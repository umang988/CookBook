# World Ingredients Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The built-in ingredient list grows from 214 Indian items to 2,000+ items from the world's cuisines, without duplicates, and the ingredient picker stays quick.

**Architecture:** The seed generator reads batch files (`tools/seed/batches/NN_*.txt`, same line format as today) and writes `app/src/main/assets/seed/ingredients.json`, failing on duplicates. The app's existing "add only missing keys" seeding delivers them. The editor's picker caps how many chips it draws (search: best 60; tabs: 80 at a time with "Show more"), and searches a precomputed index. After a backup restore the built-in list is re-applied so an old backup doesn't hide the new items.

**Tech Stack:** Python 3 (generator), Kotlin, Compose, Room, Robolectric — nothing new.

**Spec:** `docs/superpowers/specs/2026-12-07-world-ingredients-design.md`

## Global Constraints
- Run Gradle as `. ./env.sh && ./gradlew …` from the project root (Git Bash). Not a git repo: skip commits; run `./gradlew testDebugUnitTest` at the end of every task, all green.
- No new dependencies. No database schema change.
- Seeding only ever adds keys that are missing; existing keys (the 214 Indian items) are never renamed, re-keyed or re-categorised.
- Ingredient line format (unchanged): `key | English name | other names (comma separated) | category | extra states | =states override`.
- "Same text" means equal after `IngredientSearch.normalize` (accents stripped, lower-case, spaces collapsed); the Python generator uses the same rule (`unicodedata` NFD, drop combining marks, lower, collapse spaces).
- Duplicate rule (build fails): a key used twice; an item's name equal to another item's name or other name. Other-name vs other-name overlaps between items are allowed (warnings only).
- Names: English, sentence case, first letter upper-case; British/American variants and local names go in other names (e.g. Zucchini ← courgette). Only true synonyms: a related-but-different ingredient is its own item, never an other name.
- New tabs (key → tab label → default planned unit), in this tab order after the existing ones they sit beside:
  Vegetables, Onion & garlic, Greens, Herbs, Fruits, Whole spices, Masalas, **Dals & beans** (relabelled `dal`), Rice & grains, Flours,
  `pasta_noodle` → "Pasta & noodles" → GRAM, `bread` → "Breads" → PIECE, Dairy, `cheese` → "Cheese" → GRAM, `tofu` → "Tofu & soy" → GRAM,
  Meat, Fish, Eggs, Nuts & seeds, Dry fruits, Oils, Sweeteners, Sour, `sauce` → "Sauces" → TABLESPOON, `pickle` → "Pickles" → TABLESPOON,
  `baking` → "Baking" → TEASPOON, `drink` → "Drinks" → MILLILITRE, Pantry.
- Picker copy: tab overflow chip `Show more (N left)`; search overflow line `N more — keep typing to narrow down`.
- Release: versionName `0.2.6`, versionCode `8`, APK copied to `dist/cookbook-0.2.6.apk`.

## Review Focus
1. **The phone already has the 214 items, some renamed or hidden by the user, plus the user's own "Oregano"-style additions.** Expected: the update adds only the new items, adds no second "Oregano", and changes nothing the user touched. → Task 1 test `upgrading from the Indian list adds only the new items`.
2. **Restoring a backup made before this update.** Expected: after the restore, the world items are there again without restarting the app. → Task 3 test `a restore is followed by the built-in list`.
3. **Typing a single letter in search with 2,000+ items.** Expected: at most 60 chips drawn, best matches first. → Task 2 test `a short search shows the best 60 matches and says how many more`.
4. **Spelling with or without accents / other names** ("jalapeno", "creme fraiche", "aubergine", "pak choi"). Expected: each finds the one right item. → Tasks 4–7 search-word tests.
5. **A batch quietly re-adding something the Indian list already has under another name** (Eggplant vs Brinjal, Cilantro vs Coriander leaves, Bell pepper vs Capsicum). Expected: the build fails. → Task 1 test `a name that is another item's name or other name is a problem`, plus the generator's own check.

---

### Task 1: Batch files, duplicate checks, new categories and prep states

