# Import a Recipe from a Photo or PDF — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** From Home's + button, pick a picture or PDF; Google Gemini (owner's free key) reads it; the app saves it as a new recipe and opens it in the editor.

**Architecture:** A pure mapper turns Gemini's JSON answer + the ingredient list into an `ImportDraft`; a repository call saves it in one transaction (creating marked "added by import" ingredients that are auto-removed once unused). A small `HttpTransport` + `GeminiRecipeReader` talk REST with kotlinx.serialization (no SDK). `RecipeImporter` orchestrates load → read (with one reworded retry on `RECITATION`) → map → save, and a reading screen shows progress/failures.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room 2.8, kotlinx.serialization, HttpURLConnection, Coil 3, Robolectric tests.

**Spec:** docs/superpowers/specs/2026-12-09-import-recipe-design.md

## Global Constraints
- **Precondition:** no other session is mid-change: every `.superpowers/sdd/*/progress.md` ends complete/DONE and `app/build.gradle.kts` is still `versionName = "0.2.14"` / `versionCode = 16`. If another release happened, take the next numbers instead of 0.2.15/17 and DB/backup numbers one higher than whatever is current.
- Network: only `generativelanguage.googleapis.com`, only during an import the owner started or a key check from the AI import page. Add `<uses-permission android:name="android.permission.INTERNET" />`; nothing else in the app may use it.
- Gemini, as checked in the live docs on 2026-12-09 (aistudio.google.com/docs): `POST https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent`, headers `x-goog-api-key: <key>` and `Content-Type: application/json`; body `contents[0].parts = [{"inlineData":{"mimeType":..., "data": <base64, no newlines>}}, {"text": prompt}]`, `generationConfig.responseFormat.text = {"mimeType":"APPLICATION_JSON","schema": <schema>}`. Answer text = all `candidates[0].content.parts[*].text` joined. `candidates[0].finishReason == "RECITATION"` = copyright refusal; `promptFeedback.blockReason` present or no candidates = refused. Errors: 400 with `API_KEY_INVALID` in the body or 401/403 = key refused; 429 or 402 = limit; 404 = needs update. Key check: `GET https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest` with the same header (no generate quota).
- Model id `gemini-flash-latest` in one constant `GeminiRecipeReader.MODEL`.
- Limits: picture shrunk to ≤ 3072 px long side, upright (EXIF), JPEG quality 85; any file > 14 MB (14 × 1024 × 1024 bytes) after shrinking → too big. Connect timeout 15 s, read timeout 90 s.
- Copy, exactly (‹…› = filled in):
  - + sheet: title `New recipe`; rows `Type it in`, `Import from a photo or PDF`.
  - AI import page: title `AI import`; intro `The app sends the photo or PDF you pick to Google's Gemini, which reads the recipe. Only then does the app use the internet.`; heading `Get a free key`; steps `1. Open aistudio.google.com and sign in with your Google account` / `2. Tap "Get API key", then "Create API key"` / `3. Copy the key and paste it here`; warning `Don't add a card or billing: without it the key stays free.`; field label `Your key`; buttons `Open Google AI Studio`, `Save`. Saved state: `Key saved` with `Change`, `Remove`. Checking: `Checking the key…`. Key refused on save: `Google didn't accept this key. Check it was copied fully.`
  - Settings section `AI import`: `Reads recipes from photos and PDFs with Google Gemini.` then `Key saved` + `Change` + `Remove`, or `No key yet` + `Set up`.
  - Reading page: `Reading your recipe…` / `This can take up to half a minute.` / button `Cancel`; PDF label `PDF`.
  - Failures (title line of the page; buttons `Try again`, `Choose another file`, plus Back):
    `No internet. Import needs a connection; the rest of the app works without one.` ·
    `Google's free limit is used up for now. Try again later or tomorrow.` ·
    `Google didn't accept your key.` (+ button `Open AI import`) ·
    `Couldn't find a recipe in this file.` ·
    `This file is too big to send (max 14 MB).` · `Couldn't open this file.` ·
    `Import needs an app update.` ·
    `Google wouldn't read this recipe. You can type it in instead.` (+ button `Type it in`) ·
    `Something went wrong reading the file. Try again.`
  - Editor message after import: `Read from your file. Check everything before cooking.` + (if any) ` Added to your ingredients: ‹A, B›.` + (if reworded) ` The steps are in Gemini's own words, because Google wouldn't copy them word for word.`
  - Notes block: `Ingredients as written in the file:` then one `• ‹line›` per line.
  - Blank name → `Imported recipe`.
