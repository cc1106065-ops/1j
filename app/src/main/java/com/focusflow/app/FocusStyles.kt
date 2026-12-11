package com.focusflow.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class StyleMeta(
    val shortLabel: String,
    val isDark: Boolean,
    val bgColor: Color
)

val FocusStyleList = listOf(
    StyleMeta("规格 1 · 经典三栏", false, Color(0xFFFFFFFF)),
    StyleMeta("规格 2 · 暗夜极简", true, Color(0xFF000000)),
    StyleMeta("规格 3 · 翻页时钟", true, Color(0xFF111216)),
    StyleMeta("规格 4 · 巨字海报", false, Color(0xFFFFFFFF)),
    StyleMeta("规格 5 · 液态全屏", false, Color(0xFFFFF8F0)),
    StyleMeta("规格 6 · 待机双卡", true, Color(0xFF0B0D14))
)

data class FocusDisplayData(
    val title: String,
    val timeRangeLine: String,
    val countdownText: String,
    val progress: Float,
    val showProgress: Boolean,
    val clockHour: String,
    val clockMinute: String,
    val clockSecond: String,
    val isLandscape: Boolean,
    val dockVisible: Boolean
)

@Composable
fun FocusStyleContent(
    styleIndex: Int,
    data: FocusDisplayData,
    bottomPadding: Dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = if (data.showProgress) data.progress else 0f,
        label = "styleProg_$styleIndex"
    )
    when (styleIndex) {
        0 -> Style1ClassicTriColumn(data, animatedProgress, bottomPadding)
        1 -> Style2OledDark(data, animatedProgress, bottomPadding)
        2 -> Style3FlipClock(data, animatedProgress, bottomPadding)
        3 -> Style4GiantPoster(data, animatedProgress, bottomPadding)
        4 -> Style5LiquidSweep(data, animatedProgress, bottomPadding)
        else -> Style6StandbyDualCards(data, animatedProgress, bottomPadding)
    }
}

