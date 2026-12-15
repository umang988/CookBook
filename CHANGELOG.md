# Changelog

What changed in each version of Cookbook, written for the person using the app. Settings › App updates shows a
version's section under "What's new", and `scripts/publish-release.ps1` copies it onto the GitHub release.

## [0.2.18] - 2026-12-15

### Added
- Mark an ingredient as optional. In the editor, tap an ingredient and tick Optional. It then says "optional" under
  its name in the editor and on the recipe page, and "(optional)" after its name in a shared PDF.
- AI import ticks Optional for you when the recipe says an ingredient is optional.

### Changed
- Backups now remember which ingredients are optional. A backup made by an older version still restores, with
  nothing marked optional.

## [0.2.17] - 2026-12-15

### Added
- Group a recipe's ingredients into parts like Pizza sauce and Dough. In the editor, on the Ingredients page, tap
  Add part, type a name or tap one of Dough, Sauce, Toppings, Filling, Gravy, Marinade, Tadka, Batter or Garnish.
  The ingredients you add next go under that part. Tap a part's title to rename it or remove it (Remove part keeps
  its ingredients), and drag an ingredient past a title to move it into that part.
- Each part shows as a green title with a thin green line down its ingredients, in the editor and on the recipe
  page. In a shared PDF each part has its own title, and the numbers start again at 1 in each part.

### Changed
- AI import: when the ingredient list has headings like "For the dough:", they now become parts. Before, the
  whole list was copied into the notes.
- Backups now carry parts. A backup made by an older version still restores, just without parts.

## [0.2.16] - 2026-12-11

### Added
- AI import: tap + and pick "Import from a photo or PDF". Google's Gemini reads the recipe (typed pages,
  handwriting, magazine pages, English or Hindi) and it opens in the editor for you to check. It uses your own free
  Gemini key: Settings › AI import shows how to get one. The key stays on this phone and is not in backups.
- Settings › App updates: each time you open Settings, Cookbook looks for a newer version. When there is one, tap
  Update now: it downloads, and Android's install screen opens. Your recipes, photos and settings stay as they are.
  The first time, Android asks you to allow installs from Cookbook.

### Changed
- Cookbook now goes online for these two things only: reading a file you picked for AI import, and looking for and
  fetching a new version from its GitHub page. Nothing about you or your recipes is sent for updates.
