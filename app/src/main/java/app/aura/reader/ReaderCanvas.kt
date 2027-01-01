package app.aura.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import app.aura.image.AuraImageRequest
import app.aura.image.ReaderImageMetrics
import coil.ImageLoader
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import kotlinx.coroutines.flow.distinctUntilChanged

data class ReaderDocument(
    val key: String,
    val pages: List<AuraImageRequest>,
    val initialPage: Int,
    val mode: String,
    val prefetch: Int = 3,
)

/** A jump request; [nonce] makes repeated jumps to the same page distinct. */
data class ReaderJump(val page: Int, val nonce: Int)

/**
 * The reading surface only: pages, zoom and position. Toolbars, chapter lists and
 * history live in the replaceable UI and talk to this through callbacks.
 */
@Composable
fun ReaderCanvas(
    document: ReaderDocument,
    jump: ReaderJump?,
    imageLoader: ImageLoader,
    onTap: (x: Float, y: Float) -> Unit,
    onPage: (Int) -> Unit,
    background: Color = ReaderBackground,
) {
    val paged = document.mode == "ltr" || document.mode == "rtl"
    val pages = document.pages
    val start = document.initialPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val listState = remember(document.key) { androidx.compose.foundation.lazy.LazyListState(start) }
    val pagerState = androidx.compose.runtime.key(document.key) {
        rememberPagerState(initialPage = start) { pages.size }
    }
    val context = LocalContext.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnPage by rememberUpdatedState(onPage)

    var scale by remember(document.key) { mutableFloatStateOf(1f) }
    var offset by remember(document.key) { mutableStateOf(Offset.Zero) }

    fun clamp(value: Offset, size: IntSize, zoom: Float): Offset {
        val maxX = size.width * (zoom - 1f) / 2f
        val maxY = size.height * (zoom - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    // Switching mode keeps the page the reader is on.
    var position by remember(document.key) { mutableIntStateOf(start) }
    LaunchedEffect(document.key, paged) {
        if (paged) pagerState.scrollToPage(position) else listState.scrollToItem(position)
        snapshotFlow { if (paged) pagerState.currentPage else listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { page ->
                position = page
                currentOnPage(page)
                pages.drop(page + 1).take(document.prefetch).forEach { request ->
                    imageLoader.enqueue(ImageRequest.Builder(context).data(request).build())
                }
            }
    }
    LaunchedEffect(jump) {
        val target = jump?.page?.coerceIn(0, (pages.size - 1).coerceAtLeast(0)) ?: return@LaunchedEffect
        scale = 1f
        offset = Offset.Zero
        if (paged) pagerState.animateScrollToPage(target) else listState.scrollToItem(target)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .pointerInput(document.key) {
                detectTapGestures(
                    onTap = { currentOnTap(it.x / size.width, it.y / size.height) },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = DOUBLE_TAP_SCALE
                            offset = clamp(
                                Offset(size.width / 2f - tap.x, size.height / 2f - tap.y) * (DOUBLE_TAP_SCALE - 1f),
                                size,
                                DOUBLE_TAP_SCALE,
                            )
                        }
                    },
                )
            }
            .pointerInput(document.key) {
                // One finger at 1x belongs to the list; only pinches and pans while zoomed are consumed.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1f) {
                            val next = (scale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                            val centroid = event.calculateCentroid()
                            val moved = if (centroid == Offset.Unspecified) {
                                offset
                            } else {
                                val anchor = Offset(centroid.x - size.width / 2f, centroid.y - size.height / 2f)
                                anchor - (anchor - offset) * (next / scale) + event.calculatePan()
                            }
                            scale = next
                            offset = clamp(moved, size, next)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val zoom = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
        if (paged) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = scale <= 1f,
                reverseLayout = document.mode == "rtl",
                modifier = zoom,
                key = { it },
            ) { index ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ReaderPage(pages[index], imageLoader, ContentScale.Fit)
                }
            }
        } else {
            LazyColumn(state = listState, userScrollEnabled = scale <= 1f, modifier = zoom) {
                items(count = pages.size, key = { it }) { index ->
                    ReaderPage(pages[index], imageLoader, ContentScale.FillWidth)
                }
            }
        }
    }
}

@Composable
private fun ReaderPage(request: AuraImageRequest, imageLoader: ImageLoader, scale: ContentScale) {
    var attempt by remember(request) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val model = remember(request, attempt) {
        ImageRequest.Builder(context).data(request).setParameter("attempt", attempt, null).build()
    }
    SubcomposeAsyncImage(
        model = model,
        imageLoader = imageLoader,
        contentDescription = null,
        modifier = if (scale == ContentScale.Fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        contentScale = scale,
    ) {
        val state = painter.state
        when (state) {
            is AsyncImagePainter.State.Success -> SubcomposeAsyncImageContent()
            else -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ReaderImageMetrics.widthHeightRatio(request.url) ?: DEFAULT_RATIO)
                    .background(PagePlaceholder),
                contentAlignment = Alignment.Center,
            ) {
                if (state is AsyncImagePainter.State.Error) {
                    TextButton(onClick = { attempt++ }) {
                        Text("这一页加载失败，点此重试", color = PageMuted)
                    }
                } else {
                    CircularProgressIndicator(color = PageAccent)
                }
            }
        }
    }
}

private const val DOUBLE_TAP_SCALE = 2.5f
private const val MAX_SCALE = 5f
private const val DEFAULT_RATIO = 0.72f
private val ReaderBackground = Color(0xFF151110)
private val PagePlaceholder = Color(0xFF241C19)
private val PageMuted = Color(0xFFBFAEA5)
private val PageAccent = Color(0xFFD8B79B)
