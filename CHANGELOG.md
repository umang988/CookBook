# Changelog

What changed in each version of Cookbook, written for the person using the app. Settings › App updates shows a
version's section under "What's new", and `scripts/publish-release.ps1` copies it onto the GitHub release.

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
