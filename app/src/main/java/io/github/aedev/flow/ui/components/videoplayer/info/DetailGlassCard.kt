package io.github.aedev.flow.ui.components.videoplayer.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Portrait detail glass layers (step9, tiered in the F2 acceptance fix): title/channel,
 * comments and up-next sit on translucent tonal cards so the page ground (or ambient glow)
 * shows through and the sections read as stacked layers instead of flat text.
 *
 * The three layers must separate on a plain ground, where translucency alone reads as a flat
 * tint, so each tier steps three things at once: the container rung, the fill alpha and the
 * hairline strength. Info is the most solid layer, comments sit one rung quieter, related is
 * the most translucent with the faintest edge and a tighter radius, so a long up-next lane
 * stays dense instead of turning into a stack of heavy cards.
 *
 * Deliberately no real backdrop blur: these cards live in a scrolling list over a plain ground,
 * so tonal steps give the layered read at zero per-frame cost and never touch the player
 * surface or subtitle layer above them. Landscape keeps the flat layout until step10.
 */
internal enum class DetailGlassTier {
    Info,
    Comments,
    Related,
}

@Composable
internal fun DetailGlassCard(
    modifier: Modifier = Modifier,
    tier: DetailGlassTier = DetailGlassTier.Related,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = detailGlassShape(tier),
        color = detailGlassContainerColor(colors, tier),
        contentColor = colors.onSurface,
        border = detailGlassBorder(colors, tier),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

internal val DetailGlassShape = RoundedCornerShape(20.dp)
internal val DetailGlassRelatedShape = RoundedCornerShape(16.dp)
internal val DetailGlassOuterPadding = 12.dp

internal fun detailGlassShape(tier: DetailGlassTier): RoundedCornerShape =
    if (tier == DetailGlassTier.Related) DetailGlassRelatedShape else DetailGlassShape

/**
 * Container rung per tier. Note surfaceContainerLowest equals the background in this theme, so
 * the ladder here is High > Container > Low; alpha then widens the step against the ground.
 * Light (Claude cream): info composites near (224,219,211), comments near (237,232,225),
 * related near (243,239,233) over a (247,244,239) ground. Dark: info (55,52,49), comments
 * (40,37,34), related (34,31,29) over (29,27,25). Related is the quietest tier but still a
 * visible step off the ground in both themes, with its hairline carrying the rest.
 */
internal fun detailGlassContainerColor(
    colors: ColorScheme,
    tier: DetailGlassTier,
): Color {
    val dark = colors.background.luminance() < 0.5f
    return when (tier) {
        DetailGlassTier.Info -> colors.surfaceContainerHigh.copy(alpha = if (dark) 0.90f else 0.95f)
        DetailGlassTier.Comments -> colors.surfaceContainer.copy(alpha = if (dark) 0.98f else 0.90f)
        DetailGlassTier.Related -> colors.surfaceContainerLow.copy(alpha = if (dark) 0.62f else 0.68f)
    }
}

/** Hairline strength follows the same ladder: firmest on info, faintest on related. */
internal fun detailGlassBorder(
    colors: ColorScheme,
    tier: DetailGlassTier,
): BorderStroke {
    val dark = colors.background.luminance() < 0.5f
    val alpha =
        when (tier) {
            DetailGlassTier.Info -> if (dark) 0.85f else 0.95f
            DetailGlassTier.Comments -> if (dark) 0.60f else 0.65f
            DetailGlassTier.Related -> if (dark) 0.48f else 0.50f
        }
    return BorderStroke(1.dp, colors.outlineVariant.copy(alpha = alpha))
}
