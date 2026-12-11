# App updates ("Update now") — design

Status: written 2026-12-11; approved by the owner 2026-12-11 ("yes"), including publishing each release's APK on the
public CookBook GitHub page.

## Intent
Owner asked: "add the update now functionality, replicate from connect us app". Connect Us (C:/@projects/connect-us)
has Settings › App updates: it finds a newer version published on GitHub, shows what's new, downloads the APK and opens
Android's installer. Why (inferred, not stated): get new Cookbook versions onto the phone without copying APKs from the
PC (Downloads / adb) every time.

## Goals
- Settings shows whether a newer Cookbook is out, with what's new, and installs it with one tap. Recipes, photos,
  ingredients and settings stay as they are (Android replaces only the app).
- **Owner's decision (picked "B")**: the app looks for a new version automatically **each time Settings opens**, like
  Connect Us. Tapping also checks again.
- The download carries on if the owner leaves Settings; Android's install screen opens as soon as it is in.
- Each released version is published on GitHub (umang988/CookBook, public) as a Release with the APK and its notes.

## Non-goals
- No checks anywhere but Settings: none at app start, none in the background, no notifications.
- No automatic download: downloading starts only on tap.
- No Play Store in-app updates (the app isn't on the Play Store).
- No old versions published; the first version with this feature (0.2.16) is installed the old way.

## Anti-goals
- Sending anything about the owner or their recipes. The app only asks GitHub for the latest release and downloads
  the APK.
- Losing data: no update path may clear app data. (An update signed with a different key is refused by Android.
  The update never uninstalls anything to get around that.)
- A half-downloaded APK handed to the installer.

## Constraints
- Kotlin + Compose, hand-wired `AppContainer`, FileProvider `${applicationId}.fileprovider` with `res/xml/file_paths.xml`
  (cache `camera/`, `share/`), minSdk 26.
- No INTERNET permission on main today. The AI import (0.2.15 / versionCode 17, branch `feature/import-recipe`, APK
  built, waiting on the owner's phone check) adds it. Its spec's anti-goal "internet only for an import the owner
  started" changes with this decision: update checks on opening Settings are now allowed too.
- Releases are signed with this PC's debug key. Updates only install over a build signed with the same key, so release
  APKs must keep being built on this PC (until a real key is made, which would need one manual reinstall).
- Git convention: one commit per release "Cookbook X.Y.Z (versionCode N)" + tag vX.Y.Z, `git push --follow-tags`.

## Approaches
1. **Copy Connect Us's GitHub-Releases updater (picked: the owner asked for it).** It's two small files
   (`update/AppUpdates.kt`: release JSON parsing, version compare, download, install intent; `update/AppUpdater.kt`:
   state machine) plus `scripts/publish-release.ps1`. It's been used in Connect Us since 1.1.0.
2. A hand-kept version file on GitHub, read by the app. Dropped: more upkeep and no gain over Releases.
3. Android's DownloadManager for the download. Dropped: less control over checking and cleanup. Connect Us's direct
   download already handles progress, cut-off files and retries.

## Design
**Code (ported from Connect Us, package `com.homecookbook.app.update`):**
- `Release(version, apkUrl, apkSize, notes)`; `parseRelease` (tag `v0.2.16` → `0.2.16`, first `.apk` asset, https
  only); `isNewer` (numeric parts); `readableNotes` (CHANGELOG Markdown → plain text); `GitHubReleases`
  (`https://api.github.com/repos/umang988/CookBook/releases/latest`, 404 = nothing published, download into
  `cacheDir/updates/cookbook-<v>.apk` via a `.part` file, size checked, cleared when up to date); `installIntent` via
  the existing FileProvider. Dropped from the copy: `isMajorUpgrade` (pairing-specific).
- `AppUpdater` with states Checking / UpToDate / Available / Downloading(progress) / Downloaded / Failed(+release
  for retry), `refresh()` on Settings open (skipped while downloaded), `onTap()` does the next step. One per process in
  `AppContainer`; `MainActivity` hands a finished APK to Android's installer from any screen.
- Manifest: `INTERNET` (shared with import), `REQUEST_INSTALL_PACKAGES`. `file_paths.xml`: `cache-path updates/`.
  Android asks once to "allow installs from Cookbook".

**Settings (Cookbook's own section style, not Connect Us's icon rows):** a new section **App updates** just above
About. One status line and one button that does the next thing:

```
APP UPDATES
Update available: 0.2.17 (6.1 MB)
You have 0.2.16. Recipes, photos and settings stay as they are.
[ Update now ]
What's new                                    ▾
  • Added …
Updates come from the app's GitHub page. Nothing about you or your recipes is sent.
```

| State | Line | Button |
|---|---|---|
| Checking | Looking for a new version… (spinner) | — |
| Up to date | You have the latest version, 0.2.16. | Check again |
| Available | Update available: 0.2.17 (6.1 MB) + What's new | **Update now** |
| Downloading | Downloading 0.2.17 · 45% of 6.1 MB (progress bar) | — |
| Downloaded | Ready to install 0.2.17. Tap Update on the screen Android shows. | Install |
| Failed check | Couldn't reach GitHub. Check the internet, then try again. | Try again |
| Failed download | The download didn't finish. Check the internet, then try again. | Try again |

About text changes from "Everything stays on this phone: no account, no server." to say that recipes stay on the
phone, no account, and the app goes online only to look for and fetch updates (and for AI import).

**Releasing:** `scripts/publish-release.ps1` adapted for umang988/CookBook / com.homecookbook.app, asset
`cookbook-X.Y.Z.apk`, notes = the version's section of a new `CHANGELOG.md` (written for the person using the app).
Release steps from now on: bump → build → commit + tag → `git push --follow-tags` → run the script.

## Order and version
Built on its own branch from main. Released as **0.2.16 / versionCode 18** after the import's 0.2.15 is merged, so
both reach the phone together. If the owner wants updates first, the numbers swap.

## Checks
- Unit tests ported from Connect Us `AppUpdatesTest` (parse, compare, notes) + `AppUpdater` state tests with a fake
  `Releases` + a Settings screen test per state (screenshots in light/dark).
- On the phone, the full path needs a newer published version: install a copy of 0.2.16 labelled `0.2.15.9` (same
  versionCode 18) by adb, open Settings → it offers 0.2.16 from GitHub → Update now → Android installs it → the phone
  ends on the real 0.2.16 with all recipes. The owner must OK publishing and the phone run.

## Left to the builder
Exact wording beyond the table, spinner/progress styling, test names, merge conflicts with the import branch
(manifest, AppContainer, SettingsScreen, README, design.md).
