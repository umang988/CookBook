# PDF preview Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a View PDF button on the recipe page opens an in-app screen showing the exact PDF that Share sends, page by page, with pinch zoom and a Share button.

**Architecture:** a new `PdfPreviewDest(id)` screen whose ViewModel makes the PDF with the existing `RecipeExporter` (`RecipeSharer`), opens it through a small `PdfPages` interface (real one: Android `PdfRenderer` over `contentResolver.openFileDescriptor(uri)`), and hands pages to a stateless Compose screen that draws them lazily. Zoom maths lives in a pure `PageZoom` value so it can be unit-tested.

**Tech Stack:** Kotlin, Jetpack Compose (BOM 2025.12.01), Navigation Compose 2.9.6 type-safe routes, lifecycle 2.10, Robolectric tests. No new libraries.

**Spec:** `docs/superpowers/specs/2026-12-09-pdf-preview-design.md`

## Global Constraints

- No new dependencies; offline only.
- Pages always white (the PDF is light); top bar, backdrop and Share bar follow the app theme.
- Failure copy is exactly "Couldn't make the PDF" (reuse `DetailViewModel.SHARE_FAILED`), then back to the recipe.
- Button description exactly "View PDF"; placed left of Share: `← … [View PDF] [Share] [Delete] [Edit]`.
- Page count copy: "1 page" / "N pages". Each page's description: "Page 1 of 2".
- Pages at most 640dp wide (sideways too).
- Version 0.2.10, versionCode 12.
- Build/test from bash: `. ./env.sh && ./gradlew testDebugUnitTest` (not a git repo, so no commits; the ledger in `.superpowers/sdd/2026-12-09-pdf-preview/progress.md` stands in).

## Review Focus

1. Share tapped before the PDF is ready → nothing happens (no crash, no empty share menu). Test in Task 1.
2. Leaving the screen while a page is still being drawn → no crash; the renderer is closed once and later draws return null. Task 1 (close test) + `RendererPdfPages` returns null after close.
3. The recipe was deleted (or id is unknown) → "Couldn't make the PDF" and back, not an endless spinner. Test in Task 1.
4. Zoomed in → can still reach every edge of every page, and cannot drag the pages off screen. Tests in Task 2.
5. Dark mode → pages still white, bar text readable. Checked by screenshot in Task 3 Step 7.

---

### Task 1: Page source + preview ViewModel

**Files:**
- Create: `app/src/main/java/com/homecookbook/app/data/PdfPages.kt`
- Create: `app/src/main/java/com/homecookbook/app/ui/pdf/PdfPreviewViewModel.kt`
- Modify: `app/src/main/java/com/homecookbook/app/AppContainer.kt` (add `pdfOpener`)
- Test: `app/src/test/java/com/homecookbook/app/ui/PdfPreviewViewModelTest.kt`

**Interfaces:**
- Produces:
  - `interface PdfPages : Closeable { val pageCount: Int; fun aspect(index: Int): Float /* height ÷ width */; fun render(index: Int, widthPx: Int): Bitmap? /* null once closed */ }`
  - `fun interface PdfOpener { fun open(uri: Uri): PdfPages }`
  - `class RendererPdfPages(fd: ParcelFileDescriptor) : PdfPages` — `PdfRenderer`; every method `synchronized` on one lock (PdfRenderer allows one open page at a time); `render` fills white then `RENDER_MODE_FOR_DISPLAY`, ARGB_8888, height = width × aspect; `close` is idempotent.
  - `AppContainer.pdfOpener: PdfOpener` = `RendererPdfPages(contentResolver.openFileDescriptor(uri, "r")!!)`
  - `data class PdfPreviewUiState(val title: String = "", val making: Boolean = true, val aspects: List<Float> = emptyList(), val failed: Boolean = false, val shareUri: Uri? = null)` — `aspects` has one entry per page.
  - `class PdfPreviewViewModel(recipeId: Long, recipes: RecipeRepository, exporter: RecipeExporter, opener: PdfOpener) : ViewModel` with `val state: StateFlow<PdfPreviewUiState>`, `suspend fun page(index: Int, widthPx: Int): Bitmap?` (on `Dispatchers.IO`; null before ready), `fun share()` (no-op unless ready), `fun shareHandled()`, `onCleared()` closes the pages.

- [ ] **Step 1: Write the failing tests** (Robolectric, same setup as `DetailViewModelTest`: in-memory db, `UnconfinedTestDispatcher` main, `awaitState`; a `FakePages(count, closed flag)` whose `render` returns `Bitmap.createBitmap(widthPx, (widthPx * 842 / 595f).toInt(), ARGB_8888)`)

