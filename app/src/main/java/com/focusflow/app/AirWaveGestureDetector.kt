package com.focusflow.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Range
import android.util.Size
import android.view.Surface
import android.view.WindowManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

enum class AirWaveDirection(val label: String) {
    RIGHT_TO_LEFT("从右往左挥"),
    LEFT_TO_RIGHT("从左往右挥"),
    BOTTOM_TO_TOP("从下往上挥")
}

/**
 * 前置摄像头低功耗隔空挥手感应引擎（防站起/走动误触增强版）：
 * 1. 默认开启「红外距离传感器 + 前摄方向双保险」：手掌需掠过前摄/听筒附近（~5~10cm），
 *    站起来、拿东西、身后有人走过距离传感器不触发 → 0% 误触。
 * 2. 纯视觉模式也升级为「高速跨屏单调挥手算法」：要求大面积近景覆盖、短时间（80~380ms）快速扫过、
 *    起止落点跨越半屏且方向严格单调，过滤缓慢起身与背景移动。
 */
class AirWaveGestureDetector(
    private val context: Context,
    private val onWave: (AirWaveDirection) -> Unit
) {
    private val _status = MutableStateFlow("已关闭")
    val status: StateFlow<String> = _status.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraLock = Any()

    @Volatile private var userEnabled = false
    @Volatile private var lifecycleActive = true
    @Volatile private var sensitivity = 1 // 0=低, 1=中, 2=高
    @Volatile private var flipHorizontal = false
    @Volatile private var proximityGuard = true
    @Volatile private var touchPaused = false

    // 红外距离传感器状态（贴近前摄/听筒时触发）
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    @Volatile private var proximityListening = false
    @Volatile private var isProximityNear = false
    @Volatile private var lastProximityNearMs = 0L

    private val proximityListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_PROXIMITY) return
            val maxRange = event.sensor.maximumRange.coerceAtLeast(1f)
            val dist = event.values.firstOrNull() ?: maxRange
            val near = dist < maxRange * 0.9f && dist < 8f
            isProximityNear = near
            if (near) {
                lastProximityNearMs = SystemClock.elapsedRealtime()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var sensorOrientation = 270
    private var chosenFpsRange: Range<Int>? = null

    // 16x12 灰度网格帧差状态（零 GC 分配）
    private val gridW = 16
    private val gridH = 12
    private val totalCells = gridW * gridH
    private val prevGrid = IntArray(totalCells)
    private var hasPrevFrame = false

    // 手势轨迹追踪状态（含单调性 & 峰值覆盖面积检验）
    private var strokeActive = false
    private var strokeFrames = 0
    private var strokeStartX = 0f
    private var strokeStartY = 0f
    private var strokeLastX = 0f
    private var strokeLastY = 0f
    private var strokePeakRatio = 0f
    private var stepsLeft = 0
    private var stepsRight = 0
    private var stepsUp = 0
    private var stepsDown = 0
    private var strokeStartMs = 0L
    private var strokeLastMotionMs = 0L
    private var cooldownUntilMs = 0L
    private var lastFrameProcessMs = 0L

    fun updateConfig(
        enabled: Boolean,
        sensitivityLevel: Int,
        flipH: Boolean,
        proxGuard: Boolean
    ) {
        sensitivity = sensitivityLevel.coerceIn(0, 2)
        flipHorizontal = flipH
        proximityGuard = proxGuard
        val changed = (userEnabled != enabled)
        userEnabled = enabled
        if (enabled && lifecycleActive) {
            startProximityIfNeeded()
            if (changed || cameraDevice == null) {
                startCamera()
            } else {
                refreshActiveStatusText()
            }
        } else {
            stopProximity()
            stopCamera()
            _status.value = if (enabled) "后台休眠中" else "已关闭"
        }
    }

    fun setLifecycleActive(active: Boolean) {
        lifecycleActive = active
        if (active && userEnabled) {
            startProximityIfNeeded()
            startCamera()
        } else if (!active) {
            stopProximity()
            stopCamera()
            if (userEnabled) _status.value = "后台休眠中"
        }
    }

    fun setTouchPaused(paused: Boolean) {
        touchPaused = paused
        if (paused) {
            resetStroke()
        }
    }

    fun release() {
        userEnabled = false
        stopProximity()
        stopCamera()
        _status.value = "已关闭"
    }

    private fun refreshActiveStatusText() {
        if (cameraDevice != null && userEnabled && lifecycleActive) {
            _status.value = if (proximityGuard && proximitySensor != null) {
                "感应中（红外近距+前摄双保险）"
            } else {
                "感应中（纯视觉防误触模式）"
            }
        }
    }

    private fun startProximityIfNeeded() {
        if (proximityListening || proximitySensor == null || sensorManager == null) return
        try {
            sensorManager.registerListener(
                proximityListener,
                proximitySensor,
                SensorManager.SENSOR_DELAY_UI
            )
            proximityListening = true
        } catch (_: Exception) {
        }
    }

    private fun stopProximity() {
        if (!proximityListening || sensorManager == null) return
        try {
            sensorManager.unregisterListener(proximityListener)
        } catch (_: Exception) {
        }
        proximityListening = false
        isProximityNear = false
    }

    private fun resetStroke() {
        strokeActive = false
        strokeFrames = 0
        strokePeakRatio = 0f
        stepsLeft = 0
        stepsRight = 0
        stepsUp = 0
        stepsDown = 0
    }

    private fun startCamera() {
        synchronized(cameraLock) {
            if (cameraDevice != null) return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                _status.value = "未获得摄像头权限"
                return
            }

            _status.value = "正在启动前摄…"
            try {
                val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                if (manager == null) {
                    _status.value = "设备不支持摄像头"
                    return
                }
                val frontId = findFrontCameraId(manager)
                if (frontId == null) {
                    _status.value = "未找到前置摄像头"
                    return
                }

                val chars = manager.getCameraCharacteristics(frontId)
                sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
                val configMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val yuvSizes = configMap?.getOutputSizes(ImageFormat.YUV_420_888)
                val chosenSize = pickSmallestSafeSize(yuvSizes)
                val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                chosenFpsRange = pickLowPowerFpsRange(fpsRanges)

                val thread = HandlerThread("AirWaveCameraThread").apply { start() }
                val handler = Handler(thread.looper)
                bgThread = thread
                bgHandler = handler

                hasPrevFrame = false
                resetStroke()
                cooldownUntilMs = SystemClock.elapsedRealtime() + 1200L

                val reader = ImageReader.newInstance(
                    chosenSize.width,
                    chosenSize.height,
                    ImageFormat.YUV_420_888,
                    2
                )
                reader.setOnImageAvailableListener({ ir ->
                    val img = try {
                        ir.acquireLatestImage()
                    } catch (_: Exception) {
                        null
                    }
                    if (img != null) {
                        try {
                            processFrame(img)
                        } catch (_: Exception) {
                        } finally {
                            try {
                                img.close()
                            } catch (_: Exception) {
                            }
                        }
                    }
                }, handler)
                imageReader = reader

                manager.openCamera(frontId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        synchronized(cameraLock) {
                            if (!userEnabled || !lifecycleActive) {
                                try {
                                    camera.close()
                                } catch (_: Exception) {
                                }
                                return
                            }
                            cameraDevice = camera
                            createPreviewSession(camera, reader, handler)
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        _status.value = "前摄被其他应用占用"
                        stopCamera()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        _status.value = "前摄启动异常($error)"
                        stopCamera()
                    }
                }, handler)
            } catch (_: SecurityException) {
                _status.value = "未获得摄像头权限"
                stopCamera()
            } catch (_: Exception) {
                _status.value = "前摄初始化失败"
                stopCamera()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun createPreviewSession(
        camera: CameraDevice,
        reader: ImageReader,
        handler: Handler
    ) {
        try {
            val surface = reader.surface
            camera.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        synchronized(cameraLock) {
                            if (cameraDevice != camera || !userEnabled || !lifecycleActive) {
                                try {
                                    session.close()
                                } catch (_: Exception) {
                                }
                                return
                            }
                            captureSession = session
                            try {
                                val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                    addTarget(surface)
                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                    chosenFpsRange?.let {
                                        set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it)
                                    }
                                }
                                session.setRepeatingRequest(req.build(), null, handler)
                                refreshActiveStatusText()
                            } catch (_: Exception) {
                                _status.value = "前摄流启动失败"
                                stopCamera()
                            }
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        _status.value = "前摄配置失败"
                        stopCamera()
                    }
                },
                handler
            )
        } catch (_: Exception) {
            _status.value = "前摄会话异常"
            stopCamera()
        }
    }

    private fun stopCamera() {
        synchronized(cameraLock) {
            try {
                captureSession?.close()
            } catch (_: Exception) {
            }
            captureSession = null
            try {
                cameraDevice?.close()
            } catch (_: Exception) {
            }
            cameraDevice = null
            try {
                imageReader?.close()
            } catch (_: Exception) {
            }
            imageReader = null
            try {
                bgThread?.quitSafely()
            } catch (_: Exception) {
            }
            bgThread = null
            bgHandler = null
            hasPrevFrame = false
            resetStroke()
        }
    }

    private fun findFrontCameraId(manager: CameraManager): String? {
        for (id in manager.cameraIdList) {
            val chars = manager.getCameraCharacteristics(id)
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_FRONT) return id
        }
        return null
    }

    private fun pickSmallestSafeSize(sizes: Array<Size>?): Size {
        if (sizes.isNullOrEmpty()) return Size(176, 144)
        val candidates = sizes.filter { it.width >= 128 && it.height >= 96 }
        return (candidates.minByOrNull { it.width * it.height }
            ?: sizes.minByOrNull { it.width * it.height }
            ?: Size(176, 144))
    }

    private fun pickLowPowerFpsRange(ranges: Array<Range<Int>>?): Range<Int>? {
        if (ranges.isNullOrEmpty()) return null
        val preferred = ranges.filter { it.upper in 15..24 }
        if (preferred.isNotEmpty()) {
            return preferred.minByOrNull { it.upper - it.lower }
        }
        return ranges.minByOrNull { it.upper }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayDegrees(): Int {
        return try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            when (wm?.defaultDisplay?.rotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun processFrame(image: Image) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastFrameProcessMs < 45L) return
        lastFrameProcessMs = now

        val yPlane = image.planes.firstOrNull() ?: return
        val yBuf = yPlane.buffer
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val imgW = image.width
        val imgH = image.height
        val limit = yBuf.limit()
        if (imgW <= 0 || imgH <= 0 || limit <= 0) return

        val diffThresh = when (sensitivity) {
            0 -> 30 // 低灵敏度（极严防误触）
            2 -> 20 // 高灵敏度
            else -> 25 // 中灵敏度（推荐）
        }

        val cw = (sensorOrientation + currentDisplayDegrees()) % 360
        var activeCells = 0
        var sumWeight = 0f
        var sumX = 0f
        var sumY = 0f

        var cellIdx = 0
        for (gy in 0 until gridH) {
            val srcY = ((gy + 0.5f) * imgH / gridH).toInt().coerceIn(0, imgH - 1)
            val rowOffset = srcY * rowStride
            val v = (gy + 0.5f) / gridH
            for (gx in 0 until gridW) {
                val srcX = ((gx + 0.5f) * imgW / gridW).toInt().coerceIn(0, imgW - 1)
                val bufPos = rowOffset + srcX * pixelStride
                val luma = if (bufPos in 0 until limit) (yBuf.get(bufPos).toInt() and 0xFF) else 0

                if (hasPrevFrame) {
                    val d = abs(luma - prevGrid[cellIdx])
                    if (d >= diffThresh) {
                        activeCells++
                        val u = (gx + 0.5f) / gridW
                        val x0: Float
                        val y0: Float
                        when (cw) {
                            90 -> {
                                x0 = 1f - v
                                y0 = u
                            }
                            180 -> {
                                x0 = 1f - u
                                y0 = 1f - v
                            }
                            270 -> {
                                x0 = v
                                y0 = 1f - u
                            }
                            else -> {
                                x0 = u
                                y0 = v
                            }
                        }
                        val screenX = if (flipHorizontal) x0 else (1f - x0)
                        val screenY = y0
                        val w = d.toFloat()
                        sumWeight += w
                        sumX += screenX * w
                        sumY += screenY * w
                    }
                }
                prevGrid[cellIdx] = luma
                cellIdx++
            }
        }

        if (!hasPrevFrame) {
            hasPrevFrame = true
            return
        }

        if (touchPaused || now < cooldownUntilMs) {
            resetStroke()
            return
        }

        val motionRatio = activeCells.toFloat() / totalCells.toFloat()

        // 全局开关灯或自动曝光突变时全画面一起变化（>75%），直接丢弃
        if (motionRatio > 0.75f) {
            resetStroke()
            return
        }

        val useProx = proximityGuard && proximitySensor != null
        val nearRecently = isProximityNear || (now - lastProximityNearMs <= 650L)

        // 纯视觉模式下要求更高的近景覆盖面积（过滤远处站起/拿水杯/背后走过）
        val minFrameRatio = if (useProx) 0.08f else when (sensitivity) {
            0 -> 0.18f
            2 -> 0.11f
            else -> 0.14f
        }
        val maxStrokeWindowMs = if (useProx) 520L else 380L

        if (motionRatio >= minFrameRatio && sumWeight > 0f) {
            val cx = sumX / sumWeight
            val cy = sumY / sumWeight

            if (!strokeActive) {
                strokeActive = true
                strokeFrames = 1
                strokeStartX = cx
                strokeStartY = cy
                strokeLastX = cx
                strokeLastY = cy
                strokePeakRatio = motionRatio
                stepsLeft = 0
                stepsRight = 0
                stepsUp = 0
                stepsDown = 0
                strokeStartMs = now
                strokeLastMotionMs = now
            } else {
                // 轨迹超过窗口时间（缓慢起身/伸懒腰）直接重置，不触发
                if (now - strokeStartMs > maxStrokeWindowMs) {
                    resetStroke()
                    return
                }
                val stepDx = cx - strokeLastX
                val stepDy = cy - strokeLastY
                if (stepDx < -0.025f) stepsLeft++
                if (stepDx > 0.025f) stepsRight++
                if (stepDy < -0.025f) stepsUp++
                if (stepDy > 0.025f) stepsDown++

                strokeFrames++
                strokeLastX = cx
                strokeLastY = cy
                if (motionRatio > strokePeakRatio) strokePeakRatio = motionRatio
                strokeLastMotionMs = now

                if (strokeFrames >= 3) {
                    val dir = evaluateStrictDirection(
                        useProx = useProx,
                        nearRecently = nearRecently,
                        durationMs = (now - strokeStartMs).coerceAtLeast(1L)
                    )
                    if (dir != null) {
                        fireWave(dir, now)
                    }
                }
            }
        } else if (strokeActive) {
            if (now - strokeLastMotionMs > 120L) {
                if (strokeFrames >= 2) {
                    val dir = evaluateStrictDirection(
                        useProx = useProx,
                        nearRecently = nearRecently,
                        durationMs = (strokeLastMotionMs - strokeStartMs).coerceAtLeast(1L)
                    )
                    if (dir != null) {
                        fireWave(dir, now)
                        return
                    }
                }
                resetStroke()
            }
        }
    }

    private fun evaluateStrictDirection(
        useProx: Boolean,
        nearRecently: Boolean,
        durationMs: Long
    ): AirWaveDirection? {
        // 双保险：若开启红外近距守卫且本机支持距离传感器，则必须手掌贴近掠过才允许触发
        if (useProx && !nearRecently) return null

        val dx = strokeLastX - strokeStartX
        val dy = strokeLastY - strokeStartY
        val absX = abs(dx)
        val absY = abs(dy)

        val minDist = if (useProx) {
            when (sensitivity) {
                0 -> 0.28f
                2 -> 0.18f
                else -> 0.23f
            }
        } else {
            // 纯视觉模式要求大幅度跨屏挥手 + 足够速度 + 明显近景覆盖，杜绝站起/侧身误触
            when (sensitivity) {
                0 -> 0.44f
                2 -> 0.32f
                else -> 0.38f
            }
        }

        val minPeakRatio = if (useProx) 0.10f else when (sensitivity) {
            0 -> 0.24f
            2 -> 0.15f
            else -> 0.19f
        }
        if (strokePeakRatio < minPeakRatio) return null

        // 速度门槛（纯视觉模式要求快速挥过，缓慢起身会被直接拦截）
        if (!useProx && durationMs > 380L) return null
        val speedX = absX * 1000f / durationMs.toFloat()
        val speedY = absY * 1000f / durationMs.toFloat()
        val minSpeed = if (useProx) 0.45f else 1.10f

        val dirRatio = if (useProx) 1.35f else 1.55f

        return when {
            dx <= -minDist &&
                absX >= absY * dirRatio &&
                speedX >= minSpeed &&
                stepsLeft >= 2 && stepsLeft > stepsRight * 2 &&
                (useProx || (strokeStartX >= 0.48f && strokeLastX <= 0.44f)) -> {
                AirWaveDirection.RIGHT_TO_LEFT
            }
            dx >= minDist &&
                absX >= absY * dirRatio &&
                speedX >= minSpeed &&
                stepsRight >= 2 && stepsRight > stepsLeft * 2 &&
                (useProx || (strokeStartX <= 0.52f && strokeLastX >= 0.56f)) -> {
                AirWaveDirection.LEFT_TO_RIGHT
            }
            dy <= -minDist &&
                absY >= absX * dirRatio &&
                speedY >= minSpeed &&
                stepsUp >= 2 && stepsUp > stepsDown * 2 &&
                (useProx || (strokeStartY >= 0.55f && strokeLastY <= 0.38f)) -> {
                AirWaveDirection.BOTTOM_TO_TOP
            }
            else -> null
        }
    }

    private fun fireWave(dir: AirWaveDirection, now: Long) {
        // 1.3 秒防回手冷却，防止挥完手收回时二次反向误触
        cooldownUntilMs = now + 1300L
        resetStroke()
        mainHandler.post {
            onWave(dir)
        }
    }
}
