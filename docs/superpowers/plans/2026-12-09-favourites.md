# Favourites Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mark recipes as favourites with a heart on the recipe page, and find them in a "Favourites" tab on Home.

**Architecture:** A `favourite` column on `recipes` (Room v4 auto-migration, backup format 4). It is flipped by one atomic SQL UPDATE that leaves `updatedAt` alone. `RecipeRepository.save` keeps the stored value, so the editor, autosave and actual-amount saves never touch it. Home's two-state "perfecting only" filter becomes a three-value `HomeFilter`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room 2.8, kotlinx.serialization, Robolectric tests.

**Spec:** docs/superpowers/specs/2026-12-09-favourites-design.md

## Global Constraints
- Tab labels, in order: "All", "Favourites", "Still perfecting".
- Empty Favourites tab with no search: "No favourites yet. Tap the heart on a recipe to keep it here."
- Heart button descriptions: "Add to favourites" (off) / "Remove from favourites" (on). Card badge description: "Favourite".
- Marking a favourite never changes `updatedAt` (list order stays the same).
- Version 0.2.11, versionCode 13. Not a git repo: no commits; the ledger is kept by hand.
- Build/test: `source env.sh` (sets JAVA_HOME/ANDROID_HOME) then `./gradlew testDebugUnitTest` / `assembleRelease`.

## Review Focus
1. Editing a favourite (editor autosave) keeps it a favourite → Task 1 test `save keeps the favourite flag`.
2. Recording an actual amount on the recipe page keeps the favourite → Task 2 test `recording an actual amount keeps the favourite`.
3. A double tap on the heart ends where two toggles should (back to off), not stuck on → Task 1 test `toggling twice returns to not favourite` (atomic `NOT favourite`).
4. Restoring a format-3 backup (no field) works and gives no favourites → Task 1 test.
5. Search inside the Favourites tab only finds favourites → Task 3 test.

---

