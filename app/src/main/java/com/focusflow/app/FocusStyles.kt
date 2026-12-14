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

// 全色系元素文字 / 进度条颜色（白天浅底 & 夜间纯黑底均可高对比显示）
val CustomFgPalette = listOf(
    SwatchColor("纯白", Color(0xFFFFFFFF)),
    SwatchColor("柔白", Color(0xFFE5E5EA)),
    SwatchColor("浅灰", Color(0xFFA1A1AA)),
    SwatchColor("极黑", Color(0xFF111111)),
    SwatchColor("深咖", Color(0xFF24160D)),
    SwatchColor("烘焙棕", Color(0xFF7B4B27)),
    SwatchColor("朱砂红", Color(0xFFE53935)),
    SwatchColor("珊瑚红", Color(0xFFFF6B6B)),
    SwatchColor("博朗橙", Color(0xFFFF7A00)),
    SwatchColor("琥珀黄", Color(0xFFF5B400)),
    SwatchColor("柠檬黄", Color(0xFFFFE066)),
    SwatchColor("森林绿", Color(0xFF1B7A46)),
    SwatchColor("薄荷绿", Color(0xFF34D399)),
    SwatchColor("青碧色", Color(0xFF06B6D4)),
    SwatchColor("藏青蓝", Color(0xFF1D4ED8)),
    SwatchColor("天空蓝", Color(0xFF60A5FA)),
    SwatchColor("薰衣草", Color(0xFF8B5CF6)),
    SwatchColor("樱花粉", Color(0xFFF472B6))
)

// 全色系背景色（含夜间纯黑/炭黑/午夜蓝/深咖黑 + 白天白/纸/咖啡/护眼彩）
val CustomBgPalette = listOf(
    SwatchColor("纯黑", Color(0xFF000000)),
    SwatchColor("炭黑", Color(0xFF121214)),
    SwatchColor("午夜蓝", Color(0xFF0B132B)),
    SwatchColor("深咖黑", Color(0xFF1B120C)),
    SwatchColor("深墨绿", Color(0xFF0D1F18)),
    SwatchColor("暗酒红", Color(0xFF230E12)),
    SwatchColor("深紫黑", Color(0xFF181126)),
    SwatchColor("纯白", Color(0xFFFFFFFF)),
    SwatchColor("暖纸白", Color(0xFFFAF7F2)),
    SwatchColor("奶杏白", Color(0xFFFFF5E8)),
    SwatchColor("淡拿铁", Color(0xFFF3E6D6)),
    SwatchColor("经典咖啡", Color(0xFFE6D2BA)),
    SwatchColor("焦糖卡其", Color(0xFFD6BA98)),
    SwatchColor("浅灰纸", Color(0xFFEEEEF2)),
    SwatchColor("薄荷浅绿", Color(0xFFEBF4EC)),
    SwatchColor("晴空浅蓝", Color(0xFFECF3FA)),
    SwatchColor("浅薰衣草", Color(0xFFF2EEFC)),
    SwatchColor("柔和浅粉", Color(0xFFFCEFF4))
)

fun resolveElementColor(el: ElementStyleConfig): Color? {
    val idx = el.colorIndex - 1
    return CustomFgPalette.getOrNull(idx)?.color
}

fun resolveCustomBg(config: FocusCustomConfig): Color? {
    val idx = config.bgColorIndex - 1
    return CustomBgPalette.getOrNull(idx)?.color
}

fun isDarkBgColor(color: Color): Boolean {
    val lum = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return lum < 0.45f
}

private fun fitCountdownFontSize(base: TextUnit, text: String): TextUnit {
    val len = text.length
    val factor = when {
        len >= 8 -> 0.62f
        len == 7 -> 0.72f
        len == 6 -> 0.84f
        else -> 1.0f
    }
    return (base.value * factor).sp
}

private fun Modifier.elementTransform(el: ElementStyleConfig): Modifier = this.graphicsLayer {
    val s = el.scalePercent.coerceIn(50, 200) / 100f
    scaleX = s
    scaleY = s
    translationX = el.offsetX.dp.toPx()
    translationY = el.offsetY.dp.toPx()
}

