package app.aura

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ComicSummary
import coil.compose.AsyncImage

@Composable
fun DownloadsScreen(
    modifier: Modifier = Modifier,
    onOpenChapter: (ComicSummary, ChapterSummary) -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember { auraImageLoader(context) }
    val entries = AndroidDownloadStore.entries.values
        .sortedByDescending { it.updatedAtEpochMillis }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "下载",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "章节下载后可以在没有网络时阅读；图片保持原始画质，阅读时仍然会应用反置乱和水印设置。",
            modifier = Modifier.padding(top = 5.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (entries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text("还没有下载任务", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "在漫画详情页的章节右边点“下载”，完成后会出现在这里。",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(entries, key = { it.key }) { entry ->
                    DownloadEntryCard(
                        entry = entry,
                        imageLoader = imageLoader,
                        onClick = {
                            if (entry.done) {
                                onOpenChapter(
                                    ComicSummary(
                                        id = entry.comicId,
                                        source = entry.source,
                                        title = entry.comicTitle,
                                        coverUrl = entry.coverUrl,
                                    ),
                                    ChapterSummary(
                                        id = entry.chapterId,
                                        title = entry.chapterTitle,
                                        index = entry.chapterIndex,
                                    ),
                                )
                            }
                        },
                        onDelete = {
                            AndroidDownloadStore.delete(entry.source, entry.comicId, entry.chapterId)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadEntryCard(
    entry: AndroidDownloadStore.DownloadEntry,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (!entry.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = coverImageRequest(entry.coverUrl),
                        imageLoader = imageLoader,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 13.dp).weight(1f)) {
                Text(
                    text = entry.comicTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.chapterTitle,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    entry.downloading -> {
                        LinearProgressIndicator(
                            progress = { entry.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        )
                        Text(
                            text = "下载中 ${entry.doneCount}/${entry.pageCount}",
                            modifier = Modifier.padding(top = 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    entry.failed -> Text(
                        text = "下载失败：${entry.error ?: "未知原因"}",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    else -> Text(
                        text = "已完成 · ${entry.pageCount} 页",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            TextButton(onClick = onDelete) {
                Text("删除")
            }
        }
    }
}
