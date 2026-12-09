# No guess / perfect marks Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove every mark that labels an amount as guessed or a recipe as "still being perfected" / "final", keeping both stored amounts.

**Architecture:** `AmountDisplay` loses `isGuess` and the "~": primary = actual if entered, else the first amount, plain; secondary = "planned 2 pcs" under an actual (unchanged). Guess counts, the Perfecting filter, the PDF "~" note and the amber guess styling are deleted. No database or backup change.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room, JUnit4 + Robolectric. Not a git repo: "commit" steps are a line in `.superpowers/sdd/2026-12-09-no-guess-marks/progress.md`.

**Spec:** `docs/superpowers/specs/2026-12-09-no-guess-marks-design.md`

## Global Constraints

- Tests: `JAVA_HOME=$USERPROFILE/.jdks/jdk-21.0.13.1+2 ANDROID_HOME=$LOCALAPPDATA/Android/Sdk ./gradlew testDebugUnitTest [--tests ...]` from `c:\@projects\cookbook` (Git Bash).
- Other sessions edit this project too: before each task re-read the files it touches; if a `.superpowers/sdd/*/progress.md` other than this one changed in the last 10 minutes and its last line isn't "done/complete", stop and wait.
- No schema, entity, DAO-column or backup-format change. `plannedQty/plannedUnit/actualQty/actualUnit` stay.
- Copy fixed by the spec: ingredient sheet label `How much?`; empty cookbook text `Add your first recipe — ingredients, amounts, method and a photo.`; Home tabs `All`, `Favourites`.
- Words that must not appear anywhere in the app UI or PDF afterwards: "guess", "perfect", "approximate", "All amounts final", a leading "~" on an amount. Both amounts stay visible: the grey "planned 2 pcs" under an actual amount stays (owner: "both amounts are required"); the recipe-page fill-in sheet keeps "Planned: 2 pcs" in muted (grey) colour; the editor keeps the "I know the actual amount" link.

## Review Focus

- Line with only a to-taste actual (`Amount(null, TO_TASTE)`) and a planned qty → shows "to taste" (actual wins), never the planned qty. Pinned in Task 1.
- Line with no amounts at all → shows nothing, no stray "~" or separator, on recipe page, editor list and PDF. Pinned in Task 1.
- Recipe with zero ingredients on the recipe page → stats row shows only Serves/Makes, no empty gap item. Pinned in Task 2 (`recipe page shows no guess or final stat`).
- Grid card for a recipe without servings → "N INGREDIENTS"; with servings → "SERVES N" (no amber, no guess count). Pinned in Task 2.
- Restored old backup still opens and shows plain amounts — no code reads guess data, so covered by existing BackupManagerTest staying green.

---

### Task 1: Domain + PDF — plain amounts (no "~"), no guess counts, no "~" note

**Files:**
- Modify: `domain/AmountDisplay.kt`, `domain/Models.kt` (Recipe, RecipeSummary), `data/RecipeRepository.kt:30-40`, `domain/RecipeSheet.kt`, `data/RecipePdfWriter.kt:152`, `ui/components/Components.kt:95-132` (`GuessText` deleted, `AmountText` always plain)
- Modify tests: `domain/AmountDisplayTest.kt`, `domain/RecipeSheetTest.kt:25-38`, `data/RecipeRepositoryTest.kt:100`, `data/RecipePdfWriterTest.kt:37-38`, `ui/PdfPreviewLookTest.kt:43-44`, `ui/EditorViewModelTest.kt:144`, and the positional `RecipeSummary(...)` calls in `ui/FavouriteLookTest.kt:72`, `ui/FavouriteScreenTest.kt:66`, `ui/LandscapeTest.kt:78` (drop the 7th argument `0`)

**Interfaces:**
- Produces: `data class AmountDisplay(val primary: String, val secondary: String?)` with `AmountDisplay.of(planned, actual)`: primary = actual if not empty, else planned, else `""`, never with "~"; secondary = `"planned ${planned.format()}"` only when actual is set, planned is set and they differ (unchanged). `guessCount` removed from `AmountDisplay`, `Recipe`, `RecipeSummary`; `RecipeSummary.stillPerfecting` removed; `RecipeSheet.approximateNote` removed. `AmountText(display)` signature unchanged.

- [ ] **Step 1: Write the failing tests**

