# Optional ingredients Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let any ingredient line be ticked "Optional" in the editor, show it on the editor list, recipe page and shared PDF, and have AI import tick it when the file says so.

**Architecture:** One yes/no field on each ingredient line (`IngredientLine.optional`), stored in a new `recipe_ingredients.optional` column (Room auto-migration 8→9) that rides in backups as part of the line entity. One domain property (`IngredientLine.detailText`) gives the grey line under the name ("roasted · optional") so every screen says it the same way.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room 2.8 (auto-migration), kotlinx.serialization, Robolectric + JUnit4 tests.

**Spec:** `docs/superpowers/specs/2026-12-14-optional-ingredients-design.md` (read it first). Builds on ingredient parts: `docs/superpowers/specs/2026-12-14-ingredient-parts-design.md` and its plan.

## Global Constraints

- **Base:** ingredient parts was released alone as 0.2.17: `main` = ad64372 "Cookbook 0.2.17 (versionCode 19)", tag v0.2.17 (DB 8, backup format 8). Do not build on the old `feature/ingredient-parts` branch.
- Branch `feature/optional-ingredients`, created from `main` ad64372. Per-task commits are fine. Do NOT merge, tag, push or publish.
- CHANGELOG: a new `## [0.2.18]` section above `## [0.2.17] - 2026-12-15`; leave the released 0.2.17 section as it is.
- Release number: **0.2.18 (versionCode 20)**, its own CHANGELOG section; the release is one commit "Cookbook 0.2.18 (versionCode 20)" made only when the owner asks.
- Gradle from Git Bash: `. ./env.sh && ./gradlew …` (JDK 21 and the Android SDK are off PATH; env.sh sets them).
- Database version 9, `AutoMigration(from = 8, to = 9), // 9: recipe_ingredients.optional`; `BackupData.FORMAT_VERSION = 9`. Room exports `app/schemas/com.homecookbook.app.data.AppDatabase/9.json` on build: commit it.
- `IngredientLine.optional: Boolean = false` is the last constructor parameter (after `part`). `RecipeIngredientEntity.optional` is `@ColumnInfo(defaultValue = "0") val optional: Boolean = false`, last field (after `part`).
- Copy (exact): checkbox label "Optional"; the grey line word is lower-case "optional", after the prep words, joined with " · " ("roasted · optional"), or alone ("optional"); the sheet's preview line adds "optional" as its last " · " piece ("50 g · roasted · optional"); PDF row name ends " (optional)" ("Cashews, roasted (optional)").
- A recipe with nothing optional looks and behaves exactly as today (no checkbox state shown anywhere but the sheet).
- A newly picked ingredient starts unticked; editing a line keeps its flag (and its part).
- An optional non-veg ingredient still makes the recipe non-veg (`autoDiet` unchanged).
- Tests run under `TestCookbookApp` (never online). Screenshots go to `app/build/screenshots/optional-*.png` and must be looked at.

## Review Focus

1. Editing an optional line (changing only its amount) keeps it optional, and unticking it saves as not optional. (Task 2 VM test)
2. An optional line inside a part stays in that part after it's ticked or edited. (Task 2 VM test)
3. Gemini ignores the new field and writes "(optional)" in `extra` with `optional = false`: the line is still marked optional and is not sent to Notes for that word alone; "optional, or use almonds" is marked optional and still listed in Notes. (Task 4 mapper tests)
4. The phone's backups restore with nothing optional: a format 7 file (0.2.16) and a format 8 file (parts build). (Task 1 backup tests)
5. An optional egg still makes the dish non-veg. (Task 1 domain test)

---

