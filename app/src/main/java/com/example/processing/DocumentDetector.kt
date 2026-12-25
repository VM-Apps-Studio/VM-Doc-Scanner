package com.example.processing

import android.graphics.Bitmap
import com.example.data.model.CornerPoints
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * v4.7 page finder (CamScanner style: many candidate outlines, ONE judge).
 *
 * Why: until v4.6 a detector produced one outline and then a weak "confidence" check (is there an edge on
 * the sides?) looked at it. Any large rectangle in the scene (table edge, laptop, window, a clutter of
 * edges merged by convexHull) passed that check, so auto-capture fired on the wrong thing.
 *
 * Now:
 *  1. Candidates come from several independent sources (Canny edges closed into loops, bright / low-
 *     saturation region, inverse region, local adaptive threshold) and optionally from the older detectors.
 *  2. Every candidate is judged by the same score: straight sides with a real edge on each of them,
 *     the inside is brighter and less saturated than the surroundings (a sheet of paper, not a dark
 *     laptop / keyboard / screen), sensible angles and proportions, sensible size.
 *  3. The best candidate wins. A small polish moves corners by at most 5 px; the polish can never
 *     turn a weak candidate into an accepted one (the returned score is the score BEFORE polishing).
 *
 * All work is done on a copy of the frame that is at most WORK px, so the numbers (thresholds) mean the
 * same thing for the live frame and for the full photo. Corners are returned normalised (0..1).
 */
object DocumentDetector {

    private const val WORK = 400

    /** Pixel-space scene: gray and saturation (0..255) of the work-size copy. */
    private class Scene(val w: Int, val h: Int, val g: IntArray, val s: IntArray) {
        val median: Int by lazy {
            val hist = IntArray(256)
            for (v in g) hist[v.coerceIn(0, 255)]++
            var acc = 0
            var m = 128
            for (i in 0 until 256) { acc += hist[i]; if (acc >= g.size / 2) { m = i; break } }
            m
        }
    }

    private fun buildScene(bmp: Bitmap): Scene {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val g = IntArray(w * h); val s = IntArray(w * h)
        for (i in px.indices) {
            val p = px[i]
            val r = (p shr 16) and 0xFF; val gg = (p shr 8) and 0xFF; val b = p and 0xFF
            g[i] = (r * 77 + gg * 150 + b * 29) shr 8
            val mx = max(r, max(gg, b)); val mn = min(r, min(gg, b))
            s[i] = if (mx == 0) 0 else (mx - mn) * 255 / mx
        }
        return Scene(w, h, g, s)
    }

    private fun toPx(c: CornerPoints, w: Int, h: Int) = floatArrayOf(
        c.tlX * w, c.tlY * h, c.trX * w, c.trY * h, c.brX * w, c.brY * h, c.blX * w, c.blY * h
    )

    private fun toNorm(q: FloatArray, w: Int, h: Int) = CornerPoints(
        (q[0] / w).coerceIn(0f, 1f), (q[1] / h).coerceIn(0f, 1f),
        (q[2] / w).coerceIn(0f, 1f), (q[3] / h).coerceIn(0f, 1f),
        (q[4] / w).coerceIn(0f, 1f), (q[5] / h).coerceIn(0f, 1f),
        (q[6] / w).coerceIn(0f, 1f), (q[7] / h).coerceIn(0f, 1f)
    )

    /** Smooth stickiness bonus (0..0.08) for candidates matching the already-locked quad. */
    private fun proximityBonus(prevPx: FloatArray, candPx: FloatArray, w: Int, h: Int): Float {
        val invW = 1f / max(1, w)
        val invH = 1f / max(1, h)
        var maxDist = 0f
        for (i in 0 until 4) {
            val dx = abs(prevPx[2 * i] - candPx[2 * i]) * invW
            val dy = abs(prevPx[2 * i + 1] - candPx[2 * i + 1]) * invH
            val d = max(dx, dy)
            if (d > maxDist) maxDist = d
        }
        return when {
            maxDist <= 0.06f -> 0.08f
            maxDist >= 0.16f -> 0f
            else -> 0.08f * (1f - (maxDist - 0.06f) / 0.10f)
        }
    }

