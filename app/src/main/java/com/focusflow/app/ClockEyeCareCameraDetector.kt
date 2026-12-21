package com.focusflow.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Range
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs

const val EYE_CARE_WORK_SECONDS = 20 * 60
const val EYE_CARE_BREAK_SECONDS = 3 * 60
const val EYE_CARE_AWAY_RESET_SECONDS = 3 * 60

data class ClockEyeCareCameraState(
    val isRunning: Boolean = false,
    val isPresent: Boolean = false,
    val faceCount: Int = 0,
    val errorText: String? = null
)

data class ClockEyeCareUiState(
    val enabled: Boolean = false,
    val isCameraRunning: Boolean = false,
    val isPresent: Boolean = false,
    val workRemainSec: Int = EYE_CARE_WORK_SECONDS,
    val isRedBreakActive: Boolean = false,
    val breakRemainSec: Int = EYE_CARE_BREAK_SECONDS
)

/**
 * 时间界面专属前置摄像头在座检测器（仅用于纯时间空闲页的 20 分钟久坐护眼红屏提醒）：
 * - 优先使用 Android Camera2 硬件人脸检测 (STATISTICS_FACE_DETECT_MODE_SIMPLE)
 * - 叠加低帧率 YUV 肤色区域检测兜底（低头打字/侧脸也能稳定识别在座）
 * - 内置防抖：在座确认快 (~1.0s)，离座确认稳 (~3.0s)，防止眨眼或短暂低头误判离开
 */
