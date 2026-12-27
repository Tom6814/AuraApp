package app.aura

import kotlinx.serialization.json.jsonPrimitive

import kotlinx.serialization.json.contentOrNull

import app.aura.core.kernel.ContributionSlots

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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.HomeSection
import app.aura.core.domain.NovelChapter
import app.aura.core.domain.NovelDetail
import app.aura.core.domain.NovelSummary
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private class CatalogBrowseState {
    var query by mutableStateOf("")
    var pluginSourceKey by mutableStateOf<String?>(null)
    var source by mutableStateOf(ContentSource.Jm)
    var results by mutableStateOf<List<ComicSummary>>(emptyList())
    var novelResults by mutableStateOf<List<NovelSummary>>(emptyList())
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
    data object Search : CatalogDestination
    data class Detail(val comic: ComicSummary) : CatalogDestination
    data class NovelDetail(val novel: NovelSummary) : CatalogDestination
    data class Reader(val comic: ComicSummary, val chapter: ChapterSummary, val initialPageIndex: Int = 0) : CatalogDestination
    data class NovelReader(
        val novel: NovelSummary,
        val chapter: ChapterSummary,
        val chapters: List<ChapterSummary>,
    ) : CatalogDestination
}

@Composable
fun CatalogExperience(
    providers: ClientProviderBundle,
    watermarkRemovalEnabled: Boolean,
    modifier: Modifier = Modifier,
    openRequest: CatalogOpenRequest? = null,
    onOpenRequestHandled: () -> Unit = {},
    onReaderActiveChanged: (Boolean) -> Unit = {},
    onBrowseRootBack: (() -> Unit)? = null,
    onDepthChanged: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val imageLoader = remember { auraImageLoader(context) }
    val stack = remember { mutableStateListOf<CatalogDestination>(CatalogDestination.Browse) }
    val browseState = remember { CatalogBrowseState() }

    LaunchedEffect(stack.size) {
        onDepthChanged(stack.size)
    }

    fun navigate(target: CatalogDestination) {
        stack.add(target)
    }

    fun navigateBack() {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            if (stack.size == 1 && onBrowseRootBack != null) {
                onBrowseRootBack.invoke()
            }
        }
    }

    LaunchedEffect(openRequest) {
        val request = openRequest ?: return@LaunchedEffect
        when (request) {
            is CatalogOpenRequest.Detail -> navigate(CatalogDestination.Detail(request.comic))
            is CatalogOpenRequest.Resume -> {
                navigate(CatalogDestination.Detail(request.comic))
                navigate(
                    CatalogDestination.Reader(request.comic, request.chapter, request.initialPageIndex),
                )
            }
        }
        onOpenRequestHandled()
    }

    val current = stack.last()
    LaunchedEffect(current) {
        onReaderActiveChanged(
            current is CatalogDestination.Reader || current is CatalogDestination.NovelReader,
        )
    }

    BackHandler(enabled = stack.size > 1) {
        navigateBack()
    }

    BackHandler(enabled = stack.size == 1 && onBrowseRootBack != null) {
        onBrowseRootBack?.invoke()
    }

    when (current) {
        CatalogDestination.Browse -> CatalogBrowseScreen(
            providers = providers,
            imageLoader = imageLoader,
            state = browseState,
            modifier = modifier,
            onOpenSearch = { navigate(CatalogDestination.Search) },
            onOpenComic = { navigate(CatalogDestination.Detail(it)) },
        )
        CatalogDestination.Search -> CatalogSearchScreen(
            providers = providers,
            imageLoader = imageLoader,
            state = browseState,
            modifier = modifier,
            onBack = { navigateBack() },
            onOpenComic = { navigate(CatalogDestination.Detail(it)) },
            onOpenNovel = { navigate(CatalogDestination.NovelDetail(it)) },
        )
        is CatalogDestination.NovelDetail -> NovelDetailScreen(
            providers = providers,
            imageLoader = imageLoader,
            novel = current.novel,
            modifier = modifier,
            onBack = { navigateBack() },
            onOpenChapter = { chapter, chapters ->
                navigate(CatalogDestination.NovelReader(current.novel, chapter, chapters))
            },
        )
        is CatalogDestination.Detail -> ComicDetailScreen(
            providers = providers,
            imageLoader = imageLoader,
            comic = current.comic,
            modifier = modifier,
            onBack = { navigateBack() },
            onOpenChapter = { chapter ->
                navigate(CatalogDestination.Reader(current.comic, chapter))
            },
        )
        is CatalogDestination.NovelReader -> NovelReaderScreen(
            providers = providers,
            novel = current.novel,
            initialChapter = current.chapter,
            chapters = current.chapters,
            modifier = modifier,
            onBack = { navigateBack() },
        )
        is CatalogDestination.Reader -> ComicReaderScreen(
            providers = providers,
            imageLoader = imageLoader,
            comic = current.comic,
            chapterSummary = current.chapter,
            initialPageIndex = current.initialPageIndex,
            watermarkRemovalEnabled = watermarkRemovalEnabled,
            modifier = modifier,
            onBack = { navigateBack() },
            onSwitchChapter = { target ->
                stack[stack.lastIndex] = CatalogDestination.Reader(current.comic, target)
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CatalogBrowseScreen(
    providers: ClientProviderBundle,
    imageLoader: coil.ImageLoader,
    state: CatalogBrowseState,
    modifier: Modifier,
    onOpenSearch: () -> Unit,
    onOpenComic: (ComicSummary) -> Unit,
) {
    val layoutContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(state.source) {
        state.homeLoading = true
        state.homeError = null
        try {
            state.homeSections = providers.catalog.home(state.source)
            LayoutConfig.recordHomeSections(layoutContext, state.homeSections.map { it.title })
        } catch (exception: Exception) {
            state.homeSections = emptyList()
            state.homeError = friendlyLoadError(exception, "首页暂时加载失败")
        } finally {
            state.homeLoading = false
        }
    }

    val homeContribTick = rememberContributionTick(app.aura.core.kernel.ContributionSlots.HOME_SECTIONS)
        val homeContribs = remember(homeContribTick) {
            AuraKernel.contributions.contributions(app.aura.core.kernel.ContributionSlots.HOME_SECTIONS)
        }
        LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "search-entry") {
            Surface(
                onClick = onOpenSearch,
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "搜索漫画、小说、作者或标签",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "搜索",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "home-source") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SourceChoice(
                    title = "JM",
                    selected = state.source == ContentSource.Jm,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.source = ContentSource.Jm
                        state.pluginSourceKey = null
                        ActivePluginSource.key = null
                    },
                )
                SourceChoice(
                    title = "哔咔",
                    selected = state.source == ContentSource.Bika,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.source = ContentSource.Bika
                        state.pluginSourceKey = null
                        ActivePluginSource.key = null
                    },
                )
                SourceChoice(
                    title = "拷贝",
                    selected = state.source == ContentSource.Copy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.source = ContentSource.Copy
                        state.pluginSourceKey = null
                        ActivePluginSource.key = null
                    },
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "home-plugin-sources") {
            val sourceTick = rememberContributionTick(app.aura.core.kernel.ContributionSlots.SOURCES)
            val pluginSources = remember(sourceTick) {
                AuraKernel.contributions.contributions(app.aura.core.kernel.ContributionSlots.SOURCES)
            }
            if (pluginSources.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pluginSources.forEach { contribution ->
                        val sourceName = contribution.payload["name"]?.jsonPrimitive?.contentOrNull
                            .orEmpty().ifBlank { contribution.id }
                        SourceChoice(
                            title = sourceName,
                            selected = state.source == ContentSource.PluginExt && state.pluginSourceKey == contribution.id,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                state.source = ContentSource.PluginExt
                                state.pluginSourceKey = contribution.id
                                ActivePluginSource.key = contribution.id
                            },
                        )
                    }
                }
            }
        }


        homeContribs.forEach { contribution ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "home-plugin-${contribution.pluginId}-${contribution.id}") {
                val title = contribution.payload["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                Column {
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    val blockCtx = LocalContext.current
                    PluginContributionBlock(
                        pluginId = contribution.pluginId,
                        slot = contribution.slot,
                        blockId = contribution.id,
                        host = remember(blockCtx) { AndroidPluginHost(blockCtx.applicationContext) },
                    )
                }
            }
        }

        when {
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
                state.homeSections
                    .filter { section -> section.title !in LayoutConfig.homeHiddenSections.value }
                    .forEach { section ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "home-title-${section.id}") {
                        val layoutContext = androidx.compose.ui.platform.LocalContext.current
                        Text(
                            text = section.title,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = {
                                        LayoutConfig.setHomeSectionHidden(layoutContext, section.title, true)
                                    },
                                ),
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
                        body = state.homeError ?: "这个数据源暂时取不到推荐；可以点上方搜索，或切换数据源。",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                }
            }
        }
    }
}

