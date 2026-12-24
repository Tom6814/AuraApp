package app.aura

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private class CatalogBrowseState {
    var query by mutableStateOf("")
    var source by mutableStateOf(ContentSource.Jm)
    var results by mutableStateOf<List<ComicSummary>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var searched by mutableStateOf(false)
    var page by mutableStateOf(1)
    var hasMore by mutableStateOf(false)
}

private sealed interface CatalogDestination {
    data object Browse : CatalogDestination
    data class Detail(val comic: ComicSummary) : CatalogDestination
    data class Reader(val comic: ComicSummary, val chapter: ChapterSummary) : CatalogDestination
}

@Composable
fun CatalogExperience(
    providers: ClientProviderBundle,
    watermarkRemovalEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = remember { auraImageLoader(context) }
    var destination by remember { mutableStateOf<CatalogDestination>(CatalogDestination.Browse) }
    val browseState = remember { CatalogBrowseState() }

    if (destination != CatalogDestination.Browse) {
        BackHandler {
            destination = when (val current = destination) {
                is CatalogDestination.Reader -> CatalogDestination.Detail(current.comic)
                is CatalogDestination.Detail -> CatalogDestination.Browse
                CatalogDestination.Browse -> CatalogDestination.Browse
            }
        }
    }

    when (val current = destination) {
        CatalogDestination.Browse -> CatalogBrowseScreen(
            providers = providers,
            imageLoader = imageLoader,
            state = browseState,
            modifier = modifier,
            onOpenComic = { destination = CatalogDestination.Detail(it) },
        )
        is CatalogDestination.Detail -> ComicDetailScreen(
            providers = providers,
            imageLoader = imageLoader,
            comic = current.comic,
            modifier = modifier,
            onBack = { destination = CatalogDestination.Browse },
            onOpenChapter = { chapter ->
                destination = CatalogDestination.Reader(current.comic, chapter)
            },
        )
        is CatalogDestination.Reader -> ComicReaderScreen(
            providers = providers,
            imageLoader = imageLoader,
            comic = current.comic,
            chapterSummary = current.chapter,
            watermarkRemovalEnabled = watermarkRemovalEnabled,
            modifier = modifier,
            onBack = { destination = CatalogDestination.Detail(current.comic) },
        )
    }
}

