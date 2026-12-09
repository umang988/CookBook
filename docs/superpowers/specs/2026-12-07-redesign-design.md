# Cookbook 0.2 — redesign

Status: agreed with the owner on 2026-12-07 through mockups (`.superpowers/brainstorm/…/content/`:
`directions.html` → Layout 1, `add-flow-v3.html` → the four pages). "works build it" = approved.

## Why
The owner tried v0.1 and said:
- It doesn't look good, and it looks AI-generated. They want it to look like a professional designer made it. Change the icons and the fonts.
- The brown background is terrible.
- Adding things is hard. One ingredient takes too long, and the unit dropdown covers the whole screen.
- Everything sits on one screen. Split it into pages: details, ingredients, method, then optional notes.
- Save automatically, with no Save button.
- Let me choose a grid or a list for recipes (in Settings).

Success: a new recipe gets entered quickly, and a typical ingredient takes 3–4 taps with no typing. The app should feel calm and grown-up, like a printed cookbook.

## Goals
1. **Editorial look.** Use a white background and one green accent. Titles are in Fraunces and text in Inter, with thin line icons (Phosphor Light). Photos are large, with the name underneath. Dividers are hairlines.
2. **Four-page editor** (Details → Ingredients → Method → Notes) that saves as you go. It shows "Saved" in the top right instead of having a Save button.
3. **Fast ingredient adding.** Tap a chip and a short sheet opens. Tap the prep states, an amount and a unit. There are no dropdowns and no full-screen lists.
4. **Method page.** Enter starts the next step. Steps can be dragged to reorder.
5. **Notes field** on the recipe, shown on the recipe page.
6. **Settings: recipe list as a list or a grid.**

## Non-goals (unchanged from v0.1)
- Scaling by servings, unit conversion and amount history.
- An ingredient-management screen.
- Cloud sync or accounts.

## Anti-goals
- Anything that loses typing: autosave must never drop what was entered, including when the app goes to the background.
- A screen that looks templated: no gradient blobs, no emoji, no pill soup, no heavy shadows.
- Anything that breaks existing data or backups: v0.1 databases and backup files must still open.

## Approaches considered (ingredients page)
| | Idea | Trade-off |
|---|---|---|
| A | Tap a tile, then adjust the amount in the list itself | Fastest, but the screen gets busy |
| B | Type "2 finely chopped onion" and the app works it out | Fast for typists, needs the keyboard and a parser |
| C | Planned/actual table with small pop-ups | Great for perfecting, weak for adding |
| D | Search; the result opens in the list | Focused, but one at a time and more typing |
| **Chosen** | **v2 flow: category chip tabs + search, then a short sheet** | The owner preferred this over A–D ("your previous 4 pages were better") |

