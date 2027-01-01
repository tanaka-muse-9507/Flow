package io.github.aedev.flow.ui.startup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.screens.home.FlowHeaderLogoIcon
import io.github.aedev.flow.ui.theme.LiuguangTokens
import kotlinx.coroutines.delay

/**
 * 流光启动屏覆盖层:奶油底+定版图标+流光+slogan,短停自然衔接首页,不强制长停留。
 * 图标绝对居中与系统启动屏同位,文字挂在图标下方,衔接不跳变;底色与图标底色同为奶油。
 */
@Composable
fun LiuguangSplashOverlay() {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1400); visible = false }
    AnimatedVisibility(visible = visible, exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(LiuguangTokens.SplashCream)) {
            FlowHeaderLogoIcon(
                isDeepFlowActive = false,
                modifier = Modifier.size(104.dp).align(Alignment.Center),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center).offset(y = 92.dp),
            ) {
                Text(
                    stringResource(R.string.app_name),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = LiuguangTokens.Ink,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.liuguang_slogan),
                    fontSize = 15.sp,
                    color = LiuguangTokens.Terracotta,
                )
            }
        }
    }
}
