package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.i18n.I18n
import com.example.ui.Screen
import com.example.ui.viewmodel.ScannerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Opens a saved page large: swipe between pages, pinch or double-tap to zoom, drag to pan.
 * The page always keeps its real proportions (fit with margins, never stretched).
 * "Edit" opens the filter / edit screen for the page shown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageViewerScreen(viewModel: ScannerViewModel, modifier: Modifier = Modifier) {
    BackHandler { viewModel.navigateBack() }
    val lang by viewModel.language.collectAsState()
    val pages by viewModel.activeDocumentPages.collectAsState()
    val start by viewModel.viewerStartIndex.collectAsState()

    val pagerState = rememberPagerState(initialPage = start.coerceIn(0, (pages.size - 1).coerceAtLeast(0)), pageCount = { pages.size })
    // zoom of each page (the pager only swipes when the page is not zoomed in)
    val zoomOf = remember { mutableStateMapOf<Int, Float>() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF111111),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateBack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = I18n.get("back", lang), tint = Color.White)
                    }
                },
                title = { Text(if (pages.isEmpty()) "" else "${pagerState.currentPage + 1} / ${pages.size}") },
                actions = {
                    TextButton(
                        onClick = {
                            val p = pages.getOrNull(pagerState.currentPage) ?: return@TextButton
                            viewModel.openReCropForPage(p)
                        }
                    ) {
                        Icon(Icons.Default.Crop, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(" " + I18n.get("crop", lang), color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(
                        onClick = {
                            val p = pages.getOrNull(pagerState.currentPage) ?: return@TextButton
                            viewModel.activeEditingPage.value = p
                            viewModel.navigateTo(Screen.PageEditor)
                        },
                        modifier = Modifier.testTag("viewer_edit_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White)
                        Text(" " + I18n.get("edit", lang), color = Color.White)
                    }
                }
            )
        }
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().padding(padding),
            userScrollEnabled = (zoomOf[pagerState.currentPage] ?: 1f) <= 1.01f,
            key = { idx -> pages.getOrNull(idx)?.id ?: idx }
        ) { idx ->
            val page = pages.getOrNull(idx) ?: return@HorizontalPager
            var bmp by remember(page.id, page.originalImagePath) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(page.id, page.originalImagePath) {
                bmp = withContext(Dispatchers.IO) { decodeForViewer(page.originalImagePath.ifBlank { page.thumbnailImagePath }, 3200) }
            }
            var scale by remember(page.id) { mutableFloatStateOf(1f) }
            var offset by remember(page.id) { mutableStateOf(Offset.Zero) }
            var boxSize by remember { mutableStateOf(IntSize.Zero) }

            fun clampOffset(o: Offset, s: Float): Offset {
                val b = bmp ?: return Offset.Zero
                if (boxSize.width == 0 || boxSize.height == 0) return Offset.Zero
                val fit = minOf(boxSize.width.toFloat() / b.width, boxSize.height.toFloat() / b.height)
                val maxX = ((b.width * fit * s - boxSize.width) / 2f).coerceAtLeast(0f)
                val maxY = ((b.height * fit * s - boxSize.height) / 2f).coerceAtLeast(0f)
                return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { boxSize = it }
                    .pointerInput(page.id) {
                        detectTapGestures(onDoubleTap = { tap ->
                            if (scale > 1.05f) {
                                scale = 1f; offset = Offset.Zero
                            } else {
                                val ns = 2.5f
                                // zoom towards the tapped point
                                val c = Offset(size.width / 2f, size.height / 2f)
                                offset = clampOffset((c - tap) * (ns - 1f), ns)
                                scale = ns
                            }
                            zoomOf[idx] = scale
                        })
                    }
                    .pointerInput(page.id) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val multi = event.changes.count { it.pressed } > 1
                                if (multi || scale > 1.01f) {
                                    val z = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val ns = (scale * z).coerceIn(1f, 6f)
                                    offset = clampOffset(offset + pan, ns)
                                    scale = ns
                                    zoomOf[idx] = ns
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val b = bmp
                if (b == null) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Image(
                        bitmap = remember(b) { b.asImageBitmap() },
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .graphicsLayer {
                                scaleX = scale; scaleY = scale
                                translationX = offset.x; translationY = offset.y
                            }
                    )
                }
            }
        }
    }
}

/** Decodes a page picture with its real proportions, reduced only if bigger than [maxEdge]. */
private fun decodeForViewer(path: String, maxEdge: Int): Bitmap? {
    if (path.isBlank() || !File(path).exists()) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxEdge) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}
