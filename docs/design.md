# Cookbook — design notes

Offline Android cookbook. No accounts, no server; everything lives on the phone. The internet is used only to
send a file you picked to Google Gemini for AI import, and for Settings › App updates (GitHub Releases).
Personal use first (the owner tests it); Play Store later, so nothing should block shipping.

## Why two amounts per ingredient
People often don't know exact amounts the first time. They write a **planned** (assumed) amount,
e.g. `2 pcs`; once they know it, they enter the **actual** amount, e.g. `340 g`.
- Planned is entered when adding; actual is optional and filled in later.
- Display: actual first when present, with "planned 2 pcs" in small grey under it; otherwise the planned
  amount, plainly (`2 pcs`).
- Planned is never deleted. Changing an actual amount overwrites it (no attempt history).
- Nothing marks a recipe or amount as guessed, approximate or final (v0.2.13, owner: "guesses & perfect
  wording is not required"; both amounts stay).
- On the recipe page, tapping an ingredient opens a small sheet to record the actual amount.
- With a usable video link, the recipe page shows a tinted "Watch on YouTube" pill under the stats
  ("Watch the video" for other sites). It opens the link with Android, so the YouTube app plays it when
  installed, the browser otherwise. Not in the shared PDF (Android's PdfDocument can't make tappable links).

## Recipe
Name, photos (first = cover), description, servings, optional finished weight (g/kg), ordered steps,
optional notes (tips, swaps, what to change next time), optional video link (usually YouTube). A recipe
with no name shows as "Untitled recipe".

## Editor (v0.2)
Four pages with a progress bar: **Details → Ingredients → Method → Notes (optional)**. Small round
Back / Next buttons at the bottom (Next becomes a tick on the last page); the progress bar segments
jump straight to a page.
- **Autosave, no Save button.** Every change is written about half a second after typing stops, and
  at once on page change, close, Finish and when the app goes to the background. The top bar shows
  "Saving…" / "Saved". A brand-new recipe that is still empty is never saved; one that was saved and
  then emptied is deleted on close. Finish opens the recipe page.
- **Details:** photos (gallery or camera; first is the cover), name, short description, servings
  stepper (− / +, no keyboard), optional "Makes" weight with a g | kg switch, optional "YouTube link"
  (v0.2.5). Pasted share text works ("Watch this! https://youtu.be/…" keeps just the link) and a missing
  https:// is added; text that isn't a link gets a red "This doesn't look like a web link" under the box
  but is still kept, so nothing typed is lost.
- **Ingredients:** the recipe's lines (tap to change, drag the handle to reorder), then a search field
  and category tabs (a "Recent" tab once you have recipes) with ingredients as chips — most need no
  typing. Chips already in the recipe are dashed. Searching works in English or Hindi ("jeera" finds
  Cumin seeds); a missing ingredient can be added from the search.
- **Ingredient sheet** (opens on tap): how it's prepared (chips, numbered in tap order: "boiled,
  peeled"; "+ new" adds your own), how much (one-tap numbers that suit the unit, a keyboard box for
  anything else, one row of five likely units plus "more…"), and "+ I know the actual amount" for
  the second amount. Typical ingredient: 3–4 taps.
- **Method:** one field per step; Enter starts the next step, Backspace in an empty step removes it,
  drag to reorder. While a step is typed in, a strip of hints sits above the keyboard (v0.2.8, below).
- **Notes:** one free-text box.

Units (unit decides its type):
- weight: g, kg
- volume: ml, l, tsp, tbsp, cup
- count: pcs, clove, slice
- home & loose: katori, glass, handful (mutthi), pinch, to taste

Not in v1: scaling amounts by servings; converting between units.

## Method hints (v0.2.8)
Steps repeat themselves ("heat the ghee, add the cumin, let it crackle", "until golden", "3 whistles"), so
while a step is typed in, a strip of tappable hints sits just above the keyboard; a tap puts one in at the
cursor (replacing the words it continues, plus a space). Nothing is ever inserted without a tap.
- **Where hints come from:** phrases from your own steps (every other recipe, plus this recipe's other
  steps), most used first; then ~340 built-in phrases (`assets/hints/phrases.txt`, most useful first, checked
  by `PhraseAssetTest`); and this recipe's ingredients (name or other name, as typed: "ji" → jiru).