### Task 1: Store the flag (domain, database, backup)

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/domain/Models.kt` (IngredientLine), `app/src/main/java/com/homecookbook/app/data/Entities.kt` (RecipeIngredientEntity), `AppDatabase.kt`, `Dao.kt` (LineRow + both line SELECTs, which already list `ri.note`), `RecipeRepository.kt` (`observeRecipe` mapping, `save`), `BackupManager.kt` (FORMAT_VERSION + its comment)
- Create: `app/schemas/com.homecookbook.app.data.AppDatabase/9.json` (generated)
- Test: `app/src/test/java/com/homecookbook/app/domain/OptionalIngredientTest.kt` (new), `app/src/test/java/com/homecookbook/app/data/MigrationTest.kt`, `RecipeRepositoryTest.kt`, `BackupManagerTest.kt`

**Interfaces:**
- Produces: `IngredientLine.optional: Boolean = false`; `val IngredientLine.detailText: String` (member property next to `stateText`; KDoc: the grey line under the name); `RecipeIngredientEntity.optional` (KDoc "Added in database version 9: the recipe can be made without it. Older backups get false."); `LineRow.optional: Boolean`; repository `save`/`observeRecipe` keep the flag.

- [ ] **Step 0:** On `main`, check `git rev-parse --short HEAD` is ad64372 (or a later release commit, if the owner shipped something since) and `git status` shows only the two untracked optional-ingredients docs, then `git switch -c feature/optional-ingredients`, then `git add docs/superpowers/specs/2026-12-14-optional-ingredients-design.md docs/superpowers/plans/2026-12-14-optional-ingredients.md && git commit -m "Optional ingredients: design and plan"`. Run the full suite once and note the baseline count and any known flaky test (the parts ledger names `UrlConnectionTransportTest` "cancelling stops a request…").

- [ ] **Step 1: Write the failing tests:**
  - OptionalIngredientTest `detailText`: no states, not optional → `""`; states boiled, peeled + optional → `"boiled, peeled · optional"`; no states + optional → `"optional"`; states only → `"boiled, peeled"` (same as `stateText`).
  - OptionalIngredientTest `an optional egg still makes the recipe non-veg`: `Recipe(ingredients = [Paneer(nonVeg=false), Egg(nonVeg=true, optional=true)]).autoDiet == Diet.NON_VEG`.
  - MigrationTest `version 8 database opens with nothing optional`: `createDatabase(8)`, insert an ingredient row and a `recipe_ingredients` row (raw SQL matching the v8 schema, part `'Sauce'`), open → the line has `optional == false` and still `part == "Sauce"`.
  - RecipeRepositoryTest `optional is saved and read back per line`: lines Salt(optional=false), Cashews(optional=true, part "Topping") → `observeRecipe` gives `[false, true]`, Cashews' part still "Topping".
  - BackupManagerTest `optional survives a backup round trip` (use `addAlooRecipe`-style setup with one optional line) and `a version 8 backup restores with nothing optional` (backup.json `"formatVersion":8` whose `recipeIngredients` row has `part` but no `optional`) and `a version 7 backup restores with nothing optional` (row with neither field). Follow the file's existing format-N tests.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "*OptionalIngredientTest" --tests "com.homecookbook.app.data.*"` → new tests FAIL (unresolved `optional` / missing column).

- [ ] **Step 3: Implement** the Interfaces above: `version = 9` plus the AutoMigration line; `ri.optional` in both line queries and `LineRow`; `optional = line.optional` in `observeRecipe` and in `save`'s `RecipeIngredientEntity`; `FORMAT_VERSION = 9`, comment extended with "9: recipe_ingredients.optional".

- [ ] **Step 4: Run** the same command → PASS; confirm `9.json` exists with column `optional` INTEGER NOT NULL default `'0'`.

- [ ] **Step 5: Commit** `git add -A app/src app/schemas && git commit -m "Optional: store each line's flag (DB 9, backup format 9)"`