- Owner rules: no "guess/perfect" marks; nothing permanent says "imported" or "reworded"; Back + title on one line (`BackTitleRow`); never leave a text field focused after a tap that finishes something.
- Text from the file stays as written (no translation, no fixing), except the reworded retry, which keeps every amount, temperature and time.
- Git: the owner's rule is **one commit per release** ("Cookbook 0.2.15 (versionCode 17)" + tag `v0.2.15`). No per-task commits; the ledger `.superpowers/sdd/2026-12-09-import-recipe/progress.md` records task progress. `dist/` and `.superpowers/` stay out of git. Don't touch the owner's uncommitted `tools/recipe-pack/add_labels.py` change.
- Build/test: `. ./env.sh` then `./gradlew testDebugUnitTest` (or `--tests "*Name"`) / `./gradlew assembleRelease`.
- Paths below are under `app/src/main/java/com/homecookbook/app/` (main) and `app/src/test/java/com/homecookbook/app/` (test) unless written in full.

## Review Focus
1. Owner taps Back/Cancel while Gemini is still reading → no recipe and no ingredient is created later → Task 4 test `cancelled import saves nothing`.
2. Gemini wraps the JSON in ```json fences, adds unknown fields, or leaves fields out → still read → Task 3 test `answer in code fences with extra and missing fields is read`.
3. A sideways 4000 × 3000 phone photo (EXIF rotate 90) → sent upright and ≤ 3072 px → Task 4 test `photo is shrunk and turned upright`.
4. The AI names the same new ingredient twice, or a name the owner already has as their own → one ingredient, the owner's existing one reused and not marked → Task 1 test `import reuses own and repeated names`.
5. Recitation, then the retry hits the free limit → limit message, nothing saved → Task 4 test `recitation then limit fails with the limit message`.

---

### Task 1: Import-made ingredients — mark, save, cleanup (DB 7, backup 7)

**Files:**
- Modify: `data/Entities.kt` (IngredientEntity), `data/AppDatabase.kt` (version 7, `AutoMigration(from = 6, to = 7) // 7: ingredients.addedByImport`), `data/Dao.kt` (IngredientDao), `data/RecipeRepository.kt` (RecipeRepository + IngredientRepository), `data/BackupManager.kt` (`FORMAT_VERSION = 7`, comment `7: ingredients.addedByImport`), `ui/editor/EditorViewModel.kt` (`confirmPicker`)
- Create: `domain/ImportDraft.kt`
- Generated: `app/schemas/com.homecookbook.app.data.AppDatabase/7.json`
- Test: `data/ImportSaveTest.kt` (new), `data/MigrationTest.kt`, `data/BackupManagerTest.kt`, `ui/EditorViewModelTest.kt`

**Interfaces:**
- Produces:
  - `IngredientEntity.addedByImport: Boolean = false`, `@ColumnInfo(defaultValue = "0")`, last field.
  - `domain/ImportDraft.kt`:
    `sealed interface IngredientTarget { data class Existing(val option: IngredientOption) : IngredientTarget; data class New(val name: String) : IngredientTarget }`
    `data class ImportLine(val target: IngredientTarget, val states: List<PrepStateRef>, val planned: Amount)`
    `data class ImportDraft(val name: String, val description: String, val servings: Int?, val steps: List<String>, val notes: String, val lines: List<ImportLine>)`
    `data class SavedImport(val recipeId: Long, val newIngredients: List<String>)`
  - `IngredientDao`: `@Query("DELETE FROM ingredients WHERE addedByImport = 1 AND id NOT IN (SELECT ingredientId FROM recipe_ingredients)") suspend fun deleteUnusedImported()`; `@Query("UPDATE ingredients SET addedByImport = 0 WHERE id = :id") suspend fun adopt(id: Long)`; `@Query("SELECT * FROM prep_states") suspend fun allStates(): List<PrepStateEntity>`.
  - `RecipeRepository.saveImport(draft: ImportDraft): SavedImport` — one `withTransaction`: for each distinct `New` name (case-insensitive) reuse `visibleUserIngredientByName` if present, else insert with `addedByImport = true`; offer each line's states for its ingredient (`insertIngredientStates`, IGNORE, positions after `maxStatePosition`); build a `Recipe` (lines' `nonVeg` from `NonVegIngredients.isNonVeg(category, builtInKey)`) and call `save`. `newIngredients` = names actually inserted, in line order.
  - `RecipeRepository.save` and `delete` call `ingredientDao.deleteUnusedImported()` inside their transaction, after lines are written/removed. `BackupManager.restore` calls it after inserting rows.
  - `IngredientRepository.adopt(id: Long)`, `IngredientRepository.allStates(): List<PrepStateRef>`.
  - `EditorViewModel.confirmPicker`: when `picker.editingIndex == null`, launch `ingredients.adopt(picker.ingredientId)`.