**Files:**
- Create: `tools/seed/build_seed.py` (replaces `tools/seed/build_indian_seed.py`, which is deleted), `tools/seed/batches/01_indian_core.txt` (the 214 existing lines moved verbatim, comments kept)
- Modify: `app/src/main/java/com/homecookbook/app/domain/Seed.kt` (`SeedPlanner.problems`), `domain/CategoryLabels.kt`, `domain/DefaultUnits.kt`, `app/src/main/assets/seed/ingredients.json` (regenerated)
- Test: `app/src/test/java/com/homecookbook/app/domain/SeedPlannerTest.kt`, `domain/SeedAssetTest.kt`, `domain/CategoryLabelsTest.kt`, `domain/DefaultUnitsTest.kt`, `data/IngredientRepositoryTest.kt`

**Interfaces — Produces:**
- `python tools/seed/build_seed.py` — reads `STATES`, `CATEGORIES` (kept inline in the script) and every `tools/seed/batches/*.txt` in name order; exits 1 listing problems (same rules as `SeedPlanner.problems`); prints `N ingredients (+M new since 214), S states, C categories; W other-name overlaps`. `SEED_VERSION = 2`.
- `SeedPlanner.problems(seed)` also reports `"'<name>' (<key>) is also the name or other name of <otherKey>"`.

New prep states (key | name): `zested|zested`, `segmented|segmented`, `pitted|pitted`, `shelled|shelled`, `hulled|hulled`, `cored|cored`, `wedges|cut into wedges`, `rings|cut into rings`, `strips|cut into strips`, `rinsed|rinsed`, `drained|drained`, `pressed|pressed`, `sifted|sifted`, `room_temperature|at room temperature`, `filleted|filleted`, `skinned|skinned`, `shucked|shucked`, `scaled|scaled`, `butterflied|butterflied`, `deboned|deboned`, `trimmed|trimmed`, `thawed|thawed`, `grilled|grilled`, `smoked|smoked`, `bloomed|bloomed`, `spiralized|spiralized`.

New categories (key | seed name | default states):
`pasta_noodle|Pasta & noodles|boiled,cooked,drained,soaked,fried` · `bread|Breads & wraps|toasted,warm,sliced,halved,cubed,crumbled` ·
`cheese|Cheese|grated,shredded,cubed,sliced,crumbled,melted,softened,room_temperature` · `tofu|Tofu, tempeh & mock meats|pressed,cubed,sliced,crumbled,marinated,fried` ·
`sauce|Sauces, pastes & condiments|` · `pickle|Pickles & preserved|chopped,sliced,drained,rinsed` · `baking|Baking & desserts|` · `drink|Drinks & alcohol|chilled,warm`.

