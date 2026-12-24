package app.aura

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.HomeSection
import app.aura.core.domain.ReadingHistory
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    var homeSections by mutableStateOf<List<HomeSection>>(emptyList())
    var homeLoading by mutableStateOf(false)
    var homeError by mutableStateOf<String?>(null)
}

sealed interface CatalogOpenRequest {
    data class Detail(val comic: ComicSummary) : CatalogOpenRequest
    data class Resume(
        val comic: ComicSummary,
        val chapter: ChapterSummary,
        val initialPageIndex: Int,
    ) : CatalogOpenRequest
}

private sealed interface CatalogDestination {
    data object Browse : CatalogDestination
    data class Detail(val comic: ComicSummary) : CatalogDestination
    data class Reader(val comic: ComicSummary, val chapter: ChapterSummary, val initialPageIndex: Int = 0) : CatalogDestination
}

@Composable
fun CatalogExperience(
    providers: ClientProviderBundle,
    watermarkRemovalEnabled: Boolean,
    modifier: Modifier = Modifier,
    openRequest: CatalogOpenRequest? = null,
    onOpenRequestHandled: () -> Unit = {},
    onReaderActiveChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val imageLoader = remember { auraImageLoader(context) }
    var destination by remember { mutableStateOf<CatalogDestination>(CatalogDestination.Browse) }
    val browseState = remember { CatalogBrowseState() }

    LaunchedEffect(openRequest) {
        val request = openRequest ?: return@LaunchedEffect
        destination = when (request) {
            is CatalogOpenRequest.Detail -> CatalogDestination.Detail(request.comic)
            is CatalogOpenRequest.Resume -> CatalogDestination.Reader(request.comic, request.chapter, request.initialPageIndex)
        }
        onOpenRequestHandled()
    }

    LaunchedEffect(destination) {
        onReaderActiveChanged(destination is CatalogDestination.Reader)
    }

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
            initialPageIndex = current.initialPageIndex,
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
    LaunchedEffect(state.source) {
        state.homeLoading = true
        state.homeError = null
        try {
            state.homeSections = providers.catalog.home(state.source)
        } catch (exception: Exception) {
            state.homeSections = emptyList()
            state.homeError = exception.message ?: "首页暂时加载失败"
        } finally {
            state.homeLoading = false
        }
    }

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

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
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
                        SourceChoice(
                            title = "拷贝",
                            selected = state.source == ContentSource.Copy,
                            modifier = Modifier.weight(1f),
                            onClick = { state.source = ContentSource.Copy },
                        )
                    }
                    Button(
                        onClick = { search() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("搜索")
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
        }

        state.error?.let { message ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = message,
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        when {
            state.loading -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LoadingBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                }
            }
            state.results.isNotEmpty() -> {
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
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("加载更多")
                        }
                    }
                }
            }
            state.searched -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyBlock(
                        title = "没有找到结果",
                        body = "换个关键词，或者切换到另一个数据源试试。",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                }
            }
            state.homeLoading -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LoadingBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                }
            }
            state.homeSections.isNotEmpty() -> {
                state.homeSections.forEach { section ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "home-title-${section.id}") {
                        Text(
                            text = section.title,
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }, key = "home-row-${section.id}") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(section.comics, key = { "${section.id}:${it.source}:${it.id}" }) { comic ->
                                Box(modifier = Modifier.width(142.dp)) {
                                    ComicResultCard(
                                        comic = comic,
                                        imageLoader = imageLoader,
                                        onClick = { onOpenComic(comic) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyBlock(
                        title = "首页暂时没有内容",
                        body = state.homeError ?: "这个数据源暂时取不到推荐；可以直接搜索，或切换数据源。",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                }
            }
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
    var favorite by remember(comic.source, comic.id) { mutableStateOf(false) }
    var favoriteReady by remember(comic.source, comic.id) { mutableStateOf(false) }
    var favoriteBusy by remember(comic.source, comic.id) { mutableStateOf(false) }
    var interactionError by remember(comic.source, comic.id) { mutableStateOf<String?>(null) }
    var comments by remember(comic.source, comic.id) { mutableStateOf<List<ComicComment>>(emptyList()) }
    var commentsPage by remember(comic.source, comic.id) { mutableStateOf(1) }
    var commentsHasMore by remember(comic.source, comic.id) { mutableStateOf(false) }
    var commentsLoading by remember(comic.source, comic.id) { mutableStateOf(true) }
    var commentsLoadingMore by remember(comic.source, comic.id) { mutableStateOf(false) }
    var commentDraft by remember(comic.source, comic.id) { mutableStateOf("") }
    var replyTarget by remember(comic.source, comic.id) { mutableStateOf<ComicComment?>(null) }
    var commentBusy by remember(comic.source, comic.id) { mutableStateOf(false) }
    var accountCanFavorite by remember(comic.source, comic.id) { mutableStateOf(false) }
    var accountCanComment by remember(comic.source, comic.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val detailScrollState = rememberScrollState()

    LaunchedEffect(comic.source, comic.id) {
        loading = true
        error = null
        try {
            val loadedDetail = providers.catalog.comic(comic.source, comic.id)
            detail = loadedDetail
            favorite = loadedDetail.isFavorite ?: false
            favoriteReady = loadedDetail.isFavorite != null
        } catch (exception: Exception) {
            error = exception.message ?: "详情加载失败"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(providers, comic.source) {
        val accountState = runCatching { providers.account.state(comic.source) }.getOrNull()
        accountCanFavorite = accountState?.canFavorite == true
        accountCanComment = accountState?.canComment == true
    }

    LaunchedEffect(comic.source, comic.id) {
        commentsLoading = true
        val result = runCatching {
            providers.catalog.comments(comic.source, comic.id, 1)
        }.getOrNull()
        comments = result?.items.orEmpty()
        commentsPage = result?.page ?: 1
        commentsHasMore = result?.hasMore == true
        commentsLoading = false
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
                        .verticalScroll(detailScrollState),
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
                                text = when (comic.source) {
                                    ContentSource.Jm -> "JM 直连"
                                    ContentSource.Bika -> "哔咔直连"
                                    ContentSource.Copy -> "拷贝直连"
                                },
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
                    Row(
                        modifier = Modifier.padding(top = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (!favoriteBusy) {
                                    scope.launch {
                                        favoriteBusy = true
                                        interactionError = null
                                        try {
                                            if (!accountCanFavorite) {
                                                throw IllegalStateException("请先在设置里登录这个上游账号")
                                            }
                                            providers.account.setFavorite(comic.source, comic.id, !favorite)
                                            favorite = !favorite
                                            favoriteReady = true
                                            detail = detail?.copy(isFavorite = favorite)
                                        } catch (exception: Exception) {
                                            interactionError = exception.message ?: "收藏操作失败"
                                        } finally {
                                            favoriteBusy = false
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(
                                when {
                                    favoriteBusy -> "处理中…"
                                    favorite -> "已收藏"
                                    favoriteReady -> "收藏"
                                    else -> "收藏"
                                },
                            )
                        }
                        Surface(
                            onClick = {
                                scope.launch { detailScrollState.animateScrollTo(detailScrollState.maxValue) }
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "评论 ${comments.size}",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    interactionError?.let { message ->
                        Text(
                            text = message,
                            modifier = Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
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
                    Text(
                        text = "评论",
                        modifier = Modifier.padding(top = 26.dp),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    if (accountCanComment) {
                        replyTarget?.let { target ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "回复 ${target.author}",
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    TextButton(onClick = { replyTarget = null }) {
                                        Text("取消")
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = commentDraft,
                            onValueChange = { commentDraft = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            placeholder = {
                                Text(replyTarget?.let { "回复 ${it.author}" } ?: "写下你的想法")
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(18.dp),
                        )
                        Button(
                            onClick = {
                                if (!commentBusy && commentDraft.isNotBlank()) {
                                    scope.launch {
                                        commentBusy = true
                                        interactionError = null
                                        try {
                                            providers.account.postComment(
                                                comic.source,
                                                comic.id,
                                                commentDraft,
                                                replyTo = replyTarget?.id,
                                            )
                                            commentDraft = ""
                                            replyTarget = null
                                            val firstPage = providers.catalog.comments(comic.source, comic.id, 1)
                                            comments = firstPage.items
                                            commentsPage = firstPage.page
                                            commentsHasMore = firstPage.hasMore
                                        } catch (exception: Exception) {
                                            interactionError = exception.message ?: "评论发送失败"
                                        } finally {
                                            commentBusy = false
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(if (commentBusy) "发送中…" else "发送评论")
                        }
                    } else {
                        Text(
                            text = if (comic.source == ContentSource.Copy) {
                                "拷贝漫画评论暂时只支持阅读；写评论接口还在确认。"
                            } else {
                                "登录上游账号后可以在这里发送评论。"
                            },
                            modifier = Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    when {
                        commentsLoading -> Text(
                            text = "评论加载中…",
                            modifier = Modifier.padding(top = 14.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        comments.isEmpty() -> Text(
                            text = "还没有评论，或者这个数据源暂时取不到评论。",
                            modifier = Modifier.padding(top = 14.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        else -> comments.forEach { comment ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = comment.author,
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        val createdAt = comment.createdAt
                                        if (!createdAt.isNullOrBlank()) {
                                            Text(
                                                text = createdAt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Text(
                                        text = comment.content,
                                        modifier = Modifier.padding(top = 7.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Row(
                                        modifier = Modifier.padding(top = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (comment.likes > 0 || comment.replyCount > 0) {
                                            Text(
                                                text = buildString {
                                                    if (comment.likes > 0) append("赞 ${comment.likes}")
                                                    if (comment.likes > 0 && comment.replyCount > 0) append(" · ")
                                                    if (comment.replyCount > 0) append("回复 ${comment.replyCount}")
                                                },
                                                modifier = Modifier.weight(1f),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                        if (accountCanComment) {
                                            TextButton(onClick = { replyTarget = comment }) {
                                                Text("回复")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!commentsLoading && commentsHasMore) {
                        TextButton(
                            onClick = {
                                if (!commentsLoadingMore) {
                                    scope.launch {
                                        commentsLoadingMore = true
                                        interactionError = null
                                        try {
                                            val nextPage = providers.catalog.comments(
                                                comic.source,
                                                comic.id,
                                                commentsPage + 1,
                                            )
                                            comments = (comments + nextPage.items).distinctBy { it.id }
                                            commentsPage = nextPage.page
                                            commentsHasMore = nextPage.hasMore
                                        } catch (exception: Exception) {
                                            interactionError = exception.message ?: "更多评论加载失败"
                                        } finally {
                                            commentsLoadingMore = false
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        ) {
                            Text(if (commentsLoadingMore) "加载中…" else "加载更多评论")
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
    initialPageIndex: Int,
    watermarkRemovalEnabled: Boolean,
    modifier: Modifier,
    onBack: () -> Unit,
) {
    var chapter by remember(chapterSummary.id) { mutableStateOf<ChapterDetail?>(null) }
    var loading by remember(chapterSummary.id) { mutableStateOf(true) }
    var error by remember(chapterSummary.id) { mutableStateOf<String?>(null) }
    var controlsVisible by remember(chapterSummary.id) { mutableStateOf(true) }
    var historySaveJob by remember(chapterSummary.id) { mutableStateOf<Job?>(null) }
    var initialPositionApplied by remember(chapterSummary.id, initialPageIndex) { mutableStateOf(initialPageIndex == 0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val context = LocalContext.current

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

    LaunchedEffect(chapter?.id, initialPageIndex) {
        if (chapter != null) {
            if (initialPageIndex > 0) {
                listState.scrollToItem(initialPageIndex.coerceIn(0, chapter?.pages.orEmpty().lastIndex.coerceAtLeast(0)))
            }
            initialPositionApplied = true
        }
    }

    LaunchedEffect(chapter?.id, watermarkRemovalEnabled) {
        chapter?.pages.orEmpty().take(4).forEach { page ->
            imageLoader.enqueue(
                ImageRequest.Builder(context)
                    .data(
                        AuraImageRequest(
                            url = page.imageUrl,
                            photoId = page.photoId,
                            scrambleId = page.scrambleId,
                            removeWatermark = watermarkRemovalEnabled,
                        ),
                    )
                    .build(),
            )
        }
    }

    DisposableEffect(controlsVisible) {
        val activity = view.context.findActivity()
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (controlsVisible) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val readerBackground = Color(0xFF151110)
    val pages = chapter?.pages.orEmpty()
    val currentPage = (listState.firstVisibleItemIndex + 1).coerceIn(1, pages.size.coerceAtLeast(1))
    val progress = if (pages.isEmpty()) 0f else currentPage.toFloat() / pages.size.toFloat()

    LaunchedEffect(currentPage, chapter?.id, pages.size) {
        if (initialPositionApplied && !loading && chapter != null && pages.isNotEmpty()) {
            historySaveJob?.cancel()
            historySaveJob = scope.launch {
                delay(650)
                runCatching {
                    providers.library.saveHistory(
                        ReadingHistory(
                            comicId = comic.id,
                            source = comic.source,
                            chapterId = chapterSummary.id,
                            pageIndex = currentPage - 1,
                            updatedAtEpochMillis = System.currentTimeMillis(),
                            comicTitle = comic.title,
                            chapterTitle = chapter?.title?.ifBlank { chapterSummary.title } ?: chapterSummary.title,
                            chapterIndex = chapterSummary.index,
                            coverUrl = comic.coverUrl,
                            progress = progress,
                        ),
                    )
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(readerBackground)
            .pointerInput(chapterSummary.id, pages.size) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    val inCenter = offset.x in width / 3f..width * 2f / 3f &&
                        offset.y in height / 3f..height * 2f / 3f
                    if (inCenter || pages.isEmpty()) {
                        controlsVisible = !controlsVisible
                    } else {
                        val delta = if (offset.y < height / 2f) -1 else 1
                        val target = (listState.firstVisibleItemIndex + delta).coerceIn(0, pages.lastIndex)
                        scope.launch { listState.animateScrollToItem(target) }
                    }
                }
            },
    ) {
        when {
            loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFFD8B79B))
            }
            error != null -> Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "这一章暂时打不开",
                        color = Color(0xFFF3E8E0),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = error.orEmpty(),
                        modifier = Modifier.padding(top = 8.dp),
                        color = Color(0xFFBFAEA5),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onBack, modifier = Modifier.padding(top = 14.dp)) {
                        Text("返回详情")
                    }
                }
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(pages, key = { it.index }) { page ->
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

        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xF214100F), Color(0x0014100F)),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = onBack,
                        shape = CircleShape,
                        color = Color(0x66FFF4EA),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_back),
                            contentDescription = "返回",
                            modifier = Modifier.padding(9.dp).size(21.dp),
                            tint = Color(0xFFFFF3EA),
                        )
                    }
                    Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(
                            text = chapterSummary.title,
                            color = Color(0xFFFFF3EA),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = comic.title,
                            color = Color(0xB3FFF3EA),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = if (watermarkRemovalEnabled) "水印清理开" else "水印清理关",
                        color = Color(0xB3FFF3EA),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && pages.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x0014100F), Color(0xF214100F)),
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = chapter?.title?.ifBlank { chapterSummary.title } ?: chapterSummary.title,
                            modifier = Modifier.weight(1f),
                            color = Color(0xFFFFF3EA),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$currentPage / ${pages.size}",
                            color = Color(0xFFFFF3EA),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        color = Color(0xFFD8B79B),
                        trackColor = Color(0x33FFF3EA),
                    )
                    Text(
                        text = "点按中间显示控制，点按上下两侧翻页",
                        modifier = Modifier.padding(top = 8.dp),
                        color = Color(0x99FFF3EA),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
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
    val placeholderRatio = ReaderImageMetrics.widthHeightRatio(url) ?: 0.72f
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
                    .aspectRatio(placeholderRatio)
                    .background(Color(0xFF241C19)),
                contentAlignment = Alignment.Center,
            ) {
                if (imageState is coil.compose.AsyncImagePainter.State.Error) {
                    Text(
                        text = "这一页加载失败",
                        color = Color(0xFFBFAEA5),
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