class ClockEyeCareCameraDetector(
    private val context: Context
) {
    private val _state = MutableStateFlow(ClockEyeCareCameraState())
    val state: StateFlow<ClockEyeCareCameraState> = _state.asStateFlow()

    private var active = false
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null

    @Volatile
    private var opening = false

    @Volatile
    private var supportsFaceDetect = false

    @Volatile
    private var lastFaceDetectMs = 0L

    @Volatile
    private var lastFaceCount = 0

    @Volatile
    private var lastSkinPresentMs = 0L

    private var lastFrameAnalyzeMs = 0L
    private var rawPresentStartMs = 0L
    private var rawAbsentStartMs = 0L
    private var confirmedPresent = false

    fun setActive(enabled: Boolean) {
        if (active == enabled) return
        active = enabled
        if (enabled) {
            startCamera()
        } else {
            stopCamera()
        }
    }

    fun release() {
        active = false
        stopCamera()
    }

    @SuppressLint("MissingPermission")
    private fun startCamera() {
        if (opening || cameraDevice != null) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            _state.value = ClockEyeCareCameraState(
                isRunning = false,
                isPresent = false,
                errorText = "未授摄像头权限"
            )
            return
        }
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val frontId = findFrontCameraId(manager)
        if (frontId == null) {
            _state.value = ClockEyeCareCameraState(
                isRunning = false,
                isPresent = false,
                errorText = "未找到前置摄像头"
            )
            return
        }

        opening = true
        lastFaceDetectMs = 0L
        lastFaceCount = 0
        lastSkinPresentMs = 0L
        lastFrameAnalyzeMs = 0L
        rawPresentStartMs = 0L
        rawAbsentStartMs = 0L
        confirmedPresent = false

        val thread = HandlerThread("FocusEyeCareCam").apply { start() }
        val handler = Handler(thread.looper)
        cameraThread = thread
        cameraHandler = handler

        try {
            val chars = manager.getCameraCharacteristics(frontId)
            val faceModes = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
            supportsFaceDetect = faceModes != null &&
                faceModes.any { it == CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE || it == CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL }

            val size = pickSmallYuvSize(chars)
            val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
            reader.setOnImageAvailableListener({ r ->
                val img = try {
                    r.acquireLatestImage()
                } catch (_: Throwable) {
                    null
                } ?: return@setOnImageAvailableListener
                try {
                    processImage(img)
                } catch (_: Throwable) {
                } finally {
                    try {
                        img.close()
                    } catch (_: Throwable) {
                    }
                }
            }, handler)
            imageReader = reader

            manager.openCamera(frontId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    opening = false
                    if (!active) {
                        try {
                            camera.close()
                        } catch (_: Throwable) {
                        }
                        return
                    }
                    cameraDevice = camera
                    createCaptureSession(camera, reader, chars, handler)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    opening = false
                    try {
                        camera.close()
                    } catch (_: Throwable) {
                    }
                    cameraDevice = null
                    _state.value = ClockEyeCareCameraState(isRunning = false, isPresent = false)
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    opening = false
                    try {
                        camera.close()
                    } catch (_: Throwable) {
                    }
                    cameraDevice = null
                    _state.value = ClockEyeCareCameraState(
                        isRunning = false,
                        isPresent = false,
                        errorText = "摄像头错误($error)"
                    )
                }
            }, handler)
        } catch (t: Throwable) {
            opening = false
            stopCamera()
            _state.value = ClockEyeCareCameraState(
                isRunning = false,
                isPresent = false,
                errorText = t.message ?: "摄像头打开失败"
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun createCaptureSession(
        camera: CameraDevice,
        reader: ImageReader,
        chars: CameraCharacteristics,
        handler: Handler
    ) {
        try {
            val surface = reader.surface
            camera.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (!active || cameraDevice == null) {
                            try {
                                session.close()
                            } catch (_: Throwable) {
                            }
                            return
                        }
                        captureSession = session
                        try {
                            val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(surface)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                if (supportsFaceDetect) {
                                    set(
                                        CaptureRequest.STATISTICS_FACE_DETECT_MODE,
                                        CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE
                                    )
                                }
                                pickLowFpsRange(chars)?.let { fps ->
                                    set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps)
                                }
                            }
                            session.setRepeatingRequest(
                                req.build(),
                                object : CameraCaptureSession.CaptureCallback() {
                                    override fun onCaptureCompleted(
                                        session: CameraCaptureSession,
                                        request: CaptureRequest,
                                        result: TotalCaptureResult
                                    ) {
                                        if (!active) return
                                        val faces = try {
                                            result.get(CaptureResult.STATISTICS_FACES)
                                        } catch (_: Throwable) {
                                            null
                                        }
                                        val count = faces?.size ?: 0
                                        lastFaceCount = count
                                        if (count > 0) {
                                            lastFaceDetectMs = SystemClock.elapsedRealtime()
                                        }
                                    }
                                },
                                handler
                            )
                            _state.value = ClockEyeCareCameraState(
                                isRunning = true,
                                isPresent = confirmedPresent,
                                faceCount = lastFaceCount
                            )
                        } catch (_: Throwable) {
                            stopCamera()
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        stopCamera()
                    }
                },
                handler
            )
        } catch (_: Throwable) {
            stopCamera()
        }
    }

    private fun stopCamera() {
        opening = false
        try {
            captureSession?.stopRepeating()
        } catch (_: Throwable) {
        }
        try {
            captureSession?.close()
        } catch (_: Throwable) {
        }
        captureSession = null
        try {
            cameraDevice?.close()
        } catch (_: Throwable) {
        }
        cameraDevice = null
        try {
            imageReader?.close()
        } catch (_: Throwable) {
        }
        imageReader = null
        try {
            cameraThread?.quitSafely()
        } catch (_: Throwable) {
        }
        cameraThread = null
        cameraHandler = null
        confirmedPresent = false
        rawPresentStartMs = 0L
        rawAbsentStartMs = 0L
        _state.value = ClockEyeCareCameraState(isRunning = false, isPresent = false, faceCount = 0)
    }

    private fun findFrontCameraId(manager: CameraManager): String? {
        return try {
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun pickSmallYuvSize(chars: CameraCharacteristics): Size {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888) ?: return Size(320, 240)
        return sizes
            .filter { it.width in 160..640 && it.height in 120..480 }
            .minByOrNull { abs(it.width * it.height - 320 * 240) }
            ?: sizes.minByOrNull { it.width * it.height }
            ?: Size(320, 240)
    }

    private fun pickLowFpsRange(chars: CameraCharacteristics): Range<Int>? {
        val ranges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: return null
        return ranges
            .filter { it.upper in 8..20 }
            .minByOrNull { it.upper }
            ?: ranges.minByOrNull { it.upper }
    }

    private fun processImage(image: Image) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastFrameAnalyzeMs < 400L) return
        lastFrameAnalyzeMs = now

        val width = image.width
        val height = image.height
        val planes = image.planes
        if (planes.size < 3 || width < 32 || height < 32) return

        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val yPixelStride = planes[0].pixelStride
        val uRowStride = planes[1].rowStride
        val uPixelStride = planes[1].pixelStride
        val vRowStride = planes[2].rowStride
        val vPixelStride = planes[2].pixelStride

        val step = 8
        val xStart = width / 8
        val xEnd = width - xStart
        val yStart = height / 8
        val yEnd = height - yStart

        var sampleCount = 0
        var skinCount = 0
        var ySum = 0L

        var py = yStart
        while (py < yEnd) {
            val yRowOff = py * yRowStride
            val uvY = py shr 1
            val uRowOff = uvY * uRowStride
            val vRowOff = uvY * vRowStride
            var px = xStart
            while (px < xEnd) {
                val yIdx = yRowOff + px * yPixelStride
                val uvX = px shr 1
                val uIdx = uRowOff + uvX * uPixelStride
                val vIdx = vRowOff + uvX * vPixelStride
                if (yIdx < yBuf.limit() && uIdx < uBuf.limit() && vIdx < vBuf.limit()) {
                    val yVal = yBuf.get(yIdx).toInt() and 0xFF
                    val cb = uBuf.get(uIdx).toInt() and 0xFF
                    val cr = vBuf.get(vIdx).toInt() and 0xFF
                    ySum += yVal
                    sampleCount++
                    if (yVal in 45..245 && cb in 77..127 && cr in 133..173) {
                        skinCount++
                    }
                }
                px += step
            }
            py += step
        }

        if (sampleCount <= 0) return
        val avgY = ySum.toFloat() / sampleCount.toFloat()
        val skinRatio = skinCount.toFloat() / sampleCount.toFloat()

        val skinHit = if (supportsFaceDetect) {
            avgY >= 24f && skinRatio >= 0.095f
        } else {
            avgY >= 22f && skinRatio >= 0.075f
        }
        if (skinHit) {
            lastSkinPresentMs = now
        }

        val faceRecent = (now - lastFaceDetectMs) <= 1800L
        val skinRecent = (now - lastSkinPresentMs) <= 1500L
        val rawPresent = faceRecent || skinRecent

        if (rawPresent) {
            rawAbsentStartMs = 0L
            if (rawPresentStartMs == 0L) rawPresentStartMs = now
            // 人脸直接命中时快速确认在座（~0.8s），纯肤色兜底 ~1.4s 确认
            val confirmDelay = if (faceRecent) 800L else 1400L
            if (!confirmedPresent && (now - rawPresentStartMs) >= confirmDelay) {
                confirmedPresent = true
            }
        } else {
            rawPresentStartMs = 0L
            if (rawAbsentStartMs == 0L) rawAbsentStartMs = now
            // 连续 3 秒检测不到人才判定为已离开，防止低头/眨眼误判
            if (confirmedPresent && (now - rawAbsentStartMs) >= 3000L) {
                confirmedPresent = false
            }
        }

        _state.value = ClockEyeCareCameraState(
            isRunning = true,
            isPresent = confirmedPresent,
            faceCount = if (faceRecent) lastFaceCount.coerceAtLeast(1) else 0,
            errorText = null
        )
    }
}