- [ ] **Step 1: Tests** in `ImportSaveTest` (in-memory DB, seed Potato/Sugar built-ins + state "sliced"):
  - `import creates marked ingredients and the recipe`: draft with `Existing(Sugar)` 0.5 cup + `New("Kirsch")` → recipe has 2 lines in order, Kirsch row `addedByImport == true`, `newIngredients == ["Kirsch"]`.
  - `import reuses own and repeated names`: owner already has own "Jaggery syrup"; draft `New("jaggery syrup")`, `New("Kirsch")`, `New("kirsch")` → no second Jaggery syrup row (its `addedByImport` stays false), one Kirsch row, `newIngredients == ["Kirsch"]`.
  - `states chosen on import are offered for the ingredient`: Sugar line with state "sliced" (not offered for Sugar before) → `observeOptions()` Sugar's states contain "sliced"; recipe line states == ["sliced"].
  - `unused import-made ingredient goes after the line is removed`: import with Kirsch, then `save(recipe.copy(ingredients = emptyList()))` → Kirsch row gone; Sugar (built-in) still there.
  - `binned recipe keeps its import-made ingredients; delete forever removes them`: import, `moveToBin` → Kirsch present; `delete(id)` → gone.
  - `adopted ingredient stays`: import, `adopt(kirschId)`, remove line → Kirsch present.
  - `hand-added ingredients are never removed`: `addIngredient("Ghee rice")` unused + any `save` → still present.
- [ ] **Step 2: Tests**: MigrationTest `version 6 database opens with nothing marked as imported` (`createDatabase(6)` + insert an own ingredient → `addedByImport == false`). BackupManagerTest `import marks survive a backup round trip` (format 7 → restored row still marked; unused marked row in the file is removed by restore) and `a version 6 backup restores with nothing marked`. EditorViewModelTest `picking an import-made ingredient by hand adopts it` (marked Kirsch, open picker from option, confirm → row `addedByImport == false`).
- [ ] **Step 3:** Run `./gradlew testDebugUnitTest --tests "*ImportSaveTest" --tests "*MigrationTest" --tests "*BackupManagerTest" --tests "*EditorViewModelTest"` → compile failure on `addedByImport` / `saveImport`.
- [ ] **Step 4:** Implement the Interfaces above.
- [ ] **Step 5:** Same command → PASS; `7.json` exists. Full suite → PASS.

### Task 2: Mapping Gemini's answer to a draft (pure)

**Files:**
- Create: `domain/ImportAnswer.kt`, `domain/ImportMapper.kt`
- Test: `domain/ImportMapperTest.kt`

**Interfaces:**
- Consumes: `ImportDraft`, `ImportLine`, `IngredientTarget` (Task 1); `IngredientOption`, `PrepStateRef`, `MeasureUnit.fromCode`, `IngredientSearch.normalize`, `IngredientIndex`.
- Produces:
  - `@Serializable data class ImportAnswer(val found: Boolean = false, val name: String = "", val description: String = "", val servings: Int = 0, val steps: List<String> = emptyList(), val notes: String = "", val hasHeadings: Boolean = false, val ingredientLines: List<String> = emptyList(), val ingredients: List<AnswerIngredient> = emptyList())`
  - `@Serializable data class AnswerIngredient(val written: String = "", val name: String = "", val listName: String = "", val quantity: Double = 0.0, val unit: String = "", val prep: List<String> = emptyList(), val extra: String = "")`
  - `object ImportMapper { fun map(answer: ImportAnswer, options: List<IngredientOption>, states: List<PrepStateRef>): ImportDraft }`
  - `ImportMapper.NOTES_HEADING = "Ingredients as written in the file:"`, `ImportMapper.UNTITLED = "Imported recipe"`.