```kotlin
@Test fun `makes the PDF and lists its pages`()          // title "Aloo jeera", aspects == listOf(842/595f, 842/595f), opener got fakeUri, !making, !failed
@Test fun `a failed export marks the preview failed`()  // exporter { error("disk full") } -> failed, !making
@Test fun `an unknown recipe fails instead of spinning`() // recipeId = 999 -> failed
@Test fun `share hands over the file already made`()    // share() -> shareUri == fakeUri, exports == 1; shareHandled() -> null
@Test fun `share before the PDF is ready does nothing`() // exporter gated by CompletableDeferred; share() while making -> shareUri stays null after gate completes
@Test fun `pages are drawn at the asked width`()        // runBlocking { vm.page(1, 300) }!!.width == 300
@Test fun `leaving the screen closes the PDF`()         // ViewModelStore + ViewModelProvider(store, viewModelFactory { initializer { vm } }); store.clear() -> fake.closed
```

- [ ] **Step 2: Run, expect compile failure** — `./gradlew testDebugUnitTest --tests '*PdfPreviewViewModelTest*'` → unresolved `PdfPreviewViewModel`.
- [ ] **Step 3: Implement `PdfPages.kt` and `PdfPreviewViewModel`.** Work in `init { viewModelScope.launch { … } }`: read the recipe with `observeRecipe(id).first()` (null → failed), `exporter.export`, `withContext(IO) { opener.open(uri) }`; catch non-cancellation exceptions → failed. Wire `pdfOpener` into `AppContainer`.
- [ ] **Step 4: Run the tests** — same command → 7 pass; then full `./gradlew testDebugUnitTest` → 0 failures.
- [ ] **Step 5: Ledger** — note Task 1 done with test counts.

### Task 2: Zoom maths

**Files:**
- Create: `app/src/main/java/com/homecookbook/app/ui/pdf/PageZoom.kt`
- Test: `app/src/test/java/com/homecookbook/app/ui/PageZoomTest.kt` (plain JUnit)

**Interfaces:**
- Produces: `data class PageZoom(val scale: Float = 1f, val offset: Offset = Offset.Zero)`; screen point = local × scale + offset (transform origin top-left). Methods, each returning a new clamped `PageZoom`:
  - `fun zoomed(factor: Float, centroid: Offset, pan: Offset, size: Size): PageZoom` — keeps the content under `centroid` under it, then adds `pan`.
  - `fun panned(pan: Offset, size: Size): PageZoom`
  - `fun toggled(at: Offset, size: Size): PageZoom` — at scale 1 → `DOUBLE_TAP` centred on `at`; otherwise back to `PageZoom()`.
  - `companion object { const val MAX = 4f; const val DOUBLE_TAP = 2.5f }`; scale clamped to 1..MAX; offset clamped to `[size × (1 − scale), 0]` per axis.

- [ ] **Step 1: Write the failing tests** (size = `Size(400f, 800f)`)

```kotlin
@Test fun `scale stays between 1 and 4`()                 // zoomed(10f,…).scale == 4f; zoomed(0.1f,…).scale == 1f
@Test fun `the point under the fingers stays put`()       // PageZoom().zoomed(2f, Offset(100f,100f), Offset.Zero, size) == PageZoom(2f, Offset(-100f,-100f))
@Test fun `cannot drag past the page edges`()             // PageZoom(2f, Offset.Zero).panned(Offset(50f, 50f), size).offset == Offset.Zero; panned(Offset(-1000f,-1000f)).offset == Offset(-400f,-800f)
@Test fun `double tap zooms in at the tap and back out`() // PageZoom().toggled(Offset(200f,400f), size) == PageZoom(2.5f, Offset(-300f,-600f)); then toggled(…) == PageZoom()
@Test fun `at full size there is no offset`()             // PageZoom(2f, Offset(-100f,-100f)).zoomed(0.5f, Offset(300f,300f), Offset.Zero, size) == PageZoom()
```

- [ ] **Step 2: Run, expect failure** — `./gradlew testDebugUnitTest --tests '*PageZoomTest*'`.
- [ ] **Step 3: Implement `PageZoom`.**
- [ ] **Step 4: Run** → 5 pass.
- [ ] **Step 5: Ledger.**

### Task 3: Preview screen, button, navigation

**Files:**
- Create: `app/src/main/java/com/homecookbook/app/ui/pdf/PdfPreviewScreen.kt` (`PdfPreviewRoute` + stateless `PdfPreviewScreen`)
- Modify: `app/src/main/java/com/homecookbook/app/ui/Navigation.kt` (`@Serializable data class PdfPreviewDest(val id: Long)`; `DetailRoute(onViewPdf = { nav.navigate(PdfPreviewDest(it)) })`)
- Modify: `app/src/main/java/com/homecookbook/app/ui/detail/DetailScreen.kt` (`onViewPdf` through `DetailRoute(…, onViewPdf: (Long) -> Unit)` → `DetailScreen(…, onViewPdf: () -> Unit = {})` → `PhotoButtons`)
- Modify: `tools/assets/build_icons.py` (add `"file-text"` to LIGHT), `ui/components/CookIcons.kt` (`val Pdf = R.drawable.ph_file_text`, add to `all`)
- Create (generated): `app/src/main/res/drawable/ph_file_text.xml`
- Test: `app/src/test/java/com/homecookbook/app/ui/PdfPreviewScreenTest.kt`

