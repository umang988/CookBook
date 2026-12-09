# Recycle Bin Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Delete moves a recipe to a Recycle bin (kept for ever) from which it can be restored or deleted forever, each step asking first.

**Architecture:** A nullable `deletedAt` column on `recipes` (Room v5 auto-migration, backup format 5). Binning/restoring is one UPDATE that leaves `updatedAt` alone; `RecipeRepository.save` keeps the stored value (like `favourite`). Home and Method hints read only recipes with `deletedAt IS NULL`; a new bin screen (Settings → Recycle bin) and the recipe page in read-only "bin mode" offer Restore / Delete forever.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room 2.8, kotlinx.serialization, Robolectric tests.

**Spec:** docs/superpowers/specs/2026-12-09-recycle-bin-design.md

## Global Constraints
- **Precondition:** the Favourites change (plan 2026-12-09-favourites, v0.2.11, DB v4, backup format 4) is finished — its ledger `.superpowers/sdd/2026-12-09-favourites/progress.md` shows Task 4 complete and nothing in `app/` changed for 10 minutes. Do not edit code before that.
- Copy, exactly:
  - Move dialog: title `Move ‹name› to the recycle bin?`, text `You can bring it back from Settings → Recycle bin.`, buttons `Cancel` / `Move to bin`.
  - Restore dialog: title `Put ‹name› back in your recipes?`, buttons `Cancel` / `Restore`.
  - Delete-forever dialog: title `Delete ‹name› forever?`, text `It and its photos will be removed from this phone. This can't be undone.`, buttons `Cancel` / `Delete forever`.
  - Bin screen: title `Recycle bin`, line `Recipes stay here until you delete them forever.`, row date `Deleted 9 Dec 2026` (`d MMM yyyy`, default locale), row buttons `Restore` / `Delete forever`, empty `Nothing in the bin.`
  - Settings section `Recycle bin`: `Deleted recipes wait here until you restore them or delete them forever.`; button `Open recycle bin`, or `Open recycle bin (3)` when the bin holds 3.
  - Recipe page in bin mode: banner `In the recycle bin since 9 Dec 2026` with `Restore` / `Delete forever`.
- ‹name› is `displayName` ("Untitled recipe" for a blank name).
- No "Empty bin" action; nothing ever clears the bin automatically.
- Binning and restoring never change `updatedAt`.
- Version 0.2.12, versionCode 14. Not a git repo: no commits; the ledger is kept by hand in `.superpowers/sdd/2026-12-09-recycle-bin/progress.md`.
- Build/test: `source env.sh` then `./gradlew testDebugUnitTest` / `assembleRelease`.

