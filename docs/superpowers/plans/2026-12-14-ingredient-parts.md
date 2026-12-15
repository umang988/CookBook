# Ingredient parts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let a recipe's ingredients be grouped under part names ("Pizza sauce", "Dough") in the editor, on the recipe page, in the shared PDF and from AI import.

**Architecture:** Each ingredient line stores its part name (`""` = no part) in one new column; the recipe stays one flat, ordered list and a title is shown wherever the part changes. A pure domain helper (`IngredientParts`) turns lines into editor rows (titles + lines) and back, and into runs for the recipe page and PDF. A part with no ingredients lives only in the editor session (`EditorDraft.emptyParts`).

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room 2.8 (auto-migration), kotlinx.serialization, Robolectric + JUnit4 tests.

**Spec:** `docs/superpowers/specs/2026-12-14-ingredient-parts-design.md` (read it first). Mockups the owner approved: https://claude.ai/artifact/TViYH2JAvMHQR1qLRjYtQr

## Global Constraints

- Gradle from Git Bash: `. ./env.sh && ./gradlew …` (JDK 21 and the Android SDK are off PATH; env.sh sets them).
- Database version 8, `AutoMigration(from = 7, to = 8)`; `BackupData.FORMAT_VERSION = 8`. Room exports `app/schemas/.../8.json` on build — commit it.
- A recipe with no parts must look and behave exactly as today (no title, no green line, PDF numbered 1…N).
- Removing a part never removes an ingredient. Method steps are untouched (one numbered list).
- Part names: trimmed, inner spaces collapsed, leading "for the "/"for " and a trailing ":" dropped, first letter capitalised, at most 40 characters; blank → not saved.
- Part title look: `MaterialTheme.typography.titleMedium`, `colorScheme.primary`, starting at the 20 dp page margin; **no drag handle on a title** (owner). Lines in a part sit right of a 2 dp vertical line in `MaterialTheme.extra.partLine` at the 20 dp margin; content starts 14 dp after the line. No-part lines have no line.
- `extra.partLine` = `Color(accent.lightSaved)` in light, `Color(accent.dark)` in dark (≥3:1 on the page in all five accents).
- Copy (exact): button "Add part"; sheet titles "New part" / the part's name; "Ingredients you add next go under it."; field label "Part name"; "Or tap one"; buttons "Add part", "Save", "Remove part"; empty-part hint "Search below to add ingredients to <name>."; remove note "Remove part takes away only the name. " + one of: "Its 1 ingredient stays and joins <above>, the part above." / "Its <n> ingredients stay and join <above>, the part above." / "Its 1 ingredient stays, without a part." / "Its <n> ingredients stay, without a part."; for a part with no ingredients the whole note is "Remove part takes it away.".
- Quick picks (new-part sheet only, tap fills the field): Dough, Sauce, Toppings, Filling, Gravy, Marinade, Tadka, Batter, Garnish.
- Text fields go in bottom sheets, never AlertDialogs (they hang Robolectric).
- Tests run under `TestCookbookApp` (never online). Screenshots go to `app/build/screenshots/parts-*.png` and must be looked at.
- Work on branch `feature/ingredient-parts`. Per-task commits are fine there; the release is one squashed commit "Cookbook 0.2.17 (versionCode 19)" made only when the owner asks to release.

## Review Focus

1. Dragging the only ingredient out of a middle part: the part's title must stay (empty, with its hint) until the editor closes — nothing vanishes mid-drag. (Task 1 test)
2. Two separate parts with the same name (Sauce, Dough, Sauce): two titles, PDF numbers restart each time, never merged. (Task 1 runs test, Task 5 sheet test)
3. Tapping a line inside a part on the recipe page opens *that* line's actual-amount sheet (index through the runs). (Task 5 screen test)
4. A backup made by 0.2.16 (format 7) restores with every line part-less, no crash; a 0.2.17 backup round-trips parts. (Task 2 tests)
5. An AI answer whose part text is messy ("For the dough:", "  SAUCE ") or longer than 40 characters is cleaned and capped; lines without a part before the first part stay part-less. (Task 6 test)

---