Rules (from the spec): ingredient = option whose normalized name equals normalized `listName`; else options exactly matching `name` by name/other name (`IngredientIndex.hasExactName`, then first of `search`); else `New(name capitalised)` (blank `name` → use `written`). Amount = `Amount(quantity, unit)` only when `quantity > 0` and `MeasureUnit.fromCode(unit)` is non-null (or `unit == "to_taste"` → `Amount(null, TO_TASTE)`); else `Amount.NONE`. States = prep words matching a state name case-insensitively, in order, no repeats. A line is **listed** in the notes block when: `extra` non-blank; or quantity > 0 / unit non-blank but no Amount was made; or a prep word didn't match; or the chosen option's name and other names don't include normalized `name`. Block = all `ingredientLines` when `hasHeadings`, else the listed lines' `written`; notes = `answer.notes` and block joined by a blank line, block omitted when empty. Servings kept only in 1..99. Steps trimmed, blanks dropped. Name trimmed, blank → `UNTITLED`.

- [ ] **Step 1: Tests** in `ImportMapperTest` with options Refined flour (aliases `maida`, `all-purpose flour`), Sugar (`white sugar`), Butter, Egg (`eggs`), Plum (`plums`), Lemon zest, Baking powder, Brown sugar; states softened, sliced, pitted, beaten:
  - `plum cake answer becomes the expected draft`: the Plum Cake answer (servings 14, 5 steps, 7 ingredients, `butter` with prep `softened`, `plums` 1.25 cup prep `pitted`,`sliced`, `eggs` 3 unit `pcs`) → 7 lines in order; Egg `Amount(3.0, PIECE)`; Plum `Amount(1.25, CUP)` states `[pitted, sliced]`; Butter state `[softened]`; Refined flour via listName; Sugar via `white sugar`; notes == answer.notes (no block); servings 14; steps == the 5 texts.
  - `units the app lacks go to the notes block`: `{written:"2 sticks butter, cold", name:"butter", listName:"Butter", quantity:2, unit:"stick", extra:"cold"}` → line Butter `Amount.NONE`; notes end with `"Ingredients as written in the file:\n• 2 sticks butter, cold"`.
  - `a different name than written is listed`: `unsalted butter` → Butter, listed; `plums` → Plum, not listed.
  - `list pick that isn't on the list falls back to the written name`: listName `"Plum jam"` (not an option), name `"plum jam"` → `New("Plum jam")`.
  - `headings put the whole list in the block`: `hasHeadings = true`, `ingredientLines = ["For the dough:", "2 cups maida", "For the topping:", "1 tbsp sugar"]` → block has all four lines.
  - `blank name, odd servings and empty steps are cleaned`: name `"  "` → `Imported recipe`; servings 0 → null, 140 → null; steps `["", " Mix. "]` → `["Mix."]`.
  - `to taste and unknown prep words`: `{name:"salt", unit:"to_taste", prep:["to taste","freshly ground"]}` → `Amount(null, TO_TASTE)`, no states, listed.
- [ ] **Step 2:** `./gradlew testDebugUnitTest --tests "*ImportMapperTest"` → compile failure.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Same command → PASS.

### Task 3: Gemini reader over a small HTTP layer

**Files:**
- Create: `data/importer/HttpTransport.kt`, `data/importer/GeminiRecipeReader.kt`, `data/importer/ImportPrompt.kt`
- Test: `data/importer/GeminiRecipeReaderTest.kt`, `data/importer/FakeTransport.kt` (test)

