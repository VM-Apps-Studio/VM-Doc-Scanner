package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.view.WindowManager
import androidx.camera.core.AspectRatio
import androidx.camera.core.ImageAnalysis
import com.example.data.model.CornerPoints
import com.example.processing.DocumentDetector
import com.example.processing.ImageProcessor
import java.util.concurrent.Executors
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat

/**
 * CameraPreview component using CameraX to display a real-time viewfinder in the UI.
 * Provides an optical document alignment viewfinder overlay, corner brackets, animated scan line,
 * tap-to-focus, pinch-to-zoom, and lifecycle-safe camera binding.
 */
@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    isFlashOn: Boolean = false,
    guideText: String = "",
    foundText: String = "",
    autoCapture: Boolean = true,
    captureBusy: Boolean = false,
    onCapture: () -> Unit = {},
    onLiveQuad: (CornerPoints?) -> Unit = {},
    onCameraBound: (ImageCapture, CameraControl) -> Unit = { _, _ -> }
) {
    val onCaptureState = rememberUpdatedState(onCapture)
    val autoState = rememberUpdatedState(autoCapture)
    val busyState = rememberUpdatedState(captureBusy)
    val onLiveQuadState = rememberUpdatedState(onLiveQuad)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Check runtime camera permission
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Camera Permission Required",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Camera access is needed to scan documents.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF94A3B8)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.testTag("request_camera_perm_btn")
                ) {
                    Text("Grant Permission")
                }
            }
        }
        return
    }

    var cameraControlRef by remember { mutableStateOf<CameraControl?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var tapFocusPoint by remember { mutableStateOf<Offset?>(null) }
    var currentZoomRatio by remember { mutableFloatStateOf(1f) }

    // Live document outline found by the analyser (normalised to the camera frame)
    var liveQuad by remember { mutableStateOf<LiveQuad?>(null) }
    // Auto capture: 0..1 progress while the page is held steady
    var steadyProgress by remember { mutableFloatStateOf(0f) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    // set by a tap capture: the page now in view counts as shot, so auto capture does not repeat it
    val markShot = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    // Glare balance: the bound camera, so the analyser can lower exposure when part of the view is blown out
    // Long-press the camera: shows conf / sharp / light / streak numbers for tuning
    var debugOn by remember { mutableStateOf(false) }
    var debugInfo by remember { mutableStateOf("") }
    val debugOnState = rememberUpdatedState(debugOn)
    // Outline colour: 0 = weak (red), 1 = ok (yellow), 2 = ready (green)
    var outlineLevel by remember { mutableIntStateOf(2) }
    // Gyroscope gate (plan 8.4): the phone itself must be still, not only the outline
    val phoneMotion = remember { java.util.concurrent.atomic.AtomicReference(0f) }
    val sensorCtx = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(Unit) {
        val sm = sensorCtx.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager
        val gyro = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_GYROSCOPE)
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val m = kotlin.math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                // smoothed angular speed in rad/s
                phoneMotion.set(phoneMotion.get() * 0.7f + m * 0.3f)
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
        }
        if (gyro != null) sm.registerListener(listener, gyro, android.hardware.SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }
    val cameraRefAtomic = remember { java.util.concurrent.atomic.AtomicReference<Camera?>(null) }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(Color.Black)) {

        key(lensFacing) {
            // CameraX Viewfinder Surface
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        // Fill the whole camera area (the photo itself is never stretched)
                        scaleType = PreviewView.ScaleType.FIT_CENTER
                    }
                    previewViewRef = previewView

                    @Suppress("DEPRECATION")
                    val displayRotation = (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                        .defaultDisplay.rotation

                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder()
                            .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                            .setTargetRotation(displayRotation)
                            .build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }

                        val captureResSelector = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                            .build()
                        val imageCapture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .setJpegQuality(100)
                            .setResolutionSelector(captureResSelector)
                            .setTargetRotation(displayRotation)
                            .setFlashMode(if (isFlashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                            .build()

                        val analysis = ImageAnalysis.Builder()
                            .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                            .setTargetRotation(displayRotation)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .build()

                        val lastRun = longArrayOf(0L)
                        val misses = intArrayOf(0)
                        var previous: CornerPoints? = null
                        // Hysteresis lock buffer: a distant candidate must repeat before replacing a locked page
                        var pendingQuad: CornerPoints? = null
                        var pendingCount = 0
                        val mainExecutor = ContextCompat.getMainExecutor(ctx)
                        // Auto capture state (analysis thread)
                        var steadyRef: CornerPoints? = null
                        var steadySince = 0L
                        // fingerprint of the last auto-shot page: the same page is not shot again (even from
                        // another angle) until a different page is shown or the page is away for 1.5 s
                        var lastShotSig: FloatArray? = null
                        var lastSeen = 0L
                        // Clarity: the photo is only taken when the page is sharp (not moving, in focus)
                        var peakSharp = 0f
                        var clearFrames = 0
                        val focusPending = java.util.concurrent.atomic.AtomicBoolean(false)
                        val resetSteady = java.util.concurrent.atomic.AtomicBoolean(false)
                        // phones whose lens never reports "focus locked": after 2 tries the sharpness check alone decides
                        val focusFails = java.util.concurrent.atomic.AtomicInteger(0)
                        // Glare balance state (analysis thread)
                        var lastExposureStep = 0L
                        var glareHigh = 0   // consecutive frames with a lot of blown-out white
                        var glareLow = 0    // consecutive frames with almost none
                        // how many frames in a row showed a trustworthy page (documentConfidence)
                        var confStreak = 0

                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            try {
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastRun[0] >= 140L) {
                                    lastRun[0] = now
                                    val raw = proxy.toBitmap()
                                    val rot = proxy.imageInfo.rotationDegrees
                                    // Shrink first, then rotate: rotating the full frame every time was
                                    // the slow part of live edge detection.
                                    val s = 400f / maxOf(raw.width, raw.height)
                                    val m = Matrix().apply {
                                        if (s < 1f) postScale(s, s)
                                        if (rot != 0) postRotate(rot.toFloat())
                                    }
                                    val frame: Bitmap = if (!m.isIdentity) {
                                        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                                    } else raw
                                    // Report the frame size in full-resolution terms (normalised corners don't change)
                                    val fw = if (rot == 90 || rot == 270) raw.height else raw.width
                                    val fh = if (rot == 90 || rot == 270) raw.width else raw.height
                                    // Detection stays the v4.1 one (user verdict: the Hough live detector of v4.2 was worse);
                                    // a confidence gate now decides whether the outline is a real page.
                                    // v4.6 (user request): detectCornersLive (colour + Hough lines) again, now only behind
                                    // the documentConfidence gate below. Remove if device test shows it worse.
                                    // v4.7: many candidate outlines, one judge (DocumentDetector). The old Otsu+Hough
                                    // detector is only used when OpenCV could not be loaded.
                                    // Smart Multi-Engine Fusion (v5.1.0): try OpenCV/DocumentDetector first;
                                    // whenever it is missing or weak (< 0.52), also fuse the Otsu+Hough live detector
                                    // so white-on-light and angled pages lock reliably without falling back to a box.
                                    var det = DocumentDetector.detect(frame, emptyList(), previous)
                                    if (det == null || det.second < 0.52f || !ImageProcessor.cvReady()) {
                                        val legacy = ImageProcessor.detectCornersLive(frame)
                                            .let { if (it.second) listOf(it.first) else emptyList() }
                                        if (legacy.isNotEmpty()) {
                                            val fused = DocumentDetector.detect(frame, legacy, previous)
                                            if (fused != null && (det == null || fused.second >= det.second)) {
                                                det = fused
                                            }
                                        }
                                    }
                                    val found = det?.first ?: CornerPoints.defaultFull()
                                    val conf = det?.second ?: 0f
                                    val ok = det != null && conf >= 0.44f
                                    // tolerant counter: one weak frame lowers the streak gently
                                    confStreak = if (ok && conf >= 0.65f) confStreak + 1 else maxOf(0, confStreak - 1)
                                    val lvl = if (confStreak >= 6) 2 else if (confStreak >= 1) 1 else 0
                                    mainExecutor.execute { outlineLevel = lvl }
                                    if (debugOnState.value) {
                                        val streakNow = confStreak
                                        mainExecutor.execute { debugInfo = "conf=%.2f streak=%d".format(conf, streakNow) }
                                    }
                                    val clarity = if (ok) ImageProcessor.pageClarity(frame, found) else floatArrayOf(0f, 0f)
                                    val sig = if (ok) ImageProcessor.pageSignature(frame, found) else null
                                    // Glare balance: share of blown-out (pure white) pixels in the view. Too much
                                    // shine -> exposure one step down (to about -2 EV); none left -> step back up.
                                    // Only the camera's brightness changes; edge detection is the same as v4.1.
                                    val clip = clippedFraction(frame)
                                    // v4.8: calm exposure. The old loop moved exposure at 2 % blown-out pixels and down to
                                    // -2 EV, every 0.45 s: a white page always crossed that, so the picture pumped
                                    // dark/bright ("ghabraya hua") and the photo itself was taken under-exposed.
                                    // Now: only a really shiny page (10 %), at most -1 EV, ~1 s of evidence, slow steps.
                                    // v5.5.0 Document-Aware Exposure: white paper fools phone AE into under-exposing (-1 EV grey).
                                    // Keep paper bright & clean at the sensor (0 to +0.7 EV) and only step down for heavy real glare.
                                    val dimPage = ok && clarity[1] in 1f..165f && clip < 0.04f
                                    glareHigh = if (clip > 0.14f) glareHigh + 1 else 0
                                    glareLow = if (dimPage) glareLow + 1 else 0
                                    if (now - lastExposureStep >= 900L) {
                                        val cam = cameraRefAtomic.get()
                                        val es = cam?.cameraInfo?.exposureState
                                        if (cam != null && es != null && es.isExposureCompensationSupported) {
                                            val idx = es.exposureCompensationIndex
                                            val stepEv = es.exposureCompensationStep.toFloat().takeIf { it > 0f } ?: 0.5f
                                            val maxIdx = minOf(es.exposureCompensationRange.upper, (0.7f / stepEv).toInt().coerceAtLeast(1))
                                            val next = when {
                                                glareHigh >= 8 && idx > 0 -> idx - 1
                                                glareLow >= 5 && idx < maxIdx -> idx + 1
                                                else -> idx
                                            }
                                            if (next != idx) {
                                                lastExposureStep = now; glareHigh = 0; glareLow = 0
                                                // brightness is changing: auto capture waits until it settles
                                                resetSteady.set(true)
                                                mainExecutor.execute { cam.cameraControl.setExposureCompensationIndex(next) }
                                            }
                                        }
                                    }
                                    if (frame !== raw) frame.recycle()
                                    raw.recycle()

                                    if (ok) {
                                        misses[0] = 0
                                        lastSeen = now
                                        val prev = previous
                                        val gyroNow = phoneMotion.get()
                                        val phoneHeldStill = gyroNow < 0.12f
                                        val smooth = if (prev != null) {
                                            val dist = cornerDistance(prev, found)
                                            if (dist >= 0.14f) {
                                                // CamScanner-style hysteresis lock: NEVER teleport on a single glare frame.
                                                // A distant candidate must repeat stably across frames before breaking lock.
                                                val pQ = pendingQuad
                                                if (pQ != null && cornerDistance(pQ, found) < 0.08f) {
                                                    pendingCount++
                                                } else {
                                                    pendingQuad = found
                                                    pendingCount = 1
                                                }
                                                val needed = if (gyroNow >= 0.20f) 1 else 2
                                                if (pendingCount >= needed && conf >= 0.54f) {
                                                    pendingQuad = null
                                                    pendingCount = 0
                                                    blendCorners(prev, found, 0.65f)
                                                } else {
                                                    // Ignore transient light/shadow jump; keep rock-steady lock
                                                    prev
                                                }
                                            } else {
                                                pendingQuad = null
                                                pendingCount = 0
                                                if (phoneHeldStill) {
                                                    // Phone is steady on desk/in hand: paper cannot physically jump with light!
                                                    val rawBlend = when {
                                                        dist < 0.012f -> prev
                                                        dist < 0.035f -> blendCorners(prev, found, 0.08f)
                                                        dist < 0.08f -> blendCorners(prev, found, 0.18f)
                                                        else -> blendCorners(prev, found, 0.28f)
                                                    }
                                                    clampCornerStep(prev, rawBlend, 0.025f)
                                                } else {
                                                    // User is moving/tilting phone: smooth responsive follow
                                                    when {
                                                        dist < 0.005f -> prev
                                                        dist < 0.02f -> blendCorners(prev, found, 0.38f)
                                                        dist < 0.07f -> blendCorners(prev, found, 0.58f)
                                                        else -> blendCorners(prev, found, 0.78f)
                                                    }
                                                }
                                            }
                                        } else {
                                            pendingQuad = null
                                            pendingCount = 0
                                            found
                                        }
                                        previous = smooth
                                        // Auto capture = page held still (~1 s) + sharp text + enough light + focus confirmed
                                        if (resetSteady.getAndSet(false)) steadyRef = null
                                        var progress = 0f
                                        val ref = steadyRef
                                        if (ref == null || cornerDistance(ref, smooth) > 0.03f) {
                                            steadyRef = smooth; steadySince = now
                                            peakSharp = 0f; clearFrames = 0
                                        } else {
                                            progress = ((now - steadySince) / 1000f).coerceIn(0f, 1f)
                                        }
                                        val sharp = clarity[0]
                                        if (sharp > peakSharp) peakSharp = sharp
                                        // sharp enough compared with the best this page has looked, and not a blank blur
                                        if (sharp >= 50f && sharp >= peakSharp * 0.88f) clearFrames++ else clearFrames = 0
                                        val lightOk = clarity[1] in 70f..235f
                                        if (debugOnState.value) {
                                            val c0 = conf; val st = confStreak; val sh = clarity[0]; val li = clarity[1]; val ex = clip; val gy = phoneMotion.get()
                                            mainExecutor.execute { debugInfo = "conf=%.2f streak=%d sharp=%.0f light=%.0f glare=%.1f%% gyro=%.2f".format(c0, st, sh, li, ex * 100f, gy) }
                                        }
                                        val clear = clearFrames >= 3 && lightOk
                                        // the same page is not shot twice: it must move away / change first
                                        if (markShot.getAndSet(false) && sig != null) lastShotSig = sig
                                        val shotSig = lastShotSig
                                        val samePage = shotSig != null && sig != null && ImageProcessor.signatureDiff(shotSig, sig) < 0.45f
                                        val baseAllowed = autoState.value && !samePage && !busyState.value && !focusPending.get()
                                        // ~0.9 s of a trustworthy page in a row before a shot
                                        val phoneStill = phoneMotion.get() < 0.35f
                                        val allowed = baseAllowed && confStreak >= 6 && phoneStill
                                        // ring: 70 % steadiness, 30 % clarity
                                        val shown = if (baseAllowed && confStreak > 0) progress * 0.7f + (minOf(clearFrames, 3) / 3f) * 0.3f * (if (lightOk) 1f else 0f) else 0f
                                        if (allowed && progress >= 1f && clear) {
                                            focusPending.set(true)
                                            val target = smooth
                                            val targetSig = sig
                                            val fwF = fw.toFloat(); val fhF = fh.toFloat()
                                            mainExecutor.execute {
                                                steadyProgress = 1f
                                                val pv = previewViewRef
                                                val ctrl = cameraControlRef
                                                if (pv == null || ctrl == null || pv.width == 0) {
                                                    focusPending.set(false); return@execute
                                                }
                                                // focus on the middle of the page, shoot only if focus locked
                                                val sc = minOf(pv.width / fwF, pv.height / fhF)
                                                val ox = (pv.width - fwF * sc) / 2f; val oy = (pv.height - fhF * sc) / 2f
                                                val cx = (target.tlX + target.trX + target.brX + target.blX) / 4f
                                                val cy = (target.tlY + target.trY + target.brY + target.blY) / 4f
                                                val pt = pv.meteringPointFactory.createPoint(ox + cx * fwF * sc, oy + cy * fhF * sc)
                                                val fut = ctrl.startFocusAndMetering(
                                                    FocusMeteringAction.Builder(pt, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE).setAutoCancelDuration(3, java.util.concurrent.TimeUnit.SECONDS).build()
                                                )
                                                fut.addListener({
                                                    val okFocus = try { fut.get().isFocusSuccessful } catch (e: Exception) { false }
                                                    val go = okFocus || focusFails.incrementAndGet() >= 3
                                                    if (go && autoState.value && !busyState.value) {
                                                        focusFails.set(0)
                                                        lastShotSig = targetSig
                                                        steadyProgress = 0f
                                                        onLiveQuadState.value(target)
                                                        onCaptureState.value()
                                                    } else {
                                                        steadyProgress = 0f
                                                        resetSteady.set(true)
                                                    }
                                                    focusPending.set(false)
                                                }, mainExecutor)
                                            }
                                        } else if (!focusPending.get()) {
                                            mainExecutor.execute { steadyProgress = shown }
                                        }
                                        mainExecutor.execute { liveQuad = LiveQuad(smooth, fw, fh); onLiveQuadState.value(smooth) }
                                    } else {
                                        misses[0]++
                                        steadyRef = null
                                        mainExecutor.execute { steadyProgress = 0f }
                                        if (now - lastSeen >= 1500L) lastShotSig = null
                                        if (misses[0] >= 10) {
                                            previous = null
                                            pendingQuad = null
                                            pendingCount = 0
                                            mainExecutor.execute { liveQuad = null; onLiveQuadState.value(null) }
                                        }
                                    }
                                }
                            } catch (e: Throwable) {
                                e.printStackTrace()
                            } finally {
                                proxy.close()
                            }
                        }

                        val cameraSelector = CameraSelector.Builder()
                            .requireLensFacing(lensFacing)
                            .build()

                        try {
                            cameraProvider.unbindAll()
                            val camera: Camera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                cameraSelector,
                                preview,
                                imageCapture,
                                analysis
                            )
                            cameraControlRef = camera.cameraControl
                            cameraRefAtomic.set(camera)
                            try { camera.cameraControl.setExposureCompensationIndex(0) } catch (_: Throwable) {}
                            onCameraBound(imageCapture, camera.cameraControl)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }, ContextCompat.getMainExecutor(ctx))

                    previewView
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // Tap anywhere: focus on that spot, then take the photo
                        detectTapGestures(onLongPress = { debugOn = !debugOn; if (!debugOn) debugInfo = "" }) { offset ->
                            tapFocusPoint = offset
                            val pView = previewViewRef
                            val ctrl = cameraControlRef
                            if (pView == null || ctrl == null) { onCaptureState.value(); return@detectTapGestures }
                            val factory: MeteringPointFactory = pView.meteringPointFactory
                            val point = factory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                .setAutoCancelDuration(3, java.util.concurrent.TimeUnit.SECONDS)
                                .build()
                            val fut = ctrl.startFocusAndMetering(action)
                            var fired = false
                            val fire = { if (!fired) { fired = true; markShot.set(true); onCaptureState.value() } }
                            fut.addListener({ fire() }, ContextCompat.getMainExecutor(pView.context))
                            // never wait more than 0.8 s for focus
                            pView.postDelayed({ fire() }, 1600L)
                        }
                    }
                    .pointerInput(Unit) {
                        // Pinch to Zoom gesture
                        detectTransformGestures { _, _, zoom, _ ->
                            val newZoom = (currentZoomRatio * zoom).coerceIn(1f, 5f)
                            currentZoomRatio = newZoom
                            cameraControlRef?.setZoomRatio(newZoom)
                        }
                    }
                    .testTag("camerax_viewfinder_surface")
            )
        }

        if (debugOn && debugInfo.isNotEmpty()) {
            Text(
                debugInfo,
                color = Color.Yellow,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                    .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Silky 60 FPS interpolation between analysis frames (CamScanner-style gliding outline)
        val rawC = liveQuad?.corners
        val animSpec = tween<Float>(durationMillis = 150, easing = FastOutSlowInEasing)
        val aTlX by animateFloatAsState(rawC?.tlX ?: 0.04f, animSpec, label = "tlX")
        val aTlY by animateFloatAsState(rawC?.tlY ?: 0.04f, animSpec, label = "tlY")
        val aTrX by animateFloatAsState(rawC?.trX ?: 0.96f, animSpec, label = "trX")
        val aTrY by animateFloatAsState(rawC?.trY ?: 0.04f, animSpec, label = "trY")
        val aBrX by animateFloatAsState(rawC?.brX ?: 0.96f, animSpec, label = "brX")
        val aBrY by animateFloatAsState(rawC?.brY ?: 0.96f, animSpec, label = "brY")
        val aBlX by animateFloatAsState(rawC?.blX ?: 0.04f, animSpec, label = "blX")
        val aBlY by animateFloatAsState(rawC?.blY ?: 0.96f, animSpec, label = "blY")

        // Live outline that follows the paper's real edges (no fixed frame)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasW = size.width
            val canvasH = size.height
            val quad = liveQuad

            if (quad != null) {
                // PreviewView uses FILL_CENTER: frame scaled to cover the area (edges may be cut, never stretched)
                val s = minOf(canvasW / quad.frameW, canvasH / quad.frameH)
                val dx = (canvasW - quad.frameW * s) / 2f
                val dy = (canvasH - quad.frameH * s) / 2f
                fun px(nx: Float) = dx + nx * quad.frameW * s
                fun py(ny: Float) = dy + ny * quad.frameH * s

                val pts = listOf(
                    Offset(px(aTlX), py(aTlY)),
                    Offset(px(aTrX), py(aTrY)),
                    Offset(px(aBrX), py(aBrY)),
                    Offset(px(aBlX), py(aBlY))
                )
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                val oc = when (outlineLevel) { 0 -> Color(0xFFEF4444); 1 -> Color(0xFFF59E0B); else -> Color(0xFF10B981) }
                // CamScanner / Adobe Scan style: translucent tint smoothly fills the locked page as steadiness grows
                val fillAlpha = (0.08f + 0.22f * steadyProgress).coerceIn(0.08f, 0.30f)
                drawPath(path, oc.copy(alpha = fillAlpha))
                drawPath(path, oc.copy(alpha = 0.95f), style = Stroke(width = 3.dp.toPx()))
                pts.forEach { p ->
                    drawCircle(oc, radius = 7.dp.toPx(), center = p)
                    drawCircle(Color.White, radius = 3.dp.toPx(), center = p)
                }
                // Auto capture progress: a ring in the middle of the page fills up
                if (steadyProgress > 0.05f) {
                    val cx = pts.sumOf { it.x.toDouble() }.toFloat() / 4f
                    val cy = pts.sumOf { it.y.toDouble() }.toFloat() / 4f
                    val rr = 30.dp.toPx()
                    drawCircle(Color.Black.copy(alpha = 0.35f), radius = rr, center = Offset(cx, cy))
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = 360f * steadyProgress,
                        useCenter = false,
                        topLeft = Offset(cx - rr, cy - rr),
                        size = Size(rr * 2, rr * 2),
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
            }

            // Tap-to-focus ring indicator
            tapFocusPoint?.let { pt ->
                drawCircle(
                    color = Color(0xFFF59E0B),
                    radius = 28.dp.toPx(),
                    center = pt,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = pt
                )
            }
        }

    }
}