### Task 1: Parts in the domain

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/domain/Models.kt` (IngredientLine)
- Create: `app/src/main/java/com/homecookbook/app/domain/IngredientParts.kt`
- Test: `app/src/test/java/com/homecookbook/app/domain/IngredientPartsTest.kt`

**Interfaces:**
- Produces:
  - `IngredientLine.part: String = ""` (last constructor parameter, after `nonVeg`).
  - `data class EmptyPart(val name: String, val beforeLine: Int)` — a part title with no lines yet, placed just before line `beforeLine` (`== lines.size` → at the end). Editor-only, never saved.
  - `sealed interface IngredientRow { data class Title(val part: String, val empty: Boolean = false); data class Line(val index: Int, val line: IngredientLine) }`
  - `data class PartRun(val part: String, val indices: IntRange)`
  - `object IngredientParts { const val MAX_NAME = 40; val suggestions: List<String>; fun cleanName(raw: String): String?; fun rows(lines: List<IngredientLine>, empty: List<EmptyPart>): List<IngredientRow>; fun fromRows(rows: List<IngredientRow>): Pair<List<IngredientLine>, List<EmptyPart>>; fun runs(parts: List<String>): List<PartRun> }`

- [ ] **Step 1: Write the failing tests** in `IngredientPartsTest` (helper `l(name, part = "")` builds an `IngredientLine(name.hashCode().toLong(), name, part = part)`; `names(rows)` renders rows as `"#Sauce"`, `"#Toppings(empty)"`, `"Tomato"`):
  - `cleanName`: `"  for the dough: "` → `"Dough"`; `"pizza   sauce"` → `"Pizza sauce"`; `"For Sauce"` → `"Sauce"`; `"   "` → `null`; `":"` → `null`; a 60-letter name → length 40.
  - `rows of lines without parts have no titles`: `[Tomato, Salt]` → `["Tomato", "Salt"]`.
  - `a title wherever the part changes`: Tomato/Sauce, Garlic/Sauce, Maida/Dough → `["#Sauce","Tomato","Garlic","#Dough","Maida"]`; no-part lines first stay above the first title.
  - `an empty part shows at its place`: lines Tomato/Sauce + `EmptyPart("Toppings", 1)` → `["#Sauce","Tomato","#Toppings(empty)"]`.
  - `fromRows gives each line the nearest title above`: rows `[Line Salt, Title Sauce, Line Tomato]` → parts `["", "Sauce"]`, no empty parts.
  - `a title with nothing under it becomes an empty part`: rows `[Title A, Line x, Title B, Title C, Line y]` → `EmptyPart("B", 1)`; x in A, y in C.
  - `round trip keeps rows` for the three shapes above: `rows(fromRows(r)) == r`.
  - `dragging the only line out of a middle part leaves it empty, not gone`: rows of Sauce[Tomato], Dough[Maida], Top[Cheese]; move Maida's row up past `#Dough` (`rows.moved(3, 2)`), `fromRows`, `rows` again → `["#Sauce","Tomato","Maida","#Dough(empty)","#Top","Cheese"]`.
  - `runs`: `["","","Sauce","Sauce","Dough","Sauce"]` → `[("",0..1),("Sauce",2..3),("Dough",4..4),("Sauce",5..5)]`; `[]` → `[]`.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "com.homecookbook.app.domain.IngredientPartsTest"` → FAIL (unresolved `IngredientParts`).

- [ ] **Step 3: Implement** `part` on `IngredientLine` and `IngredientParts.kt`. `rows`: walk lines; before line i first emit `EmptyPart`s with `beforeLine == i` (as `Title(name, empty = true)`, setting the current part), then a `Title(line.part)` when `line.part` is non-blank and differs from the current part; empty parts with `beforeLine >= lines.size` go at the end. `fromRows`: current part starts `""`; a `Title` sets it; a `Line` becomes `line.copy(part = current)`; a `Title` followed by another `Title` or the end becomes `EmptyPart(part, linesSoFar)`. Use the existing `List.moved` from `Editing.kt` in the test.

- [ ] **Step 4: Run** the same command → PASS.

- [ ] **Step 5: Commit** `git add -A app/src/main/java/com/homecookbook/app/domain app/src/test/java/com/homecookbook/app/domain && git commit -m "Parts: domain model for ingredient parts"`

### Task 2: Saving parts (database, repository, backup)

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/data/Entities.kt` (RecipeIngredientEntity), `AppDatabase.kt`, `Dao.kt` (LineRow + both line SELECTs), `RecipeRepository.kt` (observeRecipe, save), `BackupManager.kt` (FORMAT_VERSION + comment)
- Create: `app/schemas/com.homecookbook.app.data.AppDatabase/8.json` (generated by the build)
- Test: `app/src/test/java/com/homecookbook/app/data/MigrationTest.kt`, `RecipeRepositoryTest.kt`, `BackupManagerTest.kt`