## Decided by the owner
- Green (#1E5B3A) and Layout 1 Editorial.
- Back and Next are small round buttons. Next has no text label; the last page shows ✓.
- Grid or list is chosen in Settings.

## Design

### Tokens
- **Colours.** Background and surface are white. Ink #151515. Muted #6B6B6B. Hairlines #E6E6E6 and #F0F0F0.
- **Green** #1E5B3A (primary), tint #EAF2EC, text on tint #1E5B3A, "Saved" #4C7A5E.
- **Guess colour.** Amber #9A5B00 with a dashed underline #C99A4B. It marks planned-only amounts.
- **Dark theme.** Kept: near-black #121412, ink #ECEDEA, green #8FC9A3, amber #E0B068.
- **Type.** Fraunces Medium for titles: a display instance (opsz 144) for screen titles and a text instance (opsz 36) for card names and step numbers. Inter 400/500/600 for everything else. Amounts use tabular figures.
- **Shapes.** Photos have a 4dp radius, chips are pills, sheets have a 22dp top radius, buttons a 10dp radius.
- **Icons.** Phosphor Light vector drawables (MIT licence), converted from SVG by a script. The Material icons dependency is removed.

### Home
- Book icon on the left and settings icon on the right.
- "Cookbook" title, with a count line: "14 recipes · 3 still being perfected".
- An underline search field, then underline tabs: All · Still perfecting.
- **List** (default): a full-width photo (16:10, radius 4) with the name in Fraunces below. Under the name, an uppercase meta line: "SERVES 4 · 11 INGREDIENTS · 2 GUESSES", with the guesses part in amber.
- **Grid**: two columns, each a square photo with the name and meta below.
- Round green FAB with a plus.
- **Recipes without a photo** get a muted tint (sage, sand, clay or stone, chosen from the name) with the initial in Fraunces.
- **Empty state**: a thin cooking-pot icon, a Fraunces heading, a line of text and a green button.
- **Backup reminder**: a quiet hairline-bordered row.

### Recipe page
- **Top.** A 300dp photo pager with round white buttons: back, edit and delete.
- **Header.** Fraunces title, then the description. A stats row with icons: serves, makes, and either "N guesses" in amber or "All amounts final" in green.
- **Sections** are an overline with a hairline under it: INGREDIENTS, METHOD and NOTES (only when there are notes).
- **Ingredient rows.** The name, with its states small underneath. On the right, the actual amount in bold tabular figures with "planned X" under it. A guess shows as an amber "~X" with a dashed underline. Tapping a row opens the actual-amount sheet, which uses the same amount control as the editor.

### Editor (all four pages)
- **Top bar.** X on the left. On the right, "Saving…" or "Saved ✓".
- **Progress bar.** Four segments that can be tapped to jump to a page. Below them, a line like "2 of 4 · Ingredients", then the page title in Fraunces.
- **Bottom.** A round outlined Back button (44dp), hidden on page 1. A round green Next button (52dp) with a → arrow, which becomes ✓ on page 4. Screen readers hear "Next: Method" or "Finish".
- **Back.** System back moves to the previous page. On page 1 it closes the editor.

**Page 1 · Details**
- A photo row: an "Add photos" tile (choose gallery or camera) and thumbnails. Tapping a thumbnail offers Make cover or Remove.
- Underline fields for the recipe name and a short description.
- Serves is a − / + stepper. Makes is an optional number field with a g/kg toggle.

**Page 2 · Ingredients**
- The added lines, each with a drag handle, the name, its states and the amount.
- An underline search field: "Search, or tap one below".
- Underline category tabs: **Recent** first (ingredients used in your recipes, newest first), then the seed categories with short labels.
- A flow of ingredient chips. Ones already added are dashed.
- While typing, matches replace the tabs, plus an "Add 'xyz' as a new ingredient" chip.

**Ingredient sheet** (a short bottom sheet, opened by tapping a chip or an added line)
- Title (name) with its alias, and a green preview line: "2 pcs · finely chopped, fried".
- **"How is it prepared?"** Prep chips, numbered in the order tapped, plus a "+ new" chip that opens an inline field.
- **"How much? (your guess is fine)"** Quick number chips that depend on the unit:
  - g/ml: 50 100 200 250 500
  - kg/l: ½ 1 1½ 2
  - everything else: ½ 1 2 3 4
  - plus a keyboard chip for any other number.
- **Units.** One row of likely units: the default first, then g, pcs, tsp, tbsp, katori, cup, up to six. A "more…" chip shows the rest inline. Units that take no number (to taste) hide the number chips.
- **"+ I know the actual amount"** reveals the same number and unit control for the actual amount.
- **Buttons.** One primary button, "Add onion" (or "Update" when editing). When editing there is also a "Remove" text button.

**Page 3 · Method**
- Numbered steps (Fraunces green numbers) as borderless text, each with a drag handle.
- Typing Enter splits the step at the cursor and moves to a new one. Pasting several lines makes several steps.
- The focused step shows a small × to remove it.
- An empty recipe starts with one empty step. A hint reads "Press Enter to start the next step".

**Page 4 · Notes**: one multi-line box. ✓ finishes.

### Autosave rules
- **When to save.** Every change saves about 0.6s after the last one. A save also happens immediately on page change, X, ✓ and when the app goes to the background.
- **Order of saves.** Saves run one at a time and always write the newest draft.
- **New recipes.** A new recipe is first saved once it has any content. If a recipe saved this way is emptied and then closed, it is deleted, and so are the photos it added.
- **Untitled recipes.** A blank name saves as "". Lists and pages show "Untitled recipe".
- **Removed photos.** After each save, photo files no longer used by the recipe are deleted.
- **Where you land.** ✓ on a new recipe opens its recipe page. X on a new recipe returns to the list. Editing an existing recipe returns to its page either way.

### Data
- `recipes.notes TEXT NOT NULL DEFAULT ''`, added by Room `AutoMigration(1 → 2)` and covered by a migration test.
- The backup format becomes version 2. A v1 file (with no notes) still restores.
- Settings gets a new `recipeLayout` value (LIST/GRID), stored in SharedPreferences.
- `IngredientRepository.observeRecentIngredientIds()`: distinct ingredient ids from recipe lines, ordered by the recipe's last update.

## Left to the builder
- Animations: subtle, 150–250ms, and respecting reduced motion.
- Exact spacing.
- Drag-reorder implementation details.
- Font instancing and the icon conversion scripts.