**Interfaces:**
- Consumes: `PdfPreviewUiState`, `PdfPreviewViewModel.page/share/shareHandled` (Task 1); `PageZoom` (Task 2); `RecipeSharer.chooser(uri, title)`; `DetailViewModel.SHARE_FAILED`.
- Produces: `@Composable fun PdfPreviewScreen(state: PdfPreviewUiState, page: suspend (index: Int, widthPx: Int) -> Bitmap?, onBack: () -> Unit, onShare: () -> Unit)`; `@Composable fun PdfPreviewRoute(recipeId: Long, onBack: () -> Unit)`.

Screen layout: `Surface(background)` → `Column`: top bar row (Back icon button "Back", title `titleMedium` one line ellipsized, weight 1; page count `labelMedium` muted) → `Box(weight 1f, backdrop = surfaceVariant-ish)` holding a `LazyColumn` (centered, `widthIn(max = 640.dp)`, 16dp padding, 12dp spacing) of white pages with a 2dp shadow, each `aspectRatio(1f / aspect)`; each page draws its bitmap from `produceState { page(i, (widthPx * 1.5f).toInt().coerceAtMost(2000)) }` and shows nothing until ready → bottom bar with a full-width `Button` "Share" (Share icon), disabled while `making`. While `making`: centred `CircularProgressIndicator` with description "Making the PDF". Zoom: `graphicsLayer(scaleX/Y = zoom.scale, translationX/Y = zoom.offset, transformOrigin = TransformOrigin(0f, 0f))` on the LazyColumn; the parent Box's `pointerInput` reads events in `PointerEventPass.Initial`: with 2+ pointers → `zoomed(calculateZoom(), calculateCentroid(), calculatePan())` and consume (so the list doesn't scroll); with 1 pointer and scale > 1 → `panned(Offset(pan.x, 0f))` without consuming (the list scrolls vertically); a second `pointerInput` with `detectTapGestures(onDoubleTap = { zoom = zoom.toggled(it, size) })`.
Route: `appViewModel(key = "pdf-$recipeId") { PdfPreviewViewModel(recipeId, it.recipes, it.sharer, it.pdfOpener) }`; `LaunchedEffect(failed)` → Toast `SHARE_FAILED` + `onBack()`; `LaunchedEffect(shareUri)` → `startActivity(RecipeSharer.chooser(uri, title))` + `shareHandled()`.

- [ ] **Step 1: Write the failing tests** (Robolectric, `w400dp-h860dp-xhdpi`, `CookbookTheme`, fake `page` returning a white bitmap)

```kotlin
@Test fun `shows the recipe name and page count`()   // title "Chole", "2 pages"; aspects of size 1 -> "1 page"
@Test fun `each page is labelled`()                   // onNodeWithContentDescription("Page 1 of 2") and ("Page 2 of 2") exist
@Test fun `a spinner shows while the PDF is made`()   // making = true -> "Making the PDF" exists; "Share" assertIsNotEnabled()
@Test fun `share and back call through`()             // click "Share" -> onShare called; click "Back" -> onBack called
@Test fun `the recipe page has a View PDF button`()   // DetailScreen(…, onViewPdf = { opened = true }); click "View PDF" -> opened
```

- [ ] **Step 2: Run, expect compile failure** — `--tests '*PdfPreviewScreenTest*'`.
- [ ] **Step 3: Generate the icon** — `python tools/assets/build_icons.py` (needs network); check that only `ph_file_text.xml` is new and the other drawables are unchanged (compare file hashes before/after).
- [ ] **Step 4: Implement the screen, route, navigation and button.**
- [ ] **Step 5: Run** → 5 pass; full `./gradlew testDebugUnitTest` → 0 failures (CookIconsTest covers the new icon).
- [ ] **Step 6: Screenshots** — render the preview (light, dark, sideways `h400dp-w860dp`) with fake pages and the recipe page buttons to PNG (as in earlier sessions: draw `decorView` into a bitmap under `@GraphicsMode(NATIVE)`), look at them: pages white in dark mode, bar readable, five buttons fit on the photo sideways.
- [ ] **Step 7: Ledger.**

### Task 4: Release

**Files:**
- Modify: `app/build.gradle.kts` (versionCode 12, versionName "0.2.10"), `README.md` (one line: 0.2.10 adds **View PDF**), `docs/design.md` (Share section: View PDF button and preview screen; sideways line lists View PDF)

- [ ] **Step 1:** `. ./env.sh && ./gradlew testDebugUnitTest assembleRelease` → 0 failures; copy `app/build/outputs/apk/release/app-release.apk` to `dist/cookbook-0.2.10.apk` and `C:\Users\Umang\Downloads\cookbook-0.2.10.apk`.
- [ ] **Step 2:** Final whole-change review by a fresh reviewer; fix real findings, re-run tests, rebuild.
- [ ] **Step 3:** Update memory; offer to install on the phone (check it's connected, unlocked and not on a call first). The real PdfRenderer path is only checked on the phone.
