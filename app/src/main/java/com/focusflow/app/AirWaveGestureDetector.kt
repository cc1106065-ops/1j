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
 * 前置摄像头低功耗隔空挥手感应引擎（针对 20~40cm 轻挥手势 + 防起身误触专项调优）：
 * - 默认 30cm 隔空轻挥模式：只识别「紧凑局部移动目标（手掌/手指）+ 快速干脆扫过（<420ms）+ 方向单调不抖动」
 * - 自动过滤「整个人站起来/缓慢侧身」（大面积慢速移动或全身上下占满画面会被直接拦截）
 * - 可选开启「极严贴近模式（红外距离传感器 5cm 双保险）」用于嘈杂环境 0 误触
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
    @Volatile private var sensitivity = 1 // 0=低, 1=中(推荐30cm), 2=高
    @Volatile private var flipHorizontal = false
    @Volatile private var proximityGuard = false // 默认关闭，支持 30cm 隔空轻挥
    @Volatile private var touchPaused = false

    // 可选红外距离传感器（仅在用户手动开启“极严贴近模式”时生效）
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

    // 手势轨迹追踪状态
    private var strokeActive = false
    private var strokeFrames = 0
    private var strokeStartX = 0f
    private var strokeStartY = 0f
    private var strokeLastX = 0f
    private var strokeLastY = 0f
    private var strokePeakRatio = 0f
    private var strokeMaxSpanArea = 0f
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
            if (proxGuard) startProximityIfNeeded() else stopProximity()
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
            if (proximityGuard) startProximityIfNeeded()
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
                "感应中（极严贴近 5cm 双保险）"
            } else {
                "感应中（30cm 隔空轻挥 · 防起身误触）"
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
        strokeMaxSpanArea = 0f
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
                cooldownUntilMs = SystemClock.elapsedRealtime() + 1000L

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
        val preferred = ranges.filter { it.upper in 18..30 }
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
        // ~24fps 高响应采样，精准捕捉 30cm 处快速轻挥手指
        if (now - lastFrameProcessMs < 38L) return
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
            0 -> 24 // 低（更抗噪）
            2 -> 14 // 高（极轻挥）
            else -> 18 // 中（推荐：30cm 手指轻挥）
        }

        val cw = (sensorOrientation + currentDisplayDegrees()) % 360
        var activeCells = 0
        var sumWeight = 0f
        var sumX = 0f
        var sumY = 0f
        var minX = 1f
        var maxX = 0f
        var minY = 1f
        var maxY = 0f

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
                        if (screenX < minX) minX = screenX
                        if (screenX > maxX) maxX = screenX
                        if (screenY < minY) minY = screenY
                        if (screenY > maxY) maxY = screenY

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
        val spanArea = if (activeCells > 0) ((maxX - minX) * (maxY - minY)).coerceIn(0f, 1f) else 0f

        // 全屏光照突变或整个人贴脸大范围晃动（>68%），直接忽略
        if (motionRatio > 0.68f) {
            resetStroke()
            return
        }

        val useProx = proximityGuard && proximitySensor != null
        val nearRecently = isProximityNear || (now - lastProximityNearMs <= 650L)

        // 30cm 处手指/手掌轻挥通常只占 3.5%~35% 画面
        val minFrameRatio = when (sensitivity) {
            0 -> 0.055f
            2 -> 0.025f
            else -> 0.038f
        }
        val maxStrokeWindowMs = 420L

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
                strokeMaxSpanArea = spanArea
                stepsLeft = 0
                stepsRight = 0
                stepsUp = 0
                stepsDown = 0
                strokeStartMs = now
                strokeLastMotionMs = now
            } else {
                // 超过 420ms 的持续动作属于缓慢起身/挪动身体，直接进入短冷却不触发
                if (now - strokeStartMs > maxStrokeWindowMs) {
                    resetStroke()
                    cooldownUntilMs = now + 350L
                    return
                }
                val stepDx = cx - strokeLastX
                val stepDy = cy - strokeLastY
                if (stepDx < -0.02f) stepsLeft++
                if (stepDx > 0.02f) stepsRight++
                if (stepDy < -0.02f) stepsUp++
                if (stepDy > 0.02f) stepsDown++

                strokeFrames++
                strokeLastX = cx
                strokeLastY = cy
                if (motionRatio > strokePeakRatio) strokePeakRatio = motionRatio
                if (spanArea > strokeMaxSpanArea) strokeMaxSpanArea = spanArea
                strokeLastMotionMs = now

                if (strokeFrames >= 2) {
                    val dir = evaluateDirection(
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
            if (now - strokeLastMotionMs > 110L) {
                if (strokeFrames >= 2) {
                    val dir = evaluateDirection(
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

    private fun evaluateDirection(
        useProx: Boolean,
        nearRecently: Boolean,
        durationMs: Long
    ): AirWaveDirection? {
        if (useProx && !nearRecently) return null

        val dx = strokeLastX - strokeStartX
        val dy = strokeLastY - strokeStartY
        val absX = abs(dx)
        val absY = abs(dy)

        // 针对 30cm 手指轻挥：行程适中（22%画面）但速度干脆，同时过滤全身站起（满屏大面积慢速移动）
        val minDist = when (sensitivity) {
            0 -> 0.28f
            2 -> 0.16f
            else -> 0.21f
        }
        val minSpeed = when (sensitivity) {
            0 -> 1.05f
            2 -> 0.55f
            else -> 0.80f
        }

        if (durationMs > 420L) return null

        // 核心防“站起来误触”判定：整个人站起时身体+肩膀横跨大半个画面（motionRatio 大且覆盖框占全屏 >65%），
        // 且速度通常偏慢；30cm 手指/手掌挥动是紧凑局部快扫
        if (!useProx && strokePeakRatio > 0.48f && strokeMaxSpanArea > 0.68f) {
            return null
        }

        val speedX = absX * 1000f / durationMs.toFloat()
        val speedY = absY * 1000f / durationMs.toFloat()
        val dirRatio = 1.40f

        return when {
            dx <= -minDist &&
                absX >= absY * dirRatio &&
                speedX >= minSpeed &&
                stepsLeft >= 2 && stepsRight == 0 -> {
                AirWaveDirection.RIGHT_TO_LEFT
            }
            dx >= minDist &&
                absX >= absY * dirRatio &&
                speedX >= minSpeed &&
                stepsRight >= 2 && stepsLeft == 0 -> {
                AirWaveDirection.LEFT_TO_RIGHT
            }
            dy <= -minDist &&
                absY >= absX * dirRatio &&
                speedY >= minSpeed &&
                stepsUp >= 2 && stepsDown == 0 &&
                // 往上挥额外防起身：起身时通常连带下半身大面积一起上升，要求移动更干脆快速
                (useProx || speedY >= minSpeed * 1.15f) -> {
                AirWaveDirection.BOTTOM_TO_TOP
            }
            else -> null
        }
    }

    private fun fireWave(dir: AirWaveDirection, now: Long) {
        // 1.05 秒冷却：防止挥手后收手造成反向二次触发
        cooldownUntilMs = now + 1050L
        resetStroke()
        mainHandler.post {
            onWave(dir)
        }
    }
}