### Task 2: Tick it in the editor

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/ui/editor/EditorViewModel.kt` (PickerState, `openPickerForEdit`, `confirmPicker`, new `toggleOptional`), `EditorScreen.kt` (`SheetActions`, wiring), `IngredientSheet.kt` (checkbox row, preview), `IngredientsPage.kt` (grey line)
- Test: `app/src/test/java/com/homecookbook/app/ui/EditorViewModelTest.kt`, `app/src/test/java/com/homecookbook/app/ui/OptionalIngredientScreenTest.kt` (new; `@Config(qualifiers = "w411dp-h914dp-port-xhdpi")`, `@GraphicsMode(NATIVE)`, sheet setup like `IngredientSheetTest`, `shot()` like `RecipeLabelsScreenTest`; sheets are drawn via the `WindowManagerGlobal` root view as noted in `IngredientSheetTest`)

**Interfaces:**
- Consumes: `IngredientLine.optional`, `detailText` (Task 1).
- Produces: `PickerState.optional: Boolean = false`; `EditorViewModel.toggleOptional()`; `SheetActions.onToggleOptional: () -> Unit = {}` (last parameter, defaulted so existing `SheetActions(...)` calls in tests still compile).

- [ ] **Step 1: Write the failing tests:**
  - EditorViewModelTest `ticking optional marks the line and it is saved`: `open("Potato")` → `picker.optional == false`; `toggleOptional()`; `confirmPicker()` → line `optional == true`; after autosave `recipes.observeRecipe(id)` has it optional.
  - EditorViewModelTest `editing an optional line keeps it optional until unticked`: add an optional Potato; `openPickerForEdit(0)` → `picker.optional == true`; change planned qty, confirm → still optional; open again, `toggleOptional()`, confirm → `optional == false`.
  - EditorViewModelTest `an optional line keeps its part`: with the parts API (`openNewPart()`, `savePart("Topping")`), add Potato, tick optional on edit, confirm → part still "Topping", optional true. Read state only through `awaitState { … }`, never `state.value` directly (direct reads race the options flow; the parts tests were fixed for this).
  - OptionalIngredientScreenTest `the sheet has an Optional checkbox that toggles`: `PickerState(..., plannedQty = "2", plannedUnit = PIECE)` with a `SheetActions` whose `onToggleOptional` counts → node with text "Optional" exists; `performClick()` on it → count 1. With `optional = true`: the toggleable node `assertIsOn()` and the preview reads "2 pcs · optional". Screenshot `optional-sheet` (dark too: `optional-sheet-dark`).
  - OptionalIngredientScreenTest `the editor list shows optional under the name`: draft lines Cashews(states roasted, optional), Salt → "roasted · optional" shown, and `onAllNodesWithText("optional", substring = true)` has exactly 1 node (Salt shows none). Screenshot `optional-editor`.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "*EditorViewModelTest" --tests "*OptionalIngredientScreenTest"` → FAIL.

- [ ] **Step 3: Implement:** `openPickerForEdit` copies `line.optional`; `confirmPicker` builds the line with `optional = picker.optional` (keep whatever parts did for `part`); `toggleOptional() = editPicker { it.copy(optional = !it.optional) }`; wire `onToggleOptional = vm::toggleOptional`. In `IngredientSheet`, after the actual-amount block (last item of the scrolling column), a full-width row `Modifier.toggleable(value = picker.optional, role = Role.Checkbox, onValueChange = { actions.onToggleOptional() })` holding a Material 3 `Checkbox(checked = picker.optional, onCheckedChange = null)` (primary colour) and `Text("Optional")` in `bodyMedium`; its box lines up with the chips above at the 20 dp margin, 12 dp above it. The preview list gets `"optional".takeIf { picker.optional }` as its last piece. In `IngredientsPage`'s line row, the grey line shows `line.detailText` when it is non-empty (replacing the states-only check).

- [ ] **Step 4: Run** the same command → PASS; look at `optional-sheet*.png` and `optional-editor.png`; run the whole `com.homecookbook.app.ui.*` package → all pass.

- [ ] **Step 5: Commit** `git add -A app/src && git commit -m "Optional: checkbox in the ingredient sheet, mark in the editor list"`

### Task 3: Recipe page and PDF

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/ui/detail/DetailScreen.kt` (`IngredientRow` and `ActualAmountSheet` grey lines), `app/src/main/java/com/homecookbook/app/domain/RecipeSheet.kt` (row name)
- Test: `app/src/test/java/com/homecookbook/app/domain/RecipeSheetTest.kt`, `app/src/test/java/com/homecookbook/app/ui/OptionalIngredientScreenTest.kt`

**Interfaces:**
- Consumes: `IngredientLine.detailText`, `IngredientLine.optional` (Task 1).

- [ ] **Step 1: Write the failing tests:**
  - RecipeSheetTest `an optional row says so after its name`: optional Cashews with state roasted → name `"Cashews, roasted (optional)"`; optional Salt with no state and no amount → `"Salt (optional)"`, amount `""`; a non-optional line is unchanged (existing tests still pass).
  - OptionalIngredientScreenTest `the recipe page shows optional under the name`: `DetailScreen` (set up as in `NoGuessMarksTest`) with Cashews(roasted, optional, 50 g) and Salt → "roasted · optional" shown; clicking "Cashews" opens the actual-amount sheet, after which "roasted · optional" appears on 2 nodes (row + sheet). Screenshots `optional-recipe`, `optional-recipe-dark`.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "*RecipeSheetTest" --tests "*OptionalIngredientScreenTest"` → new tests FAIL.