private fun formatEyeCareMmSs(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val m = safe / 60
    val s = safe % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

/**
 * 纯时间界面右上角护眼倒计时小胶囊（显示 20:00 久坐倒计时与在座检测状态）
 */
@Composable
fun ClockEyeCareTopRightPill(
    uiState: ClockEyeCareUiState,
    isDarkBg: Boolean,
    modifier: Modifier = Modifier
) {
    val dotColor = when {
        !uiState.isCameraRunning -> Color(0xFF9CA3AF)
        uiState.isPresent -> Color(0xFF22C55E)
        else -> Color(0xFFF59E0B)
    }
    val bgColor = if (isDarkBg) Color(0xAA16181F) else Color(0xD9FFFFFF)
    val borderColor = if (uiState.isPresent) {
        Color(0x6622C55E)
    } else if (isDarkBg) {
        Color(0x33FFFFFF)
    } else {
        Color(0x22000000)
    }
    val textColor = if (isDarkBg) Color(0xFFF3F4F6) else Color(0xFF1F2937)
    val subColor = if (isDarkBg) Color(0xB3D1D5DB) else Color(0xFF6B7280)

    Row(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.displayCutout)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = "护眼 ${formatEyeCareMmSs(uiState.workRemainSec)}",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = textColor
        )
        Text(
            text = when {
                !uiState.isCameraRunning -> "启动中"
                uiState.isPresent -> "在座"
                else -> "离座暂停"
            },
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = subColor
        )
    }
}

