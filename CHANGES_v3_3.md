# VM Doc Scanner – v3.3 changes

Composer
1. Resize handle icon is now a diagonal (top-left <-> bottom-right) double arrow.
2. Rotate slider removed (rotate with the on-picture handle).
3. "Full screen" button now works: Fit to page (biggest size inside margins, same proportions, centred).
4. Text box: tap Edit icon or double-tap to edit text. Box height follows wrapped text. Corner handle scales
   box + text together; side handle changes width only (text re-wraps). Export uses the same layout
   (processing/TextBoxLayout.kt), so saved page = what you see.

Camera / filters
5. Capture JPEG quality 100, lossless-ish re-save, editor preview 2200 px (was 1500).
6. All colour/gray filters get a luminance unsharp-mask (crisp text). Remove Shadow rebuilt: fine
   paper-brightness map (160 px grid) + floor so dark content is not washed out.

Export: format chips read only PDF / JPEG / PNG. JPG/PNG exports now carry DPI metadata.

Passport sheet
7. Photo size and Sheet size are dropdowns; "Custom" shows width/height with in / cm / px.
8. Real DPI setting (chips + number). Sheet is rendered at that DPI and DPI is written into the file
   (JPEG JFIF density / PNG pHYs). Buttons: Save sheet as JPEG / PNG straight to gallery.

Image quality (round 2)
9. downscale(): big reductions in exact 2x steps (true averaging) – used by decode, import, editor preview,
   thumbnails. Less jagged / soft text.
10. denoiseDark(): edge-preserving 3x3 sigma filter, only on dark / shadow areas, before the lighting
    correction (which amplifies noise). Memory: 3 spare rows only.
11. android:largeHeap="true" in the manifest (large photos + filters).
12. warpPerspective: bicubic (Catmull-Rom) sampling, run in parallel bands on all CPU cores; if the page must be
    reduced >1.5x the source is first averaged down (no skipped pixels).

# v3.4 fixes (on top of v3.3)
- v3.3 did not compile: ImageProcessor.kt had lost 14 functions (downscale, solveHomography, detectCorners,
  detectCornersSync, paintWhiteSpots, refineQuadByLines, fitLine, boxBlur3, erode3, largestRegion,
  extremeCorners, isSensibleQuad, ...). All restored; downscale() rewritten with exact 2x averaging steps
  as v3.3 intended.
- Composer "Fit to page" for text now also respects page height (text never runs off the page).
- Verified: full `gradle assembleDebug` build passes (Gradle 9.3.1, AGP 9.1.1, KSP 2.3.6, SDK 36).

## v3.5 (2026-11-03)
1. HD: corner crop ab 4096px tak ki photo se hota hai (pehle 3200), warp maxEdge 4096 (pehle 3000). Page ~30% zyada pixels.
2. Saaf syahi: Magic Color / Remove Shadow / Auto / Grayscale mein naya inkBoost (image ke sabse gehre 0.5% ko near-black, mid-tone gamma, colored ink vivid). Paper safed hi rehta hai.
3. PDF export button: "Save to Files" (Documents), images Gallery mein.
4. Editor filter panel compact (thumbnails 56x70dp).
5. Adjust aur Rotate tab mein Reset button.
6. Signature: bada pad, pen width, 3 color, undo, signature save/reuse; page par layer (ungli se move, do ungli se resize, size slider, delete). Save full resolution par.
7. "Cover Brush": width slider, 5 color (white, black, blue, red, yellow highlight), undo/clear; full resolution par save.

## v3.6 (2026-11-03)
1. Composer text box: box = exact text size (auto width/height), only rotate + resize handles on the box; delete moved to toolbar. New format bar: 7 fonts, Bold/Italic/Underline, align L/C/R, size -/+, 7 colours. Exported page uses the same layout (TextBoxLayout.fit/draw).
2. Camera: batch only (Single/Batch chips removed). Smaller shutter (66dp ring). Last photo thumbnail + count badge on the camera screen; tap or "Review" opens the filter screen. Gallery + phone-camera as small labelled icons.
3. Filter screen (BatchReview) redesigned OKEN-style: cropped + filtered page large in a pager (1/n arrows), editable doc name, Done; filter strip with real previews; "Apply to all pages" checkbox; Retake / Add / Left rotate / Crop / Delete.
4. Document screen: Select mode (top icon, bottom button or long press). Tap order = number badge. Selected pages: Save to Gallery (JPEG), Share, Export (PDF etc. with only those pages), Delete. "Tap to add new pages" tile + Add button: new batch is appended to the same document.
5. Settings: About card with app name, version (3.6, code 36), description.