- **Phrases:** steps are cut at punctuation, dashes and "then"; each clause of 2–8 words can start a step,
  and pieces from until/till/for/on/over/in/into/with/and to the clause's end only continue one. A built-in
  line written with a capital can start a step, one in lower case only continues one.
- **Order (at most 10):** more typed words matched first ("Cook until g" → "Cook until golden brown",
  "until golden brown", then "ginger"); an ingredient right after add/the/and/with or a comma counts two
  extra words, so after "Add the " the ingredients not yet used in any step lead, in page order. Ties:
  unused ingredients, own phrases, built-in phrases, used ingredients. A hint's first letter follows what
  was typed; with nothing typed, a capital starts the step or a sentence.
- **Strip:** fixed height (the steps don't jump), scrolls sideways, ends with a "Hide keyboard" button.
  The round Back/Next hide while typing; closing the keyboard any way ends typing and brings them back.
  Sideways they stay in the top row.
- Nothing is stored: the phrases are worked out when the editor opens. Code: `domain/PhraseBook.kt`,
  `domain/MethodHints.kt`, `ui/editor/HintStrip.kt`.

## Built-in ingredient list
~2,000 ingredients from the world's cuisines (since 0.2.6; 0.2.0–0.2.5 had 214 Indian ones). Each has an
English name, other names as search words (Hindi, Gujarati in English letters, local and British/American names: Brinjal ←
baingan, ringan, eggplant, aubergine), a type (tab) with default prep states, and sometimes extra states (ginger → paste).
Written in batch files `tools/seed/batches/NN_*.txt` (one per cuisine or group) and built into
`assets/seed/ingredients.json` by `tools/seed/build_seed.py`, which refuses duplicate keys, unknown types or
states, and a name that is already another item's name or other name ("Eggplant" beside Brinjal).
Seeding only **adds** items whose stable key is missing, never renames, re-types or un-hides anything,
and the only change to existing built-ins is that their other names follow the list's current ones,
so a wrong other name can be corrected later (people can't edit those).
Built-in items are hidden, not deleted. Restoring a backup re-applies the list, so an older backup
doesn't take the world items away.

Tabs (in order): Vegetables, Onion & garlic, Greens, Herbs, Fruits, Whole spices, Masalas, Dals & beans,
Rice & grains, Flours, Pasta & noodles, Breads, Dairy, Cheese, Tofu & soy, Meat, Fish, Eggs, Nuts &
seeds, Dry fruits, Oils, Sweeteners, Sour, Sauces, Pickles, Baking, Drinks, Pantry. Recent stays first.
The picker draws at most 80 chips per tab (a "Show more (N left)" chip adds 80 more) and the best 60
search matches ("N more — keep typing to narrow down"); an exact name or other name ranks first.

## Home
"Cookbook" with a count line ("14 recipes"), search (names, descriptions,
ingredients and labels), tabs All / Favourites, the label chips (below), and a round green + button. Settings → Recipe list switches
between **List** (full-width photo, name, "SERVES 4 · 11 INGREDIENTS") and **Grid** (two
columns of square photos).

**Favourites (v0.2.11).** The owner asked "add to fav". A heart sits last in the recipe page's photo buttons
(Back · View PDF, Share, Delete, Edit, ♡): it's an outline when off and filled in the accent colour when on, and one tap
flips it. Home's **Favourites** tab shows only hearted recipes (search works inside it; when it's empty:
"No favourites yet. Tap the heart on a recipe to keep it here."), and their cards carry a small filled heart
in the photo's top-right corner. That card heart is display-only, so scrolling can't change a favourite.
Stored as `recipes.favourite` (database v4, backup format 4; older backups restore with no favourites). It's
flipped by one SQL `NOT favourite` update that leaves `updatedAt` alone, so the list order never moves and
a double tap ends where it started. Saving a recipe (editor autosave, recording an actual amount) keeps
the stored flag. The shared PDF doesn't show it.

**Recycle bin (v0.2.12).** The owner asked for deleted recipes to go to a recycle bin with no time limit and
nothing clearing it automatically; their reason: "I dont want to accidently remove or restore the recipe.
Delete should still ask before deleting". So every step asks first: Delete on the recipe page ("Move ‹name› to
the recycle bin?"), Restore ("Put ‹name› back in your recipes?") and Delete forever ("Delete ‹name› forever?
… This can't be undone."). There is no Empty-bin button: recipes leave the bin one at a time. The bin is
Settings → **Recycle bin** ("Open recycle bin (3)"): newest first, each row with its cover, name, "Deleted 9 Dec
2026" and Restore / Delete forever on a line of their own under the name (so tapping the recipe never lands on a
button). Tapping a binned recipe opens its page read-only: only Back over the photo, a banner "In the recycle bin
since …" with Restore and Delete forever, and no amounts to record. Stored as `recipes.deletedAt` (database v5,
backup format 5): binning and restoring only set or clear it, so photos, steps, lines and the favourite stay put
and `updatedAt` doesn't move (a restored recipe returns to its old place). Saving a recipe keeps the stored value.
Home, its search and tabs, and the Method hints skip binned recipes; backups include them, and a restore puts them
back in the bin. A brand-new recipe the editor throws away because it was left empty is still deleted outright.