**Interfaces:**
- Consumes: `IngredientLine.part` (Task 1).
- Produces: `RecipeIngredientEntity.part: String` (`@ColumnInfo(defaultValue = "") val part: String = ""`, last field, KDoc "Added in database version 8: the part this line is under ("Dough"); "" = none. Older backups get ""."); `LineRow.part: String`; `RecipeRepository.save/observeRecipe` keep `IngredientLine.part`.

- [ ] **Step 1: Write the failing tests:**
  - MigrationTest `version 7 database opens with no parts`: `createDatabase(7)`, insert an ingredient row and a `recipe_ingredients` row for recipe 1 (raw SQL matching the v7 schema), open → `recipe.ingredients.single().part == ""`.
  - RecipeRepositoryTest `parts are saved and read back in order`: save a recipe with lines Salt(""), Tomato("Sauce"), Maida("Dough") → `observeRecipe` gives parts `["", "Sauce", "Dough"]` and the same names in order.
  - BackupManagerTest `parts survive a backup and restore` (round trip) and `a format 7 backup restores with no parts` (write a backup.json with `"formatVersion":7` and a `recipeIngredients` row without `part`, restore, read the recipe → part `""`). Follow the file's existing helpers for building zips.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "com.homecookbook.app.data.*"` → the new tests FAIL (compile error on `part` / missing column).

- [ ] **Step 3: Implement:** entity field; `version = 8` + `AutoMigration(from = 7, to = 8), // 8: recipe_ingredients.part`; `ri.part` in both line queries and `LineRow`; map `part = line.part` in `observeRecipe` and write `part = line.part` in `save`; `FORMAT_VERSION = 8` with the comment extended ("8: recipe_ingredients.part").

- [ ] **Step 4: Run** the same command → PASS; confirm `app/schemas/.../8.json` exists and has the `part` column with default `''`.

- [ ] **Step 5: Commit** `git commit -am "Parts: store each line's part (DB 8, backup format 8)" && git add app/schemas && git commit -m "Room schema 8"`

