package io.github.aedev.flow.ui.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.R
import io.github.aedev.flow.data.liuguang.LiuguangSupplyGate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import io.github.aedev.flow.ui.theme.LiuguangTokens
import kotlin.math.PI
import kotlin.math.sin

// slogan 是预加载等候厅:最短停留 1.6s(动画站稳+静置),首页就绪后淡出,最长 3s 必进页。
private const val TOTAL_MS = 3000f
private const val MIN_STAY_MS = 1600L
private const val REDUCED_MOTION_MIN_STAY_MS = 800L
private const val MAX_STAY_MS = 3000L
private const val SKIP_AFTER_MS = 800L
private const val EXIT_FADE_MS = 250
private const val BG_MS = 240f
private const val ICON_MS = 420f
private const val HALO_START_MS = 140f
private const val HALO_MS = 1010f
private const val TITLE_START_MS = 160f
private const val TITLE_MS = 360f
private const val SLOGAN_START_MS = 340f
private const val SLOGAN_STAGGER_MS = 42f
private const val SLOGAN_CHAR_MS = 280f

private fun fraction(
    elapsedMs: Float,
    startMs: Float,
    durationMs: Float,
    easing: Easing,
): Float = easing.transform(((elapsedMs - startMs) / durationMs).coerceIn(0f, 1f))

private fun mix(
    from: Float,
    to: Float,
    fraction: Float,
): Float = from + (to - from) * fraction

/**
 * 流光启动屏覆盖层:系统启动窗与覆盖层同为 #1D1B19 深底+透明底抠图流光带
 * (无方框轮廓/贴片),同尺寸同位衔接;「流光」淡入轻缩放,slogan 逐字浮现,
 * 流光带后陶土/琥珀光晕缓呼吸一周期,整层淡出移除。时长门控不在本文件视觉层。
 * 单时钟驱动,每帧只读在 graphicsLayer/draw 阶段,不重组。
 * 光晕径向渐变是本屏明确设计要求,非通用表面填充。
 */
