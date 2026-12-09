# Method Hints Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** While typing a Method step, a strip above the keyboard offers whole phrases (the user's own, then built-in) and this recipe's ingredient names; a tap puts one in at the cursor.

**Architecture:** Pure-Kotlin `PhraseBook` (splits steps into phrases, counts them, merges the built-in list) and `MethodHints` (picks and orders hints for the text before the cursor, applies a tapped hint). The editor view model loads other recipes' steps + the built-in asset once into a `PhraseBook` and exposes it with the recipe's ingredient names in `EditorUiState`. `MethodPage` keeps a cursor-aware value per step, computes hints for the focused step and draws `HintStrip` at its bottom; `EditorScreen` hides Back/Next while a step is being typed.

**Tech Stack:** Kotlin, Compose, Room, Robolectric — nothing new.

**Spec:** `docs/superpowers/specs/2026-12-07-method-hints-design.md`

## Global Constraints
- Run Gradle as `. ./env.sh && ./gradlew …` from the project root (Git Bash). Not a git repo: skip commits; run `./gradlew testDebugUnitTest` at the end of every task, all green.
- No new dependencies. No database schema change, no backup format change (stays 3), no PDF change.
- Nothing is ever inserted into a step without a tap.
- Text normalisation for matching = `IngredientSearch.normalize` (accents stripped, lower-case, spaces collapsed).
- Clause breaks: `. , ; : ! ? ( )`, `—`, `–`, a ` - ` with spaces, and the word `then` (dropped).
- Connector words (a phrase may start there mid-clause): `until till for on over in into with and`.
- Trigger words (ingredients offered after them): `add the and with`.
- Phrases are 2–8 words. At most `MethodHints.MAX = 10` hints.
- Copy: strip button content description `Hide keyboard`. Built-in asset path `app/src/main/assets/hints/phrases.txt`.
- Release: versionName `0.2.7`, versionCode `9`, APK copied to `dist/cookbook-0.2.7.apk`.

## Review Focus
1. **Editing the middle of an existing step** (cursor not at the end). Expected: hints use only the text before the cursor; a tap keeps the text after it. → Task 1 `apply` tests + Task 3 test `a hint goes in at the cursor, keeping the rest`.
2. **Enter, Backspace-on-empty and drag-to-reorder with the new cursor-aware field.** Expected: unchanged behaviour. → Task 3 test `Enter still starts the next step`; existing `AppFlowTest` and `EditorViewModelTest` step tests stay green.
3. **Closing the keyboard with the Back gesture while a step has focus.** Expected: the strip goes, Back/Next return, the editor does not close. → Not testable in Robolectric (no IME); Task 4 on-phone step.
4. **A phone with hundreds of recipes.** Expected: typing stays smooth. → Task 1 test `hints stay quick with 2,000 own steps`.
5. **The phone keyboard's own suggestions/autocorrect while typing a step** (the field now passes a `TextFieldValue`). Expected: tapping a Gboard suggestion still replaces the word correctly; nothing doubles. → Task 3 keeps the IME composition (see step note); Task 4 on-phone step.

---

### Task 1: Phrase book and hint picking (pure Kotlin)

**Files:**
- Create: `app/src/main/java/com/homecookbook/app/domain/PhraseBook.kt`, `app/src/main/java/com/homecookbook/app/domain/MethodHints.kt`
- Test: `app/src/test/java/com/homecookbook/app/domain/PhraseBookTest.kt`, `app/src/test/java/com/homecookbook/app/domain/MethodHintsTest.kt`

