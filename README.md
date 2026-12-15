# Cookbook

An offline Android cookbook. No account, no server: recipes, photos and the ingredient list live on the phone,
and one backup file moves or restores everything. The app goes online for two things only: AI import sends a
file you picked to Google Gemini, and Settings › App updates looks for a newer version on this repository's GitHub
Releases. Design notes: [docs/design.md](docs/design.md).

| Home | Adding an ingredient | Recipe |
|---|---|---|
| ![Home](docs/screenshots/9-home-list.png) | ![Ingredient sheet](docs/screenshots/3-sheet.png) | ![Recipe page](docs/screenshots/8-detail-after-actual.png) |

## Install on a phone
Copy `dist/cookbook-0.2.16.apk` to the phone and open it (allow "install unknown apps" when asked),
or with USB debugging on: `adb install -r dist/cookbook-0.2.16.apk`. It installs over every earlier
version and keeps your recipes (the database upgrades itself). 0.2.1 added **Share** on the recipe page
(a PDF for WhatsApp and other apps); 0.2.2 added Settings → **Theme** (Auto / Light / Dark) and fixed
the recipe title being unreadable in dark mode; 0.2.3 makes every screen work with the phone held
sideways (recipes as a grid, photo beside the recipe, the editor's buttons in one top row); 0.2.4 adds
Settings → **Colour** (Green, Teal, Blue, Plum or Berry for buttons, tabs, highlights and the shared
PDF's step numbers); 0.2.5 adds a **YouTube link** to each recipe (editor → Details) and a
"Watch on YouTube" button on the recipe page that opens the video; 0.2.6 grows the built-in ingredient list
from 214 Indian items to about 2,000 from the world's cuisines (new tabs such as Pasta & noodles, Cheese,
Sauces, Baking and Drinks; long tabs show 80 at a time with "Show more"); everyday items also answer to
their Gujarati names typed in English letters (tametu, dungli, kothmir); 0.2.7 fixes the ingredient sheet,
where a long list of other names (Coriander leaves, Dried red chilli…) squeezed the name into a column one
letter wide: the other names now sit under the name; 0.2.8 adds **Method hints**: while typing a step, a
strip above the keyboard offers whole phrases (your own, then about 340 built-in ones like "until golden
brown" or "for 3 whistles") and this recipe's ingredients to tap instead of type; 0.2.9 makes adding an
ingredient search-only: no tabs or long list, just type a name (tomato, jeera, paneer) and tap the match; 0.2.10 adds **View PDF** on
the recipe page: the PDF that Share sends, shown page by page inside the app (pinch or double-tap to
zoom), with Share at the bottom; 0.2.11 adds **Favourites**: tap the heart on a recipe page, then find it
under Home's Favourites tab (favourite cards show a small heart); 0.2.12 adds a **Recycle bin**: Delete on a
recipe page now moves the recipe to Settings → Recycle bin, where it stays (no time limit) until you restore it
or delete it forever, and each of those steps asks first; 0.2.13 drops the "guess" and "perfect" marks:
amounts show plainly (the actual, with the planned amount in small grey under it), Home has just All and
Favourites, and the shared PDF has no "~"; 0.2.14 adds **labels**: on the editor's Details page tap Veg or
non-veg (picked from the ingredients until you tap), meals (Breakfast, Lunch, Dinner, Snack), courses (Starter …
Drink) and main ingredients (Paneer, Egg, Rice… or your own), then narrow Home with the row of chips under the
tabs (Veg / Non-veg ▾ · Meal ▾ · Course ▾ · Main ingredient ▾); cards and recipe pages show the veg / non-veg
mark. It also puts Back and the page title on one line (Settings, Recycle bin) and numbers the ingredients in
the shared PDF; 0.2.16 adds **AI import**: the + button's "Import from a photo or PDF" sends a photo or PDF of a recipe
(a cookbook page, handwriting, a screenshot) to Google's Gemini with your own free key (Settings → AI import
explains how to get one; the key stays on the phone and is not in backups), then opens the recipe in the editor to check
before cooking, and Settings → **App updates**: each time Settings opens it looks for a newer version on GitHub;
tap Update now and Android installs it over this one, keeping everything (0.2.15 was never released).

## Build and test (Git Bash, from this folder)
```sh
. ./env.sh                      # points JAVA_HOME / ANDROID_HOME at the JDK and SDK on this PC
./gradlew testDebugUnitTest     # unit, database, backup, ViewModel and full-app flow tests
./gradlew assembleDebug         # APK in app/build/outputs/apk/debug/
```
The full-app flow test (`AppFlowTest`) walks the whole journey (empty home → four-page editor →
recipe page → actual amount → list and grid) and writes a screenshot of each step to
`app/build/screenshots/`; the current set is in `docs/screenshots/`.

## Releasing a new version
From 0.2.16 on, Settings › App updates offers each new version (the owner taps Update now and confirms
Android's install screen); it reads this repository's latest GitHub Release. To release:
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, and turn `## [Unreleased]` in `CHANGELOG.md`
   into `## [X.Y.Z] - <date>` (the app shows that section under "What's new", so write it for the person using it).
2. `./gradlew testDebugUnitTest assembleRelease` **on this PC**: release APKs are signed with this PC's debug key,
   and a phone only accepts an update signed with the same key.
3. Commit `Cookbook X.Y.Z (versionCode N)`, tag `vX.Y.Z`, `git push --follow-tags`.
4. `powershell -ExecutionPolicy Bypass -File scripts/publish-release.ps1 -DryRun`, check what it prints, then run
   it again without `-DryRun`. It creates the Release and attaches `cookbook-X.Y.Z.apk`.

## Ingredient parts (v0.2.17)
A recipe's ingredients can be grouped into parts (Dough, Sauce, ...): Add part in the editor's Ingredients page,
tap a title to rename or remove it, drag a line past a title to move it. The recipe page and the shared PDF show
each part's title (the PDF numbers from 1 in each part); AI import turns ingredient headings into parts; backups
carry them (format 8; older backups still restore, without parts). The method stays one numbered list.
Design: [docs/design.md](docs/design.md). Spec: docs/superpowers/specs/2026-12-14-ingredient-parts-design.md.

## Optional ingredients (v0.2.18)
An ingredient can be ticked Optional in its sheet in the editor. It then says "optional" under its name in the
editor and on the recipe page, and "(optional)" after its name in the PDF; AI import ticks it when the file says so;
backups carry it (format 9; older backups still restore, with nothing optional). An optional non-veg ingredient
still makes the recipe non-veg. Spec: docs/superpowers/specs/2026-12-14-optional-ingredients-design.md.

## Built-in ingredients
`app/src/main/assets/seed/ingredients.json` is generated by `python tools/seed/build_seed.py` from the batch
files in `tools/seed/batches/` (one per cuisine or group; line format at the top of the script). To add
ingredients, add lines to a batch file (or a new `NN_name.txt`) and run the script: it stops on duplicate
keys, unknown tabs or states, or a name that is already another item's name or other name. Never rename or
re-key a shipped key, and don't delete one (hide it in a later change instead). The app only ever adds
missing items and brings built-in items' other names in line with the list; it never touches the user's
own items.

## Layout
- `domain/` — pure logic: amounts and units, search, seed planning, quantity parsing, what a shared PDF
  says (`RecipeSheet`) and where its pages break (`Paginator`)
- `data/` — Room database, repositories, backup/restore, photo storage, the PDF (`RecipePdfWriter`) and
  sharing it (`RecipeSharer`)
- `ui/` — Compose screens: home (list/grid), recipe page, four-page editor (`ui/editor/`: one file per
  page plus the ingredient sheet), settings & backup; shared pieces in `ui/components/`
- `tools/assets/` — scripts that build the bundled fonts and the Phosphor icon drawables
- `tools/recipe-pack/` — 8 sample Indian recipes with photos, merged into a phone backup by `add_recipes.py`
  (also gives photos to the 6 samples added before); `add_labels.py` gives the 15 phone recipes their labels; photo credits in [docs/photo-credits.md](docs/photo-credits.md)
