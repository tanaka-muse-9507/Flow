package io.github.aedev.flow.ui.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.screens.home.FlowHeaderLogoIcon
import io.github.aedev.flow.ui.theme.LiuguangTokens
import kotlin.math.PI
import kotlin.math.sin

// 启动覆盖层总时长:含淡出 1.5s 封顶,内容在底层并行加载,不等动画。
private const val TOTAL_MS = 1500f
private const val BG_MS = 240f
private const val ICON_MS = 420f
private const val HALO_START_MS = 140f
private const val HALO_MS = 1010f
private const val TITLE_START_MS = 160f
private const val TITLE_MS = 360f
private const val SLOGAN_START_MS = 340f
private const val SLOGAN_STAGGER_MS = 42f
private const val SLOGAN_CHAR_MS = 280f
private const val EXIT_START_MS = 1180f
private const val EXIT_MS = 320f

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
 * 流光启动屏覆盖层:系统启动窗保持奶油底+定版图标,覆盖层交叉淡化到暖炭深色页,
 * 图标与「流光」淡入轻缩放,slogan 逐字浮现,图标后陶土/琥珀光晕缓呼吸一周期,
 * 1.5s 内整层淡出移除。单时钟驱动,每帧只读在 graphicsLayer/draw 阶段,不重组。
 * 光晕径向渐变是本屏明确设计要求,非通用表面填充。
 */
@Composable
fun LiuguangSplashOverlay() {
    val clock = remember { Animatable(0f) }
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        clock.animateTo(TOTAL_MS, tween(TOTAL_MS.toInt(), easing = LinearEasing))
        gone = true
    }
    if (gone) return

    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics {}
            .graphicsLayer {
                alpha = 1f - fraction(clock.value, EXIT_START_MS, EXIT_MS, FastOutSlowInEasing)
            }.drawBehind {
                val bg = fraction(clock.value, 0f, BG_MS, FastOutSlowInEasing)
                drawRect(lerp(LiuguangTokens.SplashCream, LiuguangTokens.DarkBackground, bg))
            },
    ) {
        // 图标后光晕:淡入到峰值再缓落,伴随缓慢扩张,一周期呼吸后随整层淡出。
        Box(
            Modifier
                .size(300.dp)
                .align(Alignment.Center)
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
        FlowHeaderLogoIcon(
            isDeepFlowActive = false,
            modifier =
                Modifier
                    .size(104.dp)
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val enter = fraction(clock.value, 0f, ICON_MS, LinearOutSlowInEasing)
                        alpha = mix(0.25f, 1f, enter)
                        val scale = mix(0.94f, 1f, enter)
                        scaleX = scale
                        scaleY = scale
                    },
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center).offset(y = 92.dp),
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