### Task 3: Editor logic for parts

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/ui/editor/EditorViewModel.kt`
- Test: `app/src/test/java/com/homecookbook/app/ui/EditorViewModelTest.kt`

**Interfaces:**
- Consumes: `IngredientParts`, `EmptyPart`, `IngredientRow` (Task 1); repository keeps `part` (Task 2).
- Produces:
  - `EditorDraft.emptyParts: List<EmptyPart> = emptyList()` (not part of `hasContent`; never saved; `toRecipe` ignores it; `toDraft` leaves it empty).
  - `data class PartSheet(val row: Int?, val name: String, val lineCount: Int, val partAbove: String?)` — `row == null` = a new part; `partAbove` = the title above `row` (null if none).
  - `EditorUiState.partSheet: PartSheet? = null` (also in `Session`).
  - VM: `fun moveRow(from: Int, to: Int)` (replaces `moveIngredient`; row positions from `IngredientParts.rows(draft.ingredients, draft.emptyParts)`; only a `Line` row moves, a `Title` at `from` is ignored), `fun openNewPart()`, `fun openPart(row: Int)`, `fun savePart(name: String)`, `fun removePart()`, `fun closePartSheet()`.
  - New ingredient from the picker (`confirmPicker` with `editingIndex == null`) goes at the end of the rows, so it takes the last title's part (an empty part at the end stops being empty). Updating a line keeps its part. `removePickedLine` removes that line's row (its part stays, possibly empty). Every change goes rows → edit → `fromRows` → `draft.copy(ingredients, emptyParts)`.

- [ ] **Step 1: Write the failing tests** (reuse the file's VM/db setup and its way of picking an ingredient):
  - `a new part takes the next ingredients`: `openNewPart()`, `savePart("  pizza sauce ")` → `partSheet == null`, rows end with `Title("Pizza sauce", empty = true)`; pick Tomato and confirm → its line has part `"Pizza sauce"`, no empty parts; after autosave, `recipes.observeRecipe(id)` gives part `"Pizza sauce"`.
  - `a blank part name is not added`: `savePart("   ")` → draft unchanged, sheet stays open.
  - `renaming a part renames all its lines`: two lines in "Dough", `openPart(titleRow)`, `savePart("Pizza dough")` → both lines' part `"Pizza dough"`.
  - `removing a part keeps its ingredients under the part above`: Sauce[Tomato], Dough[Maida] → `openPart(dough row)` (`partAbove == "Sauce"`, `lineCount == 1`), `removePart()` → Maida's part `"Sauce"`, 2 lines remain; removing the first part leaves its lines part-less.
  - `dragging a line past a title moves it into that part`: Sauce[Tomato, Garlic], Dough[Maida]; `moveRow(2, 3)` (Garlic past `#Dough`) → Garlic part `"Dough"`; `moveRow(0, 1)` on a title → no change.
  - `an empty part is not kept after reopening`: add part "Toppings" with no lines, close the editor, open a new VM on the same recipe → `emptyParts` empty.
  - Update existing callers of `moveIngredient` in this file to `moveRow` (no titles → same positions).

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "com.homecookbook.app.ui.EditorViewModelTest"` → FAIL (unresolved `openNewPart` …).

- [ ] **Step 3: Implement** the interfaces above in `EditorViewModel.kt`, using `IngredientParts.cleanName` in `savePart` (null → return, sheet stays). `goTo` closes the part sheet like the picker.

- [ ] **Step 4: Run** the same command → PASS.

- [ ] **Step 5: Commit** `git commit -am "Parts: editor logic (add, rename, remove, drag across parts)"`

### Task 4: Editor screens for parts

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/ui/editor/IngredientsPage.kt`, `EditorScreen.kt` (actions, wiring, sheet), `app/src/main/java/com/homecookbook/app/ui/theme/Theme.kt` (`ExtraColors.partLine`)
- Create: `app/src/main/java/com/homecookbook/app/ui/editor/PartSheet.kt`, `app/src/main/java/com/homecookbook/app/ui/components/PartLine.kt` (`fun Modifier.partLine(): Modifier` — draws the 2 dp line at the 20 dp margin over the full height and pads content to start 14 dp after it; reused by the recipe page)
- Test: `app/src/test/java/com/homecookbook/app/ui/IngredientPartsScreenTest.kt` (`@Config(qualifiers = "w411dp-h914dp-port-xhdpi")`, `@GraphicsMode(NATIVE)`, `shot()` as in `RecipeLabelsScreenTest`)

**Interfaces:**
- Consumes: Task 3's VM functions and `EditorUiState.partSheet`, `IngredientParts.rows`.
- Produces:
  - `EditorActions`: `onMoveLine` now carries **row** positions (KDoc says so); new `val onNewPart: () -> Unit = {}`, `val onEditPart: (row: Int) -> Unit = {}`.
  - `class PartSheetActions(val onSave: (String) -> Unit, val onRemove: () -> Unit, val onDismiss: () -> Unit)`; `EditorScreen(..., partActions: PartSheetActions = PartSheetActions({}, {}, {}))`.
  - `ExtraColors.partLine: Color`.

