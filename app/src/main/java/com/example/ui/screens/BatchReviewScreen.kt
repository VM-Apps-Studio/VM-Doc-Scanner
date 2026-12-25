package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EditParameters
import com.example.data.model.FilterType
import com.example.i18n.I18n
import com.example.ui.components.*
import com.example.processing.ImageProcessor
import com.example.ui.Screen
import com.example.ui.viewmodel.BatchCaptureItem
import com.example.ui.viewmodel.ScannerViewModel
import kotlinx.coroutines.launch

/**
 * Filter screen for a freshly scanned batch (OKEN style): the cropped + filtered page large in a pager,
 * a strip of filter thumbnails, "apply to all pages", and Retake / Add / Rotate / Crop / Delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchReviewScreen(
    viewModel: ScannerViewModel,
    modifier: Modifier = Modifier
) {
    BackHandler { viewModel.navigateBack() }

    val lang by viewModel.language.collectAsState()
    val batchItems by viewModel.batchItems.collectAsState()
    val appendTarget by viewModel.appendTargetDocId.collectAsState()
    val docs by viewModel.allDocuments.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var docName by remember { mutableStateOf(I18n.defaultScanName(System.currentTimeMillis())) }
    var applyToAll by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var askEdges by remember { mutableStateOf(false) }
    fun doSave() {
        if (isSaving) return
        isSaving = true
        viewModel.finishBatch(docName) { docId ->
            isSaving = false
            viewModel.showDocumentAfterSave(docId)
        }
    }

    val pagerState = rememberPagerState(pageCount = { batchItems.size })
    // zoom of each page; the pager swipes only while the page is not zoomed in
    val zoomOf = remember { mutableStateMapOf<String, Float>() }
    val currentItem = batchItems.getOrNull(pagerState.currentPage)

    // Cache of cropped (warped) previews per page + corners, so changing a filter is quick
    val warpCache = remember { mutableStateMapOf<String, Bitmap>() }
    fun warpKey(item: BatchCaptureItem) = item.id + "|" + item.corners.hashCode() + "|" + item.previewBitmap.hashCode()

    suspend fun warped(item: BatchCaptureItem): Bitmap {
        val k = warpKey(item)
        warpCache[k]?.let { return it }
        val w = ImageProcessor.warpPerspective(item.previewBitmap, item.corners, maxEdge = 2600)
        warpCache[k] = w
        return w
    }

    // Thumbnails of every filter for the current page
    val filters = listOf(
        FilterType.REMOVE_SHADOW to "filter_remove_shadow",
        FilterType.ORIGINAL to "filter_original",
        FilterType.LIGHTEN to "filter_lighten",
        FilterType.MAGIC_COLOR to "filter_magic_color",
        FilterType.GRAYSCALE to "filter_grayscale",
        FilterType.DOCUMENT_BW to "filter_doc_bw",
        FilterType.BW2 to "filter_bw2"
    )
    val filterThumbs = remember { mutableStateMapOf<FilterType, Bitmap>() }
    LaunchedEffect(currentItem?.let { warpKey(it) }) {
        filterThumbs.clear()
        val item = currentItem ?: return@LaunchedEffect
        val small = ImageProcessor.downscale(warped(item), 200)
        for ((f, _) in filters) {
            filterThumbs[f] = ImageProcessor.applyFiltersAndEdits(small, f, EditParameters())
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF1E1E1E),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateBack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = I18n.get("back", lang), tint = Color.White)
                    }
                },
                title = {
                    if (appendTarget != null) {
                        Text(
                            docs.find { it.id == appendTarget }?.name ?: "",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White
                        )
                    } else {
                        BasicTextField(
                            value = docName,
                            onValueChange = { docName = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("batch_doc_name_input")
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            if (isSaving) return@Button
                            // pages whose edges were not found: ask once before saving
                            if (batchItems.any { !it.autoCropSuccess }) askEdges = true else doSave()
                        },
                        enabled = batchItems.isNotEmpty() && !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F9D58)),
                        modifier = Modifier.padding(end = 8.dp).testTag("finish_batch_btn")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text(I18n.get("done", lang))
                        }
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding()) {
                // Apply to all pages
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { applyToAll = !applyToAll }
                        .height(34.dp)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(I18n.get("apply_all_pages", lang), color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(8.dp))
                    BorderlessSwitch(checked = applyToAll, onCheckedChange = { applyToAll = it })
                }
                // Filter strip with real previews
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filters.forEach { (f, key) ->
                        val selected = currentItem?.filter == f
                        Box(
                            modifier = Modifier
                                .size(width = 60.dp, height = 54.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .border(if (selected) 3.dp else 0.dp, if (selected) Color(0xFF0F9D58) else Color.Transparent, RoundedCornerShape(4.dp))
                                .background(Color.DarkGray)
                                .clickable {
                                    val item = currentItem ?: return@clickable
                                    if (applyToAll) viewModel.setFilterForAllBatchItems(f)
                                    else viewModel.setFilterForBatchItem(item.id, f)
                                }
                        ) {
                            filterThumbs[f]?.let {
                                Image(
                                    bitmap = it.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                I18n.get(key, lang),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(if (selected) Color(0xFF0F9D58) else Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 2.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    BatchAction(Icons.Default.Replay, I18n.get("retake", lang)) {
                        currentItem?.let { viewModel.removeBatchItem(it.id) }
                        viewModel.navigateBack()
                    }
                    BatchAction(Icons.Default.AddAPhoto, I18n.get("add", lang)) {
                        viewModel.navigateBack()
                    }
                    BatchAction(Icons.Default.RotateLeft, I18n.get("rotate_left", lang)) {
                        currentItem?.let { viewModel.rotateBatchItemLeft(it) }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                            .clickable { currentItem?.let { viewModel.editBatchItemCorners(it) } }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.Crop,
                            contentDescription = I18n.get("crop", lang),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            I18n.get("crop", lang),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    BatchAction(Icons.Default.Delete, I18n.get("delete", lang)) {
                        currentItem?.let { viewModel.removeBatchItem(it.id) }
                    }
                }
            }
        }
    ) { padding ->
        if (batchItems.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(I18n.get("no_scans_yet", lang), color = Color.LightGray)
            }
            return@Scaffold
        }
        if (askEdges) {
            AlertDialog(
                onDismissRequest = { askEdges = false },
                title = { Text(I18n.get("edges_check_title", lang)) },
                text = { Text(I18n.get("edges_check_msg", lang)) },
                confirmButton = {
                    TextButton(onClick = {
                        askEdges = false
                        val idx = batchItems.indexOfFirst { !it.autoCropSuccess }
                        if (idx >= 0) coroutineScope.launch { pagerState.animateScrollToPage(idx) }
                    }) { Text(I18n.get("check_first", lang)) }
                },
                dismissButton = {
                    TextButton(onClick = { askEdges = false; doSave() }) { Text(I18n.get("save_anyway", lang)) }
                }
            )
        }
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 24.dp),
                userScrollEnabled = (currentItem?.let { zoomOf[it.id] } ?: 1f) <= 1.01f,
                pageSpacing = 12.dp,
                key = { idx -> batchItems.getOrNull(idx)?.id ?: idx }
            ) { idx ->
                val item = batchItems.getOrNull(idx) ?: return@HorizontalPager
                var shown by remember { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(warpKey(item), item.filter) {
                    val w = warped(item)
                    shown = ImageProcessor.applyFiltersAndEdits(w, item.filter, EditParameters())
                }
                // X-ray style scan: a light sweeps from top to bottom; above it the page is already straight
                val scan = remember(item.id) { Animatable(if (item.id in XrayRevealed.ids) 1f else 0f) }
                LaunchedEffect(item.id, shown != null) {
                    if (shown != null && scan.value < 1f) {
                        scan.animateTo(1f, tween(durationMillis = 1500, easing = LinearEasing))
                        XrayRevealed.ids.add(item.id)
                    }
                }
                Box(Modifier.fillMaxSize().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    val b = shown
                    if (b != null && scan.value >= 1f) {
                        // Fit = whole page visible, original proportions, margins where needed (never stretched).
                        // Pinch or double-tap to zoom, drag to move while zoomed.
                        var scale by remember(item.id) { mutableFloatStateOf(1f) }
                        var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
                        var boxSize by remember { mutableStateOf(IntSize.Zero) }
                        fun clampOffset(o: Offset, sc: Float): Offset {
                            if (boxSize.width == 0 || boxSize.height == 0) return Offset.Zero
                            val fit = minOf(boxSize.width.toFloat() / b.width, boxSize.height.toFloat() / b.height)
                            val maxX = ((b.width * fit * sc - boxSize.width) / 2f).coerceAtLeast(0f)
                            val maxY = ((b.height * fit * sc - boxSize.height) / 2f).coerceAtLeast(0f)
                            return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
                        }
                        Image(
                            bitmap = remember(b) { b.asImageBitmap() },
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { boxSize = it }
                                .clipToBounds()
                                .pointerInput(item.id) {
                                    detectTapGestures(onDoubleTap = { tap ->
                                        if (scale > 1.05f) { scale = 1f; offset = Offset.Zero }
                                        else {
                                            val ns = 2.5f
                                            val c = Offset(size.width / 2f, size.height / 2f)
                                            offset = clampOffset((c - tap) * (ns - 1f), ns)
                                            scale = ns
                                        }
                                        zoomOf[item.id] = scale
                                    })
                                }
                                .pointerInput(item.id) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            val multi = event.changes.count { it.pressed } > 1
                                            if (multi || scale > 1.01f) {
                                                val ns = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                                                offset = clampOffset(offset + event.calculatePan(), ns)
                                                scale = ns
                                                zoomOf[item.id] = ns
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                                .graphicsLayer {
                                    scaleX = scale; scaleY = scale
                                    translationX = offset.x; translationY = offset.y
                                }
                        )
                    } else if (b != null) {
                        val photo = remember(item.previewBitmap) { item.previewBitmap.asImageBitmap() }
                        val page = remember(b) { b.asImageBitmap() }
                        Canvas(Modifier.fillMaxSize()) {
                            fun fitRect(iw: Int, ih: Int): FloatArray {
                                val sc = minOf(size.width / iw, size.height / ih)
                                val dw = iw * sc; val dh = ih * sc
                                return floatArrayOf((size.width - dw) / 2f, (size.height - dh) / 2f, dw, dh)
                            }
                            val ro = fitRect(photo.width, photo.height)
                            val rp = fitRect(page.width, page.height)
                            val lineY = size.height * scan.value
                            // below the light: the photo as taken, with the found outline
                            clipRect(top = lineY) {
                                drawImage(photo, dstOffset = IntOffset(ro[0].toInt(), ro[1].toInt()), dstSize = IntSize(ro[2].toInt(), ro[3].toInt()))
                                val c = item.corners
                                val path = Path().apply {
                                    moveTo(ro[0] + c.tlX * ro[2], ro[1] + c.tlY * ro[3])
                                    lineTo(ro[0] + c.trX * ro[2], ro[1] + c.trY * ro[3])
                                    lineTo(ro[0] + c.brX * ro[2], ro[1] + c.brY * ro[3])
                                    lineTo(ro[0] + c.blX * ro[2], ro[1] + c.blY * ro[3])
                                    close()
                                }
                                drawPath(path, Color(0xFF22D3EE), style = Stroke(width = 2.dp.toPx()))
                            }
                            // above the light: the straightened page
                            clipRect(bottom = lineY) {
                                drawImage(page, dstOffset = IntOffset(rp[0].toInt(), rp[1].toInt()), dstSize = IntSize(rp[2].toInt(), rp[3].toInt()))
                            }
                            // the scan light with a soft glow trail
                            val glow = 60.dp.toPx()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0x5522D3EE), Color(0xCC22D3EE)),
                                    startY = lineY - glow, endY = lineY
                                ),
                                topLeft = Offset(0f, lineY - glow),
                                size = Size(size.width, glow)
                            )
                            drawLine(Color.White, Offset(0f, lineY), Offset(size.width, lineY), strokeWidth = 3.dp.toPx())
                        }
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                    // edges were not found for this page: red badge, tap opens the corner editor
                    if (!item.autoCropSuccess) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFD32F2F))
                                .clickable { viewModel.editBatchItemCorners(item) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(I18n.get("check_edges", lang), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            // 1/2 pager control
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { coroutineScope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                    enabled = pagerState.currentPage > 0,
                    modifier = Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) { Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = Color.White) }
                Text(
                    "${pagerState.currentPage + 1}/${batchItems.size}",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                IconButton(
                    onClick = { coroutineScope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(batchItems.size - 1)) } },
                    enabled = pagerState.currentPage < batchItems.size - 1,
                    modifier = Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) { Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.White) }
            }
        }
    }
}

/** Pages that already played the X-ray scan (so it plays once per page). */
private object XrayRevealed { val ids = mutableSetOf<String>() }

@Composable
private fun BatchAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}
