# Favourites — design (short)

Approved by the owner 2026-12-09 ("go").

## Intent
Owner asked "add to fav". Mark the recipes you keep coming back to and find them quickly among the 15+ recipes.

## Goals
- Heart on the recipe page: one tap marks a favourite, another tap unmarks it.
- Home gets a third tab: **All · Favourites · Still perfecting**. Search works inside it.
- Favourite cards on Home show a small filled heart in the photo's corner.
- Favourites survive backup and restore.

## Non-goals
- The shared PDF doesn't change.
- The order of the recipe list doesn't change, and marking a favourite doesn't move a recipe to the top.
- No heart in the editor.

## Anti-goals
- A favourite must not be lost when the recipe is edited or autosaved, or when an actual amount is recorded.
- Hearts on Home cards are display-only, so a scroll can't change a favourite by accident.

## Approaches considered
1. **A flag on the recipe row (chosen).** `recipes.favourite` column (DB v4, auto-migration, default 0), backup format 4. It's set by its own UPDATE that leaves `updatedAt` alone, and the whole-recipe save keeps the stored value. It's simple and travels in the backup automatically, because entities are the backup rows.
2. A separate `favourites` table: more code and a new backup list, with nothing gained for a yes/no flag.
3. Store favourites in settings (DataStore): they wouldn't be in backups, and would go stale when recipes are restored or deleted.

## Decided
- Heart sits at the end of the recipe page's photo buttons: ← · 📄 ⤴ 🗑 ✎ ♡. Outline when off, filled in the accent colour when on.
- Tab label is "Favourites" (British spelling, like the app's "Colour").
- Empty Favourites tab with no search: "No favourites yet. Tap the heart on a recipe to keep it here."

## Builder's calls (my calls)
- The Home header count line stays as it is (no favourites count).
- The card heart is a filled heart in the accent colour, on a small white circle in the top-right of the photo, so it reads on any photo.
- Phosphor "heart" icons: Light (outline) and Fill, added through `tools/assets/build_icons.py`.
- Version 0.2.11 (versionCode 13).