    private fun workCopy(bitmap: Bitmap): Pair<Bitmap, Boolean> {
        val sc = min(1f, WORK.toFloat() / max(bitmap.width, bitmap.height))
        var bmp = if (sc < 1f) {
            Bitmap.createScaledBitmap(
                bitmap, (bitmap.width * sc).toInt().coerceAtLeast(32), (bitmap.height * sc).toInt().coerceAtLeast(32), true
            )
        } else bitmap
        if (bmp.config != Bitmap.Config.ARGB_8888) {
            val c = bmp.copy(Bitmap.Config.ARGB_8888, false)
            if (bmp !== bitmap) bmp.recycle()
            bmp = c
        }
        return Pair(bmp, bmp !== bitmap)   // second = "we own it, recycle when done"
    }

    // ------------------------------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------------------------------

    /**
     * Best page outline in [bitmap] and its score (0..1), or null when no candidate at all.
     * [extras] = outlines from other detectors (normalised); they are judged by the same score.
     * Reading the score: >= 0.70 trustworthy (auto-capture), 0.55-0.70 probably a page, < 0.50 not a page.
     */
    fun detect(
        bitmap: Bitmap,
        extras: List<CornerPoints> = emptyList(),
        prevHint: CornerPoints? = null
    ): Pair<CornerPoints, Float>? {
        var owned: Bitmap? = null
        try {
            val (bmp, own) = workCopy(bitmap)
            if (own) owned = bmp
            val scene = buildScene(bmp)
            val cands = ArrayList<FloatArray>()
            val prevPx = prevHint?.let { toPx(it, scene.w, scene.h) }
            if (prevPx != null) cands.add(prevPx)
            for (e in extras) cands.add(toPx(e, scene.w, scene.h))
            if (ImageProcessor.cvReady()) cands.addAll(cvCandidates(bmp, scene))
            if (cands.isEmpty()) return null
            var best: FloatArray? = null
            var bestRawScore = 0f
            var bestRankScore = 0f
            for (q in cands) {
                val raw = score(scene, q)
                // Temporal hysteresis: slightly favour candidates anchored on the currently locked object
                // so minor lighting/glare shifts cannot steal the box away from a real document.
                val bonus = if (prevPx != null) proximityBonus(prevPx, q, scene.w, scene.h) else 0f
                val rank = raw + bonus
                if (rank > bestRankScore) { bestRankScore = rank; bestRawScore = raw; best = q }
            }
            if (best == null || bestRawScore <= 0.2f) return null
            val polished = polish(scene, best, bestRawScore)
            // the score returned is the raw geometric/edge score BEFORE polishing & hysteresis bonus
            return Pair(toNorm(polished, scene.w, scene.h), bestRawScore)
        } catch (e: Throwable) {
            e.printStackTrace()
            return null
        } finally {
            try { owned?.recycle() } catch (_: Throwable) {}
        }
    }

    /** Same judge for an outline someone else produced (user hint, older detector, refined quad). */
    fun score(bitmap: Bitmap, c: CornerPoints): Float {
        var owned: Bitmap? = null
        return try {
            val (bmp, own) = workCopy(bitmap)
            if (own) owned = bmp
            val scene = buildScene(bmp)
            score(scene, toPx(c, scene.w, scene.h))
        } catch (e: Throwable) {
            0f
        } finally {
            try { owned?.recycle() } catch (_: Throwable) {}
        }
    }

    // ------------------------------------------------------------------------------------------
    // Candidate generation (OpenCV)
    // ------------------------------------------------------------------------------------------