## v3.7 (2026-11-03)
- Signature: full-screen signing pad; every saved signature kept in a list (filesDir/signatures), tap to place, x to delete. Old my_signature.png migrated.
- True page ratio: warpPerspective estimates the real width/height from the 4 corners (Zhang-He, focal length solved), snaps to A4/Letter/Legal/ID within 3%. Tilted photos no longer squash/stretch.
- Camera preview FIT_CENTER in its own area (top bar | 4:3 preview | controls), nothing cropped or stretched; live outline mapping updated.
- Double inset gap removed app-wide (consumeWindowInsets in MainActivity). Filter screen: smaller filter thumbnails and action bar, bigger image.
- Remove Shadow: per-channel paper division + neutralise near-grey pixels (no blue haze), satBoost 0.1, dilate 3.
- Update without uninstall: fixed signing key vmdoc-stable.keystore in project root used by the debug signingConfig. versionCode 37 / 3.7. Keep this file in every future zip.

## v3.8 (2026-11-03)
- Page detection: new edge + Hough line detector (CamScanner style) works with white paper on light background; competes with colour-region detector. If no page border is visible, the page is still de-skewed/de-keystoned from the tilt of heading bars / borders / rules.
- Camera: removed the separate "Review batch" button (thumbnail with count opens the filter screen).
- Signatures: any number of signatures per page; tap to select, drag/pinch/slider to resize, delete removes the selected one.
- Composer text: new text starts readable (48 size, shrunk to page width if long), box = text size; alignment buttons removed; placeholder localised.
- versionCode 38 / versionName 3.8, same stable keystore.
## v3.9 (2026-11-04)
- Camera: AUTO capture (page held steady ~1.2 s -> photo, ring shows progress; same page is not shot twice). AUTO button in top bar to turn it off.
- Camera: tap anywhere on the picture = focus there + take photo. Shutter focuses on the centre before shooting (sharper text).
- Camera: Gallery / phone-camera labels removed (icons only); "Align document within frame" pill removed.
- Camera preview fills the whole area (FILL_CENTER); outline mapping updated. The photo itself is never stretched.
- Filter screen: X-ray scan animation (light sweeps top to bottom, page becomes straight above it), once per page. Preview 2000 px (was 1400).
- Warp: page ratio estimate limited to ±25 % of the measured sides, so a bad estimate cannot stretch the page.
- New PageViewer screen: tap a page in a saved document -> opens large, swipe pages, pinch / double-tap zoom, pan; Edit button opens the edit screen.
- Document page grid and Library thumbnails use Fit (whole page, real proportions) instead of Crop.
- versionCode 39, versionName 3.9.

## v4.0 (2026-11-07)
- Auto crop restored: the green boundary shown in the camera at the moment of capture (auto, tap or shutter) is passed to the page as its crop. The full-resolution detector only replaces it when it agrees within 6 %; otherwise the live boundary is used. Warp keeps the real page proportions (no stretching).
- versionCode 40, versionName 4.0.

## v4.1 (2026-11-07)
- Auto capture waits for a clear scan: page still ~1 s, text sharp (Laplacian variance of the page area >= 88 % of its best for 3 frames, minimum 30), light OK (mean 45-240), then focus is locked on the page centre and only then the photo is taken. If the lens never reports focus lock, the 2nd try shoots on sharpness alone. Ring = 70 % steadiness + 30 % clarity.
- Live analysis frame 400 px (detection still 220 px) for the sharpness check.
- Filter screen: pinch / double-tap zoom and pan on the page; swipe between pages works when not zoomed.
- versionCode 41, versionName 4.1.