private fun friendlyLoadError(exception: Throwable, fallback: String): String {
    val raw = exception.message.orEmpty()
    return when {
        raw.contains("timeout", ignoreCase = true) -> "网络超时，请检查网络后重试"
        raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("UnknownHost", ignoreCase = true) -> "网络连接失败，请检查网络"
        raw.contains("401") || raw.contains("403") -> "需要登录或登录已过期"
        else -> fallback
    }
}

@Composable
private fun CatalogSearchScreen(
    providers: ClientProviderBundle,
    imageLoader: coil.ImageLoader,
    state: CatalogBrowseState,
    modifier: Modifier,
    onBack: () -> Unit,
    onOpenComic: (ComicSummary) -> Unit,
    onOpenNovel: (NovelSummary) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val focusRequester = remember { FocusRequester() }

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
                val novelResult = if (state.source == ContentSource.Jm) {
                    runCatching {
                        providers.novel.search(state.source, state.query.trim(), page)
                    }.getOrNull()
                } else {
                    null
                }
                state.results = if (loadMore) {
                    (state.results + result.items).distinctBy { "${it.source}:${it.id}" }
                } else {
                    result.items
                }
                state.novelResults = if (state.source == ContentSource.Jm) {
                    val items = novelResult?.items.orEmpty()
                    if (loadMore) {
                        (state.novelResults + items).distinctBy { "${it.source}:${it.id}" }
                    } else {
                        items
                    }
                } else {
                    emptyList()
                }
                state.page = page
                state.hasMore = result.hasMore || novelResult?.hasMore == true
            } catch (exception: Exception) {
                state.error = friendlyLoadError(exception, "搜索失败，请重试")
                if (!loadMore) {
                    state.results = emptyList()
                    state.novelResults = emptyList()
                }
            } finally {
                state.loading = false
            }
        }
    }

    LaunchedEffect(state.source) {
        if (state.searched && state.query.isNotBlank()) {
            search()
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "search-head") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) {
                    Text("返回")
                }
                OutlinedTextField(
                    value = state.query,
                    onValueChange = { state.query = it },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    placeholder = { Text("搜索漫画、小说、作者或标签") },
                    trailingIcon = if (state.query.isNotEmpty()) {
                        {
                            TextButton(onClick = { state.query = "" }) {
                                Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        null
                    },
                )
                TextButton(onClick = { search() }) {
                    Text("搜索", fontWeight = FontWeight.Bold)
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "search-source") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SourceChoice(
                    title = "JM",
                    selected = state.source == ContentSource.Jm,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.source = ContentSource.Jm
                        state.pluginSourceKey = null
                        ActivePluginSource.key = null
                    },
                )
                SourceChoice(
                    title = "哔咔",
                    selected = state.source == ContentSource.Bika,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.source = ContentSource.Bika
                        state.pluginSourceKey = null
                        ActivePluginSource.key = null
                    },
                )
                SourceChoice(
                    title = "拷贝",
                    selected = state.source == ContentSource.Copy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.source = ContentSource.Copy
                        state.pluginSourceKey = null
                        ActivePluginSource.key = null
                    },
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "search-plugin-sources") {
            val sourceTick = rememberContributionTick(app.aura.core.kernel.ContributionSlots.SOURCES)
            val pluginSources = remember(sourceTick) {
                AuraKernel.contributions.contributions(app.aura.core.kernel.ContributionSlots.SOURCES)
            }
            if (pluginSources.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pluginSources.forEach { contribution ->
                        val sourceName = contribution.payload["name"]?.jsonPrimitive?.contentOrNull
                            .orEmpty().ifBlank { contribution.id }
                        SourceChoice(
                            title = sourceName,
                            selected = state.source == ContentSource.PluginExt && state.pluginSourceKey == contribution.id,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                state.source = ContentSource.PluginExt
                                state.pluginSourceKey = contribution.id
                                ActivePluginSource.key = contribution.id
                            },
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }, key = "search-suggestions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("全彩", "汉化", "同人").forEach { suggestion ->
                    SmallActionPill(text = suggestion) {
                        state.query = suggestion
                        search()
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
            state.loading && state.results.isEmpty() && state.novelResults.isEmpty() -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LoadingBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                }
            }
            state.results.isNotEmpty() || state.novelResults.isNotEmpty() -> {
                if (state.novelResults.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "novel-results-title") {
                        Text(
                            text = "小说",
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(
                        state.novelResults,
                        key = { "novel:${it.source}:${it.id}" },
                        span = { GridItemSpan(maxLineSpan) },
                    ) { novel ->
                        NovelResultCard(
                            novel = novel,
                            imageLoader = imageLoader,
                            onClick = { onOpenNovel(novel) },
                        )
                    }
                }
                if (state.results.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "comic-results-title") {
                        Text(
                            text = "漫画",
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                items(state.results, key = { "${it.source}:${it.id}" }) { comic ->
                    ComicResultCard(
                        comic = comic,
                        imageLoader = imageLoader,
                        onClick = { onOpenComic(comic) },
                    )
                }
                if (state.loading) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "loading-more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                        }
                    }
                } else if (state.hasMore) {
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
            else -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyBlock(
                        title = "输入关键词开始搜索",
                        body = "可以搜作品名、作者或标签；JM 源会同时搜索小说。",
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
                        model = coverImageRequest(comic.coverUrl),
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
                    text = comic.author?.takeUnless { it.isBlank() || it.equals("N/A", ignoreCase = true) } ?: comic.tags.take(2).joinToString(" · "),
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
private fun NovelResultCard(
    novel: NovelSummary,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 54.dp, height = 74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (!novel.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = coverImageRequest(novel.coverUrl),
                        imageLoader = imageLoader,
                        contentDescription = novel.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = novel.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(novel.author, novel.category).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "JM 小说" },
                    modifier = Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "小说",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun NovelDetailScreen(
    providers: ClientProviderBundle,
    imageLoader: coil.ImageLoader,
    novel: NovelSummary,
    modifier: Modifier,
    onBack: () -> Unit,
    onOpenChapter: (ChapterSummary, List<ChapterSummary>) -> Unit,
) {
    var detail by remember(novel.source, novel.id) { mutableStateOf<NovelDetail?>(null) }
    var loading by remember(novel.source, novel.id) { mutableStateOf(true) }
    var error by remember(novel.source, novel.id) { mutableStateOf<String?>(null) }
    var exportState by remember(novel.source, novel.id) { mutableStateOf<String?>(null) }
    var exporting by remember(novel.source, novel.id) { mutableStateOf(false) }
    val exportScope = rememberCoroutineScope()
    val exportContext = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(novel.source, novel.id) {
        loading = true
        error = null
        try {
            detail = providers.novel.novel(novel.source, novel.id)
        } catch (exception: Exception) {
            error = exception.message ?: "小说详情加载失败"
        } finally {
            loading = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(title = novel.title, onBack = onBack)
        when {
            loading -> LoadingBlock(modifier = Modifier.fillMaxSize())
            error != null -> EmptyBlock(
                title = "小说暂时打不开",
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
                            if (!novel.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = coverImageRequest(novel.coverUrl),
                                    imageLoader = imageLoader,
                                    contentDescription = novel.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        Column(modifier = Modifier.padding(start = 16.dp)) {
                            Text(
                                text = loaded?.summary?.title?.ifBlank { novel.title } ?: novel.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            val author = loaded?.summary?.author ?: novel.author
                            if (!author.isNullOrBlank()) {
                                Text(
                                    text = author,
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "JM 小说 · 直连",
                                modifier = Modifier.padding(top = 10.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    val description = loaded?.description
                    if (!description.isNullOrBlank()) {
                        Text(
                            text = cleanNovelText(description),
                            modifier = Modifier.padding(top = 18.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "章节",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (exporting) {
                            Text(
                                text = "导出中…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        } else {
                            TextButton(
                                onClick = {
                                    val chaptersToExport = loaded?.chapters.orEmpty()
                                    if (chaptersToExport.isEmpty()) return@TextButton
                                    exportScope.launch {
                                        exporting = true
                                        exportState = null
                                        try {
                                            val builder = StringBuilder()
                                            builder.append(loaded?.summary?.title?.ifBlank { novel.title } ?: novel.title).append("\n\n")
                                            chaptersToExport.forEach { chapter ->
                                                val content = providers.novel.chapter(novel.source, chapter.id)
                                                builder.append("\n\n==== ").append(chapter.title).append(" ====\n\n")
                                                builder.append(cleanNovelText(content.content))
                                            }
                                            val safeName = (loaded?.summary?.title ?: novel.title)
                                                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                                .take(48)
                                            val dir = exportContext.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS)
                                                ?: exportContext.filesDir
                                            val file = java.io.File(dir, "$safeName.txt")
                                            file.writeText(builder.toString())
                                            exportState = "已导出：${file.absolutePath}"
                                        } catch (exception: Exception) {
                                            exportState = "导出失败：${exception.message ?: "未知错误"}"
                                        } finally {
                                            exporting = false
                                        }
                                    }
                                },
                            ) {
                                Text("导出 TXT")
                            }
                        }
                    }
                    exportState?.let { message ->
                        Text(
                            text = message,
                            modifier = Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (message.startsWith("已导出")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    val chapters = loaded?.chapters.orEmpty()
                    if (chapters.isEmpty()) {
                        Text(
                            text = "暂时没有取到章节。",
                            modifier = Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    chapters.forEach { chapter ->
                        Surface(
                            onClick = { onOpenChapter(chapter, chapters) },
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
private fun NovelReaderScreen(
    providers: ClientProviderBundle,
    novel: NovelSummary,
    initialChapter: ChapterSummary,
    chapters: List<ChapterSummary>,
    modifier: Modifier,
    onBack: () -> Unit,
) {
    var currentChapter by remember(initialChapter.id) { mutableStateOf(initialChapter) }
    var chapter by remember(currentChapter.id) { mutableStateOf<NovelChapter?>(null) }
    var loading by remember(currentChapter.id) { mutableStateOf(true) }
    var error by remember(currentChapter.id) { mutableStateOf<String?>(null) }
    var controlsVisible by remember(initialChapter.id) { mutableStateOf(true) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val currentIndex = chapters.indexOfFirst { it.id == currentChapter.id }.coerceAtLeast(0)
    val previousChapter = chapters.getOrNull(currentIndex - 1)
    val nextChapter = chapters.getOrNull(currentIndex + 1)

    LaunchedEffect(currentChapter.id) {
        loading = true
        error = null
        chapter = null
        try {
            chapter = providers.novel.chapter(novel.source, currentChapter.id)
            scrollState.scrollTo(0)
        } catch (exception: Exception) {
            error = exception.message ?: "小说章节加载失败"
        } finally {
            loading = false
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

    fun openChapter(target: ChapterSummary) {
        currentChapter = target
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(currentChapter.id) {
                detectTapGestures {
                    controlsVisible = !controlsVisible
                }
            },
    ) {
        when {
            loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            error != null -> Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "这一章暂时打不开",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = error.orEmpty(),
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onBack, modifier = Modifier.padding(top = 14.dp)) {
                        Text("返回详情")
                    }
                }
            }
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp)
                    .padding(top = 104.dp, bottom = 118.dp),
            ) {
                Text(
                    text = chapter?.title?.ifBlank { currentChapter.title } ?: currentChapter.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = cleanNovelText(chapter?.content.orEmpty()).ifBlank { "这一章暂时没有正文。" },
                    modifier = Modifier.padding(top = 22.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 18.sp,
                        lineHeight = 30.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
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
                            colors = listOf(
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.background.copy(alpha = 0f),
                            ),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = onBack,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_back),
                            contentDescription = "返回",
                            modifier = Modifier.padding(9.dp).size(21.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(
                            text = currentChapter.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = novel.title,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 3.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { previousChapter?.let(::openChapter) },
                        enabled = previousChapter != null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("上一章")
                    }
                    Text(
                        text = "${currentIndex + 1}/${chapters.size.coerceAtLeast(1)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { nextChapter?.let(::openChapter) },
                        enabled = nextChapter != null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("下一章")
                    }
                }
            }
        }
    }
}

private fun cleanCommentText(raw: String): String {
    var text = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p\\s*>"), "\n")
        .replace(Regex("<[^>]+>"), "")
    text = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&hellip;", "…")
    text = Regex("&#(x?[0-9A-Fa-f]+);").replace(text) { match ->
        val value = match.groupValues[1]
        val codePoint = if (value.startsWith("x", ignoreCase = true)) {
            value.drop(1).toIntOrNull(16)
        } else {
            value.toIntOrNull()
        }
        codePoint?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: match.value
    }
    return text
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}

private fun cleanNovelText(raw: String): String {
    var text = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p\\s*>"), "\n\n")
        .replace(Regex("<[^>]+>"), "")
    text = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&hellip;", "…")
        .replace("&mdash;", "—")
        .replace("&ndash;", "–")
        .replace("&ldquo;", "“")
        .replace("&rdquo;", "”")
        .replace("&lsquo;", "‘")
        .replace("&rsquo;", "’")
    text = Regex("&#(x?[0-9A-Fa-f]+);").replace(text) { match ->
        val value = match.groupValues[1]
        val codePoint = runCatching {
            if (value.startsWith("x", ignoreCase = true)) {
                value.drop(1).toInt(16)
            } else {
                value.toInt(10)
            }
        }.getOrNull()
        codePoint?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: match.value
    }
    return text
        .replace(Regex("\\n[ \\t]+"), "\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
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

    // 详情页运行时上报：插件/AI 可读"正在看哪部漫画的详情"
    androidx.compose.runtime.DisposableEffect(comic.source, comic.id) {
        RuntimeState.updateDetail(
            RuntimeState.DetailSnapshot(
                source = comic.source.name,
                comicId = comic.id,
                comicTitle = comic.title,
            )
        )
        onDispose { RuntimeState.clearDetail() }
    }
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
            error = friendlyLoadError(exception, "详情加载失败，下拉或重进试试")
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
        // 页面整页替换：插件注册 detail override 时顶替内建实现，卸载自动恢复
        val overrideTick = rememberPageOverrideTick()
        val overridePlugin = remember(overrideTick) {
            AuraKernel.pageOverrides.activeOverride("detail") as? String
        }
        if (overridePlugin != null) {
            val overrideContext = LocalContext.current
            val overrideHost = remember(overrideContext) { AndroidPluginHost(overrideContext.applicationContext) }
            val contextJson = remember(comic.id) {
                org.json.JSONObject()
                    .put("id", comic.id)
                    .put("title", comic.title)
                    .put("author", comic.author.orEmpty())
                    .put("coverUrl", comic.coverUrl.orEmpty())
                    .put("source", comic.source.name)
                    .toString()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(detailScrollState)
                    .padding(horizontal = 16.dp),
            ) {
                PluginOverrideScreen(
                    pluginId = overridePlugin,
                    pageKey = "detail",
                    contextJson = contextJson,
                    host = overrideHost,
                )
            }
        } else when {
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
                    // ---- 详情页区块注册表渲染：AI 可排序/显隐/注入——像改 HTML 一样改这个页面 ----
                    val detailContribTick = rememberContributionTick(ContributionSlots.DETAIL_MODULES)
                    val detailContribs = remember(detailContribTick) {
                        AuraKernel.contributions.contributions(ContributionSlots.DETAIL_MODULES)
                    }
                    val sectionInfo: @Composable () -> Unit = {
                    Row(modifier = Modifier.padding(top = 8.dp)) {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.size(width = 118.dp, height = 164.dp),
                        ) {
                            if (!comic.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = coverImageRequest(comic.coverUrl),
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
                                    ContentSource.PluginExt -> "插件数据源"
                                },
                                modifier = Modifier.padding(top = 10.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    }

                    val sectionDescription: @Composable () -> Unit = {
                    val description = loaded?.description
                    if (!description.isNullOrBlank() && !LayoutConfig.detailHideDescription.value) {
                        Text(
                            text = description,
                            modifier = Modifier.padding(top = 18.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    }

                    val sectionActions: @Composable () -> Unit = {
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
                    }

                    val sectionChapters: @Composable () -> Unit = {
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
                                val downloadEntry = AndroidDownloadStore.entryFor(comic.source, comic.id, chapter.id)
                                when {
                                    downloadEntry?.done == true -> Text(
                                        text = "已下载",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    downloadEntry?.downloading == true -> Text(
                                        text = "${(downloadEntry.progress * 100).toInt()}%",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    else -> Text(
                                        text = "下载",
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .pointerInput(chapter.id) {
                                                detectTapGestures {
                                                    AndroidDownloadStore.enqueue(comic, chapter) {
                                                        providers.catalog.chapter(comic.source, chapter.id)
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                                Text(
                                    text = "阅读",
                                    modifier = Modifier.padding(start = 12.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                    }

                    val sectionComments: @Composable () -> Unit = {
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
                                        text = cleanCommentText(comment.content),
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
                                    if (comment.replies.isNotEmpty()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                    RoundedCornerShape(12.dp),
                                                )
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                        ) {
                                            comment.replies.forEach { reply ->
                                                Text(
                                                    text = "${reply.author}：${cleanCommentText(reply.content)}",
                                                    modifier = Modifier.padding(top = 4.dp),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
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
                    }

                    val sectionPlugins: @Composable () -> Unit = {
                    detailContribs.forEach { contribution ->
                        val moduleTitle = contribution.payload["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        Column(modifier = Modifier.padding(top = 16.dp)) {
                            if (moduleTitle.isNotBlank()) {
                                Text(
                                    text = moduleTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            val blockCtx = LocalContext.current
                            PluginContributionBlock(
                                pluginId = contribution.pluginId,
                                slot = contribution.slot,
                                blockId = contribution.id,
                                host = remember(blockCtx) { AndroidPluginHost(blockCtx.applicationContext) },
                            )
                        }
                    }
                    }

                    val detailOrder = LayoutConfig.detailSectionOrder.value
                    val detailHidden = LayoutConfig.detailHiddenSections.value
                    // 兼容旧开关：legacy hide 设置并入 hidden 集
                    val detailHiddenAll = detailHidden +
                        (if (LayoutConfig.detailHideDescription.value) setOf("description") else emptySet()) +
                        (if (LayoutConfig.detailHideComments.value) setOf("comments") else emptySet())
                    detailOrder.forEach { sectionKey ->
                        if (sectionKey !in detailHiddenAll) {
                            when (sectionKey) {
                                "info" -> sectionInfo()
                                "description" -> sectionDescription()
                                "actions" -> sectionActions()
                                "chapters" -> sectionChapters()
                                "comments" -> sectionComments()
                                "plugins" -> sectionPlugins()
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    onSwitchChapter: (ChapterSummary) -> Unit,
) {
    var chapter by remember(chapterSummary.id) { mutableStateOf<ChapterDetail?>(null) }
    var loading by remember(chapterSummary.id) { mutableStateOf(true) }
    var error by remember(chapterSummary.id) { mutableStateOf<String?>(null) }
    var controlsVisible by remember(chapterSummary.id) { mutableStateOf(true) }
    var historySaveJob by remember(chapterSummary.id) { mutableStateOf<Job?>(null) }
    var initialPositionApplied by remember(chapterSummary.id, initialPageIndex) { mutableStateOf(initialPageIndex == 0) }
    val listState = rememberLazyListState()
    val pageModeState = ReaderSettingsState.pageMode.value
    val pagedMode = pageModeState == "ltr" || pageModeState == "rtl"
    val pagerState = rememberPagerState(pageCount = { chapter?.pages?.size ?: 0 })
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val context = LocalContext.current
    var allChapters by remember(comic.source, comic.id) { mutableStateOf<List<ChapterSummary>>(emptyList()) }
    var chapterPickerOpen by remember { mutableStateOf(false) }
    var zoomScale by remember(chapterSummary.id) { mutableStateOf(1f) }
    var zoomOffset by remember(chapterSummary.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    LaunchedEffect(comic.source, comic.id) {
        runCatching { providers.catalog.comic(comic.source, comic.id) }
            .onSuccess { allChapters = it.chapters }
    }

    // 运行时状态上报：插件/AI 可读"当前在读什么"（aura.runtime 真相源）
    val chapterIndex = allChapters.indexOfFirst { it.id == chapterSummary.id }
    fun pushRuntime(page: Int) {
        RuntimeState.updateReader(
            RuntimeState.ReaderSnapshot(
                inReader = true,
                source = comic.source.name,
                comicId = comic.id,
                comicTitle = comic.title,
                chapterId = chapterSummary.id,
                chapterTitle = chapterSummary.title,
                chapterIndex = chapterIndex,
                chapterCount = allChapters.size,
                pageIndex = page,
                pageCount = chapter?.pages?.size ?: 0,
                pageMode = pageModeState,
            )
        )
    }
    LaunchedEffect(chapter?.id, chapterIndex, allChapters.size, pageModeState) {
        pushRuntime(if (pagedMode) pagerState.currentPage else listState.firstVisibleItemIndex)
    }
    LaunchedEffect(pagerState.currentPage, listState.firstVisibleItemIndex) {
        if (chapter != null) {
            pushRuntime(if (pagedMode) pagerState.currentPage else listState.firstVisibleItemIndex)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { RuntimeState.clearReader() }
    }

    LaunchedEffect(chapterSummary.id) {
        loading = true
        error = null
        val downloaded = AndroidDownloadStore.downloadedChapterDetail(comic.source, comic.id, chapterSummary.id)
        if (downloaded != null) {
            chapter = downloaded
            loading = false
            return@LaunchedEffect
        }
        try {
            chapter = providers.catalog.chapter(comic.source, chapterSummary.id)
        } catch (exception: Exception) {
            error = friendlyLoadError(exception, "章节加载失败，请重试")
        } finally {
            loading = false
        }
    }

    LaunchedEffect(chapter?.id, initialPageIndex, pagedMode) {
        if (chapter != null) {
            val target = initialPageIndex.coerceIn(0, chapter?.pages.orEmpty().lastIndex.coerceAtLeast(0))
            if (pagedMode) {
                pagerState.scrollToPage(target)
            } else {
                // 切章后必须显式滚动——LazyListState 跨章复用，
                // initialPageIndex=0 时不动就会停在上一话末尾
                listState.scrollToItem(target)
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
    val currentPage = if (pagedMode) {
        (pagerState.currentPage + 1).coerceIn(1, pages.size.coerceAtLeast(1))
    } else {
        (listState.firstVisibleItemIndex + 1).coerceIn(1, pages.size.coerceAtLeast(1))
    }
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

    LaunchedEffect(currentPage, chapter?.id) {
        if (chapter != null && pages.isNotEmpty()) {
            val prefetchFrom = currentPage.coerceAtLeast(0)
            pages.drop(prefetchFrom).take(3).forEach { page ->
                imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(
                            AuraImageRequest(
                                url = page.imageUrl,
                                photoId = page.photoId,
                                scrambleId = page.scrambleId,
                                removeWatermark = watermarkRemovalEnabled,
                                localPath = AndroidDownloadStore.pageFile(
                                    comic.source,
                                    comic.id,
                                    chapterSummary.id,
                                    page.index,
                                )?.absolutePath,
                            ),
                        )
                        .build(),
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(readerBackground)
            .pointerInput(chapterSummary.id, pages.size) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                    },
                    onDoubleTap = { tap ->
                        if (zoomScale > 1f) {
                            zoomScale = 1f
                            zoomOffset = androidx.compose.ui.geometry.Offset.Zero
                        } else {
                            zoomScale = 2.5f
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            zoomOffset = androidx.compose.ui.geometry.Offset(
                                (centerX - tap.x) * (zoomScale - 1f),
                                (centerY - tap.y) * (zoomScale - 1f),
                            )
                        }
                    },
                )
            }
            .pointerInput(chapterSummary.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val next = (zoomScale * zoom).coerceIn(1f, 5f)
                    zoomScale = next
                    zoomOffset = if (next > 1f) {
                        val maxX = size.width * (next - 1f) / 2f
                        val maxY = size.height * (next - 1f) / 2f
                        androidx.compose.ui.geometry.Offset(
                            (zoomOffset.x + pan.x).coerceIn(-maxX, maxX),
                            (zoomOffset.y + pan.y).coerceIn(-maxY, maxY),
                        )
                    } else {
                        androidx.compose.ui.geometry.Offset.Zero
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
            else -> {
                val zoomModifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (zoomScale > 1f) {
                            Modifier.graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = zoomOffset.x
                                translationY = zoomOffset.y
                            }
                        } else {
                            Modifier
                        },
                    )
                if (pagedMode) {
                    // 翻页模式：ltr 从左到右（正向滑动），rtl 反转页面顺序实现从右到左
                    val ordered = if (pageModeState == "rtl") pages.asReversed() else pages
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = zoomScale <= 1f,
                        modifier = zoomModifier,
                        key = { position -> "${ordered[position].photoId.orEmpty()}:${ordered[position].index}:$position" },
                    ) { position ->
                        val page = ordered[position]
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ReaderPageImage(
                                imageLoader = imageLoader,
                                url = page.imageUrl,
                                photoId = page.photoId,
                                scrambleId = page.scrambleId,
                                removeWatermark = watermarkRemovalEnabled,
                                localPath = AndroidDownloadStore.pageFile(
                                    comic.source,
                                    comic.id,
                                    chapterSummary.id,
                                    page.index,
                                )?.absolutePath,
                            )
                        }
                    }
                } else LazyColumn(
                    state = listState,
                    userScrollEnabled = zoomScale <= 1f,
                    modifier = zoomModifier,
                ) {
                    items(
                        count = pages.size,
                        key = { position -> "${pages[position].photoId.orEmpty()}:${pages[position].index}:$position" },
                    ) { position ->
                        val page = pages[position]
                        ReaderPageImage(
                            imageLoader = imageLoader,
                            url = page.imageUrl,
                            photoId = page.photoId,
                            scrambleId = page.scrambleId,
                            removeWatermark = watermarkRemovalEnabled,
                            localPath = AndroidDownloadStore.pageFile(
                                comic.source,
                                comic.id,
                                chapterSummary.id,
                                page.index,
                            )?.absolutePath,
                        )
                    }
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
                    if (pages.isNotEmpty()) {
                        Text(
                            text = "$currentPage / ${pages.size}",
                            color = Color(0xB3FFF3EA),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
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
                val currentIndex = allChapters.indexOfFirst { it.id == chapterSummary.id }
                val previousChapter = allChapters.getOrNull(currentIndex - 1)
                val nextChapter = allChapters.getOrNull(currentIndex + 1)
                // 贡献点插槽：脚本插件的阅读器动作
                val readerContribTick = rememberContributionTick(ContributionSlots.READER_ACTIONS)
                val readerContribs = remember(readerContribTick) {
                    AuraKernel.contributions.contributions(ContributionSlots.READER_ACTIONS)
                }
                // ---- 阅读器 toolbar 区块注册表渲染：AI 可排序/显隐 ----
                val readerPluginActions: @Composable () -> Unit = {
                if (readerContribs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val readerHost = remember { AndroidPluginHost(context.applicationContext) }
                        val readerScope = rememberCoroutineScope()
                        readerContribs.forEach { contribution ->
                            val actionTitle = contribution.payload["title"]?.jsonPrimitive?.contentOrNull
                                .orEmpty().ifBlank { contribution.id }
                            Surface(
                                onClick = {
                                    readerScope.launch {
                                        val loaded = withContext(Dispatchers.Default) {
                                            readerHost.loadScriptPlugin(contribution.pluginId)
                                        } ?: return@launch
                                        val payload = org.json.JSONObject()
                                            .put("comicId", comic.id)
                                            .put("comicTitle", comic.title)
                                            .put("chapterId", chapterSummary.id)
                                            .put("source", comic.source.name)
                                            .toString()
                                        val actionBridge = ScriptPluginHostBridge(
                                            appContext = context.applicationContext,
                                            pluginId = contribution.pluginId,
                                            permissions = loaded.manifest.permissions,
                                            sink = { line -> readerHost.appendScriptLog(contribution.pluginId, line) },
                                        )
                                        val invokeResult = withContext(Dispatchers.Default) {
                                            AuraScriptRuntime.invoke(
                                                loaded.script,
                                                actionBridge,
                                                contribution.id,
                                                payload,
                                            )
                                        }
                                        if (invokeResult is AuraScriptRuntime.InvokeResult.Error) {
                                            readerHost.appendScriptLog(contribution.pluginId, "动作失败：${invokeResult.message}")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x33FFF4EA),
                            ) {
                                Text(
                                    text = actionTitle,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    color = Color(0xFFFFF3EA),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
                }

                val readerChapterNav: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = { previousChapter?.let(onSwitchChapter) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = if (previousChapter != null) Color(0x33FFF4EA) else Color(0x14FFF4EA),
                    ) {
                        Text(
                            text = "上一话",
                            modifier = Modifier.padding(vertical = 11.dp),
                            color = if (previousChapter != null) Color(0xFFFFF3EA) else Color(0x66FFF3EA),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Surface(
                        onClick = { chapterPickerOpen = true },
                        modifier = Modifier
                            .weight(1.4f)
                            .padding(horizontal = 10.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x59FFF4EA),
                    ) {
                        Text(
                            text = run {
                                val summaryTitle = chapterSummary.title
                                val detailTitle = chapter?.title.orEmpty()
                                when {
                                    summaryTitle.isNotBlank() && summaryTitle != comic.title -> summaryTitle
                                    detailTitle.isNotBlank() && detailTitle != comic.title -> detailTitle
                                    else -> "第 ${chapterSummary.index + 1} 话"
                                }
                            },
                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
                            color = Color(0xFFFFF3EA),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Surface(
                        onClick = { nextChapter?.let(onSwitchChapter) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = if (nextChapter != null) Color(0x33FFF4EA) else Color(0x14FFF4EA),
                    ) {
                        Text(
                            text = "下一话",
                            modifier = Modifier.padding(vertical = 11.dp),
                            color = if (nextChapter != null) Color(0xFFFFF3EA) else Color(0x66FFF3EA),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                }

                val readerOrder = LayoutConfig.readerSectionOrder.value
                val readerHidden = LayoutConfig.readerHiddenSections.value
                readerOrder.forEach { sectionKey ->
                    if (sectionKey !in readerHidden) {
                        when (sectionKey) {
                            "pluginActions" -> readerPluginActions()
                            "chapterNav" -> readerChapterNav()
                        }
                    }
                }
                }
            }
        }
        if (chapterPickerOpen) {
            ModalBottomSheet(onDismissRequest = { chapterPickerOpen = false }) {
                Text(
                    text = "选择章节",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                LazyColumn(modifier = Modifier.padding(bottom = 28.dp)) {
                    items(allChapters.size, key = { position -> allChapters[position].id }) { position ->
                        val item = allChapters[position]
                        val isCurrent = item.id == chapterSummary.id
                        Surface(
                            onClick = {
                                chapterPickerOpen = false
                                if (!isCurrent) onSwitchChapter(item)
                            },
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        ) {
                            Text(
                                text = item.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 13.dp),
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isCurrent) FontWeight.Bold else null,
                            )
                        }
                    }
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
    localPath: String? = null,
) {
    val placeholderRatio = ReaderImageMetrics.widthHeightRatio(url) ?: 0.72f
    SubcomposeAsyncImage(
        model = AuraImageRequest(
            url = url,
            photoId = photoId,
            scrambleId = scrambleId,
            removeWatermark = removeWatermark,
            localPath = localPath,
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