    private fun orderQuad(p: Array<Point>): FloatArray? {
        if (p.size != 4) return null
        var tl = p[0]; var br = p[0]; var tr = p[0]; var bl = p[0]
        for (q in p) {
            if (q.x + q.y < tl.x + tl.y) tl = q
            if (q.x + q.y > br.x + br.y) br = q
            if (q.x - q.y > tr.x - tr.y) tr = q
            if (q.x - q.y < bl.x - bl.y) bl = q
        }
        if (tl === tr || tl === br || tl === bl || tr === br || tr === bl || br === bl) return null
        return floatArrayOf(
            tl.x.toFloat(), tl.y.toFloat(), tr.x.toFloat(), tr.y.toFloat(),
            br.x.toFloat(), br.y.toFloat(), bl.x.toFloat(), bl.y.toFloat()
        )
    }

    /** 4-point outlines from big contours, both the raw contour and its convex hull, tight tolerance only. */
    private fun quadsFromContours(contours: List<MatOfPoint>, frameArea: Double, out: MutableList<FloatArray>) {
        val big = contours.map { it to Imgproc.contourArea(it) }
            .filter { it.second >= 0.06 * frameArea }
            .sortedByDescending { it.second }
            .take(5)
        for ((c, _) in big) {
            val pts = c.toArray()
            val hullIdx = MatOfInt()
            Imgproc.convexHull(c, hullIdx)
            val idx = hullIdx.toArray()
            hullIdx.release()
            val sources = ArrayList<MatOfPoint2f>()
            sources.add(MatOfPoint2f(*pts))
            if (idx.size >= 4) sources.add(MatOfPoint2f(*Array(idx.size) { pts[idx[it]] }))
            for (src in sources) {
                val peri = Imgproc.arcLength(src, true)
                for (eps in doubleArrayOf(0.015, 0.022, 0.03, 0.04)) {
                    val approx = MatOfPoint2f()
                    Imgproc.approxPolyDP(src, approx, eps * peri, true)
                    val q = approx.toArray()
                    approx.release()
                    if (q.size == 4) { orderQuad(q)?.let { out.add(it) }; break }
                    if (q.size < 4) break
                }
                src.release()
            }
        }
    }

