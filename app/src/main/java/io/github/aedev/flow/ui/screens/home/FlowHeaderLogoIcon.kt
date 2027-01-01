package io.github.aedev.flow.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.aedev.flow.ui.theme.LiuguangTokens

@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.homeLogoClicks(
    clickLabel: String,
    longClickLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
): Modifier = combinedClickable(onClickLabel = clickLabel, onLongClickLabel = longClickLabel, onClick = onClick, onLongClick = onLongClick)

/** 流光品牌标：奶油白底 + 陶土橙丝带播放三角（第一版图标），不再用 Flow 红 F。 */
@Composable
internal fun FlowHeaderLogoIcon(
    isDeepFlowActive: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        drawRoundRect(color = LiuguangTokens.Cream, cornerRadius = CornerRadius(size.width * 0.28f))
        val w = size.width; val h = size.height
        val ribbon = Path().apply {
            moveTo(w * 0.34f, h * 0.24f)
            cubicTo(w * 0.62f, h * 0.38f, w * 0.78f, h * 0.46f, w * 0.80f, h * 0.52f)
            cubicTo(w * 0.78f, h * 0.60f, w * 0.58f, h * 0.70f, w * 0.36f, h * 0.80f)
            cubicTo(w * 0.28f, h * 0.62f, w * 0.28f, h * 0.42f, w * 0.34f, h * 0.24f)
            close()
        }
        drawPath(
            path = ribbon,
            brush = Brush.linearGradient(
                listOf(LiuguangTokens.Terracotta, LiuguangTokens.Amber),
                start = Offset(0f, 0f), end = Offset(w, h),
            ),
            style = Stroke(width = w * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