`AmountDisplayTest`: `without an actual amount the planned amount is shown as a guess` → `without an actual amount the first amount shows plainly`: `assertEquals("2 pcs", shown.primary)`, `assertNull(shown.secondary)`. `no amounts at all shows nothing and is still a guess` → `no amounts at all shows nothing`: `assertEquals("", shown.primary)`. Add `a to-taste actual wins over a planned quantity`: `of(planned = Amount(1.0, TEASPOON), actual = Amount(null, TO_TASTE)).primary == Amount(null, TO_TASTE).format()` and secondary `"planned 1 tsp"`. Delete every `isGuess` assert and the guess-count test.
`RecipeSheetTest`: rename `actual amount wins, otherwise the guess with a tilde` → `actual amount wins, otherwise the first amount, never a tilde`, expecting `listOf("340 g", "1 tsp", "")`; delete `the approximate note shows only when a guess is shown`.
`EditorViewModelTest:144`: `assertEquals("2 pcs", line.display.primary)`.
`RecipeRepositoryTest:100`: delete the `guessCount` assert line.

- [ ] **Step 2: Run to see it fail**

Run: `./gradlew testDebugUnitTest --tests "*AmountDisplayTest" --tests "*RecipeSheetTest"`
Expected: FAIL — primary is `"~2 pcs"`, rows contain `"~1 tsp"`.

- [ ] **Step 3: Implement**