    private fun cvCandidates(bmp: Bitmap, scene: Scene): List<FloatArray> {
        val out = ArrayList<FloatArray>()
        val mats = ArrayList<Mat>()
        fun m(): Mat = Mat().also { mats.add(it) }
        fun kernel(k: Int): Mat = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(k.toDouble(), k.toDouble())).also { mats.add(it) }
        try {
            val rgba = m()
            Utils.bitmapToMat(bmp, rgba)
            val fa = (scene.w * scene.h).toDouble()
            val gray = m(); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            val blur = m(); Imgproc.GaussianBlur(gray, blur, Size(5.0, 5.0), 0.0)

            // Fast illumination-normalized pass (runs on every frame)
            val bg = m()
            Imgproc.GaussianBlur(blur, bg, Size(31.0, 31.0), 0.0)
            val normGray = m()
            Core.divide(blur, bg, normGray, 200.0)
            Imgproc.GaussianBlur(normGray, normGray, Size(5.0, 5.0), 0.0)

            val k5 = kernel(5); val k9 = kernel(9); val k19 = kernel(19)
            val passInputs = ArrayList<Triple<Mat, Double, Double>>()
            passInputs.add(Triple(normGray, 35.0, 105.0))
            // Conditional CLAHE: run only on dark / low-contrast scenes for snappy live speed
            if (scene.median < 110) {
                val claheMat = m()
                val clahe = Imgproc.createCLAHE(2.0, Size(8.0, 8.0))
                clahe.apply(blur, claheMat)
                val medClamped = scene.median.toDouble().coerceIn(75.0, 175.0)
                passInputs.add(Triple(claheMat, max(32.0, medClamped * 0.36), max(88.0, medClamped * 0.90)))
            }

            // (1) Outer luminance Canny passes (kept separate from saturation so internal photos cannot cut corners)
            for ((srcMat, lo, hi) in passInputs) {
                val e1 = m(); Imgproc.Canny(srcMat, e1, lo, hi)
                val closed = m(); Imgproc.morphologyEx(e1, closed, Imgproc.MORPH_CLOSE, k5)
                val cs = ArrayList<MatOfPoint>(); val hier = m()
                Imgproc.findContours(closed, cs, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
                quadsFromContours(cs, fa, out)
                cs.forEach { it.release() }
            }

            // (1b) Separate saturation pass strictly for solid colored cards (e.g. PAN / ID card)
            val rgb = m(); Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            val hsv = m(); Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
            val sat = m(); Core.extractChannel(hsv, sat, 1)
            Imgproc.GaussianBlur(sat, sat, Size(5.0, 5.0), 0.0)
            val eSat = m(); Imgproc.Canny(sat, eSat, 40.0, 115.0)
            val satClosed = m(); Imgproc.morphologyEx(eSat, satClosed, Imgproc.MORPH_CLOSE, k5)
            val csSat = ArrayList<MatOfPoint>(); val hierSat = m()
            Imgproc.findContours(satClosed, csSat, hierSat, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            quadsFromContours(csSat, fa, out)
            csSat.forEach { it.release() }

            // (1c) Low-saturation paper silhouette (catches gray/brown/cream/crumpled paper on colorful cloth/desk)
            val lowSat = m(); Imgproc.threshold(sat, lowSat, 48.0, 255.0, Imgproc.THRESH_BINARY_INV)
            val lsOpen = m(); Imgproc.morphologyEx(lowSat, lsOpen, Imgproc.MORPH_OPEN, k5)
            val lsClose = m(); Imgproc.morphologyEx(lsOpen, lsClose, Imgproc.MORPH_CLOSE, k19)
            val csLs = ArrayList<MatOfPoint>(); val hierLs = m()
            Imgproc.findContours(lsClose, csLs, hierLs, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            quadsFromContours(csLs, fa, out)
            // For serrated/crumpled edges where approxPolyDP misses 4 corners, add largest contour's minAreaRect
            val bestLs = csLs.maxByOrNull { Imgproc.contourArea(it) }
            if (bestLs != null) {
                val lsArea = Imgproc.contourArea(bestLs)
                if (lsArea in (fa * 0.12)..(fa * 0.88)) {
                    val pts2f = MatOfPoint2f(*bestLs.toArray())
                    val rect = Imgproc.minAreaRect(pts2f)
                    val box = Array(4) { Point() }
                    rect.points(box)
                    out.add(order(FloatArray(8) { i -> if (i % 2 == 0) box[i / 2].x.toFloat() else box[i / 2].y.toFloat() }))
                    pts2f.release()
                }
            }
            csLs.forEach { it.release() }

            // (2) Outer-page silhouette (hole-filling MORPH_CLOSE fills corner passport photos, logos & stamps)
            val mask = m(); Imgproc.threshold(blur, mask, 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
            val inv = m(); Core.bitwise_not(mask, inv)
            for (mk in listOf(mask, inv)) {
                val opened = m(); Imgproc.morphologyEx(mk, opened, Imgproc.MORPH_OPEN, k5)
                val closed = m(); Imgproc.morphologyEx(opened, closed, Imgproc.MORPH_CLOSE, k9)
                val cs = ArrayList<MatOfPoint>(); val hier = m()
                Imgproc.findContours(closed, cs, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
                quadsFromContours(cs, fa, out)
                cs.forEach { it.release() }
            }
            // Extra heavy close on the bright white-paper silhouette so corner photos never carve out a chunk
            val paperOpened = m(); Imgproc.morphologyEx(mask, paperOpened, Imgproc.MORPH_OPEN, k5)
            val paperFilled = m(); Imgproc.morphologyEx(paperOpened, paperFilled, Imgproc.MORPH_CLOSE, k19)
            val csPaper = ArrayList<MatOfPoint>(); val hierPaper = m()
            Imgproc.findContours(paperFilled, csPaper, hierPaper, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            quadsFromContours(csPaper, fa, out)
            csPaper.forEach { it.release() }

            // (3) local adaptive threshold (uneven light, shadow across the page)
            val ad = m()
            Imgproc.adaptiveThreshold(blur, ad, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 51, -6.0)
            val adClosed = m(); Imgproc.morphologyEx(ad, adClosed, Imgproc.MORPH_CLOSE, k9)
            val cs3 = ArrayList<MatOfPoint>(); val hier3 = m()
            Imgproc.findContours(adClosed, cs3, hier3, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            quadsFromContours(cs3, fa, out)
            cs3.forEach { it.release() }
        } catch (e: Throwable) {
            e.printStackTrace()
        } finally {
            mats.forEach { try { it.release() } catch (_: Throwable) {} }
        }
        return out
    }

    // ------------------------------------------------------------------------------------------
    // The judge: does this outline look like a sheet of paper?
    // ------------------------------------------------------------------------------------------

    private fun idx(x: Float, y: Float, w: Int, h: Int): Int {
        if (x < 0f || y < 0f) return -1
        val xi = x.toInt(); val yi = y.toInt()
        return if (xi >= w || yi >= h) -1 else yi * w + xi
    }

    private fun score(sc: Scene, q: FloatArray): Float {
        val w = sc.w; val h = sc.h
        val xs = floatArrayOf(q[0], q[2], q[4], q[6])
        val ys = floatArrayOf(q[1], q[3], q[5], q[7])

        // size
        var a2 = 0f
        for (i in 0 until 4) { val j = (i + 1) % 4; a2 += xs[i] * ys[j] - xs[j] * ys[i] }
        val area = abs(a2) / 2f / (w * h).toFloat()
        if (area < 0.06f || area > 0.97f) return 0f

        // shape: convex, corner angles 60..120 degrees, opposite sides of similar length
        var angPen = 0f
        var sign = 0
        for (i in 0 until 4) {
            val p = (i + 3) % 4; val n = (i + 1) % 4
            val ax = xs[p] - xs[i]; val ay = ys[p] - ys[i]
            val bx = xs[n] - xs[i]; val by = ys[n] - ys[i]
            val la = hypot(ax, ay); val lb = hypot(bx, by)
            if (la < 8f || lb < 8f) return 0f
            val cs = ((ax * bx + ay * by) / (la * lb)).coerceIn(-1f, 1f)
            val deg = Math.toDegrees(acos(cs.toDouble()))
            if (deg < 60.0 || deg > 120.0) return 0f
            angPen += (abs(deg - 90.0) / 30.0).toFloat()
            val sg = if (ax * by - ay * bx > 0f) 1 else -1
            if (sign == 0) sign = sg else if (sign != sg) return 0f
        }
        val shape = max(0f, 1f - angPen / 4f)
        fun len(a: Int, b: Int) = hypot(xs[b] - xs[a], ys[b] - ys[a])
        val r1 = len(0, 1) / max(len(3, 2), 1f)
        val r2 = len(0, 3) / max(len(1, 2), 1f)
        if (r1 < 0.55f || r1 > 1.8f || r2 < 0.55f || r2 > 1.8f) return 0f

        // a real edge along every side (best brightness / colour step within +-0.7*off shift)
        val cx = xs.average().toFloat(); val cy = ys.average().toFloat()
        val off = max(3f, 0.012f * min(w, h))
        val sups = FloatArray(4)
        val nxs = FloatArray(4); val nys = FloatArray(4)
        for (s in 0 until 4) {
            val ax = xs[s]; val ay = ys[s]
            val bx = xs[(s + 1) % 4]; val by = ys[(s + 1) % 4]
            val tx = bx - ax; val ty = by - ay
            val l = hypot(tx, ty)
            var nx = -ty / l; var ny = tx / l
            if (((ax + bx) / 2f - cx) * nx + ((ay + by) / 2f - cy) * ny < 0f) { nx = -nx; ny = -ny }
            nxs[s] = nx; nys[s] = ny
            var hit = 0; var tot = 0
            for (k in 2..21) {
                val px = ax + tx * (k / 24f); val py = ay + ty * (k / 24f)
                var best = 0f; var frameEdge = false
                for (d in floatArrayOf(-off * 0.7f, 0f, off * 0.7f)) {
                    val ii = idx(px + nx * (d - off), py + ny * (d - off), w, h)
                    if (ii < 0) continue
                    val oo = idx(px + nx * (d + off), py + ny * (d + off), w, h)
                    if (oo < 0) { frameEdge = true; continue }   // side lies on the photo border
                    val v = abs(sc.g[ii] - sc.g[oo]).toFloat() + 0.8f * abs(sc.s[ii] - sc.s[oo])
                    if (v > best) best = v
                }
                tot++
                if (best >= 16f) hit++
            }
            sups[s] = hit / tot.toFloat()
        }
        val edge = 0.5f * (sups.sum() / 4f) + 0.5f * (sups.minOrNull() ?: 0f)

        // inside samples (grid inside the outline)
        val insG = IntArray(99); val insS = IntArray(99)
        var nIn = 0
        for (ui in 0 until 9) {
            val u = 0.12f + 0.76f * ui / 8f
            for (vi in 0 until 11) {
                val v = 0.12f + 0.76f * vi / 10f
                val topX = xs[0] * (1 - u) + xs[1] * u; val topY = ys[0] * (1 - u) + ys[1] * u
                val botX = xs[3] * (1 - u) + xs[2] * u; val botY = ys[3] * (1 - u) + ys[2] * u
                val ii = idx(topX * (1 - v) + botX * v, topY * (1 - v) + botY * v, w, h)
                if (ii < 0) continue
                insG[nIn] = sc.g[ii]; insS[nIn] = sc.s[ii]; nIn++
            }
        }
        if (nIn < 20) return 0f
        val sg = insG.copyOf(nIn); sg.sort()
        val ss = insS.copyOf(nIn); ss.sort()
        val inL = sg[((nIn - 1) * 0.7f).roundToInt()].toFloat()
        val inSat = ss[nIn / 2].toFloat()
        var mean = 0f
        for (i in 0 until nIn) mean += insG[i]
        mean /= nIn
        var varSum = 0f
        for (i in 0 until nIn) { val d = insG[i] - mean; varSum += d * d }
        val std = sqrt(varSum / nIn)
        val uni = (1f - std / 70f).coerceIn(0f, 1f)

        // outside samples (band just outside every side)
        val outG = IntArray(4 * 10 * 2); val outS = IntArray(4 * 10 * 2)
        var nOut = 0
        for (s in 0 until 4) {
            val ax = xs[s]; val ay = ys[s]
            val tx = xs[(s + 1) % 4] - ax; val ty = ys[(s + 1) % 4] - ay
            var k = 2
            while (k <= 20) {
                for (d in floatArrayOf(off * 2f, off * 3.5f)) {
                    val ii = idx(ax + tx * (k / 24f) + nxs[s] * d, ay + ty * (k / 24f) + nys[s] * d, w, h)
                    if (ii >= 0) { outG[nOut] = sc.g[ii]; outS[nOut] = sc.s[ii]; nOut++ }
                }
                k += 2
            }
        }
        // paper is brighter and less saturated than what is around it; a darker rectangle (keyboard,
        // laptop, screen, tray) is not a page
        val contrast: Float = if (nOut < 10) {
            0.5f   // the page fills the frame: nothing outside to compare with
        } else {
            val og = outG.copyOf(nOut); og.sort()
            val os = outS.copyOf(nOut); os.sort()
            val c = (((inL - og[nOut / 2]) + 0.6f * (os[nOut / 2] - inSat)) / 45f).coerceIn(-1f, 1f)
            if (c >= 0f) c else c * 2f
        }
        // Per-side outer-boundary check (NO parallel-angle penalty, so tilted perspective trapezoids stay accurate!):
        // If a side has bright white paper on the outside or cuts across a high-saturation photo sitting on white paper,
        // it is likely an internal edge (e.g. the bottom edge of a corner passport photo) rather than the page border.
        var internalPenalty = 0f
        if (nOut >= 10) {
            for (s in 0 until 4) {
                val ax = xs[s]; val ay = ys[s]
                val tx = xs[(s + 1) % 4] - ax; val ty = ys[(s + 1) % 4] - ay
                var oL = 0f; var oS = 0f; var iL = 0f; var iS = 0f; var cntO = 0; var cntI = 0
                var k = 3
                while (k <= 21) {
                    val f = k / 24f
                    val iiOut = idx(ax + tx * f + nxs[s] * (off * 2.5f), ay + ty * f + nys[s] * (off * 2.5f), w, h)
                    if (iiOut >= 0) { oL += sc.g[iiOut]; oS += sc.s[iiOut]; cntO++ }
                    val iiIn = idx(ax + tx * f - nxs[s] * (off * 2.5f), ay + ty * f - nys[s] * (off * 2.5f), w, h)
                    if (iiIn >= 0) { iL += sc.g[iiIn]; iS += sc.s[iiIn]; cntI++ }
                    k += 3
                }
                if (cntO >= 4 && cntI >= 4) {
                    val avgOutL = oL / cntO; val avgOutS = oS / cntO
                    val avgInL = iL / cntI; val avgInS = iS / cntI
                    val paperContinuesOut = avgOutL >= inL - 10f && avgOutS < 28f && avgInL >= inL - 35f
                    val photoBorderInside = avgOutS >= 34f && avgInL >= 135f && avgInS < 28f
                    if (paperContinuesOut || photoBorderInside) {
                        internalPenalty += 0.12f
                    }
                }
            }
            internalPenalty = internalPenalty.coerceAtMost(0.30f)
        }
        val size = if (area in 0.25f..0.92f) 1f else 0.7f
        val bright = ((inL - 80f) / 80f).coerceIn(0f, 1f)   // gentle prior; glare must not win over edges
        var total = (0.42f * edge + 0.22f * contrast + 0.08f * uni + 0.22f * shape + 0.06f * bright) * size - internalPenalty
        var touching = 0
        for (i in 0 until 4) {
            if (xs[i] < 0.01f * w || xs[i] > 0.99f * w || ys[i] < 0.01f * h || ys[i] > 0.99f * h) touching++
        }
        total -= 0.11f * touching
        return total.coerceIn(0f, 1f)
    }

    private val DIRS = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, -1 to -1, 1 to -1, -1 to 1)

    /** Moves each corner by at most 5 px (3 px steps, then 1 px) while the score improves. */
    private fun polish(sc: Scene, q0: FloatArray, s0: Float): FloatArray {
        var q = q0.copyOf()
        var best = s0
        for (r in 0 until 2) {
            val step = if (r == 0) 3f else 1f
            for (i in 0 until 4) {
                for ((dx, dy) in DIRS) {
                    val t = q.copyOf()
                    t[2 * i] += dx * step; t[2 * i + 1] += dy * step
                    if (hypot(t[2 * i] - q0[2 * i], t[2 * i + 1] - q0[2 * i + 1]) > 5f) continue
                    val s = score(sc, t)
                    if (s > best + 1e-4f) { best = s; q = t }
                }
            }
        }
        return q
    }
}