**Interfaces — Produces:**
```kotlin
/** [own]: from the user's steps; [count]: times seen (0 for built-in); [opener]: may start a step. */
data class Phrase(val text: String, val own: Boolean, val count: Int, val opener: Boolean)

class PhraseBook(ownSteps: List<String>, builtIn: List<String>) {
    /** Own phrases (count desc, then first seen), then built-in ones not already own (file order). */
    val phrases: List<Phrase>
    /** This book plus [steps]' phrases counted as own; parses only [steps]. */
    fun plus(steps: List<String>): PhraseBook
    companion object {
        val EMPTY: PhraseBook
        /** One phrase per line; blank lines and lines starting with # skipped; trimmed. */
        fun parse(asset: String): List<String>
    }
}

data class HintIngredient(val name: String, val otherNames: List<String> = emptyList())
/** [text] as it will be inserted (capitals already applied); it replaces the [replaces] characters before the cursor. */
data class Hint(val text: String, val replaces: Int, val ingredient: Boolean)
data class HintEdit(val text: String, val cursor: Int)

object MethodHints {
    const val MAX = 10
    /** [before]: the step's text before the cursor; [steps]: all the recipe's steps (tells which ingredients are used). */
    fun hints(before: String, book: PhraseBook, ingredients: List<HintIngredient>, steps: List<String>): List<Hint>
    fun apply(text: String, cursor: Int, hint: Hint): HintEdit
}
```

**Phrase rules:** split a step at clause breaks; per clause drop a leading `and`/`or`; the clause (2–8 words) is an opener; every piece starting at a connector word after the clause's first word, running to the clause's end (2–8 words), is a non-opener. Reading order: a clause, then its pieces. Same normalised text counts as one phrase, written as first seen; it is an opener if any occurrence was a whole clause. Built-in: `opener` = first character is upper-case.