### Task 1: Favourite flag in data, migration and backup

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/data/Entities.kt` (RecipeEntity), `AppDatabase.kt` (version 4, `AutoMigration(from = 3, to = 4)`), `Dao.kt` (RecipeDao), `RecipeRepository.kt`, `BackupManager.kt` (`FORMAT_VERSION = 4`), `domain/Models.kt` (Recipe, RecipeSummary)
- Generated: `app/schemas/com.homecookbook.app.data.AppDatabase/4.json` (by the build)
- Test: `data/RecipeRepositoryTest.kt`, `data/MigrationTest.kt`, `data/BackupManagerTest.kt`

**Interfaces:**
- Produces: `RecipeEntity.favourite: Boolean = false` with `@ColumnInfo(defaultValue = "0")`; `Recipe.favourite: Boolean = false`; `RecipeSummary.favourite: Boolean = false` (last parameter); `RecipeRepository.toggleFavourite(id: Long)` (suspend).
- DAO: `@Query("UPDATE recipes SET favourite = NOT favourite WHERE id = :id") suspend fun toggleFavourite(id: Long)`; `@Query("SELECT favourite FROM recipes WHERE id = :id") suspend fun favourite(id: Long): Boolean?`.

- [ ] Tests, RecipeRepositoryTest:
  - `toggling marks a favourite without changing when it was updated`: save at now=1000, now=5000, toggle → `observeRecipe.favourite == true`, `updatedAt == 1000`, summary `favourite == true`.
  - `toggling twice returns to not favourite`.
  - `save keeps the favourite flag`: toggle, then `save(loaded.copy(name = "x", favourite = false))` → still `true`; a brand-new recipe saves as `false`.
- [ ] Tests, MigrationTest: `version 3 database opens with no favourites` (`createDatabase(3)` → `favourite == false`).
- [ ] Tests, BackupManagerTest: `favourites survive a backup round trip`; `a version 3 backup without favourites still restores` (JSON with notes + videoUrl, no favourite → `false`).
- [ ] Run, expect compile failure; implement; `./gradlew testDebugUnitTest --tests "*RecipeRepositoryTest" --tests "*MigrationTest" --tests "*BackupManagerTest"` → PASS; 4.json exists.

### Task 2: Heart on the recipe page

**Files:**
- Modify: `tools/assets/build_icons.py` (add `"heart"` to LIGHT; add `FILL = ["heart"]` → `assets/fill/heart-fill.svg` → `ph_heart_fill.xml`), run it; `ui/components/CookIcons.kt` (`Heart`, `HeartFill`, include in `all`); `ui/detail/DetailViewModel.kt`; `ui/detail/DetailScreen.kt`
- Test: `ui/DetailViewModelTest.kt`, new `ui/FavouriteScreenTest.kt`

**Interfaces:**
- Consumes: `RecipeRepository.toggleFavourite`, `Recipe.favourite`.
- Produces: `DetailViewModel.toggleFavourite()`; `DetailScreen(..., onToggleFavourite: () -> Unit = {})`.

- [ ] Tests: DetailViewModelTest `toggleFavourite marks and unmarks the recipe`, and `recording an actual amount keeps the favourite` (recipe with one ingredient line; toggle; `setActual(0, …)` → still favourite). FavouriteScreenTest: DetailScreen with `favourite=false` shows "Add to favourites"; with `true` shows "Remove from favourites"; tapping calls the callback.
- [ ] Implement: the heart is the last button in `PhotoButtons` (after Edit), in both upright and sideways layouts. Off is the outline icon tinted #151515 like the others; on is `HeartFill` tinted `MaterialTheme.colorScheme.primary`. Add a `tint` parameter to `OverlayButton`.
- [ ] Run the detail, icons and landscape tests → PASS.

### Task 3: Favourites tab and card hearts on Home

**Files:**
- Modify: `ui/home/HomeViewModel.kt`, `ui/home/HomeScreen.kt`, `test/.../ui/LandscapeTest.kt` (new parameter name)
- Test: new `ui/HomeViewModelTest.kt`, `ui/FavouriteScreenTest.kt`, `ui/AppFlowTest.kt` (journey)

**Interfaces:**
- Produces: `enum class HomeFilter { ALL, FAVOURITES, PERFECTING }`; `HomeUiState.filter: HomeFilter = ALL` (replaces `perfectingOnly`); `HomeViewModel.onFilterChange(HomeFilter)` (replaces `onPerfectingOnlyChange`); `HomeScreen(..., onFilterChange: (HomeFilter) -> Unit, ...)`.

- [ ] Tests, HomeViewModelTest: `the favourites filter shows only favourites`; `search inside favourites only finds favourites` (two recipes both containing "dal", one favourite → one result); `totals still count every recipe`.
- [ ] Tests, FavouriteScreenTest: the Favourites tab with no favourites and an empty query shows the empty text from Global Constraints; a favourite card shows a node with description "Favourite" and a non-favourite card doesn't.
- [ ] AppFlowTest journey: after "Back" to Home, open the recipe, tap "Add to favourites", Back, tap "Favourites" → the recipe shows; tap "All".
- [ ] Implement: the tabs come from `HomeFilter`; the empty-text `when` covers FAVOURITES/PERFECTING with a blank query. The card badge is a 22dp white (alpha 0.92) circle with a 13dp `HeartFill` in primary, at `Alignment.TopEnd` with 6dp padding over the photo, in both ListRecipe and GridRecipe.
- [ ] Full suite `./gradlew testDebugUnitTest` → all PASS; look at the AppFlow screenshots.

### Task 4: Release

- [ ] `app/build.gradle.kts`: versionCode 13, versionName "0.2.11".
- [ ] docs/design.md: add a "Favourites (v0.2.11)" section and mention the third Home tab; README: one line.
- [ ] `./gradlew assembleRelease` → copy to `dist/cookbook-0.2.11.apk` and `C:\Users\Umang\Downloads\cookbook-0.2.11.apk`.
- [ ] One fresh whole-change review; fix what it confirms.