@Composable
private fun RingWidget(
    ringSize: Dp,
    strokeDp: Dp,
    trackColor: Color,
    progressColor: Color,
    centerFill: Color,
    progress: Float,
    showProgress: Boolean,
    countdownText: String,
    countdownSize: TextUnit,
    countdownColor: Color
) {
    Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeDp.toPx()
            val diameter = size.minDimension - strokePx
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokePx)
            )
            if (showProgress && progress > 0f) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(diameter, diameter),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
            drawCircle(
                color = centerFill,
                radius = (diameter - strokePx) / 2f
            )
        }
        Text(
            text = countdownText,
            fontSize = countdownSize,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
            color = countdownColor,
            letterSpacing = 1.sp,
            maxLines = 1,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun StackedThreeLineClock(
    hour: String,
    minute: String,
    second: String,
    fontSize: TextUnit,
    primaryColor: Color,
    secColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = hour,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = primaryColor,
            lineHeight = fontSize * 1.02f,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Text(
            text = minute,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = primaryColor,
            lineHeight = fontSize * 1.02f,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Text(
            text = second,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = secColor,
            lineHeight = fontSize * 1.02f,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

// ==================== 规格 1：经典三栏（左三段时钟 + 中大圆环倒计时 + 下大字时间段 + 右大字任务名） ====================
@Composable
private fun Style1ClassicTriColumn(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp
) {
    val ink = Color(0xFF141414)
    val sub = Color(0xFF42424A)

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(horizontal = 24.dp)
                .padding(bottom = bottomPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                StackedThreeLineClock(
                    hour = data.clockHour,
                    minute = data.clockMinute,
                    second = data.clockSecond,
                    fontSize = if (data.dockVisible) 58.sp else 68.sp,
                    primaryColor = ink,
                    secColor = ink
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                RingWidget(
                    ringSize = if (data.dockVisible) 232.dp else 274.dp,
                    strokeDp = 32.dp,
                    trackColor = Color(0xFFF1EFFD),
                    progressColor = Color(0xFF9B8AFB),
                    centerFill = Color(0xFFFDF1E2),
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = if (data.dockVisible) 56.sp else 66.sp,
                    countdownColor = ink
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = sub,
                    maxLines = 1,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = data.title,
                    fontSize = 50.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    textAlign = TextAlign.Center,
                    lineHeight = 56.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(horizontal = 24.dp)
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                fontSize = 52.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = data.title,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(24.dp))
            RingWidget(
                ringSize = 300.dp,
                strokeDp = 36.dp,
                trackColor = Color(0xFFF1EFFD),
                progressColor = Color(0xFF9B8AFB),
                centerFill = Color(0xFFFDF1E2),
                progress = animatedProgress,
                showProgress = data.showProgress,
                countdownText = data.countdownText,
                countdownSize = 72.sp,
                countdownColor = ink
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 2：暗夜 OLED 护眼黑 ====================
@Composable
private fun Style2OledDark(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp
) {
    val fg = Color(0xFFF5F5FA)
    val dim = Color(0xFF9A9AB0)

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(horizontal = 24.dp)
                .padding(bottom = bottomPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                StackedThreeLineClock(
                    hour = data.clockHour,
                    minute = data.clockMinute,
                    second = data.clockSecond,
                    fontSize = if (data.dockVisible) 58.sp else 68.sp,
                    primaryColor = fg,
                    secColor = Color(0xFF9B8AFB)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RingWidget(
                    ringSize = if (data.dockVisible) 232.dp else 274.dp,
                    strokeDp = 30.dp,
                    trackColor = Color(0xFF1D1D26),
                    progressColor = Color(0xFF8C7BFF),
                    centerFill = Color(0xFF111118),
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = if (data.dockVisible) 56.sp else 66.sp,
                    countdownColor = fg
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = dim,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = data.title,
                    fontSize = 50.sp,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                    textAlign = TextAlign.Center,
                    lineHeight = 56.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(horizontal = 24.dp)
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                fontSize = 52.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = data.title, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = fg)
            Spacer(modifier = Modifier.height(24.dp))
            RingWidget(
                ringSize = 300.dp,
                strokeDp = 34.dp,
                trackColor = Color(0xFF1D1D26),
                progressColor = Color(0xFF8C7BFF),
                centerFill = Color(0xFF111118),
                progress = animatedProgress,
                showProgress = data.showProgress,
                countdownText = data.countdownText,
                countdownSize = 72.sp,
                countdownColor = fg
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = dim,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 3：经典复古翻页时钟 ====================
@Composable
private fun FlipCard(text: String, widthDp: Dp, heightDp: Dp, fontSize: TextUnit) {
    Box(
        modifier = Modifier
            .width(widthDp)
            .height(heightDp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1E2028)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFF3F4F8),
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(Color(0xFF111216))
        )
    }
}

@Composable
private fun Style3FlipClock(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111216))
            .padding(horizontal = 28.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (data.isLandscape) 16.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val w = if (data.isLandscape) 150.dp else 104.dp
            val h = if (data.isLandscape) 150.dp else 116.dp
            val fs = if (data.isLandscape) 86.sp else 58.sp
            FlipCard(data.clockHour, w, h, fs)
            FlipCard(data.clockMinute, w, h, fs)
            FlipCard(data.clockSecond, w, h, fs)
        }

        Spacer(modifier = Modifier.height(if (data.isLandscape) 22.dp else 30.dp))

        // 粗进度条
        Box(
            modifier = Modifier
                .fillMaxWidth(if (data.isLandscape) 0.72f else 0.92f)
                .height(14.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF262934))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF9B8AFB))
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (data.isLandscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                Text(
                    text = data.title,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = data.countdownText,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB4A7FF),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF9EA2B3),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Text(text = data.title, fontSize = 38.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.countdownText,
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFB4A7FF),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 24.sp,
                color = Color(0xFF9EA2B3),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 4：极简巨字海报风 ====================
@Composable
private fun Style4GiantPoster(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp
) {
    val ink = Color(0xFF0E0E10)
    val sub = Color(0xFF4A4A54)

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(horizontal = 42.dp)
                .padding(bottom = bottomPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1.15f),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = data.countdownText,
                    fontSize = 112.sp,
                    fontWeight = FontWeight.Black,
                    color = ink,
                    lineHeight = 112.sp,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFEEEFF3))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                            .clip(RoundedCornerShape(50))
                            .background(ink)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = sub,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            Column(
                modifier = Modifier.weight(0.85f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = data.title,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = sub,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(horizontal = 28.dp)
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                fontSize = 46.sp,
                fontWeight = FontWeight.SemiBold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(text = data.title, fontSize = 46.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = data.countdownText,
                fontSize = 104.sp,
                fontWeight = FontWeight.Black,
                color = ink,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFEEEFF3))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(ink)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 5：暖杏全屏液态进度 ====================
@Composable
private fun Style5LiquidSweep(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp
) {
    val ink = Color(0xFF2B2118)
    val sub = Color(0xFF6B5848)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFF8F0))
    ) {
        // 全屏流动进度背景（剩余比例从左向右铺满）
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                .background(Color(0xFFFCE6CD))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp)
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = data.title,
                fontSize = if (data.isLandscape) 46.sp else 40.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.countdownText,
                fontSize = if (data.isLandscape) 118.sp else 96.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                color = ink,
                lineHeight = if (data.isLandscape) 118.sp else 96.sp,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}   ·   ${data.timeRangeLine}",
                fontSize = if (data.isLandscape) 28.sp else 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = sub,
                textAlign = TextAlign.Center,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 6：苹果待机风深色双表盘 ====================
@Composable
private fun Style6StandbyDualCards(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp
) {
    val bg = Color(0xFF0B0D14)
    val card = Color(0xFF161925)
    val amber = Color(0xFFFFA559)
    val mint = Color(0xFF34D399)

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .padding(bottom = bottomPadding),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左卡：超大暖橙时钟 + 任务名
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(32.dp))
                    .background(card)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Bold,
                    color = amber,
                    maxLines = 1,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = data.title,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 右卡：青绿荧光大圆环 + 下方大字时间段
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(32.dp))
                    .background(card)
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                RingWidget(
                    ringSize = if (data.dockVisible) 196.dp else 224.dp,
                    strokeDp = 24.dp,
                    trackColor = Color(0xFF23283B),
                    progressColor = mint,
                    centerFill = Color(0xFF111420),
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = if (data.dockVisible) 48.sp else 56.sp,
                    countdownColor = Color.White
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFB0B7C9),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .padding(bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(card)
                    .padding(vertical = 26.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = amber,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = data.title, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(card)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                RingWidget(
                    ringSize = 250.dp,
                    strokeDp = 28.dp,
                    trackColor = Color(0xFF23283B),
                    progressColor = mint,
                    centerFill = Color(0xFF111420),
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = 62.sp,
                    countdownColor = Color.White
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFB0B7C9),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}
