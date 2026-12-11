package com.focusflow.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.graphicsLayer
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
    val bgColor: Color,
    val badgeBg: Color,
    val badgeFg: Color
)

data class SwatchColor(
    val name: String,
    val color: Color
)

// 10 种高对比度文字/主色
val CustomFgPalette = listOf(
    SwatchColor("极黑", Color(0xFF111111)),
    SwatchColor("深咖", Color(0xFF24160D)),
    SwatchColor("烘焙棕", Color(0xFF6B3E1D)),
    SwatchColor("朱砂红", Color(0xFFC93B2B)),
    SwatchColor("博朗橙", Color(0xFFD95304)),
    SwatchColor("森林绿", Color(0xFF1B5E3A)),
    SwatchColor("藏青蓝", Color(0xFF1D3E8A)),
    SwatchColor("薰衣草", Color(0xFF6D52E8)),
    SwatchColor("石墨灰", Color(0xFF3F434A)),
    SwatchColor("纯白", Color(0xFFFFFFFF))
)

// 10 种高对比度日间背景色（白 / 暖纸 / 咖啡 / 护眼浅色系）
val CustomBgPalette = listOf(
    SwatchColor("纯白", Color(0xFFFFFFFF)),
    SwatchColor("暖纸白", Color(0xFFFAF7F2)),
    SwatchColor("奶杏白", Color(0xFFFFF5E8)),
    SwatchColor("淡拿铁", Color(0xFFF3E6D6)),
    SwatchColor("经典咖啡", Color(0xFFE6D2BA)),
    SwatchColor("焦糖卡其", Color(0xFFD6BA98)),
    SwatchColor("浅灰纸", Color(0xFFEEEEF2)),
    SwatchColor("薄荷绿", Color(0xFFEBF4EC)),
    SwatchColor("晴空蓝", Color(0xFFECF3FA)),
    SwatchColor("浅薰衣草", Color(0xFFF2EEFC))
)

fun resolveCustomFg(config: FocusCustomConfig): Color? {
    val idx = config.fgColorIndex - 1
    return CustomFgPalette.getOrNull(idx)?.color
}

fun resolveCustomBg(config: FocusCustomConfig): Color? {
    val idx = config.bgColorIndex - 1
    return CustomBgPalette.getOrNull(idx)?.color
}