- [ ] **Step 1: Write the failing tests**
  - `SeedPlannerTest`:
    - `a name that is another item's name or other name is a problem`: seed with Brinjal(aliases eggplant) + Eggplant → problems contains `"'Eggplant' (eggplant) is also the name or other name of brinjal"`; "Aubergine" vs "aubergine" alias also caught; `"Jalapeño"` vs another item's name `"jalapeno"` caught (accents ignored).
    - `two items sharing an other name is not a problem`: Mustard seeds(sarson) + Mustard greens(sarson) → `emptyList()`.
  - `CategoryLabelsTest.categories have short tab labels`: add `assertEquals("Dals & beans", CategoryLabels.label("dal"))`, `assertEquals("Pasta & noodles", CategoryLabels.label("pasta_noodle"))`, `assertEquals("Tofu & soy", CategoryLabels.label("tofu"))`; new test `new tabs sit after their neighbours`: `order.indexOf("pasta_noodle") == order.indexOf("flour") + 1`, `order.indexOf("cheese") == order.indexOf("dairy") + 1`, `order.last() == "pantry"`.
  - `DefaultUnitsTest`: new test `world tabs start in the unit people guess in`: `pasta_noodle`→GRAM, `bread`→PIECE, `cheese`→GRAM, `tofu`→GRAM, `sauce`→TABLESPOON, `pickle`→TABLESPOON, `baking`→TEASPOON, `drink`→MILLILITRE.
  - `IngredientRepositoryTest.upgrading from the Indian list adds only the new items`: `old` = real asset seed filtered to the keys in `../tools/seed/batches/01_indian_core.txt` (key = text before the first `|` of each non-blank, non-`#` line); `new` = real asset seed plus `SeedIngredient("zz_test_herb", "Zz test herb", category = "herb")`. Apply `old`; rename Potato to "Aloo (mine)", hide Okra, add own "Zz test herb"; apply `new` → visible count == `new.ingredients.size - 1`, exactly one visible "Zz test herb" (the user's), Potato still "Aloo (mine)", Okra still hidden.
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests '*SeedPlannerTest' --tests '*CategoryLabelsTest' --tests '*DefaultUnitsTest' --tests '*IngredientRepositoryTest'` — Expected: the new tests FAIL (no name rule; old labels/units).
- [ ] **Step 3: Implement** the name rule in `SeedPlanner.problems` (map normalized name → key and normalized other name → keys; report a name hitting a different key), the labels/order and units above, `build_seed.py` with the same rule, the states/categories above, and move the 214 lines into `01_indian_core.txt`. Regenerate the JSON: `python tools/seed/build_seed.py` → `214 ingredients …`. If the existing 214 already break the name rule, fix the data (drop the clashing other name), never the rule.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — Expected: all PASS, including `SeedAssetTest.the built-in list has no mistakes`.

---

### Task 2: A picker that stays quick with thousands of items

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/domain/IngredientSearch.kt`, `ui/editor/EditorViewModel.kt`, `ui/editor/EditorScreen.kt`, `ui/editor/IngredientsPage.kt`
- Test: `app/src/test/java/com/homecookbook/app/domain/IngredientSearchTest.kt`, `ui/EditorViewModelTest.kt`, new `ui/IngredientChipsTest.kt`; update `ui/LandscapeTest.kt`, `ui/VideoLinkScreenTest.kt` (`EditorActions` gains a parameter)

**Interfaces:**
- Produces: `class IngredientIndex(items: List<SearchItem>) { fun search(query: String): List<SearchItem>; fun hasExactName(query: String): Boolean }` — normalizes each item once at construction; same ranking as today. `IngredientSearch.filter(query, items)` stays and delegates to it.
- Produces: `EditorUiState.moreChips: Int` (matches not drawn, 0 when all shown); `EditorViewModel.showMoreChips()`; `EditorActions.onShowMore: () -> Unit`; constants `SEARCH_CHIPS = 60`, `TAB_CHIPS = 80` in `EditorViewModel`'s companion.
- Session gains `chipLimit: Int = TAB_CHIPS`; `onSearch` and `selectTab` reset it; `showMoreChips()` adds `TAB_CHIPS`. Search always shows at most `SEARCH_CHIPS`.
- The index is built once per options emission (map the options flow to a holder with the list, `byId` and the index before `stateIn`), not in `buildState`.

- [ ] **Step 1: Write the failing tests**
  - `IngredientSearchTest`: `the index ranks like before` (name start, then other-name start, then word start, then anywhere — reuse the existing filter test data through `IngredientIndex`); `exact name check ignores case and accents`: index with "Jalapeño"(aliases "chile jalapeño") → `hasExactName("jalapeno")`, `hasExactName("CHILE JALAPENO")` true, `hasExactName("jalap")` false.
  - `EditorViewModelTest` (each applies an extra seed of 200 vegetables `"Veg 001"…"Veg 200"` in the test body):
    - `a long tab shows 80 chips and show more adds the next 80`: vegetable tab → chips 80, `moreChips` 122; `showMoreChips()` → 160 / 42; again → 202 / 0; `selectTab("dal")` then `selectTab("vegetable")` → back to 80.
    - `a short search shows the best 60 matches and says how many more`: `onSearch("veg")` → chips 60, `moreChips` 140, first chip name starts with "Veg"; `onSearch("potato")` → chips `["Potato"]`, `moreChips` 0.
  - `IngredientChipsTest` (Robolectric Compose, like `VideoLinkScreenTest`): `IngredientsPage` with `moreChips = 5` and blank search shows `Show more (5 left)` and clicking it calls `onShowMore`; with search `"v"` and `moreChips = 140` shows `140 more — keep typing to narrow down` and no "Show more" chip.
- [ ] **Step 2: Run** the three test classes — Expected: FAIL (no `IngredientIndex`, no `moreChips`).
- [ ] **Step 3: Implement** `IngredientIndex`, the limits, the options holder, `onShowMore` wiring (EditorScreen passes `vm::showMoreChips`; the two test `noActions` pass `{}`), and in `IngredientsPage` the overflow chip (a `PillChip` after the chips, before the "+ Add" chip) or the muted overflow line under the chips while searching. `newIngredientName` uses `hasExactName`.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — Expected: all PASS.

---

### Task 3: An old backup doesn't hide the new items

**Files:**
- Modify: `app/src/main/java/com/homecookbook/app/AppContainer.kt`, `ui/settings/SettingsViewModel.kt`, `ui/settings/SettingsScreen.kt:73`
- Test: new `app/src/test/java/com/homecookbook/app/ui/SettingsViewModelTest.kt`

**Interfaces:**
- Produces: `AppContainer.suspend fun applyBuiltInIngredients()` (reads the asset, `ingredients.applySeed`); `seedIngredients()` launches it.
- Produces: `SettingsViewModel(…, afterRestore: suspend () -> Unit = {}, clock = …)` — called after a successful restore, before the "Restored …" message; not called when the restore fails. `SettingsScreen` passes `it::applyBuiltInIngredients`.

- [ ] **Step 1: Write the failing tests** — `SettingsViewModelTest` (Robolectric, in-memory DB, backup written to a temp file and restored through a `file://` `Uri`):
  - `a restore is followed by the built-in list`: export a DB seeded with a 2-item seed; restore with `afterRestore = { ingredients.applySeed(threeItemSeed) }` → after the message appears, the DB has 3 ingredients.
  - `a failed restore does not re-apply the list`: restore from a non-zip file → `afterRestore` call count 0, message `"This file isn't a Cookbook backup."` (`BackupManager.NOT_A_BACKUP`).
- [ ] **Step 2: Run** — Expected: FAIL (no `afterRestore` parameter).
- [ ] **Step 3: Implement** as in Interfaces.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — Expected: all PASS.

---

### Tasks 4–7: The world batches

Each task writes its batch files in `tools/seed/batches/`, runs `python tools/seed/build_seed.py` until it reports no problems, adds one search-word test to `SeedAssetTest`, and runs `./gradlew testDebugUnitTest`. Task 4 adds the helper `private fun find(word: String): String` to `SeedAssetTest`: the key of the first result of `IngredientIndex` (Task 2) over the seed's items (`SearchItem(id = position, name, aliases)`). Batches hold ~80–250 items each. Rules for every batch:
- Before adding an item, search the existing files for it (name **and** other names); if it exists, add missing other names to the existing line only when the line belongs to a batch written in this plan (never edit `01_indian_core.txt` keys/names; adding other names there is allowed — the app ignores changes to keys it already has, so those only reach fresh installs).
- Other names: real synonyms only — other-language names commonly used in recipes (e.g. "pak choi", "aubergine", "cilantro", "haricots verts"), British/American variants, and Hindi names where one exists.
- States: rely on the category's defaults; add extras / overrides where they fit the ingredient.
- Each task's search-word test asserts `find(word) == key` for every pair listed in its step 2.

### Task 4: Batches 02–05
**Files:** `02_western_staples.txt` (everyday vegetables, herbs, dairy, pantry of Western home cooking), `03_italian_mediterranean.txt` (incl. Greek, Spanish, Portuguese), `04_european.txt` (French, British, German, Eastern European, Scandinavian), `05_chinese.txt`.
- [ ] **Step 1:** Write the four files; generator clean.
- [ ] **Step 2: Test** `western, European and Chinese names find their ingredient`: `zucchini`←"courgette", `brinjal`←"aubergine", `coriander_leaves`←"cilantro", `parmesan`←"parmigiano", `creme_fraiche`←"creme fraiche", `bok_choy`←"pak choi", `shaoxing_wine`←"shaoxing", `oregano`←"oregano".
- [ ] **Step 3: Run** `./gradlew testDebugUnitTest` — all PASS.

### Task 5: Batches 06–10
**Files:** `06_japanese_korean.txt`, `07_southeast_asian.txt` (Thai, Vietnamese, Indonesian, Malaysian, Filipino, Burmese), `08_middle_eastern.txt` (Levant, Turkish, Persian, Gulf), `09_african.txt` (North, West, East, Southern), `10_latin_american.txt` (Mexican, Central & South American, Caribbean).
- [ ] **Step 1:** Write the five files; generator clean.
- [ ] **Step 2: Test** `Asian, Middle Eastern, African and Latin names find their ingredient`: `nori`←"nori", `gochujang`←"gochujang", `galangal`←"galangal", `sumac`←"sumac", `harissa`←"harissa", `berbere`←"berbere", `tomatillo`←"tomatillo", `jalapeno`←"jalapeno" (name "Jalapeño").
- [ ] **Step 3: Run** — all PASS.

### Task 6: Batches 11–15
**Files:** `11_indian_regional.txt` (South Indian, Bengali, Goan, Kashmiri, North-East, Gujarati, Rajasthani, Maharashtrian), `12_cheese.txt`, `13_fish_seafood.txt`, `14_meat_poultry.txt` (cuts, poultry, game, cured meats, offal), `15_fruits.txt`.
- [ ] **Step 1:** Write the five files; generator clean.
- [ ] **Step 2: Test** `regional Indian, cheese, fish, meat and fruit names find their ingredient`: `gongura`←"gongura", `bamboo_shoot`←"bamboo shoot", `mozzarella`←"mozzarella", `salmon`←"salmon", `lamb`←"lamb", `bacon`←"bacon", `dragon_fruit`←"pitaya".
- [ ] **Step 3: Run** — all PASS.

### Task 7: Batches 16–20
**Files:** `16_grains_pasta_breads.txt` (world grains, flours, pasta, noodles, breads & wraps), `17_baking_desserts.txt`, `18_sauces_pickles.txt` (sauces, pastes, condiments, pickles & preserved), `19_spices_nuts_oils.txt` (world spices & blends, nuts, seeds, oils & fats), `20_drinks_plant_based.txt` (cooking wines & spirits, stocks, plant milks, tofu/tempeh/seitan/mock meats).
- [ ] **Step 1:** Write the five files; generator clean.
- [ ] **Step 2: Test** `staple groups find their ingredient`: `spaghetti`←"spaghetti", `udon`←"udon", `tortilla`←"tortilla", `cocoa_powder`←"cocoa", `gelatin`←"gelatine", `fish_sauce`←"nam pla", `kimchi`←"kimchi", `za_atar`←"zaatar", `chia_seeds`←"chia", `red_wine`←"red wine", `oat_milk`←"oat milk", `tofu`←"bean curd".
- [ ] **Step 3: Test** `the list covers the world`: replaces `covers about two hundred Indian ingredients` — total ≥ 2,000; every category in `CategoryLabels.order` has ≥ 5 items.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — all PASS.

---

### Task 8: Release 0.2.6 and check it on the phone

**Files:**
- Modify: `app/build.gradle.kts` (versionCode 8, versionName "0.2.6"), `README.md` (install line → 0.2.6 + one sentence on the world list; "Built-in ingredients" section → `python tools/seed/build_seed.py` and the batch files), `docs/design.md` ("Built-in ingredient list" section: size, batches, new tabs, picker limits)
- Output: `dist/cookbook-0.2.6.apk`

- [ ] **Step 1: Run** `./gradlew testDebugUnitTest assembleRelease` — all PASS; copy the release APK to `dist/cookbook-0.2.6.apk`.
- [ ] **Step 2: Check screenshots** from `AppFlowTest` in `app/build/screenshots/` — the ingredient page shows the new tabs and a "Show more" chip on Vegetables.
- [ ] **Step 3: Ask the user before installing** (they may be using the phone; it must be unlocked). Check `dumpsys telephony.registry` mCallState is 0, then `adb install -r dist/cookbook-0.2.6.apk`.
- [ ] **Step 4: On the phone** (open the editor of a new recipe, don't type in recipe text fields; close the editor after; the new empty recipe is not kept): first launch adds the items (Vegetables tab shows "Show more"); typing "a" in search responds without a visible freeze; "aubergine" finds Brinjal; existing 15 recipes intact; leave no text field focused.
- [ ] **Step 5:** Update the memory note `cookbook-app-goal.md` with the release status.
