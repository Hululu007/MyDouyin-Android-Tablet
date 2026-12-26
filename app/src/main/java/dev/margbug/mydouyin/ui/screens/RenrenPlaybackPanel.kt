package dev.margbug.mydouyin.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.margbug.mydouyin.data.PlatformCard
import dev.margbug.mydouyin.data.PlatformCore
import dev.margbug.mydouyin.data.PlatformDetail
import dev.margbug.mydouyin.data.PlatformRoute
import dev.margbug.mydouyin.data.model.DanmakuItem
import dev.margbug.mydouyin.ui.components.formatDuration

internal enum class RenrenWatchTab(val label: String) {
    EPISODES("选集"), COMMENTS("评论"), DANMAKU("弹幕"), RELATED("推荐")
}

@Composable
internal fun RenrenPlaybackPanel(
    core: PlatformCore,
    card: PlatformCard,
    detail: PlatformDetail?,
    route: PlatformRoute?,
    selectedEpisode: Int,
    tab: RenrenWatchTab,
    onTab: (RenrenWatchTab) -> Unit,
    onEpisode: (Int) -> Unit,
    danmaku: List<DanmakuItem>,
    danmakuLoading: Boolean,
    danmakuError: String?,
    onRetryDanmaku: () -> Unit,
    onSeek: (Long) -> Unit,
    onRelated: (PlatformCard) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val video = detail?.card ?: card
    val episodes = route?.episodes.orEmpty()
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(core.imageUrl(video), null, Modifier.size(42.dp, 56.dp).clip(RoundedCornerShape(6.dp)),
                    contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f)) {
                    Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    val meta = listOf(video.score.takeIf(String::isNotBlank)?.let { "★ $it" }.orEmpty(),
                        video.badge.ifBlank { video.subtitle }).filter(String::isNotBlank)
                    if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "收起侧栏") }
            }
            TabRow(selectedTabIndex = tab.ordinal, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                RenrenWatchTab.entries.forEach { item ->
                    val label = when (item) {
                        RenrenWatchTab.EPISODES -> if (episodes.isEmpty()) item.label else "选集 ${episodes.size}"
                        RenrenWatchTab.DANMAKU -> if (danmaku.isEmpty()) item.label else "弹幕 ${danmaku.size}"
                        else -> item.label
                    }
                    Tab(selected = tab == item, onClick = { onTab(item) },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                }
            }
            when (tab) {
                RenrenWatchTab.COMMENTS -> PlatformCommentList(core, card, Modifier.weight(1f))
                RenrenWatchTab.EPISODES -> LazyColumn(Modifier.weight(1f),
                    contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (episodes.isEmpty()) item { Text("暂无选集") }
                    items(episodes.size) { index ->
                        val episode = episodes[index]
                        val selected = index == selectedEpisode
                        Surface(onClick = { onEpisode(index) }, modifier = Modifier.fillMaxWidth(),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp)) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(episode.title.ifBlank { "第 ${index + 1} 集" }, Modifier.weight(1f),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (selected) Text("当前选集", color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                RenrenWatchTab.DANMAKU -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                    if (danmakuLoading) item { Text("正在加载当前时间段的弹幕…") }
                    if (danmakuError != null) item {
                        Text(danmakuError, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onRetryDanmaku) { Text("重试弹幕") }
                    } else if (danmaku.isEmpty() && !danmakuLoading) item { Text("当前时间段暂无弹幕") }
                    items(danmaku, key = { it.id }) { entry ->
                        Surface(onClick = { onSeek(entry.atMs) }, modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(formatDuration(entry.atMs), color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium)
                                Text(entry.text, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                RenrenWatchTab.RELATED -> LazyColumn(Modifier.weight(1f),
                    contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val related = detail?.related.orEmpty().filter { it.id != card.id }.distinctBy { it.id }
                    if (related.isEmpty()) item { Text("暂无推荐") }
                    items(related, key = { it.id }) { item -> PlatformMediaCard(core, item, onRelated) }
                }
            }
        }
    }
}
