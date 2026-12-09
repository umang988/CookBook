# World ingredients — design (short)

## Intent
The user wants the built-in ingredient list to hold every ingredient a home cook anywhere might use, so that
storing any recipe, from any cuisine, never hits "this ingredient isn't there". Their words: "I want this app
to have every ingredient… even if I don't cook that recipe from different cuisine but I want to store, I don't
want to have difficulty that this ingredient is not there." Cuisine order and batch size are left to the builder.

## Goals
- Grow the built-in list from 214 Indian items to roughly 2,000–3,000 items covering the world's cuisines.
- Each item: an English name, other names as search words (regional/local names, British/American spellings,
  e.g. Brinjal ← eggplant, aubergine, baingan), a tab (category) and its usual prep states.
- Added in batches; each batch is checked and the app still builds and passes its tests.
- The ingredient picker stays quick with the bigger list.

## Non-goals
- Browsing or filtering by cuisine (approach C below). The generator keeps each item's source batch, so a
  cuisine filter can be added later from data that already exists.
- Brand-name products, nutrition data, ingredient photos.

## Anti-goals (a failure even if it "works")
- Duplicates: "Eggplant" appearing next to the existing "Brinjal", "Cilantro" next to "Coriander leaves".
- A slow picker (typing one letter or opening the Vegetables tab freezing the screen).
- Changing anything the user already edited, renamed or hid, or their own ingredients.
- Indian staples becoming harder to find (search and the Recent tab must keep them one tap/word away).

## Constraints
- Offline; the list ships inside the app, so each release needs an install on the phone (recipes are kept).
- Seeding already only adds missing keys and skips a name the user already added themselves
  (`IngredientRepository.applySeed`); existing keys are never changed.
- Phone: moto g35 5G.

## Approaches
- **A. Hand-picked world list in batches (picked — builder's call; the user handed over the how).**
  Batch files in `tools/seed/`, one generator merges them into `assets/seed/ingredients.json` with a
  duplicate checker. Clean names, local names as search words, prep states.
- B. Import a public food database (USDA/Wikidata-style). Tens of thousands of noisy entries ("Bread, wheat,
  toasted", brands), no Hindi/local names, no prep states — makes finding harder. Rejected.
- C. A plus a per-cuisine filter in the picker. Extra screens for something the user didn't ask for. Deferred.

## Decided by the user
- Every ingredient; any cuisine order; any batches.

## Builder's calls (the user can revisit)
- **Batches** (~100–250 items each, any order): Western everyday staples · Italian & Mediterranean ·
  French, British & European · Eastern European & Scandinavian · Chinese · Japanese & Korean ·
  Southeast Asian (Thai, Vietnamese, Indonesian, Malaysian, Filipino) · Middle Eastern, Turkish & Persian ·
  North & Sub-Saharan African · Mexican, Latin American & Caribbean · more Indian regional
  (South Indian, Bengali, Goan, Kashmiri, North-East, Gujarati, Rajasthani) · cheeses · fish & seafood ·
  meat cuts, poultry, cured meats & offal · fruits · grains, flours, pasta & noodles · baking & desserts ·
  sauces, condiments & pickles · nuts, seeds & oils · drinks & alcohol used in cooking · plant-based
  (tofu, tempeh, seitan, plant milks).
- **New tabs** (category key → tab label, default unit):
  `pasta_noodle` → "Pasta & noodles" (g) · `bread` → "Breads" (pcs) · `cheese` → "Cheese" (g) ·
  `sauce` → "Sauces" (tbsp) · `pickle` → "Pickles" (tbsp) · `baking` → "Baking" (tsp) ·
  `tofu` → "Tofu & soy" (g) · `drink` → "Drinks" (ml). Tab "Dals" becomes "Dals & beans" (world beans go
  there). Existing keys and the stored data are unchanged — only the label text changes.
- **Picker limits**: search shows the best 60 matches in ranked order, plus a "keep typing" hint when there are
  more; a tab shows its first 80 chips with a "Show more" chip that adds the next 80. Search texts are
  normalised once, not on every keystroke.
- **Within a tab** items stay alphabetical (as today); Recent stays the first tab.
- **Duplicate rules in the generator** (build fails on any): duplicate key; a name equal (ignoring case and
  accents) to another item's name or alias; unknown category or state. Alias-vs-alias overlaps between
  different items are allowed (e.g. "sarson" for mustard seeds and greens) but listed as warnings.
- Generator renamed `tools/seed/build_seed.py`; the 214 existing lines move unchanged into the first batch file;
  `SEED_VERSION` becomes 2. README's "Built-in ingredients" section updated.
- Install on the phone after a group of batches, asking first (the user may be using the phone).
- Restoring a backup re-applies the built-in list right away (found while planning: today a restore of an older
  backup would drop the world items until the app is restarted).

## Left to the builder
Exact item lists per batch, which local names to add as search words, per-item prep-state extras, and any
new prep states a batch needs (e.g. "zested", "segmented", "shucked", "filleted").