@Composable
private fun CatalogBrowseScreen(
    providers: ClientProviderBundle,
    imageLoader: coil.ImageLoader,
    state: CatalogBrowseState,
    modifier: Modifier,
    onOpenComic: (ComicSummary) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var searchJob by remember { mutableStateOf<Job?>(null) }

    fun search(loadMore: Boolean = false) {
        if (state.query.isBlank()) {
            state.error = "先输入想搜索的作品、作者或标签"
            return
        }
        searchJob?.cancel()
        searchJob = scope.launch {
            state.loading = true
            state.error = null
            state.searched = true
            try {
                val page = if (loadMore) state.page + 1 else 1
                val result = providers.catalog.search(state.source, state.query.trim(), page)
                state.results = if (loadMore) {
                    (state.results + result.items).distinctBy { "${it.source}:${it.id}" }
                } else {
                    result.items
                }
                state.page = page
                state.hasMore = result.hasMore
            } catch (exception: Exception) {
                state.error = exception.message ?: "搜索失败"
                if (!loadMore) {
                    state.results = emptyList()
                }
            } finally {
                state.loading = false
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = { state.query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    label = { Text("搜索漫画、作者或标签") },
                )
                Row(
                    modifier = Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SourceChoice(
                        title = "JM",
                        selected = state.source == ContentSource.Jm,
                        modifier = Modifier.weight(1f),
                        onClick = { state.source = ContentSource.Jm },
                    )
                    SourceChoice(
                        title = "哔咔",
                        selected = state.source == ContentSource.Bika,
                        modifier = Modifier.weight(1f),
                        onClick = { state.source = ContentSource.Bika },
                    )
                    Button(
                        onClick = { search() },
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("搜索")
                    }
                }
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("全彩", "汉化", "同人").forEach { suggestion ->
                        SmallActionPill(text = suggestion) {
                            state.query = suggestion
                            search()
                        }
                    }
                }
            }
        }

        state.error?.let { message ->
            Text(
                text = message,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        when {
            state.loading -> LoadingBlock(modifier = Modifier.fillMaxSize())
            state.results.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(state.results, key = { "${it.source}:${it.id}" }) { comic ->
                    ComicResultCard(
                        comic = comic,
                        imageLoader = imageLoader,
                        onClick = { onOpenComic(comic) },
                    )
                }
                if (state.hasMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TextButton(
                            onClick = { search(loadMore = true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                        ) {
                            Text("加载更多")
                        }
                    }
                }
            }
            state.searched -> EmptyBlock(
                title = "没有找到结果",
                body = "换个关键词，或者切换到另一个数据源试试。",
                modifier = Modifier.fillMaxSize(),
            )
            else -> EmptyBlock(
                title = "先搜一部想看的作品",
                body = "第一版直连搜索已经接上；阅读链路会从结果一路进入章节。",
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SourceChoice(
    title: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(vertical = 10.dp),
            textAlign = TextAlign.Center,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun SmallActionPill(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun ComicResultCard(
    comic: ComicSummary,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (!comic.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = comic.coverUrl,
                        imageLoader = imageLoader,
                        contentDescription = comic.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = comic.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = comic.author ?: comic.tags.take(2).joinToString(" · ").ifBlank { "详情" },
                    modifier = Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ComicDetailScreen(
    providers: ClientProviderBundle,
    imageLoader: coil.ImageLoader,
    comic: ComicSummary,
    modifier: Modifier,
    onBack: () -> Unit,
    onOpenChapter: (ChapterSummary) -> Unit,
) {
    var detail by remember(comic.source, comic.id) { mutableStateOf<ComicDetail?>(null) }
    var loading by remember(comic.source, comic.id) { mutableStateOf(true) }
    var error by remember(comic.source, comic.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(comic.source, comic.id) {
        loading = true
        error = null
        try {
            detail = providers.catalog.comic(comic.source, comic.id)
        } catch (exception: Exception) {
            error = exception.message ?: "详情加载失败"
        } finally {
            loading = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(title = comic.title, onBack = onBack)
        when {
            loading -> LoadingBlock(modifier = Modifier.fillMaxSize())
            error != null -> EmptyBlock(
                title = "详情暂时打不开",
                body = error.orEmpty(),
                modifier = Modifier.fillMaxSize(),
            )
            else -> {
                val loaded = detail
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Row(modifier = Modifier.padding(top = 8.dp)) {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.size(width = 118.dp, height = 164.dp),
                        ) {
                            if (!comic.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = comic.coverUrl,
                                    imageLoader = imageLoader,
                                    contentDescription = comic.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        Column(modifier = Modifier.padding(start = 16.dp)) {
                            Text(
                                text = loaded?.summary?.title ?: comic.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            val author = loaded?.summary?.author ?: comic.author
                            if (!author.isNullOrBlank()) {
                                Text(
                                    text = author,
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = if (comic.source == ContentSource.Jm) "JM 直连" else "哔咔直连",
                                modifier = Modifier.padding(top = 10.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    val description = loaded?.description
                    if (!description.isNullOrBlank()) {
                        Text(
                            text = description,
                            modifier = Modifier.padding(top = 18.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "章节",
                        modifier = Modifier.padding(top = 24.dp),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    loaded?.chapters.orEmpty().forEach { chapter ->
                        Surface(
                            onClick = { onOpenChapter(chapter) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = chapter.title,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = "阅读",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ComicReaderScreen(
    providers: ClientProviderBundle,
    imageLoader: coil.ImageLoader,
    comic: ComicSummary,
    chapterSummary: ChapterSummary,
    watermarkRemovalEnabled: Boolean,
    modifier: Modifier,
    onBack: () -> Unit,
) {
    var chapter by remember(chapterSummary.id) { mutableStateOf<ChapterDetail?>(null) }
    var loading by remember(chapterSummary.id) { mutableStateOf(true) }
    var error by remember(chapterSummary.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(chapterSummary.id) {
        loading = true
        error = null
        try {
            chapter = providers.catalog.chapter(comic.source, chapterSummary.id)
        } catch (exception: Exception) {
            error = exception.message ?: "章节加载失败"
        } finally {
            loading = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(title = chapterSummary.title, onBack = onBack)
        when {
            loading -> LoadingBlock(modifier = Modifier.fillMaxSize())
            error != null -> EmptyBlock(
                title = "这一章暂时打不开",
                body = error.orEmpty(),
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                items(chapter?.pages.orEmpty(), key = { it.index }) { page ->
                    ReaderPageImage(
                        imageLoader = imageLoader,
                        url = page.imageUrl,
                        photoId = page.photoId,
                        scrambleId = page.scrambleId,
                        removeWatermark = watermarkRemovalEnabled,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderPageImage(
    imageLoader: coil.ImageLoader,
    url: String,
    photoId: String?,
    scrambleId: Long?,
    removeWatermark: Boolean,
) {
    SubcomposeAsyncImage(
        model = AuraImageRequest(
            url = url,
            photoId = photoId,
            scrambleId = scrambleId,
            removeWatermark = removeWatermark,
        ),
        imageLoader = imageLoader,
        contentDescription = null,
        modifier = Modifier.fillMaxWidth(),
        contentScale = ContentScale.FillWidth,
    ) {
        val imageState = painter.state
        when (imageState) {
            coil.compose.AsyncImagePainter.State.Empty,
            is coil.compose.AsyncImagePainter.State.Loading,
            is coil.compose.AsyncImagePainter.State.Error,
            -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (imageState is coil.compose.AsyncImagePainter.State.Error) {
                    Text(
                        text = "这一页加载失败",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    CircularProgressIndicator()
                }
            }
            is coil.compose.AsyncImagePainter.State.Success -> SubcomposeAsyncImageContent()
        }
    }
}

@Composable
private fun DetailTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text("返回")
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LoadingBlock(modifier: Modifier = Modifier) {
    Box(modifier = modifier.padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text(
                text = "正在连接上游…",
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyBlock(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
            Text(
                text = title,
                modifier = Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
