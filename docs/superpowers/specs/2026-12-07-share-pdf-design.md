# Share a recipe as a PDF (v0.2.x) — short design

**Why:** the owner wants to send a recipe to someone else (family, friends) to cook from, over
WhatsApp or any other app.

**Goal:** a Share button on the recipe page makes a PDF of the recipe and opens Android's share menu,
so WhatsApp, Gmail, Drive and the rest all work, offline.

**Non-goals:** sharing as plain text, sharing several recipes at once, importing a shared PDF back,
choosing what goes in the PDF.

**Anti-goal:** a PDF that shows the cook's working (planned vs actual). The reader just wants a recipe.

## Decided with the owner
- **Amounts:** the actual amount when one is recorded; otherwise the guessed (planned) amount.
- **Marking guesses:** a guessed amount is shown as `~2 pcs`, with a line at the end of the
  ingredients reading "~ = approximate amount". The line only appears when at least one guess is shown.
  (From option A, which the owner chose.)
- **Where:** a Share button on the recipe page's top bar, next to Delete and Edit.

## Approaches
1. **Android's built-in PDF writer (`PdfDocument`) drawing on a canvas** — chosen. It is offline,
   needs no new library, and can use the app's bundled fonts.
2. Render HTML in a WebView and print it to PDF — rejected. Android's print API wants its own print
   dialog, so it can't quietly produce a file to share.
3. A third-party PDF library (e.g. iText) — rejected. It is large, and its AGPL licence doesn't suit a
   future Play Store app.

## The PDF
- A4 portrait.
- Light colours always, whatever theme the phone uses, because it gets printed and forwarded.
- Same type as the app: Fraunces for the name and section labels, Inter for text, green
  (`#1E5B3A`) for step numbers.
- Content, in this order:
  - The cover photo, if any, full text width at 16:10.
  - The name.
  - The description.
  - A stats line, for example "Serves 3 · Makes 1.1 kg".
  - INGREDIENTS: each row is "name, states" on the left and the amount on the right; an ingredient
    with no amount shows nothing on the right.
  - METHOD: numbered steps.
  - NOTES: only when there are notes.
- Long recipes flow onto more pages, and a block is never split mid-line.
- Each page has a small footer: "Cookbook · page 1 of 2".
- File name: the recipe name with characters files can't hold removed, plus `.pdf` (e.g.
  `Aloo jeera.pdf`). Untitled recipes are `Recipe.pdf`. WhatsApp shows this name.

## Builder's calls
- **Where the PDF is made:** off the main thread, in the recipe page's ViewModel.
- **While it's being made:** a small spinner replaces the share icon.
- **If it fails:** a short "Couldn't make the PDF" message.
- **Where the file goes:** a `share/` folder in the app's cache. The folder is emptied before each
  new file, so old PDFs don't pile up.
- **How other apps read it:** through the existing FileProvider, which gets a new `share/` path.
- **What is sent:** `ACTION_SEND` with type `application/pdf`, read permission granted, and the
  recipe name as the subject. It goes through a chooser titled "Share recipe".
- **Icon:** Phosphor "share-network" (Light), added through `tools/assets/build_icons.py`.
- **Testing:** the content rules are pure Kotlin and unit-tested: which amount is shown, the "~"
  mark, the note line, the stats line and the file name. The PDF itself is checked by a test that
  writes one and reads back its page count, if Robolectric can write PDFs; if it can't, by opening
  the PDF on the phone.