**Hint rules (`hints`):**
- Clause = `before` after its last clause break. Tokens = its words (normalised); the last is *half-typed* unless `before` ends in whitespace.
- **Nothing typed in the clause:** openers, own then built-in (score 0); if the clause is mid-step (not the step's start), unused ingredients too (score 2).
- **Phrases:** for k = 6 down to 1, the last k tokens match a phrase if its first words equal the complete ones and its k-th word starts with the half-typed one (or, with none half-typed, the phrase is longer than k). Score = k (best k per phrase). `replaces` = characters from the first matched token to the end of `before`.
- **Ingredients** (name and other names, page order): the last 1–3 tokens match the start of the name's words, or (k = 1, half-typed) any word of the name starts with it. Text = the matched name or other name. Score = matched words, +2 if the word before the match is a trigger word or the match starts a mid-step clause. With nothing half-typed after a trigger word: unused ingredients, score 2, `replaces` 0.
- **Used ingredient:** its normalised name or an other name appears at a word start in the normalised, joined `steps` ("onions" uses Onion).
- **Order:** score desc; ties: unused ingredient → own phrase → built-in phrase → used ingredient; within those, page order / count desc / file order. Dedupe by normalised text (first kept). Take `MAX`.
- **Fallback:** empty result and nothing half-typed → unused ingredients, `replaces` 0.
- **Capitals:** if any typed text is replaced, the first letter takes the case of the first typed letter; otherwise capital at the step's start or after `. ! ?`, small elsewhere. A first word that is all capitals (2+ letters) is left as is.

**`apply`:** replace `[cursor - replaces, cursor)` with `hint.text`; add one space unless the next character is whitespace or one of `.,;:!?)`; cursor after the inserted text (and space).

- [ ] **Step 1: Write the failing tests**
  - `PhraseBookTest`:
    - `a step splits into clauses and the pieces inside them`: `PhraseBook(listOf("Heat the ghee, add the cumin and let it crackle. Serve."), emptyList()).phrases` == `[Phrase("Heat the ghee", true, 1, true), Phrase("add the cumin and let it crackle", true, 1, true), Phrase("and let it crackle", true, 1, false)]`.
    - `then and dashes end a clause and a leading and is dropped`: texts of `PhraseBook(listOf("Fry until golden then add salt — and stir well"), emptyList())` == `["Fry until golden", "until golden", "add salt", "stir well"]`.
    - `a phrase used more often comes first, written as first seen`: steps `["Cook on low heat.", "Simmer on Low Heat.", "Cook on low heat."]` → `(text, count)` pairs == `[("on low heat", 3), ("Cook on low heat", 2), ("Simmer on Low Heat", 1)]`.
    - `built-in phrases follow own ones in file order without repeating them`: `PhraseBook(listOf("Heat the oil."), listOf("Wash and drain", "heat the oil", "until soft"))` texts == `["Heat the oil", "Wash and drain", "until soft"]`; `"Wash and drain"` is `Phrase(…, own = false, count = 0, opener = true)`, `"until soft"` has `opener = false`.
    - `parse skips blanks and comments`: `PhraseBook.parse("# openers\nHeat the oil\n\n  Wash and drain  \n")` == `["Heat the oil", "Wash and drain"]`.
    - `plus counts a draft's steps as own`: `PhraseBook(listOf("Cook on low heat."), emptyList()).plus(listOf("Simmer on low heat.")).phrases.first()` == `Phrase("on low heat", true, 2, false)`.
  - `MethodHintsTest` — shared fixture: `book = PhraseBook(listOf("Heat the ghee, add the cumin and let it crackle.", "Cook until golden brown."), listOf("Heat the oil in a kadhai", "until soft", "Serve hot with"))`; `ings = listOf(HintIngredient("Cumin seeds", listOf("jeera", "jiru")), HintIngredient("Onion", listOf("pyaz")), HintIngredient("Ghee"))`; helpers `hints(before, steps = listOf(before), ingredients = ings) = MethodHints.hints(before, book, ingredients, steps)` and `texts(…) = hints(…).map { it.text }`.
    - `an empty step offers openers, own first`: `texts("")` == `["Heat the ghee", "Add the cumin and let it crackle", "Cook until golden brown", "Heat the oil in a kadhai", "Serve hot with"]`.
    - `typed words pick the phrases that continue them`: `hints("Heat the", …)` == `[Hint("Heat the ghee", 8, false), Hint("Heat the oil in a kadhai", 8, false)]`.
    - `a half-typed word after the offers this recipe's ingredient first`: `hints("Heat the ghee, add the cu", …)` == `[Hint("cumin seeds", 2, true), Hint("add the cumin and let it crackle", 10, false)]`.
    - `after add the it offers unused ingredients in page order`: `texts("Heat the ghee, add the ")` == `["cumin seeds", "onion", "add the cumin and let it crackle"]` (Ghee is used); the two ingredient hints have `replaces == 0`.
    - `another name finds the ingredient as typed`: `hints("Fry the ji", …)` == `[Hint("jiru", 2, true)]`.
    - `a longer phrase match beats a half-typed ingredient`: with `ingredients = listOf(HintIngredient("Ginger"), HintIngredient("Garlic"))`, `texts("Cook until g")` == `["Cook until golden brown", "until golden brown", "ginger", "garlic"]`.
    - `a comma starts a clause: unused ingredients, then openers in small letters`: `texts("Heat the ghee, ")` == `["cumin seeds", "onion", "heat the ghee", "add the cumin and let it crackle", "cook until golden brown", "heat the oil in a kadhai", "serve hot with"]`.
    - `after a full stop hints start with a capital`: `texts("Fry the onion. ")` starts with `["Cumin seeds", "Ghee"]`.
    - `nothing matching falls back to unused ingredients only when no word is half-typed`: `texts("Stir well ")` == `["cumin seeds", "onion", "ghee"]`; `texts("Stir well xq")` == `emptyList()`.
    - `no repeats and at most ten`: `MethodHints.hints("add the ga", PhraseBook(listOf("Garam masala, salt."), emptyList()), listOf(HintIngredient("Garam masala")), listOf("add the ga")).map { it.text }` == `["garam masala"]`; and `MethodHints.hints("Add ", PhraseBook((1..15).map { "Add item$it now." }, emptyList()), emptyList(), listOf("Add ")).size` == `10`.
    - `a tap replaces the typed words and adds a space`: `MethodHints.apply("Heat the gh", 11, Hint("Heat the ghee", 11, false))` == `HintEdit("Heat the ghee ", 14)`.
    - `text after the cursor is kept without a doubled space`: `apply("add the cu and stir", 10, Hint("cumin seeds", 2, true))` == `HintEdit("add the cumin seeds and stir", 19)`; `apply("add the cu, stir", 10, Hint("cumin seeds", 2, true))` == `HintEdit("add the cumin seeds, stir", 19)`.
    - `hints stay quick with 2,000 own steps`: book from 2,000 generated steps (`"Step $i: heat the oil in pan $i, add item $i and cook on low heat for $i minutes."`) + 300 built-in; 200 calls of `hints` with varying `before` (`"add the it"`, `"cook on l"`, `""`…) take < 400 ms in total (build excluded).
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests '*PhraseBookTest' --tests '*MethodHintsTest'` — Expected: FAIL (classes don't exist).
- [ ] **Step 3: Implement** `PhraseBook.kt` and `MethodHints.kt` to the rules above. Keep each phrase's normalised words alongside it (not in `Phrase`'s equality) so matching never re-normalises the book.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — Expected: all PASS.

---

### Task 2: Built-in phrase list and hints data in the editor

**Files:**
- Create: `app/src/main/assets/hints/phrases.txt`
- Modify: `app/src/main/java/com/homecookbook/app/data/Dao.kt`, `data/RecipeRepository.kt`, `AppContainer.kt`, `ui/editor/EditorViewModel.kt`, `ui/editor/EditorScreen.kt` (`EditorRoute` wiring only)
- Test: new `app/src/test/java/com/homecookbook/app/domain/PhraseAssetTest.kt`; `data/RecipeRepositoryTest.kt`; `ui/EditorViewModelTest.kt`

**Interfaces:**
- Consumes: `PhraseBook`, `PhraseBook.parse`, `HintIngredient` (Task 1).
- Produces:
  - `Dao`: `@Query("SELECT text FROM steps WHERE recipeId != :id ORDER BY recipeId, position") suspend fun stepTexts(id: Long): List<String>`
  - `RecipeRepository.stepTexts(exceptRecipeId: Long): List<String>`
  - `AppContainer.builtInPhrases(): List<String>` (suspend; reads the asset on IO, `PhraseBook.parse`)
  - `EditorViewModel(…, savedState, builtInPhrases: suspend () -> List<String> = { emptyList() })` — new last parameter; `EditorRoute` passes `it::builtInPhrases`.
  - `EditorUiState.phraseBook: PhraseBook = PhraseBook.EMPTY` — other recipes' steps (`recipes.stepTexts(restoredId ?: recipeId)`) + built-in, built once at start on `Dispatchers.Default` (a third flow into `combine`).
  - `EditorUiState.hintIngredients: List<HintIngredient> = emptyList()` — the draft's lines in page order: `HintIngredient(line.ingredientName, options.byId[line.ingredientId]?.aliases.orEmpty())`.

**Asset content:** ~300 lines, most useful first, `#` section comments allowed. Capitalised lines start a step (Heat the oil in a kadhai, Heat the ghee in a pressure cooker, Wash and soak for 30 minutes, Dry-roast on low heat, Knead into a soft dough, Preheat the oven to 180°C, Bring to a boil, Serve hot with, Garnish with chopped coriander…); lower-case lines continue one (until golden brown, until the raw smell goes, until oil separates, on low heat, for 3 whistles, let the pressure drop on its own, stirring now and then, and let it crackle, and let them splutter…). Indian home cooking first, then baking, pasta, stir-fry, salads, drinks.

- [ ] **Step 1: Write the failing tests**
  - `PhraseAssetTest.the built-in phrases are usable`: `PhraseBook.parse(File("src/main/assets/hints/phrases.txt").readText())` has size in `250..400`; every line has 2–8 words; no line ends in `. , ; :`; no two lines equal after `IngredientSearch.normalize`; it contains `"Heat the oil in a kadhai"`, `"until golden brown"`, `"on low heat"`, `"for 3 whistles"`, `"Serve hot with"`; its first line starts with a capital.
  - `RecipeRepositoryTest.step texts leave out one recipe`: save A (steps `["A1", "A2"]`) and B (steps `["B1"]`) → `stepTexts(a)` == `["B1"]`, `stepTexts(0)` == `["A1", "A2", "B1"]`.
  - `EditorViewModelTest.the editor offers phrases from other recipes and the built-in list`: save recipe X (steps `["Heat the ghee, add the cumin."]`) and Y (steps `["Boil the rajma."]`); `newEditor(y)` built with `builtInPhrases = { listOf("Serve hot with") }` (extend `newEditor` with that parameter) → `awaitState { it.phraseBook.phrases.isNotEmpty() }.phraseBook.phrases.map { it.text }` contains `"Heat the ghee"` and `"Serve hot with"`, and not `"Boil the rajma"`.
  - `EditorViewModelTest.hint ingredients follow the ingredients page with their other names`: `addPotato()` → `awaitState { it.hintIngredients.isNotEmpty() }.hintIngredients` == `listOf(HintIngredient("Potato", listOf("aloo")))`.
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests '*PhraseAssetTest' --tests '*RecipeRepositoryTest' --tests '*EditorViewModelTest'` — Expected: the new tests FAIL.
- [ ] **Step 3: Implement** the asset, DAO query, repository method, `AppContainer.builtInPhrases`, the view-model parameter and the two state fields, and the `EditorRoute` wiring.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — Expected: all PASS.

---

### Task 3: The hint strip on the Method page

**Files:**
- Create: `app/src/main/java/com/homecookbook/app/ui/editor/HintStrip.kt`
- Modify: `ui/editor/MethodPage.kt`, `ui/editor/EditorScreen.kt`
- Test: new `app/src/test/java/com/homecookbook/app/ui/MethodHintsScreenTest.kt`; `ui/AppFlowTest.kt`

**Interfaces:**
- Consumes: `MethodHints.hints/apply`, `Hint`, `EditorUiState.phraseBook`, `EditorUiState.hintIngredients`.
- Produces:
  - `@Composable internal fun HintStrip(hints: List<Hint>, onPick: (Hint) -> Unit, onHideKeyboard: () -> Unit, modifier: Modifier = Modifier)` — fixed 52 dp tall, `hairlineSoft` line on top, page background; chips scroll sideways (back to the start whenever `hints` change), then an icon button `CookIcons.Keyboard`, content description `Hide keyboard`. Ingredient chips: `primary` text on `primary` at 12 % alpha; phrase chips: `onSurface` text, `hairline` outline; pill shape, `bodyMedium`, one line. Chips must not take focus from the step.
  - `MethodPage(state, actions, onTyping: (Boolean) -> Unit)` — reports `true` while a step has focus, `false` when none does and when the page leaves (DisposableEffect).
  - `EditorScreen` draws `NavButtons` only when `chrome == Chrome.FULL && !(state.page == EditorPage.METHOD && typing)`.

**Behaviour:**
- `StepField` takes `value: TextFieldValue` / `onValueChange: (TextFieldValue) -> Unit`. `MethodPage` keeps `mutableStateMapOf<Int, TextFieldValue>()` by step index and draws `(stored ?: TextFieldValue(text, TextRange(text.length))).copy(text = text)` (as `BasicTextField`'s String overload does — keeps the keyboard's composition, so Gboard suggestions keep working). Every change is stored; `actions.onStep` is called only when the text changed.
- Strip shown (below the scrolling steps, inside the page) while a step has focus; the scrolling column's bottom space is 24 dp then, else `LocalPageBottomSpace`. Hints: `MethodHints.hints(text.take(cursor), state.phraseBook.plus(other steps), state.hintIngredients, steps)` in a `remember` keyed on the focused value, steps and state's book/ingredients; empty while a range is selected.
- Tap: `MethodHints.apply` on the focused value → store `TextFieldValue(edit.text, TextRange(edit.cursor))` → `actions.onStep(index, edit.text)`; focus stays in the step.
- Hide keyboard: `LocalFocusManager.clearFocus()` + `LocalSoftwareKeyboardController.hide()`. The keyboard going from shown to hidden (`WindowInsets.isImeVisible`) also clears focus.

- [ ] **Step 1: Write the failing tests** in `MethodHintsScreenTest` (Robolectric, `@GraphicsMode(NATIVE)`, `w400dp-h860dp-xhdpi`): content = `CookbookTheme { EditorScreen(state, …) }` where `state` is a `mutableStateOf(EditorUiState(loading = false, page = EditorPage.METHOD, draft = EditorDraft(steps = listOf("")), phraseBook = PhraseBook(listOf("Heat the ghee, add the cumin."), listOf("Serve hot with")), hintIngredients = listOf(HintIngredient("Cumin seeds"))))` and `onStep = { i, t -> state = state.copy(draft = state.draft.copy(steps = StepText.apply(state.draft.steps, i, t).steps)) }`; other actions no-ops as in `IngredientChipsTest`.
  - `no strip until a step is typed in`: `Hide keyboard` doesn't exist; content description `Next: Notes` exists.
  - `typing shows hints and hides Back and Next`: click field `Step 1`, `performTextInput("Heat the g")` → node with text `Heat the ghee` exists; `Next: Notes` doesn't exist; `state.draft.steps[0] == "Heat the g"` (nothing added without a tap). Save `build/screenshots/hints-light.png` (same drawing as `AppFlowTest.shot`).
  - `tapping a hint puts it in the step`: then click `Heat the ghee` → `state.draft.steps[0] == "Heat the ghee "`; field `Step 1` `assertIsFocused()`.
  - `a hint goes in at the cursor, keeping the rest`: start with steps `["add the cu and stir"]`; click `Step 1`, `performTextInputSelection(TextRange(10))`; click `cumin seeds` → `state.draft.steps[0] == "add the cumin seeds and stir"`.
  - `Enter still starts the next step`: `performTextInput("Boil\n")` → `state.draft.steps == listOf("Boil", "")`.
  - `hide keyboard brings back Back and Next`: after typing, click `Hide keyboard` → it no longer exists; `Next: Notes` exists.
  - `dark mode`: same as the typing test under `CookbookTheme(darkTheme = true)`; save `build/screenshots/hints-dark.png`.
  - `sideways with the keyboard up the strip still fits`: `@Config(qualifiers = "w800dp-h230dp-xhdpi")`; typing `Heat the g` → `Heat the ghee` `assertIsDisplayed()`; save `build/screenshots/hints-sideways.png`.
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests '*MethodHintsScreenTest'` — Expected: FAIL (no strip).
- [ ] **Step 3: Implement** `HintStrip`, the `MethodPage`/`StepField` changes and the `EditorScreen` NavButtons condition. In `AppFlowTest`, after `shot("5-method")`, click content description `Hide keyboard` before `tapDescription("Next: Notes")`.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — Expected: all PASS (including `AppFlowTest`, `LandscapeTest`, `DarkModeTest`).
- [ ] **Step 5: Look at** `hints-light.png`, `hints-dark.png`, `hints-sideways.png` and `5-method.png` in `app/build/screenshots/`: strip sits right under the steps, chips readable in both themes, ingredient chip tinted, nothing overlapping.

---

### Task 4: Release 0.2.7 and check it on the phone

**Files:**
- Modify: `app/build.gradle.kts` (versionCode 9, versionName "0.2.7"), `README.md` (install line → 0.2.7 + one sentence on Method hints), `docs/design.md` (new "Method hints" section: sources, order, strip; built-in list at `assets/hints/phrases.txt`)
- Output: `dist/cookbook-0.2.7.apk`

- [ ] **Step 1: Run** `./gradlew testDebugUnitTest assembleRelease` — all PASS; copy the release APK to `dist/cookbook-0.2.7.apk`.
- [ ] **Step 2: Ask the user before installing** (they may be using the phone; it must be unlocked; 0.2.7 also brings the not-yet-installed 0.2.5 YouTube link and 0.2.6 world ingredients). Check `dumpsys telephony.registry` mCallState is 0, then `adb install -r dist/cookbook-0.2.7.apk`.
- [ ] **Step 3: On the phone**, only in a new throwaway recipe named `zz hints test` (never type in the user's recipes): Method page → type `Heat the g` → strip shows, Back/Next hidden → tap a hint → it lands in the step; tap a Gboard suggestion once → word replaced cleanly; Back gesture → keyboard closes, strip gone, Back/Next back, editor still open. Close the editor, delete `zz hints test`, check the 15 recipes are intact and no text field is left focused.
- [ ] **Step 4:** Update the memory note `cookbook-app-goal.md` with the release status.