/**
 * 满 20 分钟后触发的全屏护眼红屏覆盖层：
 * - 检测到仍在屏幕前：3:00 倒计时暂停，红屏绝不结束
 * - 检测到离开屏幕前：3:00 倒计时开始，满 3 分钟后自动恢复时间界面
 */
@Composable
fun ClockEyeCareRedBreakOverlay(
    uiState: ClockEyeCareUiState,
    isLandscape: Boolean,
    onManualDismiss: () -> Unit
) {
    val redBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF991B1B),
            Color(0xFFDC2626),
            Color(0xFF7F1D1D)
        )
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(redBrush)
            .clickable(enabled = false) {}
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 24.dp, vertical = if (isLandscape) 16.dp else 32.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 10.dp else 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x38000000))
                    .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "数字视疲劳 (CVS) 强制干预 · 20-20-20 护眼法则",
                    color = Color(0xFFFEE2E2),
                    fontSize = if (isLandscape) 11.sp else 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "睫状肌放松 · 立即离座远眺",
                color = Color.White,
                fontSize = if (isLandscape) 28.sp else 32.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "连续近距离用眼已满 20 分钟，请起身离开屏幕并远眺 6 米外景物，解除调节痉挛、缓解视网膜光氧化与干眼疲劳。",
                color = Color(0xFFFECACA),
                fontSize = if (isLandscape) 13.sp else 14.sp,
                lineHeight = if (isLandscape) 19.sp else 21.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Text(
                text = formatEyeCareMmSs(uiState.breakRemainSec),
                color = Color.White,
                fontSize = if (isLandscape) 72.sp else 84.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )

            val statusBg = if (uiState.isPresent) Color(0xCC450A0A) else Color(0x40000000)
            val statusBorder = if (uiState.isPresent) Color(0xFFFCA5A5) else Color(0xAA86EFAC)
            val statusDot = if (uiState.isPresent) Color(0xFFFDE047) else Color(0xFF4ADE80)
            val statusText = if (uiState.isPresent) {
                "检测到你仍在屏幕前 · 倒计时已暂停（离座后才会开始 3 分钟）"
            } else {
                "已检测到离座 · 睫状肌远眺恢复倒计时进行中"
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(statusBg)
                    .border(1.2.dp, statusBorder, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(statusDot)
                )
                Text(
                    text = statusText,
                    color = Color.White,
                    fontSize = if (isLandscape) 12.sp else 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            if (!isLandscape) {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // 暗光环境应急手动关闭入口（低调置底，不破坏强制护眼感）
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(50))
                .background(Color(0x28000000))
                .clickable { onManualDismiss() }
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "暗光误判？手动结束本次护眼",
                color = Color(0xB3FEE2E2),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
