# See the recipe's PDF before sharing (v0.2.10) — short design

**Why:** the owner wants to see what the shared PDF looks like ("just to see pdf format") without
having to send it to someone first.

**Goal:** a View PDF button on the recipe page opens a preview screen inside Cookbook showing the
exact PDF that Share sends, page by page, with Share right there.

**Non-goals:** changing what goes in the PDF or its layout, saving it to Downloads, printing,
previewing several recipes at once.

**Anti-goal:** a preview that differs from the file people actually receive.

## Decided with the owner
- **In the app, not the phone's PDF viewer** (option B). The owner chose it over opening the
  phone's own viewer, which would have been the smaller change.

## Approaches
1. **Open the PDF in the phone's own PDF viewer** (`ACTION_VIEW`): rejected by the owner (B chosen).
2. **Preview screen that draws the real PDF file with Android's built-in `PdfRenderer`**: chosen.
   It is offline, needs no new library, and shows the very file Share sends.
3. Re-draw the recipe in Compose to look like the PDF: rejected, because it would drift from the
   real file (anti-goal).
4. Bundle a PDF viewer library or pdf.js in a WebView: rejected. It is large and adds nothing that
   approach 2 lacks.

## The screen
```
 ←  Chole                      2 pages
 ┌──────────────────────────────────┐
 │  ░░░░░░░░ grey backdrop ░░░░░░░░ │
 │   ┌──────────────────────────┐   │
 │   │ [photo]                  │   │
 │   │ Chole                    │   │
 │   │ INGREDIENTS ...          │   │  ← page 1, white, soft shadow
 │   └──────────────────────────┘   │
 │   ┌──────────────────────────┐   │
 │   │ METHOD ...               │   │  ← page 2
 │   └──────────────────────────┘   │
 ├──────────────────────────────────┤
 │          [ ⇪  Share ]            │
 └──────────────────────────────────┘
```
- **Top bar:** back arrow, the recipe name, the page count ("1 page" / "2 pages").
- **Pages:** stacked top to bottom, each fitted to the screen width (at most 640dp wide when the
  phone is sideways, as elsewhere in the app), scrolled with a finger.
- **Zoom:** pinch to zoom and drag around; double-tap zooms in, double-tap again goes back to fit.
- **Share button** at the bottom: opens the same share menu as the recipe page, with the file
  already made, without making it again.
- **Colours:** the pages are always light (the PDF is); the bar and backdrop follow the app theme.

## Builder's calls
- **Button:** a new round white button on the recipe photo, left of Share:
  `←  …  [View PDF] [Share] [Delete] [Edit]`. Phosphor "file-text" (Light) icon, added through
  `tools/assets/build_icons.py`; description "View PDF".
- **Navigation:** a new `PdfPreviewDest(id)` route; the preview screen makes the PDF itself, using
  the same `RecipeExporter` (`RecipeSharer`) as Share, so both show and send the same file.
- **While it's being made:** a spinner in the middle of the screen.
- **If it fails:** the "Couldn't make the PDF" message, then back to the recipe.
- **Drawing pages:** `PdfRenderer` behind a small interface (page count, draw page N at a width), so
  tests can use a fake. Pages are drawn only when they scroll into view, at a pixel width that stays
  sharp at moderate zoom without holding many large bitmaps.
- **The file:** stays in `cache/share/`, as today; making a new PDF (preview or Share) replaces it.
- **Testing:** the ViewModel with a fake exporter and fake page source (making, pages ready, failure,
  Share reuses the made file) and a Robolectric screen test with fake pages. Robolectric can't write
  real PDFs, so the real preview is checked on the phone.
- **Version:** 0.2.10, versionCode 12.