@Composable
fun LiuguangSplashOverlay() {
    // 暖启动/旋转重组不重播:首帧即锁定标志,停留/淡出期配置变更也不重播。
    val firstShow =
        remember {
            if (LiuguangSupplyGate.splashShown) {
                false
            } else {
                LiuguangSupplyGate.splashShown = true
                true
            }
        }
    if (!firstShow) return
    val startUptimeMs = remember { SystemClock.uptimeMillis() }
    val context = LocalContext.current
    val clock = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    var gone by remember { mutableStateOf(false) }
    var skipped by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    val reducedMotion =
        remember(context) {
            runCatching {
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            }.getOrDefault(false)
        }
    val minStayMs = if (reducedMotion) REDUCED_MOTION_MIN_STAY_MS else MIN_STAY_MS
    LaunchedEffect(Unit) {
        clock.animateTo(TOTAL_MS, tween(TOTAL_MS.toInt(), easing = LinearEasing))
    }
    // 就绪门控只卡首页(预制 ≥12 或供给落定);热门慢不延长 slogan,有自己的首帧稳定规则。
    // 超时进缓存/骨架,零外部卡规则不破;点击跳过只跳停留,不跳身份与稳定规则。
    LaunchedEffect(skipped) {
        // 用真实时钟判停留:减动效时 Animatable 会首帧跳满,不能拿它计时。
        val startMs = SystemClock.uptimeMillis() - startUptimeMs
        if (skipped) {
            val waitMs = (SKIP_AFTER_MS - startMs).coerceAtLeast(0L)
            if (waitMs > 0) delay(waitMs)
        } else {
            val waitMs = (minStayMs - startMs).coerceAtLeast(0L)
            if (waitMs > 0) delay(waitMs)
            val remainingMs = (MAX_STAY_MS - EXIT_FADE_MS - (SystemClock.uptimeMillis() - startUptimeMs)).coerceAtLeast(0L)
            if (remainingMs > 0 && !LiuguangSupplyGate.homeReady.value) {
                withTimeoutOrNull(remainingMs) { LiuguangSupplyGate.homeReady.first { it } }
            }
        }
        if (!gone && !exiting) {
            exiting = true
            exitAlpha.animateTo(0f, tween(EXIT_FADE_MS, easing = FastOutSlowInEasing))
            gone = true
        }
    }
    if (gone) return

    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics {}
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { if (!exiting && SystemClock.uptimeMillis() - startUptimeMs >= SKIP_AFTER_MS) skipped = true }
            .graphicsLayer { alpha = exitAlpha.value }.drawBehind {
                drawRect(LiuguangTokens.DarkBackground) // 去白底:系统窗与 slogan 页同深色,logo 融入
            },
    ) {
        // 图标后光晕:淡入到峰值再缓落,伴随缓慢扩张,一周期呼吸后随整层淡出。
        Box(
            Modifier
                .size(320.dp)
                .align(Alignment.Center)
                .offset(y = (-52).dp)
                .graphicsLayer {
                    val breath = fraction(clock.value, HALO_START_MS, HALO_MS, LinearEasing)
                    alpha = 0.5f * sin(PI * breath).toFloat().coerceIn(0f, 1f)
                    val scale = mix(0.92f, 1.08f, breath)
                    scaleX = scale
                    scaleY = scale
                }.drawBehind {
                    val radius = size.minDimension / 2f
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        LiuguangTokens.Terracotta.copy(alpha = 0.55f),
                                        LiuguangTokens.Amber.copy(alpha = 0.18f),
                                        Color.Transparent,
                                    ),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = radius,
                            ),
                        radius = radius,
                    )
                },
        )
        // 透明底抠图与系统启动图同源同画布:144dp 画布内流光带约 88dp 宽,
        // 与系统窗 inset 25% 的呈现尺寸对齐;整组(带+字标+slogan)光学居中偏上。
        LiuguangSplashLogo(
            modifier =
                Modifier
                    .size(144.dp)
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val enter = fraction(clock.value, 0f, ICON_MS, LinearOutSlowInEasing)
                        // 首帧与系统窗同位、同尺寸、全不透明:alpha/scale 起步若低于 1,
                        // 衔接瞬间 logo 会先闪淡缩小再长回来。入场只做上移,不动透明度。
                        translationY = mix(0f, (-52).dp.toPx(), enter)
                    },
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center).offset(y = 52.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Serif,
                letterSpacing = 6.sp,
                color = LiuguangTokens.Cream,
                modifier =
                    Modifier.graphicsLayer {
                        val enter = fraction(clock.value, TITLE_START_MS, TITLE_MS, LinearOutSlowInEasing)
                        alpha = enter
                        translationY = mix(10.dp.toPx(), 0f, enter)
                        // letterSpacing 含末字尾距,右移半个字距视觉居中。
                        translationX = 3.dp.toPx()
                        val scale = mix(0.96f, 1f, enter)
                        scaleX = scale
                        scaleY = scale
                    },
            )
            Spacer(Modifier.height(10.dp))
            SloganLine(clockValue = { clock.value })
        }
    }
}

@Composable
private fun LiuguangSplashLogo(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap =
        remember {
            runCatching {
                val text = context.assets.open("liuguang/icon-splash-dark.b64").bufferedReader().use { it.readText() }
                val bytes = Base64.decode(text, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}

@Composable
private fun SloganLine(clockValue: () -> Float) {
    val slogan = stringResource(R.string.liuguang_slogan)
    if (slogan.length > 14) {
        // 长文案(英文版)整行浮现,避免逐字排版溢出/断词。
        Text(
            slogan,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.sp,
            textAlign = TextAlign.Center,
            color = LiuguangTokens.DarkTerracotta,
            modifier =
                Modifier
                    .padding(horizontal = 32.dp)
                    .graphicsLayer {
                        val enter = fraction(clockValue(), SLOGAN_START_MS, 420f, LinearOutSlowInEasing)
                        alpha = enter
                        translationY = mix(8.dp.toPx(), 0f, enter)
                    },
        )
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        slogan.forEachIndexed { index, char ->
            Text(
                char.toString(),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = LiuguangTokens.DarkTerracotta,
                modifier =
                    Modifier.graphicsLayer {
                        val enter =
                            fraction(
                                clockValue(),
                                SLOGAN_START_MS + index * SLOGAN_STAGGER_MS,
                                SLOGAN_CHAR_MS,
                                LinearOutSlowInEasing,
                            )
                        alpha = enter
                        translationY = mix(8.dp.toPx(), 0f, enter)
                    },
            )
        }
    }
}
