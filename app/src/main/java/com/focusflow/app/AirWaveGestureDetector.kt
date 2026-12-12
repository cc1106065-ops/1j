package com.focusflow.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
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
 * 前置摄像头低功耗隔空挥手感应引擎（基于 Camera2 极小分辨率 Y 通道光流质心轨迹）：
 * - 仅采样前摄最小 YUV 尺寸的灰度亮度层（16x12 网格 = 192 点），单帧耗时 < 0.1ms，不发热不卡顿
 * - 自动根据摄像头传感器安装角度 + 当前横竖屏方向做坐标投影与前置镜像，横屏竖屏方向完全一致
 * - 内置全局光照突变过滤、触屏暂停保护、1.1 秒防回手二次触发冷却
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
    @Volatile private var touchPaused = false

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
    private var strokeStartMs = 0L
    private var strokeLastMotionMs = 0L
    private var cooldownUntilMs = 0L
    private var lastFrameProcessMs = 0L

    fun updateConfig(enabled: Boolean, sensitivityLevel: Int, flipH: Boolean) {
        sensitivity = sensitivityLevel.coerceIn(0, 2)
        flipHorizontal = flipH
        val changed = (userEnabled != enabled)
        userEnabled = enabled
        if (enabled && lifecycleActive) {
            if (changed || cameraDevice == null) {
                startCamera()
            }
        } else {
            stopCamera()
            _status.value = if (enabled) "后台休眠中" else "已关闭"
        }
    }

    fun setLifecycleActive(active: Boolean) {
        lifecycleActive = active
        if (active && userEnabled) {
            startCamera()
        } else if (!active) {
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
        stopCamera()
        _status.value = "已关闭"
    }

    private fun resetStroke() {
        strokeActive = false
        strokeFrames = 0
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
                                _status.value = "隔空感应中（低功耗前摄）"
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
        val preferred = ranges.filter { it.upper in 12..24 }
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
        // 限频到约 18fps，降低旧机 CPU 占用
        if (now - lastFrameProcessMs < 50L) return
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
            0 -> 28 // 低灵敏度（防误触）
            2 -> 16 // 高灵敏度
            else -> 21 // 中灵敏度（推荐）
        }
        val minSwipeDist = when (sensitivity) {
            0 -> 0.30f
            2 -> 0.20f
            else -> 0.25f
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
                        // 前摄镜像：用户视角从左到右 screenX 递增，从上到下 screenY 递增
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

        // 全局开关灯或自动曝光突变时全画面一起变亮/暗（>78%），直接丢弃防误触发
        if (motionRatio > 0.78f) {
            resetStroke()
            return
        }

        if (motionRatio >= 0.055f && sumWeight > 0f) {
            val cx = sumX / sumWeight
            val cy = sumY / sumWeight

            if (!strokeActive) {
                strokeActive = true
                strokeFrames = 1
                strokeStartX = cx
                strokeStartY = cy
                strokeLastX = cx
                strokeLastY = cy
                strokeStartMs = now
                strokeLastMotionMs = now
            } else {
                // 轨迹超过 650ms 视为缓慢走动/背景变化，重新开始记录
                if (now - strokeStartMs > 650L) {
                    strokeStartX = cx
                    strokeStartY = cy
                    strokeLastX = cx
                    strokeLastY = cy
                    strokeStartMs = now
                    strokeFrames = 1
                    strokeLastMotionMs = now
                } else {
                    strokeFrames++
                    strokeLastX = cx
                    strokeLastY = cy
                    strokeLastMotionMs = now

                    // 达到足够位移即立刻响应，手感干脆不拖泥带水
                    if (strokeFrames >= 3) {
                        val dir = evaluateDirection(
                            dx = strokeLastX - strokeStartX,
                            dy = strokeLastY - strokeStartY,
                            minDist = minSwipeDist
                        )
                        if (dir != null) {
                            fireWave(dir, now)
                        }
                    }
                }
            }
        } else if (strokeActive) {
            // 手挥出画面后做一次收尾判定
            if (now - strokeLastMotionMs > 140L) {
                if (strokeFrames >= 2) {
                    val dir = evaluateDirection(
                        dx = strokeLastX - strokeStartX,
                        dy = strokeLastY - strokeStartY,
                        minDist = minSwipeDist * 0.9f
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

    private fun evaluateDirection(dx: Float, dy: Float, minDist: Float): AirWaveDirection? {
        val absX = abs(dx)
        val absY = abs(dy)
        return when {
            dx <= -minDist && absX >= absY * 1.30f -> AirWaveDirection.RIGHT_TO_LEFT
            dx >= minDist && absX >= absY * 1.30f -> AirWaveDirection.LEFT_TO_RIGHT
            dy <= -minDist && absY >= absX * 1.30f -> AirWaveDirection.BOTTOM_TO_TOP
            else -> null
        }
    }

    private fun fireWave(dir: AirWaveDirection, now: Long) {
        // 1.1 秒冷却：彻底防止挥手后“把手收回来”造成反向二次误触
        cooldownUntilMs = now + 1100L
        resetStroke()
        mainHandler.post {
            onWave(dir)
        }
    }
}
