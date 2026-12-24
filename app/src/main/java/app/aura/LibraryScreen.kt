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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ReadingHistory
import coil.compose.AsyncImage

@Composable
fun LibraryScreen(
    providers: ClientProviderBundle,
    modifier: Modifier = Modifier,
    onResume: (ComicSummary, ChapterSummary, Int) -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember { auraImageLoader(context) }
    var history by remember { mutableStateOf<List<ReadingHistory>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(providers) {
        error = null
        try {
            history = providers.library.history()
        } catch (exception: Exception) {
            error = exception.message ?: "书架暂时读取失败"
            history = emptyList()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "书架",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "最近阅读会保存在这里，点一下继续看。",
            modifier = Modifier.padding(top = 5.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            history == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            error != null -> EmptyLibraryMessage("书架暂时读取失败", error.orEmpty())
            history.orEmpty().isEmpty() -> EmptyLibraryMessage(
                "还没有阅读记录",
                "先去浏览页看一章漫画；读完会自动出现在这里。",
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(history.orEmpty(), key = { "${it.source}:${it.comicId}" }) { item ->
                    LibraryHistoryCard(
                        item = item,
                        imageLoader = imageLoader,
                        onClick = {
                            val chapterId = item.chapterId ?: return@LibraryHistoryCard
                            onResume(
                                ComicSummary(
                                    id = item.comicId,
                                    source = item.source,
                                    title = item.comicTitle ?: item.comicId,
                                    coverUrl = item.coverUrl,
                                ),
                                ChapterSummary(
                                    id = chapterId,
                                    title = item.chapterTitle ?: "继续阅读",
                                    index = item.chapterIndex,
                                ),
                                item.pageIndex,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryHistoryCard(
    item: ReadingHistory,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (!item.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.coverUrl,
                        imageLoader = imageLoader,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 13.dp).weight(1f)) {
                Text(
                    text = item.comicTitle ?: item.comicId,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.chapterTitle ?: "继续阅读",
                    modifier = Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { item.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                )
                Text(
                    text = "读到第 ${item.pageIndex + 1} 页 · ${(item.progress.coerceIn(0f, 1f) * 100).toInt()}%",
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryMessage(title: String, body: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = body,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