val FocusStyleList = listOf(
    StyleMeta("规格 1 · 经典三栏", Color(0xFFFFFFFF), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 2 · 白底巨字", Color(0xFFFFFFFF), Color(0x180E0E10), Color(0xFF0E0E10)),
    StyleMeta("规格 3 · 拿铁巨字", Color(0xFFEDE0D0), Color(0x2223150C), Color(0xFF23150C)),
    StyleMeta("规格 4 · 博朗极简", Color(0xFFF7F7F4), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 5 · 白底翻页", Color(0xFFF3EFE8), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 6 · 实体红盘", Color(0xFFFFFFFF), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 7 · 咖啡双卡", Color(0xFFE7D7C3), Color(0x2224160D), Color(0xFF24160D))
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
    config: FocusCustomConfig,
    bottomPadding: Dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = if (data.showProgress) data.progress else 0f,
        label = "styleProg_$styleIndex"
    )
    val customBg = resolveCustomBg(config)
    val customFg = resolveCustomFg(config)
    val resolvedBg = customBg ?: FocusStyleList[styleIndex].bgColor
    val scale = config.scalePercent.coerceIn(50, 150) / 100f

    // 背景铺满全屏不随缩放留白边，前景内容按精确百分比缩放并按 XY 平移
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(resolvedBg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = config.offsetX.dp.toPx()
                    translationY = config.offsetY.dp.toPx()
                }
        ) {
            when (styleIndex) {
                0 -> Style1ClassicTriColumn(data, animatedProgress, bottomPadding, customFg)
                1 -> Style2WhiteGiantPoster(data, animatedProgress, bottomPadding, customFg)
                2 -> Style3LatteGiantPoster(data, animatedProgress, bottomPadding, customFg)
                3 -> Style4BraunMinimal(data, animatedProgress, bottomPadding, customFg)
                4 -> Style5WhiteFlipClock(data, animatedProgress, bottomPadding, customFg)
                5 -> Style6TimeTimerPie(data, animatedProgress, bottomPadding, customFg)
                else -> Style7CoffeeDualCards(data, animatedProgress, bottomPadding, customFg)
            }
        }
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
            fontWeight = FontWeight.Bold,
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
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = hour,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = color,
            lineHeight = fontSize * 1.02f,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Text(
            text = minute,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = color,
            lineHeight = fontSize * 1.02f,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Text(
            text = second,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = color,
            lineHeight = fontSize * 1.02f,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

// ==================== 规格 1：经典三栏 ====================
@Composable
private fun Style1ClassicTriColumn(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    customFg: Color?
) {
    val ink = customFg ?: Color(0xFF121214)
    val sub = customFg?.copy(alpha = 0.78f) ?: Color(0xFF3A3A42)
    val accent = customFg ?: Color(0xFF7B61FF)

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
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
                    color = ink
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RingWidget(
                    ringSize = if (data.dockVisible) 232.dp else 274.dp,
                    strokeDp = 32.dp,
                    trackColor = accent.copy(alpha = 0.16f),
                    progressColor = accent,
                    centerFill = Color(0xFFFDF0DF),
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
                    fontWeight = FontWeight.Bold,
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
            Text(text = data.title, fontSize = 42.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(modifier = Modifier.height(24.dp))
            RingWidget(
                ringSize = 300.dp,
                strokeDp = 36.dp,
                trackColor = accent.copy(alpha = 0.16f),
                progressColor = accent,
                centerFill = Color(0xFFFDF0DF),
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
                fontWeight = FontWeight.Bold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 2 & 3：巨字海报模板 ====================
@Composable
private fun GiantPosterLayout(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    inkColor: Color,
    subColor: Color,
    barTrack: Color,
    barFill: Color
) {
    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 42.dp)
                .padding(bottom = bottomPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1.18f),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = data.countdownText,
                    fontSize = 122.sp,
                    fontWeight = FontWeight.Black,
                    color = inkColor,
                    lineHeight = 122.sp,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(barTrack)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                            .clip(RoundedCornerShape(50))
                            .background(barFill)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = subColor,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            Column(
                modifier = Modifier.weight(0.82f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = data.title,
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Black,
                    color = inkColor,
                    textAlign = TextAlign.End,
                    lineHeight = 62.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    color = subColor,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp)
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = subColor,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(text = data.title, fontSize = 48.sp, fontWeight = FontWeight.Black, color = inkColor)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = data.countdownText,
                fontSize = 108.sp,
                fontWeight = FontWeight.Black,
                color = inkColor,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(50))
                    .background(barTrack)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(barFill)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = subColor,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun Style2WhiteGiantPoster(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    customFg: Color?
) {
    val ink = customFg ?: Color(0xFF0D0D10)
    val sub = customFg?.copy(alpha = 0.78f) ?: Color(0xFF3E3E48)
    GiantPosterLayout(
        data = data,
        animatedProgress = animatedProgress,
        bottomPadding = bottomPadding,
        inkColor = ink,
        subColor = sub,
        barTrack = ink.copy(alpha = 0.14f),
        barFill = ink
    )
}

@Composable
private fun Style3LatteGiantPoster(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    customFg: Color?
) {
    val ink = customFg ?: Color(0xFF23150C)
    val sub = customFg?.copy(alpha = 0.8f) ?: Color(0xFF5A3B24)
    val fill = customFg ?: Color(0xFF6B3E1D)
    GiantPosterLayout(
        data = data,
        animatedProgress = animatedProgress,
        bottomPadding = bottomPadding,
        inkColor = ink,
        subColor = sub,
        barTrack = fill.copy(alpha = 0.18f),
        barFill = fill
    )
}

// ==================== 规格 4：博朗 / MUJI 工业风 ====================
@Composable
private fun Style4BraunMinimal(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    customFg: Color?
) {
    val ink = customFg ?: Color(0xFF111111)
    val sub = customFg?.copy(alpha = 0.76f) ?: Color(0xFF454545)
    val braunOrange = customFg ?: Color(0xFFE85D04)
    val lineColor = ink.copy(alpha = 0.18f)

    if (data.isLandscape) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 38.dp, vertical = 22.dp)
                .padding(bottom = bottomPadding),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = data.title,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(lineColor))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = data.countdownText,
                    fontSize = 116.sp,
                    fontWeight = FontWeight.Black,
                    color = ink,
                    lineHeight = 116.sp,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = sub,
                    modifier = Modifier.padding(bottom = 14.dp),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ink.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(braunOrange)
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp, vertical = 32.dp)
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                fontSize = 46.sp,
                fontWeight = FontWeight.Bold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(lineColor))
            Spacer(modifier = Modifier.height(18.dp))
            Text(text = data.title, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(modifier = Modifier.height(16.dp))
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
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ink.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(braunOrange)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 5：白底翻页时钟 ====================
@Composable
private fun LightFlipCard(text: String, widthDp: Dp, heightDp: Dp, fontSize: TextUnit, textColor: Color) {
    Box(
        modifier = Modifier
            .width(widthDp)
            .height(heightDp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White)
            .border(1.5.dp, Color(0xFFDED8CE), RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            color = textColor,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(Color(0xFFE8E2D9))
        )
    }
}

@Composable
private fun Style5WhiteFlipClock(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    customFg: Color?
) {
    val ink = customFg ?: Color(0xFF181614)
    val sub = customFg?.copy(alpha = 0.78f) ?: Color(0xFF524B42)
    val accent = customFg ?: Color(0xFF8C4A22)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (data.isLandscape) 16.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val w = if (data.isLandscape) 152.dp else 104.dp
            val h = if (data.isLandscape) 148.dp else 116.dp
            val fs = if (data.isLandscape) 86.sp else 58.sp
            LightFlipCard(data.clockHour, w, h, fs, ink)
            LightFlipCard(data.clockMinute, w, h, fs, ink)
            LightFlipCard(data.clockSecond, w, h, fs, ink)
        }

        Spacer(modifier = Modifier.height(if (data.isLandscape) 20.dp else 28.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(if (data.isLandscape) 0.74f else 0.92f)
                .height(14.dp)
                .clip(RoundedCornerShape(50))
                .background(ink.copy(alpha = 0.14f))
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

        if (data.isLandscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                Text(text = data.title, fontSize = 42.sp, fontWeight = FontWeight.Bold, color = ink)
                Text(
                    text = data.countdownText,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black,
                    color = accent,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = sub,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Text(text = data.title, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.countdownText,
                fontSize = 66.sp,
                fontWeight = FontWeight.Black,
                color = accent,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 6：实体红盘计时器 ====================
@Composable
private fun TimeTimerDial(
    dialSize: Dp,
    progress: Float,
    showProgress: Boolean,
    pieColor: Color,
    borderColor: Color
) {
    Canvas(modifier = Modifier.size(dialSize)) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = Color(0xFFF3F3F0), radius = radius, center = center)
        drawCircle(
            color = borderColor,
            radius = radius - 3.dp.toPx(),
            center = center,
            style = Stroke(width = 4.dp.toPx())
        )
        val sweep = if (showProgress) 360f * progress.coerceIn(0f, 1f) else 0f
        if (sweep > 0f) {
            val pad = 16.dp.toPx()
            drawArc(
                color = pieColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = true,
                topLeft = Offset(pad, pad),
                size = Size(size.width - pad * 2, size.height - pad * 2)
            )
        }
        drawCircle(color = Color.White, radius = radius * 0.22f, center = center)
        drawCircle(
            color = borderColor,
            radius = radius * 0.22f,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )
    }
}

@Composable
private fun Style6TimeTimerPie(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    customFg: Color?
) {
    val ink = customFg ?: Color(0xFF141414)
    val sub = customFg?.copy(alpha = 0.78f) ?: Color(0xFF45454C)
    val pie = customFg ?: Color(0xFFD94832)

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp)
                .padding(bottom = bottomPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TimeTimerDial(
                dialSize = if (data.dockVisible) 244.dp else 284.dp,
                progress = animatedProgress,
                showProgress = data.showProgress,
                pieColor = pie,
                borderColor = ink
            )
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(start = 24.dp)
            ) {
                Text(
                    text = data.title,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = data.countdownText,
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Black,
                    color = pie,
                    lineHeight = 96.sp,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = sub,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = data.title, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(modifier = Modifier.height(22.dp))
            TimeTimerDial(
                dialSize = 264.dp,
                progress = animatedProgress,
                showProgress = data.showProgress,
                pieColor = pie,
                borderColor = ink
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = data.countdownText,
                fontSize = 72.sp,
                fontWeight = FontWeight.Black,
                color = pie,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = sub,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 7：焦糖咖啡双卡 ====================
@Composable
private fun Style7CoffeeDualCards(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    customFg: Color?
) {
    val card = Color(0xFFFDF9F3)
    val espresso = customFg ?: Color(0xFF24160D)
    val roast = customFg ?: Color(0xFF7B4B27)
    val sub = customFg?.copy(alpha = 0.78f) ?: Color(0xFF5D402B)

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .padding(bottom = bottomPadding),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(30.dp))
                    .background(card)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 62.sp,
                    fontWeight = FontWeight.Black,
                    color = espresso,
                    maxLines = 1,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = data.title,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = roast,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(30.dp))
                    .background(card)
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                RingWidget(
                    ringSize = if (data.dockVisible) 196.dp else 228.dp,
                    strokeDp = 26.dp,
                    trackColor = roast.copy(alpha = 0.16f),
                    progressColor = roast,
                    centerFill = Color(0xFFF8F1E7),
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = if (data.dockVisible) 50.sp else 58.sp,
                    countdownColor = espresso
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = sub,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                    .padding(vertical = 24.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Black,
                    color = espresso,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = data.title, fontSize = 38.sp, fontWeight = FontWeight.Bold, color = roast)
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
                    trackColor = roast.copy(alpha = 0.16f),
                    progressColor = roast,
                    centerFill = Color(0xFFF8F1E7),
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = 62.sp,
                    countdownColor = espresso
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = sub,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}
