package com.homecookbook.app.ui.pdf

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homecookbook.app.data.RecipeSharer
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.ReadableWidth
import com.homecookbook.app.ui.detail.DetailViewModel
import com.homecookbook.app.ui.theme.extra

@Composable
fun PdfPreviewRoute(recipeId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "pdf-$recipeId") { PdfPreviewViewModel(recipeId, it.recipes, it.sharer, it.pdfOpener) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.failed) {
        if (!state.failed) return@LaunchedEffect
        Toast.makeText(context, DetailViewModel.SHARE_FAILED, Toast.LENGTH_SHORT).show()
        onBack()
    }
    LaunchedEffect(state.shareUri) {
        val uri = state.shareUri ?: return@LaunchedEffect
        context.startActivity(RecipeSharer.chooser(uri, state.title.ifEmpty { "Recipe" }))
        vm.shareHandled()
    }
    PdfPreviewScreen(state = state, page = vm::page, onBack = onBack, onShare = vm::share)
}

/** The recipe's PDF, page under page on a grey backdrop, with pinch / double-tap zoom and Share at the bottom. */
@Composable
fun PdfPreviewScreen(
    state: PdfPreviewUiState,
    page: suspend (index: Int, widthPx: Int) -> Bitmap?,
    onBack: () -> Unit,
    onShare: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            TopBar(state, onBack)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.extra.hairlineSoft),
            ) {
                if (state.making) {
                    CircularProgressIndicator(
                        Modifier.align(Alignment.Center).semantics { contentDescription = "Making the PDF" },
                    )
                } else {
                    ZoomablePages(state.aspects, page)
                }
            }
            HorizontalDivider(color = MaterialTheme.extra.hairline)
            Button(
                onClick = onShare,
                enabled = !state.making && !state.failed,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .wrapContentWidth()
                    .widthIn(max = ReadableWidth)
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                CookIcon(CookIcons.Share, null, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text("Share", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun TopBar(state: PdfPreviewUiState, onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
    ) {
        IconButton(onClick = onBack) { CookIcon(CookIcons.Back, "Back", size = 24.dp) }
        Text(
            state.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp, end = 12.dp),
        )
        if (!state.making && state.aspects.isNotEmpty()) {
            val count = state.aspects.size
            Text(
                if (count == 1) "1 page" else "$count pages",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extra.muted,
            )
        }
    }
}

/**
 * The pages in a list that scrolls with one finger. Two fingers pinch-zoom and drag; once zoomed in, one finger
 * also slides the pages sideways, and scrolling past either end of the list moves the zoomed view on to the top
 * of the first page or the bottom of the last. Double tap zooms in at that spot, or back out. Touches are read
 * in the Initial pass, before the list sees them, so a pinch never scrolls the list.
 */
@Composable
private fun ZoomablePages(aspects: List<Float>, page: suspend (index: Int, widthPx: Int) -> Bitmap?) {
    var zoom by remember { mutableStateOf(PageZoom()) }
    var viewSize by remember { mutableStateOf(Size.Zero) }
    // The list scrolls inside the zoomed layer, so its deltas are in unzoomed pixels: × scale on the screen.
    val scrollPastEnds = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y == 0f || zoom.scale <= 1f) return Offset.Zero
                val before = zoom.offset.y
                zoom = zoom.panned(Offset(0f, available.y * zoom.scale), viewSize)
                return Offset(0f, (zoom.offset.y - before) / zoom.scale)
            }
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { viewSize = it.toSize() }
            .nestedScroll(scrollPastEnds)
            .pointerInput(Unit) {
                // When the last single tap lifted; a second tap soon after is a double tap. 0 = none pending.
                var lastTapUp = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var isTap = true
                    var lift = down
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val fingers = event.changes.count { it.pressed }
                        if (fingers >= 2) {
                            isTap = false
                            zoom = zoom.zoomed(event.calculateZoom(), event.calculateCentroid(), event.calculatePan(), viewSize)
                            event.changes.forEach { it.consume() }
                        } else if (fingers == 1 && zoom.scale > 1f) {
                            val pan = event.calculatePan()
                            if (pan.x != 0f) zoom = zoom.panned(Offset(pan.x, 0f), viewSize)
                        }
                        event.changes.firstOrNull { it.id == down.id }?.let { change ->
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) isTap = false
                            lift = change
                        }
                    } while (event.changes.any { it.pressed })
                    // Only a touch that stayed put counts as a tap, so quick sideways drags never toggle the zoom.
                    val tapped = isTap && lift.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                    lastTapUp = when {
                        !tapped -> 0L
                        lastTapUp != 0L && down.uptimeMillis - lastTapUp <= viewConfiguration.doubleTapTimeoutMillis -> {
                            zoom = zoom.toggled(down.position, viewSize)
                            0L
                        }
                        else -> lift.uptimeMillis
                    }
                }
            },
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.offset.x
                    translationY = zoom.offset.y
                },
        ) {
            items(aspects.size) { index -> Page(index, aspects.size, aspects[index], page) }
        }
    }
}

/** One white page; drawn when it scrolls into view, a little sharper than the screen so zooming in stays readable. */
@Composable
private fun Page(index: Int, count: Int, aspect: Float, page: suspend (index: Int, widthPx: Int) -> Bitmap?) {
    BoxWithConstraints(
        Modifier
            .widthIn(max = ReadableWidth)
            .fillMaxWidth()
            .aspectRatio(1f / aspect)
            .shadow(2.dp)
            .background(Color.White)
            .semantics { contentDescription = "Page ${index + 1} of $count" },
    ) {
        val renderWidth = (constraints.maxWidth * RENDER_SCALE).toInt().coerceIn(1, MAX_RENDER_WIDTH)
        val bitmap by produceState<Bitmap?>(null, index, renderWidth) { value = page(index, renderWidth) }
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
    }
}

private const val RENDER_SCALE = 1.5f
private const val MAX_RENDER_WIDTH = 2000
