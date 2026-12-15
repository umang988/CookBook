# Optional ingredients — design (2026-12-14)

## Intent
The owner asked for a "checkbox in ingredient to mark them as optional". Why, in their words: "We were trying to add
recipe & in some this optional thing was required but there was no option to add it." The recipes they copy say
some ingredients are optional, and the app should keep that, the way the recipe wrote it.

## Decided by the owner
- **A checkbox on each ingredient** (picked "1") rather than a free-text note on the line or an "Optional" part heading.

## Goals
- Tick "Optional" on an ingredient in the editor; see it on the editor list, the recipe page and the shared PDF / View PDF.
- AI import ticks it when the file marks an ingredient as optional.
- Existing recipes, old backups and the phone's 14 recipes keep working unchanged (nothing optional).

## Non-goals
- Free-text notes per ingredient, "or use X" substitutes, optional method steps, filtering or searching by optional,
  marks on Home cards.

## Anti-goals
- A recipe with no optional ingredients looks exactly as today.
- Ticking "Optional" never changes the amount, prep or order of the line.

## Approaches
1. **A checkbox on each ingredient line: chosen.** One new yes/no column on `recipe_ingredients`.
2. A free-text note on each line (the hidden `note` column already exists). More flexible, but you type instead of
   ticking, and the app can't tell "optional" from any other note.
3. An "Optional" part heading (after ingredient parts ships). Nothing new stored, but the ingredient leaves its place
   (an optional topping can't stay inside "Sauce"), and it isn't a checkbox.

## Design
**Data.** `IngredientLine.optional: Boolean = false`. Column `recipe_ingredients.optional INTEGER NOT NULL DEFAULT 0`,
Room auto-migration. Built after ingredient parts (spec 2026-12-14-ingredient-parts-design.md), which takes database
version 8 / backup format 8, so this is **database version 9, `AutoMigration(8 → 9)`, backup format 9** (my call). If
parts is shelved before it lands, this takes 8 instead. The entity is the backup row, so the flag rides along; old
backups read as "not optional"; an older app refuses format 9, as for every earlier bump.

**Editor: ingredient sheet.** A full-width row with a checkbox and the word "Optional", under "How much?" / the actual
amount and above Remove / Update. Tapping anywhere on the row toggles it. A newly picked ingredient starts unticked
(my call). The sheet's preview line adds "optional" at the end when ticked: "50 g · roasted · optional".

```
How much?   [ 50 ] [ g ]
+ I know the actual amount
☑ Optional

Remove                 [ Update ]
```

**Editor list and recipe page.** "optional" joins the grey line under the ingredient's name, after the prep words
("roasted · optional"), or stands alone when there's no prep. Same on the recipe page's actual-amount sheet (my call:
one look everywhere in the app).

```
Cashews                        50 g
roasted · optional
```

**Shared PDF / View PDF.** "(optional)" after the name and prep: "Cashews, roasted (optional)". Numbering unchanged.

**Veg / non-veg.** An optional non-veg ingredient still makes the dish non-veg (my call: the safe side for
vegetarians; tapping Veg on the Details page still overrides it). Home counts and method hints are unchanged.

**AI import.** The answer schema gets `optional` (boolean) on each ingredient: true only when the line marks the
ingredient as optional ("(optional)", "optional:"). Imported lines keep the flag. The word "optional" is no longer
put into `extra`, so it alone no longer pushes the line into Notes' "Ingredients as written in the file" (my call).
With ingredient parts, an optional line inside a part just shows its mark; nothing else changes.

**Release.** The owner released ingredient parts alone as 0.2.17 (2026-12-15), so this is **0.2.18 (versionCode 20)**,
built on top of 0.2.17, with its own CHANGELOG section and one release commit per the owner's convention.

## Left to the builder
Checkbox styling (Material 3 `Checkbox` in the accent colour is fine); exact import prompt wording; tests (domain
default, migration 8→9, backup round-trip with an older format, sheet toggle, recipe page and PDF text, import mapping).
