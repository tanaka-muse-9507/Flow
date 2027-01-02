package io.github.aedev.flow.data.shorts

import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.model.Video
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ShortsContentFilter(
    val enabled: Flow<Boolean>,
    /** The search Shorts chip stays while [enabled] is off. */
    val keptInSearch: Flow<Boolean> = flowOf(false),
) {
    @Inject
    constructor(preferences: PlayerPreferences) : this(
        preferences.shortsContentEnabled.distinctUntilChanged(),
        preferences.searchShortsWhenHidden.distinctUntilChanged(),
    )

    suspend fun isEnabled(): Boolean = enabled.first()
}

/**
 * 流光定版 Shorts 全域判定:标记、时长≤60s、标题 #shorts 任一命中即 Short。
 * 无竖屏比例字段,时长+标记+标题三重判定;所有供给/展示面统一用此谓词过滤。
 */
fun Video.isShortLike(): Boolean =
    isShort || duration in 1..60 || title.contains("#shorts", ignoreCase = true)

fun List<Video>.withoutShortLikes(): List<Video> = filterNot { it.isShortLike() }