`AmountDisplay`: as in Interfaces; KDoc without "guess". `Models.kt`: delete `Recipe.guessCount`, `RecipeSummary.guessCount` + `stillPerfecting`. `RecipeRepository`: drop the `guessCount =` argument. `RecipeSheet`: delete `approximateNote` and the "~" KDoc wording. `RecipePdfWriter`: delete line 152 (and the `note` paint only if nothing else uses it). Components: delete `GuessText`; `AmountText` draws `primary` in `AmountStyle`/`onSurface` always, `secondary` under it as today. Update the test call sites listed under Files. Temporarily, HomeScreen/HomeViewModel/DetailScreen references to the removed counts may be stubbed only as far as needed to compile — Task 2 rewrites them (or do Task 2's code for those lines now).

- [ ] **Step 4: Run all unit tests**

Run: `./gradlew testDebugUnitTest`
Expected: PASS except tests Task 2 rewrites (`FavouriteScreenTest` "Still perfecting" tab, `AppFlowTest` "3 guesses") — note which fail; nothing else may fail.

- [ ] **Step 5: Ledger line** "Task 1: complete (tests: …)".

### Task 2: UI — Home, recipe page, editor sheet, theme

**Files:**
- Modify: `ui/home/HomeViewModel.kt` (enum, state, filter), `ui/home/HomeScreen.kt:69,172,206-216,228-234,252-254,269-280,313-314`, `ui/detail/DetailScreen.kt` (Summary stats ~line 399-403; ActualAmountSheet "Planned:" colour ~line 538), `ui/editor/IngredientSheet.kt:122`, `ui/theme/Theme.kt` (comment line 27, `guess`/`guessUnderline` fields + values), `ui/components/CookIcons.kt` (`Guess` + its entry in the list at line 59), `domain/Accent.kt:6` comment
- Modify tests: `ui/FavouriteScreenTest.kt:87-94`, `ui/AppFlowTest.kt:192-210`, `domain/AccentTest.kt:79-87` (delete the amber test; drop now-unused imports)
- Create test: `app/src/test/java/com/homecookbook/app/ui/NoGuessMarksTest.kt` (Robolectric, same setup as FavouriteScreenTest: `@Config(qualifiers = "w400dp-h860dp-xhdpi")`, `createAndroidComposeRule<ComponentActivity>()`)
- Delete if no longer referenced: `app/src/main/res/drawable/ph_hourglass_medium.xml`

**Interfaces:**
- Consumes: `AmountDisplay` without `isGuess`, `AmountText(display)` always plain, `RecipeSummary`/`Recipe` without `guessCount` (Task 1).
- Produces: `enum class HomeFilter { ALL, FAVOURITES }`; `HomeUiState` without `perfectingCount`.

- [ ] **Step 1: Write the failing tests** (`NoGuessMarksTest`)

```kotlin
@Test fun `home shows only All and Favourites tabs and a plain count`()
  // HomeScreen with 2 summaries (no servings on the second), totalCount = 2, LIST layout
  // assertExists "All", "Favourites", "2 recipes"; assertDoesNotExist "Still perfecting"
  // onAllNodes(hasText("perfect", substring = true, ignoreCase = true)) count 0
@Test fun `cards show servings and ingredients, never guesses`()
  // LIST: summary(servings = 4, ingredientCount = 6) → text "SERVES 4 · 6 INGREDIENTS" exists
  // GRID: summary(servings = null, ingredientCount = 3) → "3 INGREDIENTS"; summary(servings = 2) → "SERVES 2"
  // no node with text containing "guess" (ignoreCase)
@Test fun `recipe page shows plain amounts and no guess or final stat`()
  // DetailScreen(recipe = Recipe(id = 1, name = "Aloo", servings = 2, ingredients = listOf(
  //   IngredientLine(1, "Potato", planned = Amount(2.0, PIECE)),
  //   IngredientLine(2, "Cumin", planned = Amount(1.0, TEASPOON), actual = Amount(5.0, GRAM)))), ...)
  // assertExists "2 pcs", "5 g", "planned 1 tsp", "Serves 2"; assertDoesNotExist "~2 pcs", "All amounts final"
  // no node containing "guess" (ignoreCase)
@Test fun `recipe page with no ingredients shows only its servings stat`()
  // Recipe(servings = 2, ingredients = empty) → "Serves 2" exists; nothing containing "guess"/"final"
@Test fun `ingredient sheet asks How much without mentioning guesses`()
  // IngredientSheet as LandscapeTest.kt:203 builds it (PickerState(..., plannedQty = "2", plannedUnit = PIECE))
  // assertExists "How much?"; no node containing "guess" (ignoreCase)
```
`FavouriteScreenTest:87`: rename `home has All and Favourites tabs`, replace the "Still perfecting" assertExists with assertDoesNotExist.
`AppFlowTest`: line 192 wait for `"Watch on YouTube"` only (drop "3 guesses"); keep the `"planned 2 pcs"` wait after Save; delete the two "2 guesses" lines; line 210 wait for `"Favourites"` instead of `"Still perfecting"`. Keep `"Planned: 2 pcs"` (line 199) — the sheet keeps it.

- [ ] **Step 2: Run to see them fail**

Run: `./gradlew testDebugUnitTest --tests "*NoGuessMarksTest" --tests "*FavouriteScreenTest"`
Expected: FAIL — "Still perfecting" exists, "GUESSES"/"guesses" text found, "How much? (your guess is fine)" instead of "How much?".

- [ ] **Step 3: Implement**

HomeViewModel: drop `PERFECTING`, `perfectingCount`, the filter branch; enum KDoc "every recipe or the hearted ones". HomeScreen: `TABS` = All, Favourites; delete the PERFECTING empty-text branch; header shows only `"N recipe(s)"`; `Meta(parts: List<String>)` = parts joined `" · "` uppercase, muted, no amber span; list card parts = servings + ingredient count (as today); grid card = `Serves N` or `N ingredients` always; empty cookbook copy per Global Constraints. DetailScreen: remove the guesses / "All amounts final" stat (and the `if (recipe.ingredients.isNotEmpty())` block around it); "Planned:" text colour `MaterialTheme.extra.muted`. IngredientSheet label `How much?`. Theme: delete `guess`, `guessUnderline` (fields + both palettes), reword the line-27 comment. CookIcons: delete `Guess`. Accent.kt:6 drop the amber clause. AccentTest: delete the amber test.

- [ ] **Step 4: Run the full suite + grep**

Run: `./gradlew testDebugUnitTest` → all PASS.
Run: `grep -rniE "guess|perfect|approximate|extra\.guess" app/src/main` → only matches inside `DefaultUnits.kt` comments/`planned(...)`, `PlannedIngredient` (seed) or other non-UI identifiers; no user-visible string. Fix any user-visible hit.
Look at the AppFlowTest screenshots `7-detail`, `8-detail-after-actual`, `9-home-list` (light) for plain amounts and no amber.

- [ ] **Step 5: Ledger line** "Task 2: complete (tests: …)".

### Task 3: Release — version, docs, APK

**Files:**
- Modify: `app/build.gradle.kts:17-18` (next versionCode/versionName after whatever is there, e.g. 14/0.2.12 → 15/0.2.13), `docs/design.md`, `README.md` (remove/reword guess, "~", "still perfecting", "All amounts final" descriptions; one changelog line: "0.2.13 — no guess/perfect marks: amounts plain (actual with planned under it, as before), Home tabs All · Favourites, PDF without ~")

- [ ] **Step 1:** Bump version; update docs (`grep -niE "guess|perfect|~ =|approximate" docs/design.md README.md` → only historical changelog lines remain).
- [ ] **Step 2:** `./gradlew testDebugUnitTest assembleRelease` → BUILD SUCCESSFUL.
- [ ] **Step 3:** Copy `app/build/outputs/apk/release/app-release.apk` to `dist/cookbook-<version>.apk` and `C:\Users\Umang\Downloads\cookbook-<version>.apk`; md5 of both match.
- [ ] **Step 4: Ledger line** "Task 3: complete (version, md5)".