/** Document outline found in a camera frame of size frameW x frameH. */
private class LiveQuad(val corners: CornerPoints, val frameW: Int, val frameH: Int)

private fun cornerDistance(a: CornerPoints, b: CornerPoints): Float {
    val x = a.toNormalizedArray()
    val y = b.toNormalizedArray()
    var m = 0f
    for (i in x.indices) {
        val d = kotlin.math.abs(x[i] - y[i])
        if (d > m) m = d
    }
    return m
}

private fun blendCorners(old: CornerPoints, new: CornerPoints, newWeight: Float): CornerPoints {
    val o = old.toNormalizedArray()
    val n = new.toNormalizedArray()
    val r = FloatArray(8) { o[it] * (1f - newWeight) + n[it] * newWeight }
    return CornerPoints(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7])
}

private fun clampCornerStep(old: CornerPoints, target: CornerPoints, maxStep: Float): CornerPoints {
    val o = old.toNormalizedArray()
    val t = target.toNormalizedArray()
    val r = FloatArray(8) { i ->
        val d = t[i] - o[i]
        o[i] + d.coerceIn(-maxStep, maxStep)
    }
    return CornerPoints(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7])
}

/** Share of pixels that are blown out (all channels >= 250), sampled on every 3rd pixel. */
private fun clippedFraction(bmp: Bitmap): Float {
    val w = bmp.width; val h = bmp.height
    if (w < 8 || h < 8) return 0f
    val row = IntArray(w)
    var hit = 0; var tot = 0
    var y = 0
    while (y < h) {
        bmp.getPixels(row, 0, w, 0, y, w, 1)
        var x = 0
        while (x < w) {
            val c = row[x]
            if (((c shr 16) and 0xFF) >= 250 && ((c shr 8) and 0xFF) >= 250 && (c and 0xFF) >= 250) hit++
            tot++
            x += 3
        }
        y += 3
    }
    return if (tot == 0) 0f else hit.toFloat() / tot
}