val FocusStyleList = listOf(
    StyleMeta("规格 1 · 经典三栏", Color(0xFFFFFFFF), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 2 · 白底巨字", Color(0xFFFFFFFF), Color(0x180E0E10), Color(0xFF0E0E10)),
    StyleMeta("规格 3 · 拿铁巨字", Color(0xFFEDE0D0), Color(0x2223150C), Color(0xFF23150C)),
    StyleMeta("规格 4 · 博朗极简", Color(0xFFF7F7F4), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 5 · 纯白无痕卡", Color(0xFFF3EFE8), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 6 · 实体红盘", Color(0xFFFFFFFF), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 7 · 咖啡双卡", Color(0xFFE7D7C3), Color(0x2224160D), Color(0xFF24160D)),
    StyleMeta("规格 8 · 暖咖无痕卡", Color(0xFFEFE4D6), Color(0x2224160D), Color(0xFF24160D)),
    StyleMeta("规格 9 · 巨幅无痕双卡", Color(0xFFFAF8F4), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 10 · 四宫格无痕卡", Color(0xFFF2F1EE), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 11 · 满屏三卡（纯白巨字）", Color(0xFFF3EFE8), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 12 · 满屏三卡（暖咖巨字）", Color(0xFFEBDCCB), Color(0x2224160D), Color(0xFF24160D)),
    StyleMeta("规格 13 · 满屏三卡（超大倒计时）", Color(0xFFFFFFFF), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 14 · 满屏三卡（暗夜纯黑）", Color(0xFF000000), Color(0x33FFFFFF), Color(0xFFFFFFFF)),
    StyleMeta("规格 15 · 满屏三卡（清新薄荷）", Color(0xFFEAF4EC), Color(0x18144226), Color(0xFF144226)),
    StyleMeta("规格 16 · 满屏三卡（晴空静蓝）", Color(0xFFEBF2FA), Color(0x1816325C), Color(0xFF16325C)),
    StyleMeta("规格 17 · 满屏三卡（柔薰衣草）", Color(0xFFF2EEFC), Color(0x18341E6B), Color(0xFF341E6B)),
    StyleMeta("规格 18 · 满屏三卡（超粗进度条）", Color(0xFFFAF8F4), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 19 · 满屏双卡（巨无霸时分）", Color(0xFFF3EFE8), Color(0x18141414), Color(0xFF141414)),
    StyleMeta("规格 20 · 倒计时主角大卡", Color(0xFFFFFFFF), Color(0x18141414), Color(0xFF141414))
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
    val dockVisible: Boolean,
    val clockOnlyMode: Boolean = false,
    val greeting: String = "",
    val dateLine: String = "",
    val weekLunarLine: String = "",
    val weatherText: String = "",
    val nextTaskLine: String = "",
    val nextTaskCountdown: String = ""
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
    val resolvedBg = resolveCustomBg(config) ?: FocusStyleList[styleIndex].bgColor
    val darkBg = isDarkBgColor(resolvedBg)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(resolvedBg)
    ) {
        if (data.clockOnlyMode) {
            PureClockOnlyView(
                styleIndex = styleIndex,
                data = data,
                bottomPadding = bottomPadding,
                config = config,
                darkBg = darkBg
            )
            return@Box
        }
        when (styleIndex) {
            0 -> Style1ClassicTriColumn(data, animatedProgress, bottomPadding, config, darkBg)
            1 -> Style2WhiteGiantPoster(data, animatedProgress, bottomPadding, config, darkBg)
            2 -> Style3LatteGiantPoster(data, animatedProgress, bottomPadding, config, darkBg)
            3 -> Style4BraunMinimal(data, animatedProgress, bottomPadding, config, darkBg)
            4 -> Style5WhiteFlipClock(data, animatedProgress, bottomPadding, config, darkBg)
            5 -> Style6TimeTimerPie(data, animatedProgress, bottomPadding, config, darkBg)
            6 -> Style7CoffeeDualCards(data, animatedProgress, bottomPadding, config, darkBg)
            7 -> Style8WarmCardSplit(data, animatedProgress, bottomPadding, config, darkBg)
            8 -> Style9GiantDualCards(data, animatedProgress, bottomPadding, config, darkBg)
            9 -> Style10QuadCleanCards(data, animatedProgress, bottomPadding, config, darkBg)
            10 -> StyleFullBleedTriCard(data, animatedProgress, bottomPadding, config, darkBg, warmCoffee = false, countdownHero = false)
            11 -> StyleFullBleedTriCard(data, animatedProgress, bottomPadding, config, darkBg, warmCoffee = true, countdownHero = false)
            12 -> StyleFullBleedTriCard(data, animatedProgress, bottomPadding, config, darkBg, warmCoffee = false, countdownHero = true)
            13 -> StyleThemedFullBleedTriCard(
                data, animatedProgress, bottomPadding, config, darkBg = true,
                themeCardBg = Color(0xFF141418), themeBorder = Color(0xFF282830),
                themeInk = Color(0xFFF5F5F7), themeSub = Color(0xFF9E9EA8),
                themeAccent = Color(0xFFFF9500), themeBar = Color(0xFFFF9500), thickBar = false
            )
            14 -> StyleThemedFullBleedTriCard(
                data, animatedProgress, bottomPadding, config, darkBg = darkBg,
                themeCardBg = Color(0xFFFFFFFF), themeBorder = Color(0xFFD2E5D7),
                themeInk = Color(0xFF143521), themeSub = Color(0xFF3B664A),
                themeAccent = Color(0xFF1B7A46), themeBar = Color(0xFF1B7A46), thickBar = false
            )
            15 -> StyleThemedFullBleedTriCard(
                data, animatedProgress, bottomPadding, config, darkBg = darkBg,
                themeCardBg = Color(0xFFFFFFFF), themeBorder = Color(0xFFD2DFEF),
                themeInk = Color(0xFF14284B), themeSub = Color(0xFF3D567D),
                themeAccent = Color(0xFF1D4ED8), themeBar = Color(0xFF1D4ED8), thickBar = false
            )
            16 -> StyleThemedFullBleedTriCard(
                data, animatedProgress, bottomPadding, config, darkBg = darkBg,
                themeCardBg = Color(0xFFFFFFFF), themeBorder = Color(0xFFE0D7F5),
                themeInk = Color(0xFF231642), themeSub = Color(0xFF5A4982),
                themeAccent = Color(0xFF6D28D9), themeBar = Color(0xFF7C3AED), thickBar = false
            )
            17 -> StyleThemedFullBleedTriCard(
                data, animatedProgress, bottomPadding, config, darkBg = darkBg,
                themeCardBg = Color(0xFFFFFFFF), themeBorder = Color(0xFFE4DED4),
                themeInk = Color(0xFF141416), themeSub = Color(0xFF45454E),
                themeAccent = Color(0xFFE53935), themeBar = Color(0xFF141416), thickBar = true
            )
            18 -> StyleFullBleedGiantDualCard(data, animatedProgress, bottomPadding, config, darkBg)
            else -> StyleCountdownHeroCard(data, animatedProgress, bottomPadding, config, darkBg)
        }

        // 所有 20 套规格在专注日程模式下，顶部居中轻显「日期 · 星期农历 · 天气温度」
        val infoParts = listOf(data.dateLine, data.weekLunarLine, data.weatherText).filter { it.isNotBlank() }
        if (infoParts.isNotEmpty()) {
            val ambientColor = if (darkBg) Color(0xAAFFFFFF) else Color(0x99141416)
            Text(
                text = infoParts.joinToString("  ·  "),
                fontSize = if (data.isLandscape) 13.sp else 11.sp,
                fontWeight = FontWeight.Medium,
                color = ambientColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(top = 6.dp, start = 56.dp, end = 56.dp)
            )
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
    countdownColor: Color,
    ringCfg: ElementStyleConfig,
    countdownCfg: ElementStyleConfig
) {
    Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .elementTransform(ringCfg)
        ) {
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
            fontSize = fitCountdownFontSize(countdownSize, countdownText),
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            color = countdownColor,
            letterSpacing = 1.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.elementTransform(countdownCfg),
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
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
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
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val defaultInk = if (darkBg) Color(0xFFEDEDEF) else Color(0xFF121214)
    val defaultSub = if (darkBg) Color(0xFFA8A8B2) else Color(0xFF3A3A42)
    val defaultAccent = if (darkBg) Color(0xFF9B8AFB) else Color(0xFF7B61FF)
    val centerFill = if (darkBg) Color(0xFF161619) else Color(0xFFFDF0DF)

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultInk
    val barColor = resolveElementColor(config.progressBar) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub
    val titleColor = resolveElementColor(config.title) ?: defaultInk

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
                    color = clockColor,
                    modifier = Modifier.elementTransform(config.clock)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RingWidget(
                    ringSize = if (data.dockVisible) 232.dp else 274.dp,
                    strokeDp = 32.dp,
                    trackColor = barColor.copy(alpha = 0.20f),
                    progressColor = barColor,
                    centerFill = centerFill,
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = if (data.dockVisible) 56.sp else 66.sp,
                    countdownColor = countdownColor,
                    ringCfg = config.progressBar,
                    countdownCfg = config.countdown
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    maxLines = 1,
                    modifier = Modifier.elementTransform(config.timeRange),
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
                    color = titleColor,
                    textAlign = TextAlign.Center,
                    lineHeight = 56.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.elementTransform(config.title)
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
                color = clockColor,
                modifier = Modifier.elementTransform(config.clock),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = data.title,
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Spacer(modifier = Modifier.height(24.dp))
            RingWidget(
                ringSize = 300.dp,
                strokeDp = 36.dp,
                trackColor = barColor.copy(alpha = 0.20f),
                progressColor = barColor,
                centerFill = centerFill,
                progress = animatedProgress,
                showProgress = data.showProgress,
                countdownText = data.countdownText,
                countdownSize = 72.sp,
                countdownColor = countdownColor,
                ringCfg = config.progressBar,
                countdownCfg = config.countdown
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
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
    config: FocusCustomConfig,
    defaultClockColor: Color,
    defaultCountdownColor: Color,
    defaultTitleColor: Color,
    defaultRangeColor: Color,
    defaultBarFill: Color
) {
    val clockColor = resolveElementColor(config.clock) ?: defaultClockColor
    val countdownColor = resolveElementColor(config.countdown) ?: defaultCountdownColor
    val titleColor = resolveElementColor(config.title) ?: defaultTitleColor
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultRangeColor
    val barFill = resolveElementColor(config.progressBar) ?: defaultBarFill
    val barTrack = barFill.copy(alpha = 0.20f)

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
                    fontSize = fitCountdownFontSize(122.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    lineHeight = fitCountdownFontSize(122.sp, data.countdownText),
                    modifier = Modifier.elementTransform(config.countdown),
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(16.dp)
                        .elementTransform(config.progressBar)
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
                    color = rangeColor,
                    modifier = Modifier.elementTransform(config.timeRange),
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
                    color = titleColor,
                    textAlign = TextAlign.End,
                    lineHeight = 62.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.elementTransform(config.title)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    color = clockColor,
                    modifier = Modifier.elementTransform(config.clock),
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
                color = clockColor,
                modifier = Modifier.elementTransform(config.clock),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = data.title,
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(108.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .height(16.dp)
                    .elementTransform(config.progressBar)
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
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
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
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val ink = if (darkBg) Color(0xFFF2F2F5) else Color(0xFF0D0D10)
    val sub = if (darkBg) Color(0xFFA8A8B2) else Color(0xFF3E3E48)
    GiantPosterLayout(
        data = data,
        animatedProgress = animatedProgress,
        bottomPadding = bottomPadding,
        config = config,
        defaultClockColor = sub,
        defaultCountdownColor = ink,
        defaultTitleColor = ink,
        defaultRangeColor = sub,
        defaultBarFill = ink
    )
}

@Composable
private fun Style3LatteGiantPoster(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val ink = if (darkBg) Color(0xFFF3E6D6) else Color(0xFF23150C)
    val sub = if (darkBg) Color(0xFFCBB195) else Color(0xFF5A3B24)
    val fill = if (darkBg) Color(0xFFD69E6B) else Color(0xFF6B3E1D)
    GiantPosterLayout(
        data = data,
        animatedProgress = animatedProgress,
        bottomPadding = bottomPadding,
        config = config,
        defaultClockColor = sub,
        defaultCountdownColor = ink,
        defaultTitleColor = ink,
        defaultRangeColor = sub,
        defaultBarFill = fill
    )
}

// ==================== 规格 4：博朗 / MUJI 工业风 ====================
@Composable
private fun Style4BraunMinimal(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val defaultInk = if (darkBg) Color(0xFFF2F2F4) else Color(0xFF111111)
    val defaultSub = if (darkBg) Color(0xFFA8A8B0) else Color(0xFF454545)
    val defaultOrange = Color(0xFFE85D04)
    val lineColor = defaultInk.copy(alpha = 0.18f)

    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultInk
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub
    val barColor = resolveElementColor(config.progressBar) ?: defaultOrange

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
                    fontSize = if (data.title.length > 10) 36.sp else 46.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 16.dp)
                        .elementTransform(config.title)
                )
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = clockColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.elementTransform(config.clock),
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
                    fontSize = fitCountdownFontSize(116.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    lineHeight = fitCountdownFontSize(116.sp, data.countdownText),
                    modifier = Modifier.elementTransform(config.countdown),
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    modifier = Modifier
                        .padding(bottom = 14.dp)
                        .elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor.copy(alpha = 0.20f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor)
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
                color = clockColor,
                modifier = Modifier.elementTransform(config.clock),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(lineColor))
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = data.title,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(104.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor.copy(alpha = 0.20f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 5：翻页时钟 ====================
@Composable
private fun LightFlipCard(
    text: String,
    widthDp: Dp,
    heightDp: Dp,
    fontSize: TextUnit,
    textColor: Color,
    darkBg: Boolean
) {
    val cardBg = if (darkBg) Color(0xFF1A1A1E) else Color.White
    val borderCol = if (darkBg) Color(0xFF2E2E34) else Color(0xFFE4DED4)
    Box(
        modifier = Modifier
            .width(widthDp)
            .height(heightDp)
            .clip(RoundedCornerShape(24.dp))
            .background(cardBg)
            .border(1.5.dp, borderCol, RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            color = textColor,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun Style5WhiteFlipClock(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val defaultInk = if (darkBg) Color(0xFFF0F0F2) else Color(0xFF181614)
    val defaultSub = if (darkBg) Color(0xFFA8A8B2) else Color(0xFF524B42)
    val defaultAccent = if (darkBg) Color(0xFFFF8C42) else Color(0xFF8C4A22)

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val barColor = resolveElementColor(config.progressBar) ?: defaultInk
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.elementTransform(config.clock),
            horizontalArrangement = Arrangement.spacedBy(if (data.isLandscape) 10.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val w = if (data.isLandscape) 148.dp else 88.dp
            val h = if (data.isLandscape) 148.dp else 110.dp
            val fs = if (data.isLandscape) 86.sp else 52.sp
            val colonFs = if (data.isLandscape) 66.sp else 40.sp
            val colonColor = clockColor.copy(alpha = 0.78f)
            val colonLift = if (data.isLandscape) 8.dp else 5.dp

            LightFlipCard(data.clockHour, w, h, fs, clockColor, darkBg)
            Text(
                text = ":",
                fontSize = colonFs,
                fontWeight = FontWeight.Black,
                color = colonColor,
                modifier = Modifier.padding(bottom = colonLift)
            )
            LightFlipCard(data.clockMinute, w, h, fs, clockColor, darkBg)
            Text(
                text = ":",
                fontSize = colonFs,
                fontWeight = FontWeight.Black,
                color = colonColor,
                modifier = Modifier.padding(bottom = colonLift)
            )
            LightFlipCard(data.clockSecond, w, h, fs, clockColor, darkBg)
        }

        Spacer(modifier = Modifier.height(if (data.isLandscape) 20.dp else 28.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(if (data.isLandscape) 0.74f else 0.92f)
                .height(14.dp)
                .elementTransform(config.progressBar)
                .clip(RoundedCornerShape(50))
                .background(barColor.copy(alpha = 0.20f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (data.isLandscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                Text(
                    text = data.title,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).elementTransform(config.title)
                )
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(52.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    modifier = Modifier.elementTransform(config.countdown),
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Text(
                text = data.title,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(66.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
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
    borderColor: Color,
    darkBg: Boolean,
    modifier: Modifier = Modifier
) {
    val dialFace = if (darkBg) Color(0xFF1A1A1D) else Color(0xFFF3F3F0)
    val knobFill = if (darkBg) Color(0xFF0E0E10) else Color.White
    Canvas(modifier = modifier.size(dialSize)) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = dialFace, radius = radius, center = center)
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
        drawCircle(color = knobFill, radius = radius * 0.22f, center = center)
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
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val defaultInk = if (darkBg) Color(0xFFF0F0F2) else Color(0xFF141414)
    val defaultSub = if (darkBg) Color(0xFFA8A8B2) else Color(0xFF45454C)
    val defaultPie = Color(0xFFD94832)

    val pieColor = resolveElementColor(config.progressBar) ?: defaultPie
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultPie
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub
    val clockColor = resolveElementColor(config.clock) ?: defaultInk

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
                pieColor = pieColor,
                borderColor = defaultInk,
                darkBg = darkBg,
                modifier = Modifier.elementTransform(config.progressBar)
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
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.elementTransform(config.title)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(96.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    lineHeight = fitCountdownFontSize(96.sp, data.countdownText),
                    modifier = Modifier.elementTransform(config.countdown),
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = clockColor,
                    modifier = Modifier.elementTransform(config.clock),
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
                color = clockColor,
                modifier = Modifier.elementTransform(config.clock),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = data.title,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Spacer(modifier = Modifier.height(22.dp))
            TimeTimerDial(
                dialSize = 264.dp,
                progress = animatedProgress,
                showProgress = data.showProgress,
                pieColor = pieColor,
                borderColor = defaultInk,
                darkBg = darkBg,
                modifier = Modifier.elementTransform(config.progressBar)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(72.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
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
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val card = if (darkBg) Color(0xFF17171B) else Color(0xFFFDF9F3)
    val centerFill = if (darkBg) Color(0xFF101013) else Color(0xFFF8F1E7)
    val defaultEspresso = if (darkBg) Color(0xFFF3E6D6) else Color(0xFF24160D)
    val defaultRoast = if (darkBg) Color(0xFFD69E6B) else Color(0xFF7B4B27)
    val defaultSub = if (darkBg) Color(0xFFA8A098) else Color(0xFF5D402B)

    val clockColor = resolveElementColor(config.clock) ?: defaultEspresso
    val titleColor = resolveElementColor(config.title) ?: defaultRoast
    val barColor = resolveElementColor(config.progressBar) ?: defaultRoast
    val countdownColor = resolveElementColor(config.countdown) ?: defaultEspresso
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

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
                    color = clockColor,
                    maxLines = 1,
                    modifier = Modifier.elementTransform(config.clock),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = data.title,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.elementTransform(config.title)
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
                    trackColor = barColor.copy(alpha = 0.20f),
                    progressColor = barColor,
                    centerFill = centerFill,
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = if (data.dockVisible) 50.sp else 58.sp,
                    countdownColor = countdownColor,
                    ringCfg = config.progressBar,
                    countdownCfg = config.countdown
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    modifier = Modifier.elementTransform(config.timeRange),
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
                    color = clockColor,
                    modifier = Modifier.elementTransform(config.clock),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = data.title,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    modifier = Modifier.elementTransform(config.title)
                )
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
                    trackColor = barColor.copy(alpha = 0.20f),
                    progressColor = barColor,
                    centerFill = centerFill,
                    progress = animatedProgress,
                    showProgress = data.showProgress,
                    countdownText = data.countdownText,
                    countdownSize = 62.sp,
                    countdownColor = countdownColor,
                    ringCfg = config.progressBar,
                    countdownCfg = config.countdown
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

// ==================== 规格 8：暖咖无痕卡片（左右双区无横线） ====================
@Composable
private fun Style8WarmCardSplit(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val cardBg = if (darkBg) Color(0xFF181614) else Color(0xFFFFFDF9)
    val cardBorder = if (darkBg) Color(0xFF2E2924) else Color(0xFFE5D7C6)
    val defaultInk = if (darkBg) Color(0xFFF3E6D6) else Color(0xFF24160D)
    val defaultSub = if (darkBg) Color(0xFFB5A492) else Color(0xFF6B4F38)
    val defaultAccent = if (darkBg) Color(0xFFD9985F) else Color(0xFF8C4A22)

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val barColor = resolveElementColor(config.progressBar) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

    if (data.isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .padding(bottom = bottomPadding),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧：时/分/秒三张无痕小卡片
            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(cardBg)
                    .border(1.5.dp, cardBorder, RoundedCornerShape(28.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.elementTransform(config.clock),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LightFlipCard(data.clockHour, 94.dp, 126.dp, 58.sp, clockColor, darkBg)
                    LightFlipCard(data.clockMinute, 94.dp, 126.dp, 58.sp, clockColor, darkBg)
                    LightFlipCard(data.clockSecond, 94.dp, 126.dp, 58.sp, clockColor, darkBg)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            // 右侧：任务名 + 大倒计时 + 进度条
            Column(
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(cardBg)
                    .border(1.5.dp, cardBorder, RoundedCornerShape(28.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = data.title,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.elementTransform(config.title)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(96.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    lineHeight = fitCountdownFontSize(96.sp, data.countdownText),
                    modifier = Modifier.elementTransform(config.countdown),
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(14.dp)
                        .elementTransform(config.progressBar)
                        .clip(RoundedCornerShape(50))
                        .background(barColor.copy(alpha = 0.20f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                            .clip(RoundedCornerShape(50))
                            .background(barColor)
                    )
                }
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
            Row(
                modifier = Modifier.elementTransform(config.clock),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LightFlipCard(data.clockHour, 102.dp, 118.dp, 56.sp, clockColor, darkBg)
                LightFlipCard(data.clockMinute, 102.dp, 118.dp, 56.sp, clockColor, darkBg)
                LightFlipCard(data.clockSecond, 102.dp, 118.dp, 56.sp, clockColor, darkBg)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(cardBg)
                    .border(1.5.dp, cardBorder, RoundedCornerShape(28.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = data.title,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    modifier = Modifier.elementTransform(config.title)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(90.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    modifier = Modifier.elementTransform(config.countdown),
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(14.dp)
                        .elementTransform(config.progressBar)
                        .clip(RoundedCornerShape(50))
                        .background(barColor.copy(alpha = 0.20f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                            .clip(RoundedCornerShape(50))
                            .background(barColor)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

// ==================== 规格 9：巨幅无痕双卡时钟 ====================
@Composable
private fun Style9GiantDualCards(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val defaultInk = if (darkBg) Color(0xFFF2F2F5) else Color(0xFF141416)
    val defaultSub = if (darkBg) Color(0xFFA8A8B2) else Color(0xFF52525C)
    val defaultAccent = if (darkBg) Color(0xFF9B8AFB) else Color(0xFF141416)

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val barColor = resolveElementColor(config.progressBar) ?: defaultAccent
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.elementTransform(config.clock),
            horizontalArrangement = Arrangement.spacedBy(if (data.isLandscape) 18.dp else 12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val w = if (data.isLandscape) 196.dp else 142.dp
            val h = if (data.isLandscape) 174.dp else 150.dp
            val fs = if (data.isLandscape) 108.sp else 82.sp
            LightFlipCard(data.clockHour, w, h, fs, clockColor, darkBg)
            LightFlipCard(data.clockMinute, w, h, fs, clockColor, darkBg)
            LightFlipCard(
                data.clockSecond,
                if (data.isLandscape) 86.dp else 64.dp,
                if (data.isLandscape) 86.dp else 68.dp,
                if (data.isLandscape) 42.sp else 32.sp,
                clockColor.copy(alpha = 0.78f),
                darkBg
            )
        }

        Spacer(modifier = Modifier.height(if (data.isLandscape) 18.dp else 26.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(if (data.isLandscape) 0.78f else 0.94f)
                .height(14.dp)
                .elementTransform(config.progressBar)
                .clip(RoundedCornerShape(50))
                .background(barColor.copy(alpha = 0.18f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (data.isLandscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                Text(
                    text = data.title,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).elementTransform(config.title)
                )
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(54.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    modifier = Modifier.elementTransform(config.countdown),
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Text(
                text = data.title,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(68.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = data.timeRangeLine,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

// ==================== 规格 10：四宫格无痕极简卡片 ====================
@Composable
private fun Style10QuadCleanCards(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val cardBg = if (darkBg) Color(0xFF17171B) else Color.White
    val cardBorder = if (darkBg) Color(0xFF2B2B32) else Color(0xFFE6E4DF)
    val defaultInk = if (darkBg) Color(0xFFF2F2F5) else Color(0xFF141416)
    val defaultSub = if (darkBg) Color(0xFFA8A8B2) else Color(0xFF55555E)
    val defaultAccent = Color(0xFF7B61FF)

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val barColor = resolveElementColor(config.progressBar) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(cardBg)
                    .border(1.5.dp, cardBorder, RoundedCornerShape(26.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = if (data.isLandscape) 56.sp else 38.sp,
                    fontWeight = FontWeight.Black,
                    color = clockColor,
                    maxLines = 1,
                    modifier = Modifier.elementTransform(config.clock),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(cardBg)
                    .border(1.5.dp, cardBorder, RoundedCornerShape(26.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = data.title,
                    fontSize = if (data.isLandscape) 48.sp else 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.elementTransform(config.title)
                )
            }
        }

        Row(
            modifier = Modifier.weight(1.15f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(cardBg)
                    .border(1.5.dp, cardBorder, RoundedCornerShape(26.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(if (data.isLandscape) 78.sp else 54.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.elementTransform(config.countdown),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(12.dp)
                        .elementTransform(config.progressBar)
                        .clip(RoundedCornerShape(50))
                        .background(barColor.copy(alpha = 0.20f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                            .clip(RoundedCornerShape(50))
                            .background(barColor)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(cardBg)
                    .border(1.5.dp, cardBorder, RoundedCornerShape(26.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = data.timeRangeLine,
                    fontSize = if (data.isLandscape) 26.sp else 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

// ==================== 规格 11 / 12 / 13：仿规格 5 满屏三卡放大版（自动避让刘海） ====================
@Composable
private fun FlexibleCleanCard(
    text: String,
    fontSize: TextUnit,
    textColor: Color,
    cardBg: Color,
    borderCol: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(cardBg)
            .border(1.5.dp, borderCol, RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun StyleFullBleedTriCard(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean,
    warmCoffee: Boolean,
    countdownHero: Boolean
) {
    val cardBg = when {
        darkBg -> Color(0xFF1A1A1E)
        warmCoffee -> Color(0xFFFFFBF4)
        else -> Color.White
    }
    val borderCol = when {
        darkBg -> Color(0xFF2E2E34)
        warmCoffee -> Color(0xFFE2D0BA)
        else -> Color(0xFFE4DED4)
    }
    val defaultInk = when {
        darkBg -> Color(0xFFF2F2F5)
        warmCoffee -> Color(0xFF23150C)
        else -> Color(0xFF141416)
    }
    val defaultSub = when {
        darkBg -> Color(0xFFA8A8B2)
        warmCoffee -> Color(0xFF5D402B)
        else -> Color(0xFF45454E)
    }
    val defaultAccent = when {
        darkBg -> Color(0xFFFF8C42)
        warmCoffee -> Color(0xFF8C4A22)
        else -> Color(0xFFC93B2B)
    }

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val barColor = resolveElementColor(config.progressBar) ?: defaultInk
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

    // windowInsetsPadding(WindowInsets.displayCutout) 自动精准避让刘海，其余空间尽量占满全屏
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = if (data.isLandscape) 14.dp else 16.dp, vertical = if (data.isLandscape) 10.dp else 18.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (data.isLandscape) {
            val topWeight = if (countdownHero) 0.54f else 0.64f
            val digitSize = if (countdownHero) 104.sp else 124.sp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(topWeight)
                    .elementTransform(config.clock),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlexibleCleanCard(data.clockHour, digitSize, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockMinute, digitSize, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockSecond, digitSize, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(50))
                    .background(barColor.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f - topWeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = data.title,
                    fontSize = if (countdownHero) 46.sp else 48.sp,
                    fontWeight = FontWeight.Black,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .elementTransform(config.title)
                )
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(if (countdownHero) 82.sp else 68.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(horizontal = 14.dp)
                        .elementTransform(config.countdown),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = if (countdownHero) 28.sp else 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    maxLines = 1,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .elementTransform(config.clock),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlexibleCleanCard(data.clockHour, 68.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockMinute, 68.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockSecond, 68.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(50))
                    .background(barColor.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }
            Text(
                text = data.title,
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(86.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(
                text = data.timeRangeLine,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}


/**
 * 当前无进行中日程时的极简氛围时钟视图（复刻高颜值桌面时钟构图）：
 * 顶部居中自动时段问候（如「中午好!」），中间大号时间（随 20 套规格自动匹配卡片或巨字），
 * 底部三栏展示「公历日期 | 星期+农历 | 望都县实时天气温度（不含地名）」。
 */
@Composable
private fun PureClockOnlyView(
    styleIndex: Int,
    data: FocusDisplayData,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val isCardStyle = styleIndex in setOf(4, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19)
    val isDualCard = styleIndex == 18
    val defaultInk = if (darkBg) Color(0xFFF5F5F7) else Color(0xFF141416)
    val defaultSub = if (darkBg) Color(0xFFA8A8B4) else Color(0xFF3E3E46)
    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val cardBg = when {
        darkBg -> Color(0xFF1A1A1E)
        styleIndex == 11 || styleIndex == 6 || styleIndex == 7 -> Color(0xFFFDF8F1)
        else -> Color.White
    }
    val cardBorder = if (darkBg) Color(0xFF2D2D34) else Color(0xFFE6E2DA)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(
                start = if (data.isLandscape) 26.dp else 18.dp,
                end = if (data.isLandscape) 26.dp else 18.dp,
                top = if (data.isLandscape) 16.dp else 28.dp,
                bottom = bottomPadding + (if (data.isLandscape) 16.dp else 24.dp)
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 顶部居中一行小字：展示下一个任务名称、起止时间 + 右侧红色小倒计时（所有规格通用）
        if (data.nextTaskLine.isNotBlank()) {
            val countdownRed = if (darkBg) Color(0xFFF87171) else Color(0xFFDC2626)
            val countdownBg = if (darkBg) Color(0xFFDC2626).copy(alpha = 0.20f) else Color(0xFFDC2626).copy(alpha = 0.10f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = data.nextTaskLine,
                    fontSize = if (data.isLandscape) 18.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = defaultSub,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                if (data.nextTaskCountdown.isNotBlank()) {
                    Spacer(modifier = Modifier.width(if (data.isLandscape) 10.dp else 6.dp))
                    Text(
                        text = data.nextTaskCountdown,
                        fontSize = if (data.isLandscape) 17.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = countdownRed,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(countdownBg)
                            .padding(horizontal = if (data.isLandscape) 8.dp else 6.dp, vertical = 2.dp),
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }

        // 中部超大时钟主体
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (isCardStyle) {
                val digitSp = when {
                    isDualCard && data.isLandscape -> 168.sp
                    isDualCard -> 96.sp
                    data.isLandscape -> 138.sp
                    else -> 68.sp
                }
                val cardHeight = if (data.isLandscape) 232.dp else 142.dp
                val parts = if (isDualCard) {
                    listOf(data.clockHour, data.clockMinute)
                } else {
                    listOf(data.clockHour, data.clockMinute, data.clockSecond)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .elementTransform(config.clock),
                    horizontalArrangement = Arrangement.spacedBy(if (data.isLandscape) 14.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    parts.forEach { part ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(cardHeight)
                                .clip(RoundedCornerShape(if (data.isLandscape) 26.dp else 20.dp))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(if (data.isLandscape) 26.dp else 20.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = part,
                                fontSize = digitSp,
                                fontWeight = FontWeight.Black,
                                color = clockColor,
                                letterSpacing = (-2).sp,
                                maxLines = 1,
                                softWrap = false,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            } else {
                val bigSp = if (data.isLandscape) 158.sp else 76.sp
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = bigSp,
                    fontWeight = FontWeight.Black,
                    color = clockColor,
                    letterSpacing = (-2).sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.elementTransform(config.clock),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }

        // 底部三栏信息：公历日期 | 星期 + 农历 | 实时天气与温度（不显示地名）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = data.dateLine,
                fontSize = if (data.isLandscape) 20.sp else 14.sp,
                fontWeight = FontWeight.Medium,
                color = defaultSub,
                maxLines = 1,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(
                text = data.weekLunarLine,
                fontSize = if (data.isLandscape) 20.sp else 14.sp,
                fontWeight = FontWeight.Medium,
                color = defaultSub,
                maxLines = 1
            )
            Text(
                text = data.weatherText.ifBlank { "天气更新中" },
                fontSize = if (data.isLandscape) 20.sp else 14.sp,
                fontWeight = FontWeight.Medium,
                color = defaultSub,
                maxLines = 1
            )
        }
    }
}

/**
 * 规格 14~18：用户最爱的无横线满屏三卡系列（暗夜纯黑 / 清新薄荷 / 晴空静蓝 / 柔薰衣草 / 超粗进度条）
 */
@Composable
private fun StyleThemedFullBleedTriCard(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean,
    themeCardBg: Color,
    themeBorder: Color,
    themeInk: Color,
    themeSub: Color,
    themeAccent: Color,
    themeBar: Color,
    thickBar: Boolean
) {
    val cardBg = if (darkBg) Color(0xFF16161A) else themeCardBg
    val borderCol = if (darkBg) Color(0xFF2C2C34) else themeBorder
    val defaultInk = if (darkBg) Color(0xFFF5F5F7) else themeInk
    val defaultSub = if (darkBg) Color(0xFFA4A4AE) else themeSub
    val defaultAccent = if (darkBg) Color(0xFFFF9500) else themeAccent
    val defaultBar = if (darkBg) Color(0xFFFF9500) else themeBar

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val barColor = resolveElementColor(config.progressBar) ?: defaultBar
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub
    val barHeight = if (thickBar) 30.dp else 18.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = if (data.isLandscape) 14.dp else 16.dp, vertical = if (data.isLandscape) 10.dp else 18.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (data.isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (thickBar) 0.58f else 0.64f)
                    .elementTransform(config.clock),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlexibleCleanCard(data.clockHour, 124.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockMinute, 124.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockSecond, 124.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(50))
                    .background(barColor.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (thickBar) 0.42f else 0.36f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = data.title,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Black,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .elementTransform(config.title)
                )
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(72.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(horizontal = 14.dp)
                        .elementTransform(config.countdown),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    maxLines = 1,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .elementTransform(config.clock),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlexibleCleanCard(data.clockHour, 68.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockMinute, 68.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockSecond, 68.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(50))
                    .background(barColor.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }
            Text(
                text = data.title,
                fontSize = 46.sp,
                fontWeight = FontWeight.Black,
                color = titleColor,
                modifier = Modifier.elementTransform(config.title)
            )
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(84.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(
                text = data.timeRangeLine,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = rangeColor,
                modifier = Modifier.elementTransform(config.timeRange),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

/**
 * 规格 19：满屏无痕双卡（巨无霸时 | 分 156sp 超大字，远看一眼清晰）
 */
@Composable
private fun StyleFullBleedGiantDualCard(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val cardBg = if (darkBg) Color(0xFF1A1A1E) else Color.White
    val borderCol = if (darkBg) Color(0xFF2E2E34) else Color(0xFFE4DED4)
    val defaultInk = if (darkBg) Color(0xFFF5F5F7) else Color(0xFF141416)
    val defaultSub = if (darkBg) Color(0xFFA8A8B2) else Color(0xFF45454E)
    val defaultAccent = if (darkBg) Color(0xFFFF8C42) else Color(0xFFC93B2B)

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val barColor = resolveElementColor(config.progressBar) ?: defaultInk
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = if (data.isLandscape) 14.dp else 16.dp, vertical = if (data.isLandscape) 10.dp else 18.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (data.isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.66f)
                    .elementTransform(config.clock),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlexibleCleanCard(data.clockHour, 154.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockMinute, 154.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(50))
                    .background(barColor.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.34f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = data.title,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Black,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .elementTransform(config.title)
                )
                Text(
                    text = data.countdownText,
                    fontSize = fitCountdownFontSize(72.sp, data.countdownText),
                    fontWeight = FontWeight.Black,
                    color = countdownColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(horizontal = 14.dp)
                        .elementTransform(config.countdown),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "${data.timeRangeLine} · :${data.clockSecond}",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    maxLines = 1,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .elementTransform(config.clock),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlexibleCleanCard(data.clockHour, 92.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
                FlexibleCleanCard(data.clockMinute, 92.sp, clockColor, cardBg, borderCol, Modifier.weight(1f).fillMaxHeight())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .elementTransform(config.progressBar)
                    .clip(RoundedCornerShape(50))
                    .background(barColor.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }
            Text(data.title, fontSize = 46.sp, fontWeight = FontWeight.Black, color = titleColor, modifier = Modifier.elementTransform(config.title))
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(86.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                modifier = Modifier.elementTransform(config.countdown),
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(data.timeRangeLine, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = rangeColor, modifier = Modifier.elementTransform(config.timeRange))
        }
    }
}

/**
 * 规格 20：倒计时主角无痕大卡（上半屏巨幅倒计时冲刺，下半屏进度条 + 当前时间 + 任务名）
 */
@Composable
private fun StyleCountdownHeroCard(
    data: FocusDisplayData,
    animatedProgress: Float,
    bottomPadding: Dp,
    config: FocusCustomConfig,
    darkBg: Boolean
) {
    val cardBg = if (darkBg) Color(0xFF16161A) else Color(0xFFF6F5F1)
    val borderCol = if (darkBg) Color(0xFF2C2C34) else Color(0xFFE4E1D8)
    val defaultInk = if (darkBg) Color(0xFFF5F5F7) else Color(0xFF141416)
    val defaultSub = if (darkBg) Color(0xFFA4A4AE) else Color(0xFF45454E)
    val defaultAccent = if (darkBg) Color(0xFFFF6B4A) else Color(0xFFC93B2B)

    val clockColor = resolveElementColor(config.clock) ?: defaultInk
    val barColor = resolveElementColor(config.progressBar) ?: defaultAccent
    val titleColor = resolveElementColor(config.title) ?: defaultInk
    val countdownColor = resolveElementColor(config.countdown) ?: defaultAccent
    val rangeColor = resolveElementColor(config.timeRange) ?: defaultSub

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = if (data.isLandscape) 16.dp else 16.dp, vertical = if (data.isLandscape) 10.dp else 18.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (data.isLandscape) 0.64f else 0.48f)
                .elementTransform(config.countdown)
                .clip(RoundedCornerShape(28.dp))
                .background(cardBg)
                .border(1.2.dp, borderCol, RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = data.countdownText,
                fontSize = fitCountdownFontSize(if (data.isLandscape) 156.sp else 92.sp, data.countdownText),
                fontWeight = FontWeight.Black,
                color = countdownColor,
                letterSpacing = (-3).sp,
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .elementTransform(config.progressBar)
                .clip(RoundedCornerShape(50))
                .background(barColor.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (data.showProgress) animatedProgress.coerceIn(0f, 1f) else 0f)
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (data.isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.36f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = data.title,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Black,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .elementTransform(config.title)
                )
                Text(
                    text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black,
                    color = clockColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(horizontal = 14.dp)
                        .elementTransform(config.clock),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = data.timeRangeLine,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = rangeColor,
                    maxLines = 1,
                    modifier = Modifier.elementTransform(config.timeRange),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Text(data.title, fontSize = 44.sp, fontWeight = FontWeight.Black, color = titleColor, modifier = Modifier.elementTransform(config.title))
            Text(
                text = "${data.clockHour}:${data.clockMinute}:${data.clockSecond}",
                fontSize = 56.sp,
                fontWeight = FontWeight.Black,
                color = clockColor,
                modifier = Modifier.elementTransform(config.clock),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(data.timeRangeLine, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = rangeColor, modifier = Modifier.elementTransform(config.timeRange))
        }
    }
}
