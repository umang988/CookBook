# Import a recipe from a photo or PDF — design

Status: written 2026-12-09; owner answered the builder-check questions ("a) a)": reworded-steps retry, auto-remove
unused import-made ingredients). Approved by the owner 2026-12-09 ("ok").

## Intent
Owner asked: "Can we have import functionality, which can fetch data & create a recipe", showing a phone screenshot of a
typed web recipe (Plum Cake: photo, description, servings, 7 ingredients, 5 direction paragraphs).
Then: "I will upload file either image or pdf". Kinds of file they expect (their pick of the options offered): clean typed
pages, **handwritten notes or busy magazine pages**, in **English and Hindi**. One file at a time; not a bulk migration.
Why (inferred, not stated): save typing recipes that already exist somewhere else.

How it gets read (owner's decision after the options): an online AI reads the file, using **Google Gemini's free plan**
with the owner's own key ("yes" to "plan it with Gemini's free plan"). The owner asked about free options because Claude's
API is paid; DeepSeek was considered (paid API, picture reading new) and Gemini chosen.

## Goals
- From the app, pick a picture or a PDF holding one recipe; a few seconds later it is a recipe in the cookbook, opened in
  the editor so the owner can check and fix what was read.
- Reads typed, handwritten and magazine-style pages, English and Hindi (Gujarati script works too since Gemini reads it).
- Ingredients land on the built-in list wherever one fits ("all-purpose flour" → Refined flour, "plums" → Plum), with the
  amount in the first amount box ("How much?") and prep words ("softened", "sliced") as prep states.
- Free to run: the owner's Gemini key on the free plan, no billing.
- Plain-words messages when it can't work: no internet, wrong key, free limit used up for today, no recipe found.

## Non-goals (v1)
- No bulk import (many files at once) and no "several recipes in one PDF" splitting: one file = one recipe.
- No "Share to Cookbook" from Gallery/WhatsApp/Files; import starts inside the app. (Easy follow-up if wanted.)
- No photo taken from the file: the dish photo in a screenshot is not cropped out; the owner adds photos as today.
- No labels filled by the AI (meal/course/main ingredient). Veg/non-veg already works out itself from the ingredients.
- No Claude/DeepSeek reader yet. The reader sits behind one small interface so another can be added later.
- No translation: text stays in the language of the file (see "My calls").
- No camera capture inside the import flow (the owner can take a photo with the camera app and pick it).

## Anti-goals (would be a failure even if it "works")
- The app using the internet for anything other than an import the owner started. No analytics, no background calls.
  (Changed by the owner 2026-12-11: Settings › App updates also asks GitHub for a newer version each time Settings opens;
  see docs/superpowers/specs/2026-12-11-app-updates-design.md.)
- Losing or changing existing recipes. Import only ever adds one new recipe.
- Inventing content: the AI must copy what the file says (amounts, temperatures, steps), not "improve" or fill gaps.
  Example: the Plum Cake file says 190 °C in one step and 175 °C in another, and 14 servings vs "Makes 6 servings";
  both stay as written for the owner to fix. The one exception is the reworded-steps retry below (owner's choice), which
  still keeps every amount, temperature and time.
- The key leaking: never in the zip backup, never in logs, never in the shared PDF.
- A half-made recipe after a failure: either a full recipe is saved or nothing is.

## Constraints (from the project)
- Android app, Kotlin + Jetpack Compose, Room DB v6, minSdk 26, no network code today and **no INTERNET permission**
  (README/design.md say "offline, no server"). This adds `android.permission.INTERNET`, used only by import.
- Hand-wired dependencies in `AppContainer`; settings in `SettingsStore` (SharedPreferences "settings", which Android
  cloud backup and device transfer include via `res/xml/data_extraction_rules.xml` / `backup_rules.xml`).
- Ingredients: every recipe line points at an `ingredients` row (built-in `builtInKey` or the owner's own).
  2,026 built-in names (~27 K characters) with other names/aliases; `IngredientIndex` matches name or alias exactly.
  `IngredientRepository.addIngredient(name)` makes an own ingredient; `addState(ingredientId, name)` makes/reuses a prep
  state and offers it for that ingredient. 76 built-in prep states.
- Amounts: `Amount(qty, MeasureUnit)` with units g, kg, ml, l, tsp, tbsp, cup, pcs, clove, slice, katori, glass, handful,
  pinch, to taste. `QuantityText.parse` reads "1 1/4", "½", "1.5".
- Editor autosaves every change; `EditDest(id)` edits a saved recipe; `RecipeRepository.save(Recipe)` stores a whole recipe.
- Owner's standing decisions: no "guess/perfect" marks anywhere; both amounts exist, first amount is the planned one;
  Back button and title on one line on every page (`BackTitleRow`); never keep a text field focused when done.
- Tests: Robolectric unit tests + screenshots; the real network call can only be checked with the owner's key.
- Git: one commit per released version ("Cookbook X.Y.Z (versionCode N)" + tag), dist/ and .superpowers/ stay out.

## Approaches considered
1. **Online AI reads the file — Gemini free plan (chosen by the owner).** App sends the picture/PDF + instructions to
   Gemini, gets back the recipe as structured data, then matches ingredients on the phone. Reads handwriting and messy
   layouts, Hindi and Gujarati. Needs internet during import, a free key from Google AI Studio, and a daily request limit
   (Google doesn't publish it; reports range from ~20 to far more per day). On the free plan Google may use what is sent to
   improve its products.
2. Claude reads the file: same shape, best-known quality, but paid (~₹4–5 per page) with prepaid credit. Owner preferred
   free. Kept possible later by the reader interface.
3. Free on-phone text reader (Google ML Kit) + my own rules to split text into ingredients/steps: free and offline, but
   can't read handwriting (a stated need) and rule-based splitting breaks on unusual layouts. Ruled out.
4. Both readers (on-phone for typed, AI for the rest): twice the work, two qualities of result. Ruled out.
5. DeepSeek: API is paid (cheap) and its picture reading is new (Aug 2026) with small image size caps. Ruled out by owner.

## What the owner will see

### Starting an import
Home's round **+** button opens a small sheet instead of going straight to the editor:

```
┌──────────────────────────────────────┐
│  New recipe                          │
│  ✎  Type it in                       │
│  ⇪  Import from a photo or PDF       │
└──────────────────────────────────────┘
```
"Type it in" opens the editor exactly as + does today. "Import from a photo or PDF" opens the phone's file picker
(pictures and PDFs). The empty-cookbook screen's "add your first recipe" button does the same as +.

### First time: no key yet
Picking "Import…" without a saved key opens the **AI import** setup page first (same page as Settings → AI import):

```
←  AI import
   The app sends the photo or PDF you pick to Google's Gemini,
   which reads the recipe. Only then does the app use the internet.

   Get a free key
   1. Open aistudio.google.com and sign in with your Google account
   2. Tap "Get API key", then "Create API key"
   3. Copy the key and paste it here
   Don't add a card or billing: without it the key stays free.

   [ Paste your key  AIza…              ]   (shown as dots, eye icon to show)
   [ Open Google AI Studio ]   [ Save ]
```
Save checks the key with one tiny request; wrong key → "Google didn't accept this key. Check it was copied fully."
After saving from this first-time path, the file picker opens next.

### Reading
After a file is picked: a full page with the picture (or "PDF · 2 pages"), a spinner and
"Reading your recipe… this can take up to half a minute", and a Cancel button. Back = Cancel. Leaving the app during
reading is fine: the result is used when it arrives if the page is still open.

### Result
Success: the recipe is saved and the **editor opens on its Details page**, with a message at the bottom:
"Read from your file. Check everything before cooking." plus, when some ingredients weren't on the list,
"Added to your ingredients: Plum jam, Kirsch". Done/close in the editor goes to the new recipe's page (as for a new recipe).

Failures (nothing saved; page shows the message and [Try again] / [Choose another file] / Back):
- No internet: "No internet. Import needs a connection; the rest of the app works without one."
- Free limit: "Google's free limit is used up for now. Try again later or tomorrow."
- Key refused: "Google didn't accept your key." + button to AI import settings.
- No recipe found: "Couldn't find a recipe in this file."
- File too big / unreadable: "This file is too big to send (max 14 MB)." / "Couldn't open this file."
- Anything else: "Something went wrong reading the file. Try again."

### Settings
New section **"AI import"** between "Colour" and "Back up": "Reads recipes from photos and PDFs with Google Gemini."
Shows "Key saved" with [Change] [Remove], or "No key yet" with [Set up]. Opens the AI import page above.

## How the recipe is filled
The AI returns, per file: name, description (intro text), servings (a number or none), steps (one per paragraph or
numbered step, text as written), notes (everything else worth keeping: yield like "1 9-inch tube pan", tips, storage).
Per ingredient line: the text as written, the name as written, a pick from the app's ingredient list (or none), quantity,
unit (only from the app's unit list, or none), prep words, and any leftover note.

On the phone:
- **Ingredient**: the AI's list pick if it is exactly a name on the visible list → that ingredient. Else an exact
  name/other-name match of the name as written (`IngredientIndex` over the same visible list the editor searches, e.g.
  "plums" is an other name of Plum) → that. Else a new own ingredient named as written (first letter capitalised),
  listed in the "Added to your ingredients" message.
- **How close a list pick may be** (prompt rule): the same ingredient, allowing describing words to be dropped — size,
  salted/unsalted, fresh, "large", "organic" ("unsalted butter" → Butter, "large eggs" → Egg). A *different product* is
  not a match: "plum jam" ≠ Plum, "cake flour" ≠ Refined flour (unless the list has that exact item, which the AI then
  picks). No good match → own ingredient.
- **Amount** → the first (planned) amount. Units the app has map directly ("cups" → cup, "teaspoon" → tsp, "eggs" with
  no unit → pcs). A unit the app doesn't have ("1 can", "2 sticks", "8 oz") → no amount on the line, and the line as
  written goes into the recipe's Notes (below). Nothing is silently converted. Actual amount stays empty.
- **Prep words** → prep states by exact name ("softened"; "pitted and sliced" → states "pitted", "sliced", both built
  in). The chosen states must show as selected when the owner opens that line in the editor's sheet (use `addState` to
  offer a built-in state for the ingredient if it isn't offered already). No new prep states are created by import.
- **Anything that didn't fit goes into the recipe's Notes, where it is visible and editable.** (An ingredient line's own
  `note` field is stored but shown nowhere in the app, so it is not used.) The Notes get, after whatever notes the file
  had, a block:
  ```
  Ingredients as written in the file:
  • 2 sticks butter, cold and cubed
  • 1 can chickpeas (400 g), drained and rinsed
  ```
  listing only the lines where something was dropped: an amount in a unit the app lacks, prep words that aren't a prep
  state, extra words, or a list pick whose name differs beyond plural/case from what was written ("unsalted butter").
  Lines that came over whole (amount, unit, states, name) aren't listed. No block when nothing was dropped.
- Headings inside the ingredient list ("For the dough:", "For the topping:") are not lines. The app has no ingredient
  sections, so when the file has headings the as-written block lists the **whole** ingredient list as written, headings
  included, to keep which part each ingredient belongs to. Duplicates (same ingredient twice) stay as two lines.
- Name empty → "Imported recipe". Servings not a whole number or unclear → empty.
- Labels: none set; Veg/Non-veg shows automatically from the ingredients as today.

## When Google won't copy the text (owner decided: retry with reworded steps)
Gemini can refuse to repeat published text word for word (copyright protection; the answer ends with finish reason
`RECITATION` or is blocked). A screenshot of a recipe website or magazine is the likeliest case. Then:
1. The app asks once more, the same file, telling Gemini to write the **description and steps in its own words**, keeping
   every amount, temperature, time and ingredient, and the ingredient lines as before.
2. If that works, the recipe is saved as usual and the message after import adds one sentence:
   "The steps are in Gemini's own words, because Google wouldn't copy them word for word." Shown once with the
   import message; **no lasting mark** on the recipe (owner doesn't want marks).
3. If the retry is refused too: nothing saved, "Google wouldn't read this recipe. You can type it in instead." with
   [Type it in] (opens the editor) and Back.
The retry counts as a second request against the free daily limit.

## Cleaning up ingredients the import added (owner decided: remove them once unused)
Misread or one-off names ("Sugr", "Kirsch") must not stay in the ingredient search for ever. The app today has no way to
remove an ingredient, so import-made ones are marked and removed automatically when nothing uses them:
- New column `ingredients.addedByImport` (Boolean, default false) — **DB version 7** (Room auto-migration 6→7) and
  **backup format 7** (entities are the backup rows, so the mark travels in backups; older backups restore with it false).
- After every recipe save (the editor's autosave too), every delete-forever, and every restore, the app removes
  ingredients that are marked and used by **no** recipe line — recipes in the recycle bin count as using them, so binning
  and restoring a recipe never loses its ingredients. Their prep-state offers go with them (existing cascade).
- Picking such an ingredient by hand in the editor (in any recipe) clears the mark: it is now the owner's own and stays.
- Built-in ingredients and ones the owner added by hand are never removed by this.
- Nothing is shown about it; it just doesn't clutter the list.

## Technical shape (decided by me, owner talks outcomes)
- **Gemini REST call with the app's existing tools**: `HttpURLConnection` (or the platform HTTP stack) + kotlinx
  serialization, no new SDK and no Firebase. Endpoint `generateContent` on `generativelanguage.googleapis.com`, key in the
  `x-goog-api-key` header, JSON-only answer constrained by a response schema (`responseMimeType: application/json` +
  schema). **Builder must check the current Gemini API docs at build time** for the endpoint version, the schema field
  name, and the model id; prefer a "latest Flash" alias that Google keeps pointing at a current free-tier Flash model, so
  model retirements don't break the app. If Google answers "model not found", show "Import needs an app update."
- The picture is sent inline (base64). Pictures are downscaled to at most ~3,000 px on the long side and re-encoded JPEG
  (~85) after EXIF rotation (handwriting needs the detail; keeps uploads small on mobile data). PDFs are sent as
  `application/pdf` as they are. Limit: 14 MB after shrinking (base64 makes it ~19 MB, under Gemini's ~20 MB inline
  request limit).
- The prompt includes the app's unit list, the 76 prep-state names, and **all visible ingredient names (built-in + own,
  names only, ~8 K tokens)** so the AI can pick the exact list name; tokens cost nothing on the free plan. Instructions:
  copy text as written in the file's language, don't invent or correct, ingredient list picks must be exact names or
  empty, only one recipe (the first if there are several), say "no recipe" when there isn't one.
- `RecipeReader` interface (`suspend fun read(file: ImportFile, context: ReadContext): ReadResult`) with
  `GeminiRecipeReader`; a pure `ImportedRecipeMapper` turns the AI answer + ingredient list into a `Recipe` plus the list
  of new ingredient names (unit-testable without network). Errors are a small sealed type mapped to the messages above.
- The key lives in a separate SharedPreferences file (e.g. "secrets") **excluded** from Android cloud backup and device
  transfer, and never in the zip backup. After a phone change the owner pastes the key again. Not encrypted (personal app;
  Android app storage is private) — builder may use stronger storage if it's simple.
- Network work runs off the main thread with a timeout (~60 s read). Cancel cancels the request.
- Saving: new own ingredients + the recipe are created only after a successful read; if saving fails midway nothing is
  left behind (one transaction, or create own ingredients inside the same flow and roll back).
- Navigation: new destinations for the reading page and the AI import page; after success navigate to `EditDest(id)`
  with Home underneath, and make the editor's "done" go to the recipe page for this imported recipe like a new one.

## Testing
- Unit tests for the mapper (Plum Cake answer → expected recipe: Refined flour, Sugar, Plum via "plums", Egg as 3 pcs,
  "1 1/4 cups" → 1.25 cup, softened + pitted/sliced states, notes), unit mapping, unknown units → Notes block, headings →
  whole list in the block, no block when everything fit, new ingredients, empty name.
- Reader tests against a fake HTTP layer: success, 400 bad key, 403, 429 limit, 404 model, timeout, no network,
  malformed JSON, "no recipe" answer, recitation → reworded retry succeeds, recitation twice → refused.
- Cleanup tests: marked + unused removed after save / delete-forever / restore; used by a binned recipe kept; picked by
  hand → mark cleared and kept; built-in and hand-added never removed; migration 6→7; backup format 7 round trip and
  format 6 restore.
- Screen tests + screenshots: + sheet, AI import page (empty/saved), reading page, each failure, editor message.
- The real call can only be checked with the owner's key on the phone (or a key the owner chooses to give for a PC test):
  import the Plum Cake screenshot, one handwritten page, one Hindi page, one PDF.

## Release
- Next version after 0.2.14 (0.2.15 / versionCode 17 unless another session released first — check build.gradle and
  other ledgers in .superpowers/sdd/). README + docs/design.md: say the app uses the internet only for AI import.
- DB version 7 and backup format 7 (the `addedByImport` mark). An older app refuses a format-7 backup, as before.

## My calls (owner may revisit)
- + opens a two-choice sheet (one extra tap for typing a recipe) rather than a separate Import button.
- Recipe is saved straight away and opened in the editor, rather than a separate review screen.
- Amounts go in the first (planned) box; actual stays empty.
- Units the app lacks are not converted; those lines (and anything else that didn't fit) are listed as written in the
  recipe's Notes, since a line's own note is shown nowhere.
- List picks allow dropped describing words (unsalted butter → Butter) but not a different product (plum jam ≠ Plum).
- Text stays in the file's language; ingredient names are matched to the English list.
- One file per import; a recipe split over several screenshots isn't supported in v1 (follow-up: pick several pictures).
- No dish photo taken from the file; no labels filled by the AI.
- Key excluded from Android backup; must be pasted again on a new phone.
- Reworded-steps notice is shown once after import, not kept on the recipe.
- Import-made ingredients picked by hand in the editor become the owner's own and are never auto-removed.

## Left to the builder
- Exact Gemini endpoint version, model id/alias, schema field names (check live docs).
- File picker contract (`OpenDocument` with image/* + application/pdf, or `GetContent`), image shrinking details,
  timeouts, wording polish within the meanings above, icons (Phosphor set already in res/drawable).
- How the reading page survives rotation/process death (keep it simple; losing an in-flight read on process death is OK).
