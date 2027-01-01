package io.github.aedev.flow.ui.startup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.ui.screens.home.FlowHeaderLogoIcon
import io.github.aedev.flow.ui.theme.LiuguangTokens
import kotlinx.coroutines.delay

/** 流光启动屏：白底图标 + slogan，短停自然衔接首页，不强制长停留。 */
@Composable
fun LiuguangSplashOverlay() {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1400); visible = false }
    AnimatedVisibility(visible = visible, exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(LiuguangTokens.Cream), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FlowHeaderLogoIcon(isDeepFlowActive = false, modifier = Modifier.size(96.dp))
                Spacer(Modifier.height(20.dp))
                Text("流光", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = LiuguangTokens.Ink)
                Spacer(Modifier.height(8.dp))
                Text(LiuguangTokens.SLOGAN, fontSize = 15.sp, color = LiuguangTokens.Terracotta)
            }
        }
    }
}
