package io.github.aedev.flow.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 流光自有设计 token 层（Claude 风格脱壳）：暖米白/象牙底、陶土橙、深蓝墨、衬线标题、柔和圆角。
 * 色值与 FlowPalettes 的 CLAUDE 调色板同源，feature 只消费语义值，不散落硬编码。
 */
object LiuguangTokens {
    val Cream = Color(0xFFF7F4EF)
    /** 启动屏奶油底,与定版图标底色一致,系统启动屏与覆盖层同色不闪。 */
    val SplashCream = Color(0xFFFDF0E0)
    val Surface = Color(0xFFECE7DF)
    val Terracotta = Color(0xFFC15F3C)
    val Amber = Color(0xFFF2B25C)
    val Ink = Color(0xFF1F2A44)
    val OnSurface = Color(0xFF2F2926)
    val OnSurfaceVariant = Color(0xFF6B605B)
    val Outline = Color(0xFFD2C9C0)
    val DarkBackground = Color(0xFF1D1B19)
    val DarkSurface = Color(0xFF282522)
    val DarkTerracotta = Color(0xFFE07A58)

    val HomeOuterPadding = 12.dp
    val HomeColumnGap = 8.dp
    val HomeRowGap = 12.dp
    val CardPadding = 12.dp
    val CardContentGap = 6.dp
    val ChipGap = 8.dp
    val ChipHeight = 32.dp
    val TopBarHeight = 56.dp
    val CardCorner = 16.dp
    val ChipCorner = 999.dp
    val CardTitleSize = 14.sp
    val CardTitleLineHeight = 20.sp
    val CardMetaSize = 12.sp
    val CardMetaLineHeight = 17.sp
    val HeadlineSize = 22.sp

    const val SLOGAN = "像听音乐一样刷视频"
}
