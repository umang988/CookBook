# Recycle bin — design (short)

Approved by the owner 2026-12-09 ("all looks fine go ahead").

## Intent
Owner asked: "recycle bin for deleted recipe, should not hard delete directly, no time limit in recycle bin dont clear it automatically".
Why (their words): "I dont want to accidently remove or restore the recipe. Delete should still ask before deleting".

## Goals
- Delete on the recipe page moves the recipe to a Recycle bin instead of wiping it. Its photos stay on the phone.
- The bin keeps recipes for ever: no time limit, nothing clears it automatically.
- From the bin a recipe can be **restored** (back to the recipe list) or **deleted forever** (recipe + photos gone).
- Every one of those three actions asks first (owner's rule).
- Binned recipes travel in backups, and a restore puts them back in the bin (not on Home).

## Non-goals
- No "Empty bin" button: recipes leave the bin one at a time (owner agreed; avoids clearing it by accident).
- No undo snackbar instead of the question; the question stays.
- The shared PDF doesn't change.

## Anti-goals
- A recipe must never disappear or come back from a single tap.
- Editing/autosaving a recipe must never pull it out of the bin (or put it in).
- A binned recipe must not show on Home, in Home search, in the Favourites tab, or feed the Method hints.

## Approaches considered
1. **A "deleted on" date on the recipe row (chosen).** `recipes.deletedAt` (nullable epoch millis; null = not in the bin), Room auto-migration, backup format bump. Binning/restoring is one UPDATE; nothing is copied, so a restored recipe is exactly what was binned (photos, lines, steps, favourite). Backups carry it automatically because entities are the backup rows.
2. Separate bin tables (copy rows out, delete originals): duplicates the whole schema and backup lists, and a restore has to re-insert with new ids. More code, more ways to lose data.
3. Export the binned recipe as a mini-backup zip in a bin folder, then delete it: reuses backup code but restore means re-importing with id remapping, and the bin wouldn't travel in normal backups.

## Decided (with the owner)
- Delete on the recipe page asks: **"Move ‹name› to the recycle bin?"** / "You can bring it back from Settings → Recycle bin." / [Cancel] [Move to bin].
- Restore asks: **"Put ‹name› back in your recipes?"** / [Cancel] [Restore].
- Delete forever asks: **"Delete ‹name› forever?"** / "It and its photos will be removed from this phone. This can't be undone." / [Cancel] [Delete forever].
- The bin lives in **Settings → "Recycle bin"** section (next to Back up / Restore), opening its own screen.
- Bin screen: title "Recycle bin", line "Recipes stay here until you delete them forever.", one row per recipe — cover photo, name, "Deleted 9 Dec 2026", [Restore] [Delete forever]. Most recently deleted first. Empty: "Nothing in the bin."
- Tapping a row opens the recipe page read-only: photo buttons show only Back; Restore and Delete forever (same questions) replace View PDF / Share / Delete / Edit / heart. Tapping an ingredient does nothing there.

## Builder's calls (my calls)
- Data: `RecipeEntity.deletedAt: Long? = null` (`@ColumnInfo(defaultValue = "NULL")`), DB version +1 after Favourites (v5, `AutoMigration(4, 5)`), backup `FORMAT_VERSION` 5; older backups restore with nothing in the bin.
- `RecipeRepository.save` keeps the stored `deletedAt` (like it keeps `favourite`), so an editor holding an old copy can't change it. Binning doesn't change `updatedAt`; restoring doesn't either, so a restored recipe returns to its old place in the list.
- Home list/search/tabs/counts and Method hints exclude binned recipes; the backup includes them. Backup/restore messages count every recipe in the file, bin included (they describe the file).
- A brand-new recipe the editor throws away because it was left empty is still deleted for real (nothing to recover).
- After Restore from the read-only page, go back to the bin; after Delete forever, go back to the bin.
- Settings section text: "Deleted recipes wait here until you restore them or delete them forever." + button "Open recycle bin" with the count when there are any ("Open recycle bin (3)").
- Delete forever removes the recipe's photo files the same way today's Delete does.
- Version 0.2.12 (versionCode 14), built on top of Favourites 0.2.11.