## v4.2 (2026-11-07)
- Glare / shiny surface: near-white colourless spots (>= 246 on all channels) are a "glare mask". Edge pixels touching glare get no Hough vote, a quad that is > 50 % glare is rejected, and a bright Otsu region that is > 40 % glare is not taken as paper.
- Live camera detection now uses the same straight-edge check as the photo detector (detectCornersLive: Otsu region + detectByLines at 260 px, 8 lines per direction).
- Same page not shot twice: a 16 x 16 content fingerprint (pageSignature) of the last shot page; auto capture waits until the page in view differs (signatureDiff >= 0.45) or no page was seen for 1.5 s. A tap capture also marks the page as shot. (Old rule: 8 s / corner distance, reset after ~0.3 s without a page, so a new angle re-shot the page.)
- refineQuadToEdges: the auto outline (detector or live boundary) is snapped onto the paper's real edges in the full photo (48 probes per side, robust line fit, corners may move <= 4 % of the photo; glare edges skipped). The warp then makes it a rectangle with the estimated true ratio (same warp for manual crop).
- Sharpen without halos: unsharp result clamped to the 3 x 3 local min/max, so no grey rim / shadow around letters.
- versionCode 42, versionName 4.2.

## v4.3 (2026-11-07)
- User report: v4.2 edge detection worse than v4.1. Reverted to v4.1 detection: glare mask off, live camera back to detectCornersSync(220), no refineQuadToEdges snap (functions kept, unused).
- Kept from v4.2: same-page fingerprint (no repeat capture after angle change), tap marks page as shot, halo-free sharpen.
- versionCode 43, versionName 4.3.

## v4.4 (2026-11-07)
- Glare balance (user's idea): every analysis frame measures the share of blown-out pixels (all channels >= 250). Above 2 % the camera exposure compensation goes one step down (max about -2 EV, at most every 0.45 s); below 0.4 % it steps back up to 0. Auto capture waits while brightness changes. Edge detection itself unchanged (v4.1 logic).
- versionCode 44, versionName 4.4.

## v4.5 (2026-11-07) - user's "Sudhar Yojana" plan
- STEP 1: portrait lock (AndroidManifest).
- STEP 2: ImageProcessor.documentConfidence() as in the plan (corner angles 55-125, side ratio 0.5-2, edge support per side, frame-touch penalty).
- STEP 3: live gate: ok = detection && conf >= 0.50 (otherwise no outline); auto capture needs confStreak >= 8 frames with conf >= 0.65; steady 0.02, sharp >= 50, light 70..235, focus bypass after 3 fails, throttle 110 ms.
  DEVIATION: live detector stays detectCornersSync (v4.1). The plan asked for detectCornersLive, which is what the user found worse in v4.2.
- STEP 4: pickBestCorners() (detector vs live hint by confidence; both < 0.5 -> "edges not found", whole photo, Toast). Used in addCapturedImage, gallery import, single capture. refineQuadToEdges result kept only if it raises confidence by > 0.02 (conservative, v4.2 lesson).
- userNotification is now actually shown (Toast in MainAppContent); it was never displayed before.
- STEP 5: BatchReview red "Check edges" badge on failed pages (tap -> corner editor); Done asks once if any page failed.
- STEP 6.1: importPhoto rewrites the file only when EXIF says rotated, quality 95.
- STEP 7.1: debug overlay: long-press the camera to show conf / streak / sharp / light / glare.
- Not done: 6.2 allocation reuse, 6.3 snap setting, part 8 (OpenCV / ML Kit).
- versionCode 45, versionName 4.5.

## v4.6 (2026-11-07) - user request
- Live camera detection uses detectCornersLive (Otsu + Hough lines) again, but only behind the v4.5 documentConfidence gate (ok needs conf >= 0.50, capture needs 8 frames with conf >= 0.65). User asked for this; remove again if the device test is worse.
- versionCode 46. v4.5 was not shipped separately; everything from v4.5 is in this build.

## v4.9 (2026-11-07)
- Book scan: Done दबाने पर batch के सभी scanned images एक ही pixel size के बनते हैं (batch के pages का median आकार)। दूर/पास से ली गई photo अब छोटी-बड़ी नहीं होगी।
- जिस page का आकार median से 8% के भीतर है, वह ठीक common size पर; बिल्कुल अलग आकार वाला page (रसीद, ID) अपना आकार रखता है, सिर्फ़ उसी चौड़ाई पर scale।
- Existing document में pages जोड़ने पर पुराने pages का आकार भी गिना जाता है।
- PDF tool, detection, camera में कोई बदलाव नहीं।