**Interfaces:**
- Consumes: `ImportAnswer` (Task 2).
- Produces:
  - `data class HttpRequest(val method: String, val url: String, val headers: Map<String, String>, val body: String?)`; `data class HttpResponse(val code: Int, val body: String)`; `fun interface HttpTransport { suspend fun send(request: HttpRequest): HttpResponse }` (throws `IOException` on network failure); `class UrlConnectionTransport : HttpTransport` (Dispatchers.IO, timeouts from Global Constraints, reads error stream on ≥ 400).
  - `data class ImportFile(val mimeType: String, val bytes: ByteArray)` (`"image/jpeg"` or `"application/pdf"`).
  - `sealed interface ReadOutcome { data class Answer(val answer: ImportAnswer) : ReadOutcome; data object Recitation : ReadOutcome; data class Failed(val failure: ImportFailure) : ReadOutcome }`
  - `enum class ImportFailure(val message: String) { NO_KEY, NO_INTERNET, LIMIT, KEY_REFUSED, NO_RECIPE, TOO_BIG, UNREADABLE_FILE, NEEDS_UPDATE, REFUSED, OTHER }` — messages = the Failure copy in Global Constraints (NO_KEY uses KEY_REFUSED's text; it only routes to the AI import page).
  - `interface RecipeReader { suspend fun read(file: ImportFile, ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): ReadOutcome; suspend fun checkKey(key: String): ImportFailure? }` (null = key OK).
  - `class GeminiRecipeReader(private val transport: HttpTransport, private val key: () -> String?) : RecipeReader` with `companion object { const val MODEL = "gemini-flash-latest" }`.
  - `object ImportPrompt { fun text(ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): String; val schema: JsonObject }` — schema object type with the `ImportAnswer`/`AnswerIngredient` fields (strings, integer `servings`, number `quantity`, boolean, string arrays), all required. Prompt says: read the one recipe (first if several); `found=false` if none; copy text as written in its language, never invent or correct; `listName` must be copied exactly from the list below or `""`, same ingredient allowing dropped describing words (size, salted/unsalted, fresh), not a different product; `unit` one of `g kg ml l tsp tbsp cup pcs clove slice katori glass handful pinch to_taste` or `""`; counted things without a unit → `pcs`; `prep` words from the state list where they fit; `extra` = anything on the line not captured; `ingredientLines` = the ingredient list as written incl. headings; `hasHeadings`; then `Ingredient list:` one name per line and `Prep words:` one per line. When `reworded`: description and steps in your own words, keeping every amount, temperature, time and ingredient.

- [ ] **Step 1: Tests** with `FakeTransport` (records requests, returns queued responses or throws):
  - `request has the key header, model url, inline file and schema`: URL ends `models/gemini-flash-latest:generateContent`, header `x-goog-api-key` = key, body `contents[0].parts[0].inlineData.mimeType == "image/jpeg"` and base64 of the bytes (no `\n`), `parts[1].text` contains `Refined flour` and `softened`, `generationConfig.responseFormat.text.mimeType == "APPLICATION_JSON"`.
  - `answer text is read`: response `candidates[0].content.parts[0].text` = Plum Cake JSON → `Answer` with 7 ingredients.
  - `answer in code fences with extra and missing fields is read`: text "```json\n{...unknownField..., no notes}\n```" → `Answer`, `notes == ""`.
  - `recitation is reported`: `finishReason: "RECITATION"` → `Recitation`.
  - `blocked prompt is refused`: `{"promptFeedback":{"blockReason":"OTHER"}}` → `Failed(REFUSED)`.
  - `found false is no recipe`: → `Failed(NO_RECIPE)`.
  - `http errors map to failures`: 400 with `API_KEY_INVALID` → KEY_REFUSED; 403 → KEY_REFUSED; 429 → LIMIT; 402 → LIMIT; 404 → NEEDS_UPDATE; 500 → OTHER; non-JSON 200 → OTHER; `UnknownHostException`/`ConnectException` → NO_INTERNET; `SocketTimeoutException` → OTHER; key `null` → NO_KEY (no request sent).
  - `reworded asks for own words`: `reworded = true` → prompt contains `own words`.
  - `key check uses the models endpoint`: `checkKey("k")` sends `GET .../v1beta/models/gemini-flash-latest`, 200 → null, 400 `API_KEY_INVALID` → KEY_REFUSED, IOException → NO_INTERNET.
- [ ] **Step 2:** `./gradlew testDebugUnitTest --tests "*GeminiRecipeReaderTest"` → compile failure.
- [ ] **Step 3:** Implement (kotlinx `Json { ignoreUnknownKeys = true; isLenient = true }`; strip a leading ```/```json line and trailing ```).
- [ ] **Step 4:** Same command → PASS.

### Task 4: File loading and the import use-case

**Files:**
- Create: `data/importer/ImportFileLoader.kt`, `data/importer/RecipeImporter.kt`
- Modify: `AppContainer.kt`
- Test: `data/importer/ImportFileLoaderTest.kt`, `data/importer/RecipeImporterTest.kt`

**Interfaces:**
- Consumes: Tasks 1–3 (`saveImport`, `ImportMapper.map`, `RecipeReader`, `ImportFile`, `ImportFailure`), `IngredientRepository.observeOptions()` (first value), `allStates()`.
- Produces:
  - `class ImportFileLoader(private val resolver: ContentResolver) { suspend fun load(uri: Uri): ImportFile }` — throws `ImportException(ImportFailure.UNREADABLE_FILE | TOO_BIG)`. Kind by content: bytes start `%PDF` → PDF as is; else decode as image (EXIF upright, `PhotoSizing.fit(..., 3072)`, JPEG 85). Reuse PhotoStore's decode steps by moving them into a shared `internal fun decodeUpright(resolver, uri, maxSide): Bitmap` in `data/PhotoStore.kt` (PhotoStore keeps `MAX_SIDE = 2000`).
  - `class ImportException(val failure: ImportFailure) : Exception()`.
  - `sealed interface ImportResult { data class Saved(val recipeId: Long, val message: String) : ImportResult; data class Failed(val failure: ImportFailure) : ImportResult }`
  - `class RecipeImporter(private val loader: suspend (Uri) -> ImportFile, private val reader: () -> RecipeReader, private val recipes: RecipeRepository, private val ingredients: IngredientRepository) { suspend fun import(uri: Uri): ImportResult }` — load → read (names = visible option names, states = all state names) → on `Recitation` read again with `reworded = true` (second `Recitation` → `REFUSED`) → `ImportMapper.map` → `ensureActive()` → `saveImport` → message per Global Constraints copy. Unexpected exceptions → `OTHER`; `CancellationException` rethrown.
  - `AppContainer`: `val importKey = ImportKeyStore(appContext)` (Task 5 creates the class; add this line in Task 5), `var recipeReader: RecipeReader = GeminiRecipeReader(UrlConnectionTransport()) { importKey.key.value }`, `val importer = RecipeImporter(ImportFileLoader(contentResolver)::load, { recipeReader }, recipes, ingredients)`. Until Task 5, construct the reader with `{ null }`.

- [ ] **Step 1: Tests** `ImportFileLoaderTest` (Robolectric, `@GraphicsMode(NATIVE)`, files in the test's temp dir, `Uri.fromFile`):
  - `photo is shrunk and turned upright`: 4000 × 3000 JPEG with EXIF orientation 6 → decoded result is 2304 × 3072.
  - `pdf is sent as it is`: bytes `"%PDF-1.4\n..."` → `mimeType == "application/pdf"`, same bytes.
  - `too big and unreadable files fail`: 15 MB `%PDF` file → TOO_BIG; random bytes → UNREADABLE_FILE.
- [ ] **Step 2: Tests** `RecipeImporterTest` (in-memory DB with a few built-ins, fake reader, loader returning a fixed `ImportFile`):
  - `successful import saves and explains`: answer with one new ingredient → `Saved`, recipe stored, message == `Read from your file. Check everything before cooking. Added to your ingredients: Kirsch.`
  - `recitation then success says the steps were reworded`: reader returns `Recitation`, then `Answer` → second call had `reworded = true`; message ends with the reworded sentence.
  - `recitation twice is refused`: → `Failed(REFUSED)`, no recipe.
  - `recitation then limit fails with the limit message`: → `Failed(LIMIT)`, no recipe, no ingredient.
  - `cancelled import saves nothing`: reader suspends until the test cancels the job → no recipes, no own ingredients.
  - `loader failure is passed on`: loader throws `ImportException(TOO_BIG)` → `Failed(TOO_BIG)`, reader not called.
- [ ] **Step 3:** `./gradlew testDebugUnitTest --tests "*ImportFileLoaderTest" --tests "*RecipeImporterTest"` → compile failure.
- [ ] **Step 4:** Implement.
- [ ] **Step 5:** Same command → PASS; full suite → PASS.

### Task 5: Key storage, AI import page, Settings section

**Files:**
- Create: `data/importer/ImportKeyStore.kt`, `ui/importer/AiImportScreen.kt`, `ui/importer/AiImportViewModel.kt`
- Modify: `AppContainer.kt`, `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt`, `ui/Navigation.kt`, `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/AndroidManifest.xml` (INTERNET)
- Test: `data/importer/ImportKeyStoreTest.kt`, `ui/AiImportScreenTest.kt`

**Interfaces:**
- Consumes: `RecipeReader.checkKey` (Task 3).
- Produces:
  - `class ImportKeyStore(context: Context)` — SharedPreferences file `"secrets"`; `val key: StateFlow<String?>`; `fun save(key: String)` (trimmed; blank → clear); `fun clear()`.
  - Backup rules: in both `cloud-backup` and `device-transfer`, and in `full-backup-content`, add `<exclude domain="sharedpref" path="secrets.xml" />`.
  - `data class AiImportUiState(val savedKey: Boolean = false, val editing: Boolean = true, val draft: String = "", val checking: Boolean = false, val error: String? = null, val done: Boolean = false)`; `class AiImportViewModel(store: ImportKeyStore, reader: () -> RecipeReader)` with `onDraft(String)`, `save()` (checkKey; null → store + `done = true`; KEY_REFUSED → error copy; NO_INTERNET → that failure's message), `change()`, `remove()`.
  - `@Serializable data class AiImportDest(val thenImport: Boolean = false)`; `AiImportRoute(thenImport: Boolean, onBack: () -> Unit, onSavedThenImport: () -> Unit)`. When `done` and `thenImport`, call `onSavedThenImport` (Task 6 makes it open the picker); when `done` and not, show the saved state.
  - `SettingsScreen` gains `aiKeySaved: Boolean` in `SettingsUiState` and `onOpenAiImport: () -> Unit = {}`, `onRemoveAiKey: () -> Unit = {}`; section `AI import` between `Colour` and `Back up`.
  - "Open Google AI Studio" opens `https://aistudio.google.com` with `ACTION_VIEW`.

- [ ] **Step 1: Tests** `ImportKeyStoreTest`: `key is trimmed and kept` (`save("  AIza123 \n")` → new store instance reads `"AIza123"`); `blank clears`. A rules test `key file is left out of backups`: parse both XML files, assert an `exclude` for `sharedpref`/`secrets.xml` in every section.
- [ ] **Step 2: Tests** `AiImportScreenTest` (screen with fake reader): empty state shows all copy lines; the key field hides the text (no `AIza123` node visible until the eye is tapped); Save with a refused key shows `Google didn't accept this key. Check it was copied fully.`; Save with an accepted key shows `Key saved`; `Remove` → `No key yet` in Settings; Back + `AI import` on one line (same check as `TitleRowTest`); screenshots `ai-import-empty`, `ai-import-saved-dark`, `settings-ai-import`.
- [ ] **Step 3:** `./gradlew testDebugUnitTest --tests "*ImportKeyStoreTest" --tests "*AiImportScreenTest" --tests "*TitleRowTest"` → compile failure.
- [ ] **Step 4:** Implement; wire `AppContainer.importKey` and the reader's key; Settings row opens `AiImportDest()`.
- [ ] **Step 5:** Same command → PASS; look at the three screenshots.

### Task 6: + sheet, reading page, editor hand-off

**Files:**
- Create: `ui/home/NewRecipeSheet.kt`, `ui/importer/ImportScreen.kt`, `ui/importer/ImportViewModel.kt`
- Modify: `ui/home/HomeScreen.kt` (FAB and `Add your first recipe` open the sheet), `ui/Navigation.kt`, `ui/editor/EditorViewModel.kt`, `ui/editor/EditorScreen.kt`
- Test: `ui/ImportScreenTest.kt`, `ui/ImportViewModelTest.kt`, `ui/EditorViewModelTest.kt`

**Interfaces:**
- Consumes: `RecipeImporter.import`, `ImportResult`, `ImportFailure` (Task 4); `AiImportDest` (Task 5); `ImportKeyStore.key`.
- Produces:
  - `HomeRoute(onOpenRecipe, onNewRecipe, onOpenSettings, onImport: () -> Unit)`; `HomeScreen` keeps `onNewRecipe` for the sheet's `Type it in` and gets `onImport`.
  - Nav: `@Serializable data class ImportDest(val uri: String)`; `EditDest(val id: Long = 0, val imported: Boolean = false, val message: String? = null)`. The Home and AI-import routes each hold an `ActivityResultContracts.OpenDocument()` launcher with `arrayOf("image/*", "application/pdf")`; a picked uri → `ImportDest(uri.toString())` (from AI import: pop it first). `onImport` with no saved key → `AiImportDest(thenImport = true)`.
  - `sealed interface ImportUiState { data object Reading; data class Failed(val failure: ImportFailure); data class Done(val recipeId: Long, val message: String) }`; `class ImportViewModel(uri: Uri, importer: RecipeImporter)` starts on creation; `retry()`, `retryWith(uri: Uri)`, `cancel()` (cancels the job; Back does the same).
  - `ImportScreen(state, preview: Uri, isPdf: Boolean, onCancel, onRetry, onChooseAnother, onOpenAiImport, onTypeItIn)`; picture preview with Coil, `PDF` label + `CookIcons.Pdf` for PDFs; `Done` → `EditDest(id, imported = true, message)` popping `ImportDest`.
  - `EditorViewModel(..., initialMessage: String? = null)` puts it in `session.message` once loaded; `EditorScreen` shows the message snackbar with `SnackbarDuration.Long` and `withDismissAction = true` when it is longer than 60 characters.
  - Nav: for `imported` editors, both `Done` and `Closed` go to `RecipeDest(id)` popping the editor.

- [ ] **Step 1: Tests** `ImportViewModelTest` (fake importer via a fake reader + in-memory DB): starts in `Reading`, ends `Done` with the message; `cancel()` during reading → no recipe; failure → `Failed(LIMIT)`; `retry()` runs again.
- [ ] **Step 2: Tests** `ImportScreenTest`: + opens the sheet with `New recipe`, `Type it in`, `Import from a photo or PDF`; `Type it in` calls `onNewRecipe`; reading page copy + `Cancel`; each failure shows its copy and `Try again` / `Choose another file`; KEY_REFUSED shows `Open AI import`; REFUSED shows `Type it in`; screenshots `import-sheet`, `import-reading`, `import-failed-limit-dark`. `EditorViewModelTest` `import message shows once`: `initialMessage = "Read from…"` → `state.message` equals it after load; after `messageShown()` it is null.
- [ ] **Step 3:** `./gradlew testDebugUnitTest --tests "*ImportScreenTest" --tests "*ImportViewModelTest" --tests "*EditorViewModelTest"` → compile failure.
- [ ] **Step 4:** Implement.
- [ ] **Step 5:** Same command → PASS; look at the screenshots, light and dark.

### Task 7: Journey, docs, release

**Files:**
- Test: `ui/ImportFlowTest.kt` (new)
- Modify: `README.md`, `docs/design.md` (new "Import (v0.2.15)" section; replace "no server" wording with "the internet is used only to send a file you picked to Google Gemini for AI import"), `app/build.gradle.kts` (`versionCode = 17`, `versionName = "0.2.15"`)

- [ ] **Step 1: Journey test** `ImportFlowTest` (MainActivity, real container, `container.recipeReader = FakeReader(plum cake answer)`, a key saved in `importKey`): tap `New recipe` → `Import from a photo or PDF` → answer the `OpenDocument` request with a test JPEG file uri (Robolectric `shadowOf(activity).peekNextStartedActivityForResult()` + `receiveResult`) → editor shows `Plum Cake` and the message → close → recipe page shows `Refined flour` and `1¼ cup` (as `AmountDisplay` formats it) and the Notes. Second test: no key saved → `Import…` opens `AI import`. Sideways variant of the first with `shotPrefix = "land-"`.
- [ ] **Step 2:** Full suite `./gradlew testDebugUnitTest` → all PASS; check `app/build/screenshots/` import shots.
- [ ] **Step 3:** Bump version; `./gradlew assembleRelease`; copy to `dist/cookbook-0.2.15.apk` and `C:\Users\Umang\Downloads\cookbook-0.2.15.apk`; md5s match.
- [ ] **Step 4: Live check (needs the owner):** ask before touching the phone; install; owner pastes their key in Settings → AI import; import the Plum Cake screenshot, then one handwritten page, one Hindi page, one PDF. Record in the ledger what came over, any `RECITATION`, and the request shape result. If the live call rejects `responseFormat`, switch `ImportPrompt`/request to `generationConfig.responseMimeType = "application/json"` + `responseJsonSchema` (the older documented names), re-run Task 3 tests, rebuild.
- [ ] **Step 5: Release commit** (owner's convention): `git add` the app, docs, schemas (not `dist/`, `.superpowers/`, nor `tools/recipe-pack/add_labels.py` unless the owner says so); commit `Cookbook 0.2.15 (versionCode 17)` with the Co-Authored-By line; tag `v0.2.15`; `git push --follow-tags` only after the owner says the live check is good.