**Labels (v0.2.14).** The owner asked to "categorize the recipes, my thought first veg, non-veg, then type like
breakfast, dinner then starter, main course etc, then last by paneer dish, egg dish, rice dish etc"; why: "more
efficient way to organize recipes". Each recipe can have, all optional, set as tap chips on the editor's Details page
under Serves/Makes: **Veg or non-veg** (one); **Meal** (any of Breakfast, Lunch, Dinner, Snack); **Course** (any of
Starter, Soup, Main course, Side dish, Dessert, Drink); **Main ingredient** (any of Paneer, Egg, Chicken, Mutton,
Fish & seafood, Rice, Dal & beans, Vegetables, Roti & paratha, Noodles & pasta, or the owner's own via "+ new";
own ones used in any recipe are offered in every recipe; the new-name box opens the keyboard at once and its Done
key adds the name). Veg or non-veg is worked out from the ingredients until one is tapped ("Picked from the
ingredients — tap to change"; tapping the picked one again goes back): any ingredient in the Meat, Fish or Eggs
groups, or a non-veg item filed elsewhere (fish sauce, gelatin, chicken stock, mayonnaise, egg noodles…, listed
in `NonVegIngredients`), makes it non-veg; egg counts as non-veg, as on Indian food labels; people's own
ingredients count as veg. Home has one sideways-scrolling row of drop-down chips under the tabs, in the owner's
order: **Veg / Non-veg ▾ · Meal ▾ · Course ▾ · Main ingredient ▾**. Each menu lists only the choices that still
have recipes (given the other chips, the tab and the search) with how many, so a filter never empties the list;
a chosen chip shows its choice tinted ("Dinner ▾") and its menu starts with "Any meal". A round ✕ at the row's
start (it's wider than a phone, so an end button would be out of sight) clears every chip. Search also matches
meal, course and main-ingredient words. Cards show the Indian mark (green square with a dot, brown square with a
triangle, always on white) before "SERVES 4 · …", and the recipe page shows it with "Breakfast · Main course ·
Rice" under the description. Not on the shared PDF. Stored as `recipes.diet` (NULL = from the ingredients),
`meals`, `courses` (codes) and `mainIngredients` (names), '|'-separated (database v6, backup format 6; older
backups restore with no labels). Spec: docs/superpowers/specs/2026-12-09-recipe-labels-design.md.

## Import (v0.2.16; built as 0.2.15, released together with App updates)
The owner asked to add recipes from a photo or PDF instead of typing them. The + button on Home opens a sheet with
**Type it in** and **Import from a photo or PDF**. Without a key saved, the second row opens the **AI import** page
(intro, "Get a free key" steps, a warning not to add a card or billing, a Your key field, Open Google AI Studio, Save);
saving checks the key with Google, then the file picker opens. With a key saved, the picker (`OpenDocument`, images and
PDFs) opens at once. The picked file goes to a **Reading your recipe...** page (Cancel), then straight into the editor
with the message "Read from your file. Check everything before cooking." (plus "Added to your ingredients: ..." for
new ingredients, and a note when the steps are Gemini's own words because Google wouldn't copy them). The recipe is
already saved, so leaving the editor shows its page. Failures show one plain line with Try again and Choose another file, plus Open AI import when the key is the
problem and Type it in when Google wouldn't read the recipe (no internet, free limit used up, key refused, no recipe found, file too big, can't open, needs an update,
Google wouldn't read it, other).

How it works: `ImportFileLoader` shrinks a picture to 3072 px on the long side, upright, JPEG 85 (PDFs go as they are;
a PDF, or a picture after shrinking, over 14 MB is too big, and running out of memory counts as too big too). `GeminiRecipeReader` calls `gemini-flash-latest` (`GeminiRecipeReader.MODEL`)
on `generativelanguage.googleapis.com` with the key in the `x-goog-api-key` header and a JSON schema for the answer; the
key check is a GET of the model that uses no generate quota. `ImportMapper` (pure) turns the answer into a draft against
the ingredient list: matched ingredients are used, unknown ones are added; the planned amount goes in the first
amount box, and anything that doesn't fit (other units, extra words, lines under headings) is kept under
"Ingredients as written in the file:" in Notes. Text from the file is kept as written, with no translation or fixing.
A copyright refusal (`RECITATION`) is retried once, asking for the steps in Gemini's own words with every amount,
temperature and time kept. Safety refusals count as "Google wouldn't read it". The request is built and read off the
main thread, the file is encoded straight into one array and sent with a fixed length, and Cancel disconnects the
request. A recipe name that differs from the list pick only by a plural ending is not listed in Notes; an amount
that is a range ("2-3") or "to taste" with a number is. A blank name becomes "Imported recipe".

Privacy: the key lives in its own file (`secrets.xml`), which the backup rules leave out, so it never goes to Google's
cloud backup or another phone. Network: `INTERNET` permission; for import only `generativelanguage.googleapis.com`, only during an
import the owner started or a key check from the AI import page (App updates is the app's only other request). Settings has an **AI import** section (Key saved with
Change and Remove, or No key yet with Set up); Change opens the AI import page on an empty field, ready for a new key.
Database v7, backup format 7: `ingredients.addedByImport` (AutoMigration 6 to 7) marks the ingredients an import
created. They are removed again automatically once no recipe uses them (recipes in the recycle bin still count), so
a cancelled or deleted import leaves no clutter; picking such an ingredient by hand in the editor keeps it (it becomes
the owner's own). The cleanup runs when a recipe is saved, when one is deleted for good, and after a backup is
restored. An import's saved recipe is also noted in `import_results.xml` (left out of backups like `secrets.xml`)
until the reading page is left, so if Android ends the app after the save the restored page shows that recipe instead
of importing again. Spec: docs/superpowers/specs/2026-12-09-import-recipe-design.md. Tests: `ImportFlowTest` walks it through the real app with a
fake reader; the live call to Google is checked on a phone.

## Backup
Settings → Back up writes one `.zip` (`backup.json` + `photos/`) via the system file picker
(Downloads, Drive, …). Restore replaces everything after confirmation. Home screen nudges when the last
backup is older than 30 days. Android's own cloud backup is also enabled as a safety net.

## Sharing (v0.2.1)
The recipe page's top bar has **Share** (before Delete and Edit). It makes an A4 PDF of the recipe and
opens Android's share menu (WhatsApp, Gmail, Drive…). Amounts follow one rule: the actual amount when it
has been recorded, otherwise the planned one, both shown plainly (no "~" since v0.2.13).
The PDF is always light, in the app's fonts: cover photo (16:10), name, description, "Serves 3 · Makes
1.1 kg", then Ingredients, Method and Notes, with "Cookbook · page N of M" at the foot. Long recipes flow
onto more pages; a section label never sits alone at the bottom. The file is named after the recipe
("Aloo jeera.pdf") and only the latest one is kept, in the app's cache. Example page (made with v0.2.1, before 0.2.13 dropped the "~" and its note):
[docs/screenshots/11-share-pdf.png](screenshots/11-share-pdf.png).

**View PDF (v0.2.10)**, left of Share, opens a preview screen with that same file: the recipe name and
"2 pages" in the top bar, the pages white on a grey backdrop (also in dark mode), at most 640 dp wide,
and a Share button at the bottom that sends the file already made. Pinch zooms (up to 4×) and drags;
once zoomed, one finger slides sideways and scrolls, and scrolling on past either end of the list moves the
zoomed view to the top of the first page or the bottom of the last; double tap (two taps that don't move)
zooms to 2.5× there, or back out. View PDF waits while the recipe page's Share is making its PDF. Pages
are drawn with Android's `PdfRenderer` (`data/PdfPages.kt`) as they scroll into view, 1.5× the screen
width (at most 2,000 px). If the PDF can't be made: "Couldn't make the PDF" and back. Tests use a fake
page source and pages drawn by `RecipePdfWriter.render`; the real renderer is checked on a phone.
Example: [docs/screenshots/12-pdf-preview.png](screenshots/12-pdf-preview.png).

Testing: Robolectric has no native `PdfDocument`, and androidx `FileProvider` can't resolve paths on a
Windows JVM, so tests draw the same pages onto bitmaps (`RecipePdfWriter.render`) and give `RecipeSharer`
stand-ins for those two steps. The real PDF and share menu are checked on a phone.

## App updates (v0.2.16)
Settings › App updates, ported from the Connect Us app. Each time Settings opens (the owner's choice; never at app
start, never in the background, no notifications) the app asks
`api.github.com/repos/umang988/CookBook/releases/latest` for the newest release; a newer version tag with an
`.apk` asset (https only) shows "Update available: 0.2.17 (6.1 MB)" with **Update now** and a closed "What's
new" (the release notes, i.e. the version's CHANGELOG section, as plain text). Update now downloads into
`cacheDir/updates/` (via a `.part` file; a short download is thrown away) and hands the APK to Android's
installer through the FileProvider; Android asks once to allow installs from Cookbook. The download belongs to
one `AppUpdater` per process (`AppContainer.updates`), so it carries on outside Settings, and `MainActivity`
opens the installer on whatever page is showing. One button does the next step: Check again / Update now /
Install (reopens the installer) / Try again. Only the release JSON and the APK are fetched; nothing is sent.
Code: `update/` (AppUpdates.kt, AppUpdater.kt, InstallUpdate.kt), `ui/settings/UpdateSection.kt`. Tests run
`TestCookbookApp` (src/test/resources/robolectric.properties), whose updates never go online.
Releasing: README → "Releasing a new version". Spec: docs/superpowers/specs/2026-12-11-app-updates-design.md.

## Ingredient parts (v0.2.17)
Ingredients can be grouped into parts (Dough, Sauce, ...). Each ingredient line stores its part name (empty = no
part); there is no separate parts table, so a title shows wherever the part name changes from one line to the next.
Two separated parts with the same name (Sauce, Dough, Sauce) stay separate: two titles, and the PDF numbering
restarts each time. Names are trimmed, spaces collapsed, a leading "for the "/"for " and a trailing ":" dropped,
first letter capitalised, at most 40 characters. Editor: Add part sheet ("New part", quick picks), a title tap opens
rename/remove (removing keeps the lines, which join the part above), no drag handle on a title, and one drag carries
a line past a title into the next part. A part left empty stays until the editor closes, then is dropped. A part's
lines sit right of a 2 dp line in `extra.partLine`; a recipe with no parts looks as before. The method is untouched.
AI import keeps ingredient headings as part names (cleaned and capped). Database version 8 (auto-migration 7 to 8),
backup format 8; older backups restore with no parts. Spec: docs/superpowers/specs/2026-12-14-ingredient-parts-design.md.

## Optional ingredients (v0.2.18)
Each ingredient line has a yes/no `optional`, ticked with a checkbox at the end of the ingredient sheet (a new pick
starts unticked). `IngredientLine.detailText` is the grey line under a name everywhere in the app ("roasted ·
optional"); the PDF row name ends " (optional)". Veg or non-veg ignores it: an optional egg still makes the recipe
non-veg. AI import asks Gemini for the flag and also reads the word when it is left as a phrase of its own in
`extra` or in the name (taken out of the name); that word alone no longer sends the line to the notes. A line that
says "optional" but was flagged nowhere isn't ticked, and goes to the notes so the word isn't lost. Database version 9 (auto-migration 8 to 9), backup
format 9; older backups restore with nothing optional. Spec:
docs/superpowers/specs/2026-12-14-optional-ingredients-design.md.

## Stack (builder's call)
Kotlin, Jetpack Compose + Material 3, Room (auto-migrations: v2 adds recipe notes, v3 the video link),
kotlinx.serialization (backup format v3; v1 and v2 backups still restore), Coil 3, Navigation Compose.
Manual dependency wiring (no DI framework). minSdk 26, target 36. Package `com.homecookbook.app`.

## Look (v0.2, "editorial")
White page, one accent colour for actions (deep green #1E5B3A unless changed in Settings → Colour).
(Until v0.2.13 guessed amounts were amber with a dashed underline; that mark is gone.)
Fraunces for headings and recipe names, Inter for everything else (fonts bundled, SIL OFL). Thin
Phosphor icons (MIT). Hairline dividers and uppercase section labels instead of cards and shadows;
photos with small 4dp corners. Recipes without a photo get a muted sage / sand / clay / stone tint with
the initial in Fraunces. Licences: `app/src/main/assets/licenses/`.

**Theme (v0.2.2).** Settings → Theme: **Auto** (default, follows the phone's dark mode), **Light** or
**Dark**; the status-bar icons follow the choice, and it is kept for the next launch. In dark mode every
screen must sit on a `Scaffold` or `Surface`: text with no colour of its own takes it from them, and on
a bare background it falls back to black (0.2.1 drew the recipe title black on the dark recipe page;
`DarkModeTest` guards it). The shared PDF is always light, since it is a printed page.

**Colour (v0.2.4).** Settings → Colour: Green (default, the original look), Teal, Blue, Plum or Berry,
kept for the next launch. The user asked for an editable primary colour; a short hand-picked list
instead of a free colour picker was my call, because each colour needs a tuned pair (a deep shade on
white, a pale one in dark mode, plus the tint behind selected chips) and a free pick can land on
unreadable shades. The list lives in `domain/Accent.kt`; `AccentTest` checks every colour
for 4.5:1 contrast in light and dark (until v0.2.13 it also kept each 60° of hue from the guess amber,
which is why Berry is a little pink). The swatches show the shade the current light/dark look would use. The
shared PDF's step numbers take the deep shade. The app icon stays green.

**Sideways (v0.2.3).** A phone held sideways is about 960 × 432 dp, so the upright layouts, stretched
across it, were taller than the screen. "Sideways" means wider than tall and at least 600 dp wide
(`isSideways()` in `ui/components/Sideways.kt`); upright phones never match it, so nothing upright changed.
- Home: always small grid tiles (as many ≥150 dp columns as fit; 5 on the moto g35), whatever Settings
  says; Settings notes this under List / Grid (the user's call). The list shrinks above the keyboard, so
  the search box stays in sight, and its sides keep clear of the camera cut-out.
- Recipe page: the photo fills the left 42 %, with Back, View PDF, Share, Delete, Edit and the heart on it; the recipe scrolls
  on the right.
- Editor: Close, the progress bar, the save status and small Back / Next share one top row instead of
  floating over the page; with the keyboard up (under 240 dp left) that row hides and the page gets the
  whole strip. Pages, Settings and the ingredient sheet stop at 640 dp wide (`ReadableWidth`), centred.
- Ingredient sheet: the choices scroll and the Add / Update row stays pinned under them, so the main
  button never falls off a short screen.
`LandscapeTest` pins each of these at 960 × 432 dp, and `AppFlowTest` walks the whole journey sideways
too (`docs/screenshots/land-*.png`).
