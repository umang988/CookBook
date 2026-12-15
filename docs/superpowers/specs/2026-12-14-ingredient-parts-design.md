# Ingredient parts — design (2026-12-14)

## Intent
The owner asked: "Lets say we are making Pizza, so we need to add separate ingredient by items like pizza sauce,
dough. For pizza sauce specific ingredient will go & dough separate." A recipe's ingredients can be grouped under
part names ("Pizza sauce", "Dough"), so each part's ingredients are listed together under its own heading.

## Decided by the owner
- **A heading inside the recipe** (picked "A"), not a link to another recipe. A sauce used in two dishes is typed in each.
- **Method stays one numbered list** ("stay one numbered"). Parts are for ingredients only.
- Agreed editor flow (shown as a sketch, no objection): "+ Add part" adds a heading; new ingredients land at the
  end of the list, i.e. under the latest part; drag a line to move it to another part; tap a part name to rename
  or remove it; parts are optional and recipes without them look as they do today.
- From the mockups (canvas "Ingredient parts mockups", 2026-12-14): **no drag handle on a part name** — "I dont want
  reaarange button for part title, remove that icon. so title gets more left" — and **every ingredient inside a part
  has a line on its left** — "all ingredient inside that have left border so we can exactly see that these items
  belog to this part".

## Goals
- Group ingredients under part names in the editor, on the recipe page and in the shared PDF / View PDF.
- AI import keeps a file's ingredient headings ("For the dough:") as parts.
- Existing recipes, old backups and the phone's 14 recipes keep working unchanged (no part).

## Non-goals
- Parts in the method, linked/reusable sub-recipes, per-part servings or scaling, part names on Home cards,
  filtering or searching by part.

## Anti-goals
- A recipe without parts must look and behave exactly as today (no empty heading, no extra tap).
- Never lose an ingredient: removing a part keeps its ingredients.

## Approaches (my call; the owner talks outcomes, so the how is mine)
1. **Each ingredient line stores its part name — chosen.** One new text column on `recipe_ingredients`
   (`part`, default ""), so the database auto-migrates and old backups read as "no part". The recipe stays one flat,
   ordered list of lines; a heading is shown wherever the part changes from the line before. Everything that walks
   the ingredient list (veg/non-veg, method hints, Home counts, ingredient clean-up after import) is untouched.
   Trade-off: a part with no ingredients is not kept after leaving the editor (it has nothing to show anyway).
2. Headings stored as special rows inside the ingredient list — keeps empty parts, but every reader of the list
   must skip them (more places for bugs); the line's ingredient would have to become optional.
3. A separate parts table with lines pointing at it — tidiest on paper, most work (new table, backup carries it),
   nothing for the owner that 1 doesn't give.

## Design
**Data.** `IngredientLine.part: String` ("" = no part). Database version 8: `recipe_ingredients.part TEXT NOT NULL
DEFAULT ''` (AutoMigration 7→8). Backup format 8 (the entity is the backup row, so it rides along); an older app
refuses format 8, as for every earlier bump. Part names are trimmed; a blank name can't be saved.

**Editor — Ingredients page.**
- A part name is a green semi-bold title starting at the page margin, with a pencil at the right; it has **no drag
  handle and can't be dragged** (owner). The part's lines sit inside a 2 dp green line on their left (accent-family
  shade with ≥3:1 contrast, e.g. #6E9C7D on white; follows the picked colour and dark mode), each line keeping its
  own drag handle. Lines with no part (above the first title) have no green line.
- "+ Add part" sits at the end of the list, just above the search box, so the page reads top to bottom: add a part,
  then search for its ingredients. It opens a small sheet with a name field and one-tap names (Dough, Sauce,
  Toppings, Filling, Gravy, Marinade, Tadka, Batter, Garnish; tapping one fills the name) (sheets, not dialogs —
  text fields in AlertDialogs hung the Robolectric tests). The new part appears at the end of the list; ingredients
  picked after that go into it. While it has no ingredients it shows as its title with "Search below to add
  ingredients to <name>." inside the green line; leaving the editor with it still empty drops it (my call).
- Each line's part is the nearest title above it. Dragging a line past a title moves it into that part. Parts keep
  the order they were added in (titles don't move).
- Tap a heading → the same sheet with the name filled in: Save renames the part (all its lines); "Remove part"
  removes the heading and its lines join the part above (or no part, if it was the first). Nothing asks first,
  since nothing is lost (my call).
- Two separate runs with the same name show as two headings; they are not merged (it's what was arranged).

**Recipe page.** Under "Ingredients", each part's name is a green semi-bold title at the margin and its lines sit
inside the same green left line as in the editor (no divider under a part's last line); lines before the first part
have no title or line. Tapping a line to record the actual amount works as today. No change when the recipe has no
parts.

**Shared PDF / View PDF.** Part name as a small green title inside INGREDIENTS, kept with the row after it (no
title alone at a page bottom); the part's rows sit inside a thin green left line, numbers after it. Ingredient
numbers restart at 1 in each part (my call: each part reads as its own short list while gathering ingredients).
No parts → exactly as today, numbered 1…N.

**AI import.** The answer schema gets `part` on each ingredient: the heading it sits under, shortened to the name
("For the dough:" → "Dough"), or "" with no heading. Imported lines keep their part. Because headings are now kept,
`hasHeadings` no longer forces the whole as-written ingredient list into Notes; Notes gets only the lines that lost
something (range, unknown unit, extra words…), as it already does for files without headings (my call).

**Release.** Next version 0.2.17 (versionCode 19). The uncommitted `tools/recipe-pack/add_labels.py` fix rides in
that release commit, as planned. Per the owner's convention, this spec is committed in the release commit, not alone.

## Left to the builder
How the editor's row list (headings + lines) maps to drag positions and back; heading styling details; the exact
import prompt wording; part-name length limit (something like 40 characters is fine); test split (domain grouping,
migration 7→8, backup round-trip, editor add/rename/remove/drag, recipe page and PDF screenshots, import mapping).