## Review Focus
1. Delete forever from the read-only recipe page lands on the bin, not Settings: the page leaves once even though both "left" and "recipe gone" fire → Task 4 journey ends on `Nothing in the bin.` after Delete forever from the page.
2. Editing or recording an actual amount on a recipe never bins/unbins it → Task 1 test `save keeps the bin state`.
3. A restored recipe keeps its photos, steps, lines and favourite and returns to its old list position → Task 1 test `restoring from the bin puts it back unchanged`.
4. Restoring a format-4 backup (no `deletedAt`) puts nothing in the bin; a format-5 backup puts binned recipes back in the bin → Task 1 backup tests.
5. A binned recipe's steps stop appearing as Method hints → Task 1 test `binned recipes don't feed the Method hints`.

---

### Task 1: Bin state in data, migration and backup

**Files:**
- Modify: `data/Entities.kt` (RecipeEntity), `data/AppDatabase.kt` (version 5, `AutoMigration(from = 4, to = 5)`), `data/Dao.kt` (RecipeDao), `data/RecipeRepository.kt`, `data/BackupManager.kt` (`FORMAT_VERSION = 5`, comment `5: recipes.deletedAt`), `domain/Models.kt`
- Generated: `app/schemas/com.homecookbook.app.data.AppDatabase/5.json`
- Test: `data/RecipeRepositoryTest.kt`, `data/MigrationTest.kt`, `data/BackupManagerTest.kt`

**Interfaces:**
- Produces:
  - `RecipeEntity.deletedAt: Long? = null` with `@ColumnInfo(defaultValue = "NULL")` (last field).
  - `Recipe.deletedAt: Long? = null` (read-only, like `favourite`) and `val inBin: Boolean get() = deletedAt != null`.
  - `data class BinnedRecipe(val id: Long, val name: String, val coverPhoto: String?, val deletedAt: Long)` with `displayName` (in `domain/Models.kt`).
  - `RecipeRepository.observeBin(): Flow<List<BinnedRecipe>>` (most recently deleted first), `suspend fun moveToBin(id: Long)` (sets `clock()`), `suspend fun restoreFromBin(id: Long)`. Existing `delete(id): List<String>` stays the real delete (bin's Delete forever and the editor's empty-recipe cleanup).
  - DAO: `observeRecipes()` gains `WHERE deletedAt IS NULL`; `observeBinnedRecipes(): Flow<List<RecipeEntity>>` (`WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC`); `setDeletedAt(id: Long, at: Long?)`; `deletedAt(id: Long): Long?`; `stepTexts` joins `recipes` and skips binned ones.

- [ ] **Step 1: Tests**, RecipeRepositoryTest (clock is a var so tests can move it):
  - `moving to the bin hides the recipe and keeps everything`: save (photo `a.jpg`, one step) at now=1000; now=5000, `moveToBin` → `observeSummaries()` empty; `observeBin().single()` has name, `coverPhoto == "a.jpg"`, `deletedAt == 5000`; `observeRecipe(id)` still has the step, `deletedAt == 5000`, `updatedAt == 1000`.
  - `restoring from the bin puts it back unchanged`: favourite + binned + `restoreFromBin` → in summaries, `favourite == true`, `updatedAt == 1000`, `deletedAt == null`, `observeBin()` empty.
  - `the bin lists the most recently deleted first`: bin A at 2000, B at 3000 → names `[B, A]`.
  - `save keeps the bin state`: bin, then `save(loaded.copy(name = "x", deletedAt = null))` → still in the bin; a normal recipe saved with `copy(deletedAt = 123)` stays out of it.
  - `binned recipes don't feed the Method hints`: A (step "A1") binned, B ("B1") → `stepTexts(0) == ["B1"]`.
- [ ] **Step 2: Tests**, MigrationTest `version 4 database opens with nothing in the bin` (`createDatabase(4)` → recipe present in `observeSummaries()`, `deletedAt == null`). BackupManagerTest `the recycle bin survives a backup round trip` (binned recipe with `aloo.jpg` → new phone: not in summaries, in `observeBin()`, photo file restored) and `a version 4 backup restores with nothing in the bin` (format-4 JSON with `favourite: true`, no `deletedAt` → in summaries, favourite kept).
- [ ] **Step 3:** Run `./gradlew testDebugUnitTest --tests "*RecipeRepositoryTest" --tests "*MigrationTest" --tests "*BackupManagerTest"` → compile failure on `deletedAt`/`moveToBin`.
- [ ] **Step 4:** Implement. `save` sets `deletedAt = if (recipe.id == 0L) null else dao.deletedAt(recipe.id)`. `observeBin` combines `observeBinnedRecipes()` with `observeAllPhotos()` for the cover (first by position).
- [ ] **Step 5:** Same command → PASS; `5.json` exists.

### Task 2: Recipe page — ask before binning, read-only bin mode

