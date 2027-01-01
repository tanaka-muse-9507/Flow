package io.github.aedev.flow.ui.screens.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val ICON_TINT_ALPHA = 0.5f
private val IconSize = 80.dp
private val IconBottomPadding = 16.dp
private val TitleBodySpacing = 8.dp

// 流光文案,待 strings 大表清扫时迁入资源表(step5 子任务 B 不动大表)。
private const val GROWTH_POOL_TITLE = "生长池积累中"
private const val GROWTH_POOL_BODY = "被你关注的创作者引用得够多时,新面孔会出现在这里。"

/** 推荐页空态:生长池还在积累,没有候选时不催关注、不提订阅。 */
@Composable
internal fun SubscriptionsEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            modifier =
                Modifier
                    .size(IconSize)
                    .padding(bottom = IconBottomPadding),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = ICON_TINT_ALPHA),
        )
        Text(
            text = GROWTH_POOL_TITLE,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(TitleBodySpacing))
        Text(
            text = GROWTH_POOL_BODY,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