- [ ] **Step 3: Implement:** both DetailScreen grey lines show `line.detailText` when non-empty (keeping each one's current style); `RecipeSheet.of` appends `" (optional)"` to the row name when `line.optional` (keep whatever parts added to `SheetRow`). The PDF writer needs no change: it draws `SheetRow.name`.

- [ ] **Step 4: Run** the same command → PASS; look at `optional-recipe*.png`.

- [ ] **Step 5: Commit** `git add -A app/src && git commit -m "Optional: recipe page and PDF"`

### Task 4: AI import ticks it

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/domain/ImportAnswer.kt` (AnswerIngredient), `ImportDraft.kt` (ImportLine), `ImportMapper.kt`, `app/src/main/java/com/homecookbook/app/data/importer/ImportPrompt.kt` (text + schema item), `app/src/main/java/com/homecookbook/app/data/RecipeRepository.kt` (`saveImport`)
- Test: `app/src/test/java/com/homecookbook/app/domain/ImportMapperTest.kt`, `app/src/test/java/com/homecookbook/app/data/ImportSaveTest.kt`, `app/src/test/java/com/homecookbook/app/data/importer/GeminiRecipeReaderTest.kt`

**Interfaces:**
- Consumes: `IngredientLine.optional` (Task 1).
- Produces: `AnswerIngredient.optional: Boolean = false`; `ImportLine(..., optional: Boolean = false)` (last parameter); schema item gains `"optional" to type("boolean")`.

- [ ] **Step 1: Write the failing tests:**
  - ImportMapperTest `optional comes from the answer`: `AnswerIngredient(written = "50 g cashews (optional)", name = "cashews", quantity = 50.0, unit = "g", optional = true)` → draft line `optional == true`; notes have no `NOTES_HEADING` (that line lost nothing).
  - ImportMapperTest `optional left in extra still marks the line`: same line with `optional = false, extra = "(optional)"` → `optional == true`, notes have no `NOTES_HEADING`. Also `extra = "Optional"` and `extra = "optional:"` → same.
  - ImportMapperTest `optional with other extra words is marked and still listed`: `extra = "optional, or use almonds"` → `optional == true` and notes contain `"• 50 g cashews (optional)"` under `NOTES_HEADING` (use that line's `written`).
  - ImportSaveTest `an imported recipe keeps optional lines`: save a draft with one optional and one plain line → `observeRecipe` gives `[true, false]`.
  - GeminiRecipeReaderTest: add `"optional"` to the prompt's field list in `prompt defines the fields…`; assert `ImportPrompt.schema`'s ingredient item lists `optional` in `properties` and `required`.

- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "*ImportMapperTest" --tests "*ImportSaveTest" --tests "*GeminiRecipeReaderTest"` → FAIL.

- [ ] **Step 3: Implement:** leave the parts `part is …` prompt line and `ImportMapper.partName()` / part inheritance as they are. Prompt line after the `extra` line: `optional is true only when the line marks the ingredient as optional, such as "(optional)" or "optional:"; then leave that word out of extra.` Mapper: a private `OPTIONAL_WORD` regex matching the word "optional" (any case) with its surrounding brackets/colon/comma; `optional = ing.optional || OPTIONAL_WORD.containsMatchIn(ing.extra)`; the extra that decides whether the line goes to Notes is `ing.extra` with that word removed and trimmed of leftover punctuation and spaces. `saveImport` passes `optional = line.optional` into `IngredientLine`.

- [ ] **Step 4: Run** the same command → PASS.

- [ ] **Step 5: Commit** `git commit -am "Optional: AI import ticks optional ingredients"`

### Task 5: Docs, full check, APK

**Files:**
- Modify: `app/build.gradle.kts` (`versionCode = 20`, `versionName = "0.2.18"`), `CHANGELOG.md` (new 0.2.18 section: "Tick Optional on an ingredient; it shows as optional on the recipe page and in the PDF, and AI import ticks it for you."), `README.md` and `docs/design.md` (a short "Optional ingredients (v0.2.18)" note after the parts one).

- [ ] **Step 1:** Bump the version and write the CHANGELOG/README/design notes in owner-facing words.
- [ ] **Step 2: Full suite** `. ./env.sh && ./gradlew :app:testDebugUnitTest` → all pass except the known flaky test from the baseline (note the count).
- [ ] **Step 3: Build** `./gradlew :app:assembleRelease` → OK; copy the APK to `dist/cookbook-0.2.18.apk` and `C:\Users\Umang\Downloads\cookbook-0.2.18.apk` (leave the released 0.2.17 files alone); record the md5.
- [ ] **Step 4: Commit** `git commit -am "Cookbook 0.2.18: optional ingredients"`. Do NOT merge, tag, push or publish: the owner decides the release.
