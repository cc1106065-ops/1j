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

data class IdleFingerDetectState(
    val active: Boolean = false,
    val detectedFingers: Int = 0, // 0 = 未检测到, 1..5 = 识别到的手指数
    val stabilityProgress: Float = 0f, // 0f..1f 稳定确认进度
    val statusText: String = "摄像头未开启"
)

/**
 * 喝水/空档微行动界面专属前置摄像头手指识别引擎（1~5 指自动打卡）：
 * - 仅在处于喝水界面且用户在设置中开启专属开关时启动，离开立即释放摄像头省电。
 * - 直接分析 YUV_420_888 的 Y/Cb/Cr 肤色分量（零 Bitmap 分配，兼容 Android 10 / OPPO A3）。
 * - 自动适配横屏（ROTATION_90，刘海在左）与竖屏方向。
 * - 采用「最大连通手掌区域 + 多高度水平切片指缝计数 + 1 秒连续稳定锁 + 5.5 秒防连触冷却」降低误触率。
 */
class IdleFingerCameraDetector(
    private val context: Context,
    private val onFingerConfirmed: (Int) -> Unit
) {
    private val _state = MutableStateFlow(IdleFingerDetectState())
    val state: StateFlow<IdleFingerDetectState> = _state.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraLock = Any()

    @Volatile private var activeRequested = false
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var sensorOrientation = 270
    private var chosenFpsRange: Range<Int>? = null

    private var lastProcessMs = 0L
    private var cooldownUntilMs = 0L

    // 80x60 肤色二值图（零 GC 复用）
    private val gridW = 80
    private val gridH = 60
    private val maskRaw = BooleanArray(gridW * gridH)
    private val maskClean = BooleanArray(gridW * gridH)
    private val visited = IntArray(gridW * gridH)
    private val bfsQueue = IntArray(gridW * gridH)
    private var visitStamp = 1

    // 严格 1000ms 持续稳定确认（允许最多 2 帧瞬时抖动容错，防止随手晃过误触）
    private var holdFinger = 0
    private var holdStartMs = 0L
    private var holdMatchFrames = 0
    private var holdMissFrames = 0

    fun setActive(active: Boolean) {
        if (active == activeRequested && (active == (cameraDevice != null))) return
        activeRequested = active
        if (active) {
            resetHistory()
            startCamera()
        } else {
            stopCamera()
            resetHistory()
            _state.value = IdleFingerDetectState(active = false, statusText = "摄像头未开启")
        }
    }

    fun release() {
        activeRequested = false
        stopCamera()
    }

    private fun resetHistory() {
        holdFinger = 0
        holdStartMs = 0L
        holdMatchFrames = 0
        holdMissFrames = 0
    }

    private fun startCamera() {
        synchronized(cameraLock) {
            if (cameraDevice != null) return
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) {
                _state.value = IdleFingerDetectState(active = false, statusText = "未授予摄像头权限")
                return
            }
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val frontId = try {
                cm.cameraIdList.firstOrNull { id ->
                    val chars = cm.getCameraCharacteristics(id)
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
                }
            } catch (_: Exception) {
                null
            }
            if (frontId == null) {
                _state.value = IdleFingerDetectState(active = false, statusText = "未找到前置摄像头")
                return
            }

            try {
                val chars = cm.getCameraCharacteristics(frontId)
                sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
                val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                var bestFps: Range<Int>? = null
                if (fpsRanges != null) {
                    for (r in fpsRanges) {
                        val up = r.upper
                        if (up in 10..20) {
                            if (bestFps == null || up < bestFps.upper) bestFps = r
                        }
                    }
                    if (bestFps == null) {
                        for (r in fpsRanges) {
                            if (bestFps == null || r.upper < bestFps.upper) bestFps = r
                        }
                    }
                }
                chosenFpsRange = bestFps

                val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val rawSizes: Array<Size>? = streamMap?.getOutputSizes(ImageFormat.YUV_420_888)
                var chosenSize: Size? = null
                var bestDiff = Int.MAX_VALUE
                if (rawSizes != null) {
                    for (sz in rawSizes) {
                        if (sz.width >= 160 && sz.height >= 120) {
                            val diff = abs(sz.width * sz.height - 320 * 240)
                            if (diff < bestDiff) {
                                bestDiff = diff
                                chosenSize = sz
                            }
                        }
                    }
                    if (chosenSize == null && rawSizes.isNotEmpty()) {
                        var smallest = rawSizes[0]
                        for (sz in rawSizes) {
                            if (sz.width * sz.height < smallest.width * smallest.height) {
                                smallest = sz
                            }
                        }
                        chosenSize = smallest
                    }
                }
                val finalSize = chosenSize ?: Size(320, 240)

                val thread = HandlerThread("IdleFingerCam").also { it.start() }
                bgThread = thread
                val handler = Handler(thread.looper)
                bgHandler = handler

                val reader = ImageReader.newInstance(
                    finalSize.width,
                    finalSize.height,
                    ImageFormat.YUV_420_888,
                    2
                )
                reader.setOnImageAvailableListener({ r ->
                    val img = try {
                        r.acquireLatestImage()
                    } catch (_: Exception) {
                        null
                    }
                    if (img != null) {
                        try {
                            processImage(img)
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

                _state.value = IdleFingerDetectState(active = true, statusText = "摄像头启动中...")

                cm.openCamera(frontId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        synchronized(cameraLock) {
                            if (!activeRequested) {
                                camera.close()
                                return
                            }
                            cameraDevice = camera
                            createSession(camera, reader.surface, handler)
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        stopCamera()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        stopCamera()
                        _state.value = IdleFingerDetectState(active = false, statusText = "摄像头占用或异常($error)")
                    }
                }, handler)
            } catch (_: Exception) {
                stopCamera()
                _state.value = IdleFingerDetectState(active = false, statusText = "摄像头启动失败")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun createSession(camera: CameraDevice, surface: Surface, handler: Handler) {
        try {
            camera.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        synchronized(cameraLock) {
                            if (!activeRequested || cameraDevice == null) {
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
                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                    chosenFpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                                }.build()
                                session.setRepeatingRequest(req, null, handler)
                                _state.value = IdleFingerDetectState(
                                    active = true,
                                    statusText = "镜头就绪 · 比 1–5 稳 1 秒直接倒计时"
                                )
                            } catch (_: Exception) {
                                stopCamera()
                            }
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        stopCamera()
                    }
                },
                handler
            )
        } catch (_: Exception) {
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
        }
    }

    @Suppress("DEPRECATION")
    private fun getDisplayRotationDeg(): Int {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        return when (wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }

    private fun processImage(image: Image) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastProcessMs < 95L) return // ~10 fps 省电
        lastProcessMs = now

        if (now < cooldownUntilMs) {
            val sec = ((cooldownUntilMs - now + 999L) / 1000L).coerceAtLeast(1L)
            _state.value = IdleFingerDetectState(
                active = true,
                detectedFingers = 0,
                stabilityProgress = 0f,
                statusText = "冷却中 ${sec}s（防重复打卡）"
            )
            return
        }

        val w = image.width
        val h = image.height
        val planes = image.planes
        if (planes.size < 3) return

        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val yPixStride = planes[0].pixelStride
        val uRowStride = planes[1].rowStride
        val uPixStride = planes[1].pixelStride
        val vRowStride = planes[2].rowStride
        val vPixStride = planes[2].pixelStride

        // 前置摄像头把传感器画面旋转到当前屏幕正立坐标系
        val dispDeg = getDisplayRotationDeg()
        val rotCw = (sensorOrientation + dispDeg) % 360

        var skinTotal = 0
        for (gy in 0 until gridH) {
            val ny = (gy + 0.5f) / gridH.toFloat()
            for (gx in 0 until gridW) {
                val nx = (gx + 0.5f) / gridW.toFloat()
                // 将正立坐标 (nx, ny) 映射回 sensor 坐标 (sx, sy)
                val (snx, sny) = when (rotCw) {
                    90 -> Pair(ny, 1f - nx)
                    180 -> Pair(1f - nx, 1f - ny)
                    270 -> Pair(1f - ny, nx)
                    else -> Pair(nx, ny)
                }
                val sx = (snx * (w - 1)).toInt().coerceIn(0, w - 1)
                val sy = (sny * (h - 1)).toInt().coerceIn(0, h - 1)

                val yIdx = sy * yRowStride + sx * yPixStride
                val uvX = sx ushr 1
                val uvY = sy ushr 1
                val uIdx = uvY * uRowStride + uvX * uPixStride
                val vIdx = uvY * vRowStride + uvX * vPixStride

                val yVal = yBuf.get(yIdx).toInt() and 0xFF
                val cb = uBuf.get(uIdx).toInt() and 0xFF
                val cr = vBuf.get(vIdx).toInt() and 0xFF

                val isSkin = yVal in 52..246 && cb in 76..129 && cr in 132..180
                maskRaw[gy * gridW + gx] = isSkin
                if (isSkin) skinTotal++
            }
        }

        // 快速剔除全空/过暗或画面贴脸过满
        val totalPixels = gridW * gridH
        if (skinTotal < (totalPixels * 0.035f).toInt() || skinTotal > (totalPixels * 0.68f).toInt()) {
            recordFrameFinger(0, now)
            return
        }

        // 3x3 轻量多数滤波去噪（消除散点噪声与细小孔洞）
        for (gy in 1 until gridH - 1) {
            val rowOff = gy * gridW
            for (gx in 1 until gridW - 1) {
                var cnt = 0
                for (dy in -1..1) {
                    val r = (gy + dy) * gridW
                    for (dx in -1..1) {
                        if (maskRaw[r + gx + dx]) cnt++
                    }
                }
                maskClean[rowOff + gx] = cnt >= 5
            }
        }

        // BFS 寻找最大连通肤色块（手掌 + 手指）
        visitStamp++
        if (visitStamp > 1_000_000) {
            visited.fill(0)
            visitStamp = 1
        }
        val stamp = visitStamp

        var bestArea = 0
        var bestMinX = gridW
        var bestMaxX = 0
        var bestMinY = gridH
        var bestMaxY = 0
        var bestRootIdx = -1

        for (i in 0 until totalPixels) {
            if (!maskClean[i] || visited[i] == stamp) continue
            var head = 0
            var tail = 0
            bfsQueue[tail++] = i
            visited[i] = stamp
            var area = 0
            var minX = gridW
            var maxX = 0
            var minY = gridH
            var maxY = 0
            while (head < tail) {
                val cur = bfsQueue[head++]
                val cx = cur % gridW
                val cy = cur / gridW
                area++
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy

                if (cx > 0) {
                    val n = cur - 1
                    if (maskClean[n] && visited[n] != stamp) { visited[n] = stamp; bfsQueue[tail++] = n }
                }
                if (cx + 1 < gridW) {
                    val n = cur + 1
                    if (maskClean[n] && visited[n] != stamp) { visited[n] = stamp; bfsQueue[tail++] = n }
                }
                if (cy > 0) {
                    val n = cur - gridW
                    if (maskClean[n] && visited[n] != stamp) { visited[n] = stamp; bfsQueue[tail++] = n }
                }
                if (cy + 1 < gridH) {
                    val n = cur + gridW
                    if (maskClean[n] && visited[n] != stamp) { visited[n] = stamp; bfsQueue[tail++] = n }
                }
            }
            if (area > bestArea) {
                bestArea = area
                bestMinX = minX
                bestMaxX = maxX
                bestMinY = minY
                bestMaxY = maxY
                bestRootIdx = i
            }
        }

        val blobW = bestMaxX - bestMinX + 1
        val blobH = bestMaxY - bestMinY + 1
        if (bestRootIdx < 0 || bestArea < 160 || blobH < 16 || blobW < 8) {
            recordFrameFinger(0, now)
            return
        }

        // 只保留最大连通块本身（避免背景杂物干扰扫描线）
        visitStamp++
        val keepStamp = visitStamp
        var head = 0
        var tail = 0
        bfsQueue[tail++] = bestRootIdx
        visited[bestRootIdx] = keepStamp
        while (head < tail) {
            val cur = bfsQueue[head++]
            val cx = cur % gridW
            val cy = cur / gridW
            if (cx > 0) {
                val n = cur - 1
                if (maskClean[n] && visited[n] != keepStamp) { visited[n] = keepStamp; bfsQueue[tail++] = n }
            }
            if (cx + 1 < gridW) {
                val n = cur + 1
                if (maskClean[n] && visited[n] != keepStamp) { visited[n] = keepStamp; bfsQueue[tail++] = n }
            }
            if (cy > 0) {
                val n = cur - gridW
                if (maskClean[n] && visited[n] != keepStamp) { visited[n] = keepStamp; bfsQueue[tail++] = n }
            }
            if (cy + 1 < gridH) {
                val n = cur + gridW
                if (maskClean[n] && visited[n] != keepStamp) { visited[n] = keepStamp; bfsQueue[tail++] = n }
            }
        }

        // 防止人脸/额头/身体误触发：
        // 1) 轮廓高度必须足够（>= 14），且顶部不能紧贴画面最上沿（bestMinY >= 2），避免露半张脸或头顶触发
        // 2) 面积不能超过画面 42%（人脸凑太近或大面积皮肤背景）
        if (blobH < 14 || bestMinY < 2 || bestArea > (gridW * gridH * 42) / 100) {
            recordFrameFinger(0, now)
            return
        }

        // 测量下部手掌/拳头区（58%~80% 高度）的水平跨度 palmW
        var palmWidthSum = 0
        var palmRows = 0
        val palmFracs = floatArrayOf(0.58f, 0.66f, 0.74f, 0.80f)
        for (pf in palmFracs) {
            val py = (bestMinY + (blobH * pf).toInt()).coerceIn(bestMinY, bestMaxY)
            val pOff = py * gridW
            var minPx = gridW
            var maxPx = -1
            for (px in bestMinX..bestMaxX) {
                if (visited[pOff + px] == keepStamp) {
                    if (px < minPx) minPx = px
                    if (px > maxPx) maxPx = px
                }
            }
            if (maxPx >= minPx) {
                palmWidthSum += (maxPx - minPx + 1)
                palmRows++
            }
        }
        val palmW = if (palmRows > 0) palmWidthSum.toFloat() / palmRows.toFloat() else 0f
        if (palmW < 8f) {
            recordFrameFinger(0, now)
            return
        }

        // 在手指核心区域（上 12% ~ 38%）做 6 条水平切片统计独立手指段数，并校验每根手指的合理宽度
        val sliceFracs = floatArrayOf(0.12f, 0.17f, 0.22f, 0.27f, 0.32f, 0.38f)
        val counts = IntArray(sliceFracs.size)
        val singleRunWidths = IntArray(sliceFracs.size)
        for (sIdx in sliceFracs.indices) {
            val sy = (bestMinY + (blobH * sliceFracs[sIdx]).toInt()).coerceIn(bestMinY, bestMaxY)
            val rowOff = sy * gridW
            var validRuns = 0
            var curRunLen = 0
            var maxRunLen = 0
            var hasOversizedBlob = false
            for (sx in bestMinX..bestMaxX) {
                val isBlob = visited[rowOff + sx] == keepStamp
                if (isBlob) {
                    curRunLen++
                } else {
                    if (curRunLen >= 2) {
                        if (curRunLen > 12) hasOversizedBlob = true
                        if (curRunLen > maxRunLen) maxRunLen = curRunLen
                        validRuns++
                    }
                    curRunLen = 0
                }
            }
            if (curRunLen >= 2) {
                if (curRunLen > 12) hasOversizedBlob = true
                if (curRunLen > maxRunLen) maxRunLen = curRunLen
                validRuns++
            }
            // 若该行出现宽度 > 12 像素的宽块（人脸/额头/整只手掌），该行绝不计为有效手指
            if (hasOversizedBlob) {
                counts[sIdx] = 0
            } else {
                counts[sIdx] = validRuns.coerceIn(0, 5)
                if (validRuns == 1) singleRunWidths[sIdx] = maxRunLen
            }
        }

        // 精准众数投票：要求 6 条切片中至少 3 条完全一致
        val freq = IntArray(6)
        for (c in counts) {
            if (c in 1..5) freq[c]++
        }
        var estimated = 0
        var bestFreq = 0
        for (k in 1..5) {
            if (freq[k] > bestFreq) {
                bestFreq = freq[k]
                estimated = k
            }
        }
        if (bestFreq < 3) {
            estimated = 0
        }

        // 对「1 指」施加极其严格的上细下宽指型校验，彻底杜绝坐着不动时人脸/下巴/手腕被误判为 1 指！
        // 真正的“竖起一根食指”一定是：上方细手指（宽 <= 下方拳头宽度的 54% 且 <= 11px），下方是明显更宽的拳头
        if (estimated == 1) {
            var fingerWSum = 0
            var fingerWCount = 0
            for (i in 0 until 4) {
                if (counts[i] == 1 && singleRunWidths[i] > 0) {
                    fingerWSum += singleRunWidths[i]
                    fingerWCount++
                }
            }
            if (fingerWCount < 2) {
                estimated = 0
            } else {
                val avgFingerW = fingerWSum.toFloat() / fingerWCount.toFloat()
                val ratio = avgFingerW / palmW
                if (avgFingerW > 11f || ratio > 0.54f) {
                    estimated = 0
                }
            }
        }

        recordFrameFinger(estimated, now)
    }

    private fun recordFrameFinger(fingerCount: Int, nowMs: Long) {
        if (fingerCount !in 1..5) {
            if (holdFinger != 0) {
                holdMissFrames++
                if (holdMissFrames >= 3) {
                    resetHistory()
                    _state.value = IdleFingerDetectState(
                        active = true,
                        detectedFingers = 0,
                        stabilityProgress = 0f,
                        statusText = "镜头就绪 · 比 1–5 稳 1 秒直接倒计时"
                    )
                }
            } else {
                _state.value = IdleFingerDetectState(
                    active = true,
                    detectedFingers = 0,
                    stabilityProgress = 0f,
                    statusText = "镜头就绪 · 比 1–5 稳 1 秒直接倒计时"
                )
            }
            return
        }

        if (holdFinger == 0) {
            holdFinger = fingerCount
            holdStartMs = nowMs
            holdMatchFrames = 1
            holdMissFrames = 0
            return
        }

        if (fingerCount == holdFinger) {
            holdMissFrames = 0
            holdMatchFrames++
            val elapsedMs = (nowMs - holdStartMs).coerceAtLeast(0L)
            val progress = (elapsedMs.toFloat() / 1000f).coerceIn(0f, 1f)
            if (elapsedMs >= 1000L && holdMatchFrames >= 7) {
                val confirmed = holdFinger
                cooldownUntilMs = nowMs + 8000L
                resetHistory()
                _state.value = IdleFingerDetectState(
                    active = true,
                    detectedFingers = confirmed,
                    stabilityProgress = 1f,
                    statusText = "已稳住 1 秒 · 手势 [$confirmed] 启动倒计时"
                )
                mainHandler.post {
                    onFingerConfirmed(confirmed)
                }
            } else if (elapsedMs >= 200L) {
                val secStr = String.format(java.util.Locale.US, "%.1f", elapsedMs / 1000f)
                _state.value = IdleFingerDetectState(
                    active = true,
                    detectedFingers = holdFinger,
                    stabilityProgress = progress,
                    statusText = "识别到「$holdFinger 指」保持 ${secStr}s / 1.0s"
                )
            }
        } else {
            // 允许最多 2 帧瞬时抖动，超过则切换为新手势并重新开始 1 秒计时
            holdMissFrames++
            if (holdMissFrames >= 3) {
                holdFinger = fingerCount
                holdStartMs = nowMs
                holdMatchFrames = 1
                holdMissFrames = 0
            }
        }
    }
}