- [ ] **Step 1: Write the failing screen tests** (draft with Sauce[Tomato·chopped 4 pcs, Garlic], Dough[Maida 250 g]):
  - `part titles show without a drag handle`: "Pizza sauce" and "Dough" shown; the count of "Drag to reorder" nodes == 3 (lines only).
  - `tapping a part title asks to edit it`: click "Dough" → `onEditPart` got the Dough title's row (3).
  - `Add part opens the new-part sheet and a quick pick fills the name`: state with `partSheet = PartSheet(null, "", 0, null)` shows "New part", "Or tap one", "Toppings"; click "Toppings" then "Add part" (the sheet's button) → `onSave("Toppings")`.
  - `the edit sheet says where the ingredients go`: `partSheet = PartSheet(3, "Dough", 4, "Pizza sauce")` → shows "Remove part takes away only the name. Its 4 ingredients stay and join Pizza sauce, the part above." plus "Remove part" and "Save"; `PartSheet(0, "Pizza sauce", 1, null)` → "… Its 1 ingredient stays, without a part."; `PartSheet(5, "Toppings", 0, "Dough")` → "Remove part takes it away.".
  - `an empty part shows its hint`: `emptyParts = [EmptyPart("Toppings", 3)]` → "Search below to add ingredients to Toppings." shown.
  - `a recipe without parts shows no titles`: lines Tomato, Salt with no part → 2 "Drag to reorder" nodes, the "Add part" button, and no clickable "Edit part" row.
  - Screenshots: `parts-editor`, `parts-editor-dark`, `parts-new-sheet`, `parts-edit-sheet`, and sideways `parts-editor-sideways` (`@Config(qualifiers = "w914dp-h411dp-land-xhdpi")` on that test). Sheets are drawn via `WindowManagerGlobal` root views as in `IngredientSheetTest`'s notes.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "com.homecookbook.app.ui.IngredientPartsScreenTest"` → FAIL.

- [ ] **Step 3: Implement:** `IngredientsPage` draws `IngredientParts.rows(draft.ingredients, draft.emptyParts)`: every row gets `reorderItem(reorder, rowIndex)` (so lines can be dragged past titles); `Line` rows keep the drag handle with `reorderHandle(reorder, rowIndex, rows.size, actions.onMoveLine)` and `onEditLine(line.index)`, and use `Modifier.partLine()` when `line.part` is non-blank; `Title` rows are a clickable row (`onClickLabel = "Edit part"`) with the name and a 16 dp `CookIcons.Edit` in `extra.muted`, no handle, and for `empty` the hint inside `partLine()`. No divider under a part's last line. The "Add part" `TextButton` (Plus icon, primary) sits after the rows, before the search field. `PartSheet` follows `IngredientSheet`'s sheet shell (ModalBottomSheet, 22 dp top corners, `imePadding`, scrolling body, pinned button row); its `UnderlineField` text lives in `rememberSaveable(sheet.row)` initialised from `sheet.name`. Wire `onNewPart = vm::openNewPart`, `onEditPart = vm::openPart`, `onMoveLine = vm::moveRow`, `PartSheetActions(vm::savePart, vm::removePart, vm::closePartSheet)`; Back closes the part sheet first (extend the `BackHandler` condition).

- [ ] **Step 4: Run** the same command → PASS; open each `parts-*.png` and compare with the mockups; run the whole `com.homecookbook.app.ui.*` package → all pass.

- [ ] **Step 5: Commit** `git add -A app/src && git commit -m "Parts: editor screens (titles, green line, part sheet)"`

### Task 5: Recipe page and PDF

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/ui/detail/DetailScreen.kt`, `app/src/main/java/com/homecookbook/app/domain/RecipeSheet.kt`, `app/src/main/java/com/homecookbook/app/data/RecipePdfWriter.kt`
- Test: `app/src/test/java/com/homecookbook/app/domain/RecipeSheetTest.kt`, `app/src/test/java/com/homecookbook/app/data/RecipePdfWriterTest.kt`, `app/src/test/java/com/homecookbook/app/ui/IngredientPartsScreenTest.kt`

**Interfaces:**
- Consumes: `IngredientParts.runs`, `Modifier.partLine()`, `IngredientLine.part`.
- Produces: `SheetRow(name, amount, part: String = "")`.

- [ ] **Step 1: Write the failing tests:**
  - RecipeSheetTest `rows carry their part`: lines Salt(""), Tomato("Sauce") → `rows.map { it.part } == ["", "Sauce"]`.
  - RecipePdfWriterTest `a part draws its title and a line in the accent`: sheet with rows Sauce×2, Dough×2 renders 1 page; some pixel in the 3 px column at the content's left edge, between the first and last ingredient row, is the accent's `lightSaved` colour (± small tolerance like the file's existing colour checks); a sheet without parts has none there.
  - Screen test `the recipe page shows parts and opens the tapped line`: `DetailScreen` with Sauce[Tomato], Dough[Maida, Salt] shows "Sauce" and "Dough"; clicking "Salt" calls the actual-amount sheet for index 2 (assert the sheet shows "Salt" as its title). Screenshot `parts-recipe` and `parts-recipe-dark`.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "*RecipeSheetTest" --tests "*RecipePdfWriterTest" --tests "*IngredientPartsScreenTest"` → new tests FAIL.

- [ ] **Step 3: Implement:**
  - DetailScreen `recipeText`: for each `PartRun` of `recipe.ingredients.map { it.part }`: a title item (non-blank part: `titleMedium`, primary, padding 20 dp start/end, 20 dp top, 6 dp bottom) then `items(run.indices)` drawing `IngredientRow(line, last = i == run.indices.last, …)` wrapped in `partLine()` when the part is non-blank; `onClick` keeps the flat index.
  - RecipeSheet: `part = line.part`.
  - RecipePdfWriter: iterate `IngredientParts.runs(sheet.ingredients.map { it.part })`; a non-blank run starts with a title piece (`keepWithNext = true`, the label's typeface at body size, accent light colour); its rows are indented `PART_INDENT = 10f` with a 1.5 pt vertical line in `accent().lightSaved` at the content's left edge over each row; numbers restart at 1 per run (`i - run.indices.first + 1`); `last` = end of the run. No parts → identical to today.

- [ ] **Step 4: Run** the same command → PASS; look at `parts-recipe*.png`.

- [ ] **Step 5: Commit** `git add -A app/src && git commit -m "Parts: recipe page and PDF"`

### Task 6: AI import keeps parts

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/domain/ImportAnswer.kt`, `ImportDraft.kt`, `ImportMapper.kt`, `app/src/main/java/com/homecookbook/app/data/importer/ImportPrompt.kt`, `app/src/main/java/com/homecookbook/app/data/RecipeRepository.kt` (`saveImport`)
- Test: `app/src/test/java/com/homecookbook/app/domain/ImportMapperTest.kt`, `app/src/test/java/com/homecookbook/app/data/ImportSaveTest.kt`, `app/src/test/java/com/homecookbook/app/data/importer/GeminiRecipeReaderTest.kt`

**Interfaces:**
- Consumes: `IngredientParts.cleanName`, `IngredientLine.part`.
- Produces: `AnswerIngredient.part: String = ""`; `ImportLine(target, states, planned, part: String = "")`; `ImportAnswer` loses `hasHeadings` and `ingredientLines`; schema item gains `"part"` (string) and drops those two top-level fields.

- [ ] **Step 1: Write the failing tests:**
  - ImportMapperTest `parts come from the answer, cleaned`: answer parts `""`, `"For the sauce:"`, `"  pizza  dough "`, and a 60-letter name → draft line parts `""`, `"Sauce"`, `"Pizza dough"`, and the name cut to 40.
  - ImportMapperTest `headings no longer copy the whole list into notes`: an answer whose lines all map cleanly gets notes without `NOTES_HEADING`; one line with `extra` still lists only that line. Replace the two old heading tests (lines ~95 and ~183) with these.
  - ImportSaveTest `an imported recipe keeps its parts`: save a draft with lines in "Dough" and "Sauce" → `observeRecipe` parts match.
  - GeminiRecipeReaderTest: field list at ~202 drops `hasHeadings`/`ingredientLines`; the sample JSON at ~23 may keep them (ignored keys must still parse — assert it does).

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "*ImportMapperTest" --tests "*ImportSaveTest" --tests "*GeminiRecipeReaderTest"` → FAIL.

- [ ] **Step 3: Implement:** prompt line replacing the `hasHeadings` one: `part is the heading this ingredient line sits under, as its short name ("For the dough:" gives "Dough"), or "" when the list has no headings.`; schema `"part" to type("string")` in the item; mapper sets `part = IngredientParts.cleanName(ing.part).orEmpty()` and builds the notes block from `listed` only; `saveImport` passes `part = line.part` into `IngredientLine`.

- [ ] **Step 4: Run** the same command → PASS.

- [ ] **Step 5: Commit** `git commit -am "Parts: AI import keeps ingredient headings as parts"`

### Task 7: Version, docs, full check, APK

**Files:**
- Modify: `app/build.gradle.kts` (`versionCode = 19`, `versionName = "0.2.17"`), `CHANGELOG.md` (0.2.17 section: ingredient parts), `README.md` and `docs/design.md` (a short "Ingredient parts (v0.2.17)" section)

- [ ] **Step 1:** Bump version, write the CHANGELOG/README/design notes (owner-facing words: "Group a recipe's ingredients into parts like Pizza sauce and Dough").
- [ ] **Step 2: Full suite** `. ./env.sh && ./gradlew :app:testDebugUnitTest` → all pass (note the count; was 400+).
- [ ] **Step 3: Build** `./gradlew :app:assembleRelease` → OK; copy the APK to `dist/cookbook-0.2.17.apk` and `C:\Users\Umang\Downloads\cookbook-0.2.17.apk`; record md5s.
- [ ] **Step 4: Commit** on the branch `git commit -am "Cookbook 0.2.17: ingredient parts"`. Do NOT merge, tag, push or publish — the owner decides the release.
