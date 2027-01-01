package io.github.aedev.flow.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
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
        // Astra 定案（2027-01-01）：纤细弧边三角 + 琥珀 S 形流光带斜穿，留白约两成，与桌面图标同几何。
        val triangle = Path().apply {
            moveTo(w * 0.3426f, h * 0.2778f)
            cubicTo(w * 0.4537f, h * 0.3241f, w * 0.6667f, h * 0.4259f, w * 0.7222f, h * 0.4907f)
            cubicTo(w * 0.6944f, h * 0.5556f, w * 0.4907f, h * 0.6667f, w * 0.3519f, h * 0.7222f)
            cubicTo(w * 0.3148f, h * 0.5926f, w * 0.3148f, h * 0.4074f, w * 0.3426f, h * 0.2778f)
            close()
        }
        drawPath(
            path = triangle,
            color = LiuguangTokens.Terracotta,
            style = Stroke(width = w * 0.06019f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val ribbon = Path().apply {
            moveTo(w * 0.2685f, h * 0.5741f)
            cubicTo(w * 0.3889f, h * 0.6296f, w * 0.5370f, h * 0.4074f, w * 0.7315f, h * 0.4259f)
        }
        drawPath(
            path = ribbon,
            color = LiuguangTokens.Amber,
            style = Stroke(width = w * 0.04630f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