**Files:**
- Create: `ui/bin/BinDialogs.kt` — `MoveToBinDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit)`, `RestoreDialog(...)`, `DeleteForeverDialog(...)` with the Global Constraints copy (AlertDialog, TextButtons, like today's delete dialog).
- Modify: `ui/detail/DetailViewModel.kt`, `ui/detail/DetailScreen.kt`
- Test: `ui/DetailViewModelTest.kt`, new `ui/RecycleBinScreenTest.kt`

**Interfaces:**
- Consumes: Task 1 `moveToBin`, `restoreFromBin`, `delete`, `Recipe.inBin`, `Recipe.deletedAt`.
- Produces: `DetailViewModel.moveToBin()` (replaces `delete()`), `restore()`, `deleteForever()`; `DetailUiState.left: Boolean` (replaces `deleted`; true after any of the three). `DetailScreen(..., onDelete, ..., onRestore: () -> Unit = {}, onDeleteForever: () -> Unit = {})` — `onDelete` now means "move to bin". A shared `fun deletedDate(at: Long): String` (`d MMM yyyy`, default locale) in `BinDialogs.kt`.

- [ ] **Step 1: Tests**, DetailViewModelTest: `moveToBin bins the recipe and leaves the page` (`left` true; `observeBin()` has it); `restore brings it back and leaves the page`; `deleteForever removes the recipe and its photo files` (write `photos.file("x.jpg")`, save with that photo, bin, `deleteForever` → `left`, file gone, `observeRecipe` null).
- [ ] **Step 2: Tests**, RecycleBinScreenTest (same rule/theme setup as FavouriteScreenTest):
  - `delete asks before moving to the bin`: tap "Delete recipe" → `Move Rajma to the recycle bin?` shown, `onDelete` not yet called; "Cancel" → not called, dialog gone; again + "Move to bin" → called once.
  - `a binned recipe is read-only`: `Recipe(name = "Rajma", deletedAt = <9 Dec 2026 12:00 local>)` → no "Edit recipe", "Share recipe", "View PDF", "Delete recipe", "Add to favourites"; text `In the recycle bin since 9 Dec 2026`; "Back" exists.
  - `restore and delete forever on the page ask first`: tapping banner "Restore" shows `Put Rajma back in your recipes?`, confirm (dialog's "Restore", matched with `hasAnyAncestor(isDialog())`) calls `onRestore` once; "Delete forever" shows `Delete Rajma forever?` + `This can't be undone.` (substring), confirm calls `onDeleteForever` once.
- [ ] **Step 3:** Run the two test classes → compile failure.
- [ ] **Step 4:** Implement. Bin mode: `PhotoButtons` shows only Back; the banner is the first item of `recipeText` (both layouts): a tinted rounded box (`MaterialTheme.extra.tint`) with the line and a Row of `GreenButton("Restore")` + outlined `Delete forever`; ingredient taps do nothing. `DetailRoute` calls `onBack` at most once (remembered flag), on `left` or on the recipe disappearing.
- [ ] **Step 5:** Run DetailViewModelTest, RecycleBinScreenTest, FavouriteScreenTest, LandscapeTest, DarkModeTest, VideoLinkScreenTest → PASS (fix call sites renamed from `delete`/`deleted`).

### Task 3: Bin screen, Settings entry, navigation

**Files:**
- Create: `ui/bin/RecycleBinViewModel.kt`, `ui/bin/RecycleBinScreen.kt`
- Modify: `ui/settings/SettingsViewModel.kt`, `ui/settings/SettingsScreen.kt`, `ui/Navigation.kt`
- Test: `ui/RecycleBinScreenTest.kt`, new `ui/RecycleBinViewModelTest.kt`, `ui/SettingsViewModelTest.kt`

**Interfaces:**
- Consumes: Task 1 `observeBin`, `restoreFromBin`, `delete`; Task 2 dialogs + `deletedDate`.
- Produces: `RecycleBinUiState(loading: Boolean = true, recipes: List<BinnedRecipe> = emptyList())`; `RecycleBinViewModel(recipes: RecipeRepository, photos: PhotoStore)` with `state`, `restore(id: Long)`, `deleteForever(id: Long)`; `RecycleBinScreen(state, photoFile: (String) -> File, onBack, onOpenRecipe: (Long) -> Unit, onRestore: (Long) -> Unit, onDeleteForever: (Long) -> Unit)` (dialogs live inside it, keyed by recipe id with `rememberSaveable`); `RecycleBinRoute(onBack, onOpenRecipe)`. `SettingsUiState.binCount: Int = 0`; `SettingsViewModel(..., binCount: Flow<Int> = flowOf(0))`; `SettingsScreen(..., onOpenBin: () -> Unit = {})`; `SettingsRoute(onBack, onOpenBin)`; `@Serializable object RecycleBinDest`.

- [ ] **Step 1: Tests**, RecycleBinScreenTest: `the bin lists recipes with when they were deleted` (two rows, `Deleted 9 Dec 2026`); `an empty bin says so` (`Nothing in the bin.`); `restore from the list asks first` (`Put Upma back in your recipes?` → confirm → `onRestore(2)`; Cancel → nothing); `delete forever from the list asks first` (→ `onDeleteForever(2)`); `tapping a recipe opens it` (tap "Upma" → `onOpenRecipe(2)`); `settings shows the bin with its count` (`SettingsScreen` with `binCount = 3` → `Open recycle bin (3)`, tap → `onOpenBin`; `binCount = 0` → `Open recycle bin`).
- [ ] **Step 2: Tests**, RecycleBinViewModelTest: `restore takes the recipe out of the bin`; `deleteForever removes it and its photo files`. SettingsViewModelTest: `the bin count comes from the bin` (`binCount = flowOf(2)` → `state.binCount == 2`).
- [ ] **Step 3:** Run them → compile failure.
- [ ] **Step 4:** Implement. Screen layout like Settings (Scaffold, back IconButton, `headlineMedium` title, `ReadableWidth`); rows: 56dp rounded `RecipeImage` cover, name (`titleMedium`) + date (`labelMedium`, muted), then `TextButton("Restore")` and `TextButton("Delete forever")`; row tap opens the recipe. Settings section goes after Restore, before About, with an outlined button styled like "Restore from file" (trash icon). The route passes `it.recipes.observeBin().map { it.size }`. Nav: Settings → `RecycleBinDest`; bin → `RecipeDest(id)`.
- [ ] **Step 5:** Run → PASS.

### Task 4: Journey, release

**Files:** `test/.../ui/AppFlowTest.kt`, `app/build.gradle.kts`, `docs/design.md`, `README.md`

- [ ] **Step 1: Journey** (runs upright and sideways). After the Favourites part (`tap("All")`): open "Aloo jeera" → "Delete recipe" → `Move Aloo jeera to the recycle bin?` (shot `9f-move-to-bin`) → "Move to bin" → `Your cookbook is empty` → "Settings and backup" → "Open recycle bin (1)" → `Deleted ` (shot `9g-bin`) → row "Restore" → confirm in dialog → `Nothing in the bin.` → "Back" → continue the existing Settings checks (start at `waitForText("Grid")`). At the very end (Home grid with "Aloo"): open it → bin it → Settings → "Open recycle bin (1)" → tap "Aloo jeera" → `In the recycle bin since` (shot `11-bin-recipe`) → "Delete forever" → confirm in dialog → `Nothing in the bin.` (proves the page left once and landed on the bin).
- [ ] **Step 2:** Full suite `./gradlew testDebugUnitTest` → all PASS; look at the new screenshots (upright + `land-`).
- [ ] **Step 3:** versionCode 14 / versionName "0.2.12"; docs/design.md "Recycle bin (v0.2.12)" section; README one line.
- [ ] **Step 4:** `./gradlew assembleRelease` → copy to `dist/cookbook-0.2.12.apk` and `C:\Users\Umang\Downloads\cookbook-0.2.12.apk`.
- [ ] **Step 5:** One fresh whole-change review; fix what it confirms; rerun the suite.
