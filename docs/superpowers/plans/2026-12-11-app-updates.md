# App updates ("Update now") Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Settings › App updates finds a newer Cookbook on GitHub each time Settings opens, shows what's new, and on
"Update now" downloads the APK and opens Android's installer.

**Architecture:** A port of Connect Us's updater (`C:/@projects/connect-us/app/src/main/java/com/connectus/app/update/`
`AppUpdates.kt` + `AppUpdater.kt`, tests in `app/src/test/java/com/connectus/app/update/AppUpdatesTest.kt`; read them
first). One process-wide `AppUpdater` in `AppContainer` holds the state; Settings shows it and taps it; `MainActivity`
hands a finished APK to the installer from any screen. A PowerShell script publishes each release on GitHub.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), coroutines/StateFlow, `HttpURLConnection`,
kotlinx.serialization JSON, FileProvider, JUnit + Robolectric, PowerShell.

**Spec:** `docs/superpowers/specs/2026-12-11-app-updates-design.md`

## Global Constraints

- Repo/URL: `https://api.github.com/repos/umang988/CookBook/releases/latest` (public; 404 = nothing published).
- Package `com.homecookbook.app`; FileProvider authority `${applicationId}.fileprovider` (already in the manifest).
- Downloaded APK: `cacheDir/updates/cookbook-<version>.apk`, via `cookbook-<version>.apk.part`.
- Release asset name `cookbook-X.Y.Z.apk`; tag `vX.Y.Z`; notes = the version's `## [X.Y.Z]` section of `CHANGELOG.md`.
- Checks happen only when Settings opens or on tap: none at app start, none in the background, no notifications.
  Downloads only start on tap.
- Nothing about the owner or their recipes is sent; the only requests are the latest-release JSON and the APK.
- Owner's standing UI rules: Back + title on one line (`BackTitleRow`, already on Settings); no "guess/perfect"
  wording; every screen readable in dark mode.
- Work on branch `feature/app-updates` in worktree `C:/@projects/cookbook/.worktrees/app-updates`, created from
  `main`. Task commits stay on that branch; the release reaches `main` as ONE commit
  `Cookbook 0.2.16 (versionCode 18)` + tag `v0.2.16` (owner's git convention). `dist/` and `.superpowers/` stay out of git.
- Gradle from Git Bash: `. ./env.sh && ./gradlew …` (JDK 21, Android SDK are off PATH; env.sh sets them).
- Another session owns `feature/import-recipe` (0.2.15 / versionCode 17, adds INTERNET). Don't edit that worktree.

## Review Focus

1. Opening Settings again while a download runs must not restart, cancel or reset it (Task 1 test).
2. Owner says no to "allow installs from Cookbook", or backs out of the installer: Settings shows "Install" and
   tapping it reopens the installer without downloading again (Task 1 test + Task 3 test).
3. Phone offline when Settings opens: a plain message and "Try again", no crash, rest of Settings usable (Task 1 +
   Task 3 tests).
4. A latest release with no `.apk`, a non-https URL or a tag without digits reads as "up to date", never a crash
   (Task 1 test).
5. The section is readable in dark mode (Task 3 dark screenshot, checked by eye).

---

### Task 1: Updater core (find, compare, download)

**Files:**
- Create: `app/src/main/java/com/homecookbook/app/update/AppUpdates.kt`
- Create: `app/src/main/java/com/homecookbook/app/update/AppUpdater.kt`
- Test: `app/src/test/java/com/homecookbook/app/update/AppUpdatesTest.kt`

**Interfaces:**
- Produces (AppUpdates.kt):
  - `data class Release(val version: String, val apkUrl: String, val apkSize: Long, val notes: String = "")`
  - `const val LATEST_RELEASE_URL = "https://api.github.com/repos/umang988/CookBook/releases/latest"`
  - `fun parseRelease(json: String): Release?`
  - `fun isNewer(candidate: String, current: String): Boolean`
  - `fun readableNotes(markdown: String): String`
  - `fun megabytes(bytes: Long): String?` — `null` for `bytes <= 0`, else `"%.1f MB"` of `bytes / 1_000_000.0`, `Locale.US`
  - `interface Releases { suspend fun latest(): Release?; suspend fun download(release: Release, onProgress: (Float) -> Unit): File; suspend fun clear() {} }`
  - `class GitHubReleases(cacheDir: File, userAgent: String, latestUrl: String = LATEST_RELEASE_URL, work: CoroutineDispatcher = Dispatchers.IO) : Releases`
- Produces (AppUpdater.kt):
  - `sealed interface UpdateState` with `Checking`, `UpToDate` (data objects), `Available(release)`,
    `Downloading(release, progress: Float?)`, `Downloaded(release, apk: File)`, `Failed(message: String, release: Release? = null)`
  - `class AppUpdater(releases: Releases, currentVersion: String, scope: CoroutineScope)` with
    `val state: StateFlow<UpdateState>`, `val install: StateFlow<File?>`, `fun refresh()`, `fun onTap()`, `fun installerOpened()`
  - Message copy (exact): check failed `"Couldn't reach GitHub. Check the internet, then try again."`;
    download failed `"The download didn't finish. Check the internet, then try again."`

Port Connect Us's two files with these changes only: package `com.homecookbook.app.update`; parse JSON with
kotlinx.serialization (`Json.parseToJsonElement`, already a dependency) instead of `org.json`; the file name
`cookbook-<v>.apk`; the two messages above; drop `isMajorUpgrade`; add `megabytes`; KDoc that says Settings (not
"Settings › About") and "recipes" (not "chats").

- [ ] **Step 1: Write the failing tests** — port Connect Us `AppUpdatesTest.kt` (fixtures `releaseJson`, `FakeReleases`,
  `updater(...)` with `Dispatchers.Unconfined`, the local `serve(...)` server) with Cookbook names, and drop
  `majorUpgradeNeedsBothPhones`. Expected values that change: tag `"v0.2.16"`, asset `"cookbook-0.2.16.apk"`, the APK path
  `File(cache, "updates/cookbook-0.2.16.apk")`, the new messages (`failed.message == "Couldn't reach GitHub. Check the internet, then try again."`).
  Keep: `readsTheApkOfTheLatestRelease`, `releaseWithoutNotesOrApk` (also: asset URL `http://…` → `null`; tag `"latest"` → `null`),
  `comparesVersionsAsNumbers` (add `isNewer("0.2.16", "0.2.15.9") == true`, `isNewer("0.2.16", "0.2.16") == false`,
  `isNewer("0.2.10", "0.2.9") == true`), `notesReadAsPlainText`, `offersANewerVersionAndHandsItToTheInstaller`,
  `sameOrOlderVersionIsUpToDate`, `offlineCheckAndDownloadCanBeTriedAgain`, `downloadsTheApkIntoTheCache`,
  `nothingPublishedAndBrokenDownloads`. Connect Us's `v110` becomes
  `private val v0216 = Release("0.2.16", "https://example.invalid/cookbook-0.2.16.apk", 6_100_000)`, current version
  `"0.2.14"`. Add:

```kotlin
@Test fun sizesReadAsMegabytes() {
    assertEquals("6.1 MB", megabytes(6_100_000))
    assertNull(megabytes(0))
}

@Test fun openingSettingsDuringADownloadLeavesItRunning() {
    val gate = CompletableDeferred<Unit>()
    val releases = object : Releases {
        var downloads = 0
        override suspend fun latest() = v0216
        override suspend fun download(release: Release, onProgress: (Float) -> Unit): File {
            downloads++; onProgress(0.4f); gate.await(); return File("cookbook-0.2.16.apk")
        }
    }
    val updates = AppUpdater(releases, "0.2.14", CoroutineScope(Dispatchers.Unconfined)).apply { refresh() }
    updates.onTap()
    assertEquals(UpdateState.Downloading(v0216, 0.4f), updates.state.value)
    updates.refresh()
    updates.onTap()
    assertEquals(UpdateState.Downloading(v0216, 0.4f), updates.state.value)
    gate.complete(Unit)
    assertEquals(1, releases.downloads)
    assertTrue(updates.state.value is UpdateState.Downloaded)
}
```

- [ ] **Step 2: Run, expect compile failure** — `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "com.homecookbook.app.update.*"` → FAIL (unresolved `AppUpdater`, `Release`, …).
- [ ] **Step 3: Implement** `AppUpdates.kt` and `AppUpdater.kt` per the Interfaces block.
- [ ] **Step 4: Run the same command** → all `update.*` tests PASS.
- [ ] **Step 5: Commit** — `git add app/src/main/java/com/homecookbook/app/update app/src/test/java/com/homecookbook/app/update && git commit -m "Updates: find, compare and download new versions from GitHub"`

### Task 2: Wiring (permissions, AppContainer, install hand-off)

**Files:**
- Modify: `app/src/main/AndroidManifest.xml` — add `android.permission.INTERNET` and
  `android.permission.REQUEST_INSTALL_PACKAGES`, each with a one-line comment saying what uses it.
- Modify: `app/src/main/res/xml/file_paths.xml` — add `<cache-path name="updates" path="updates/" />` with a comment.
- Modify: `app/src/main/java/com/homecookbook/app/AppContainer.kt` — add `val updates: AppUpdater`
  (lazy; `GitHubReleases(appContext.cacheDir, userAgent = "Cookbook/${BuildConfig.VERSION_NAME}")`,
  `BuildConfig.VERSION_NAME`, `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`).
- Create: `app/src/main/java/com/homecookbook/app/update/InstallUpdate.kt`
- Modify: `app/src/main/java/com/homecookbook/app/MainActivity.kt` — inside `CookbookTheme { … }` call
  `InstallDownloadedUpdate(container.updates) { apk -> startActivity(installIntent(this, apk)) }`, catching
  `ActivityNotFoundException` → `Toast` `"No app on this phone can install updates"`.
- Test: `app/src/test/java/com/homecookbook/app/update/UpdateWiringTest.kt` (Robolectric)

**Interfaces:**
- Consumes: Task 1's `AppUpdater`, `GitHubReleases`.
- Produces:
  - `fun installIntent(context: Context, apk: File): Intent` — `ACTION_VIEW`, uri from
    `FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)`, type
    `"application/vnd.android.package-archive"`, flags `FLAG_GRANT_READ_URI_PERMISSION or FLAG_ACTIVITY_NEW_TASK`.
  - `@Composable fun InstallDownloadedUpdate(updates: AppUpdater, open: (File) -> Unit)` — collects `updates.install`
    with lifecycle (so it waits while the app is in the background); for a non-null file calls `open(file)` once, then
    `updates.installerOpened()`.
  - `AppContainer.updates: AppUpdater` (Task 3 uses it).

FileProvider fails on a Windows JVM, so `installIntent` is checked on the phone (Task 5), not in unit tests.

- [ ] **Step 1: Write the failing tests** in `UpdateWiringTest`:
  - `the app may use the internet and ask to install updates` — `packageManager.getPackageInfo(packageName, GET_PERMISSIONS).requestedPermissions` contains both permissions.
  - `downloaded updates can be shared with the installer` — parse `R.xml.file_paths` with `resources.getXml(...)`: a `cache-path` with `name="updates"`, `path="updates/"`.
  - `a finished download opens the installer once` — `createComposeRule()`, an `AppUpdater` over a fake `Releases` whose `latest()` is `Release("9.9.9", "https://example.invalid/a.apk", 1)` and `download` returns `File("cookbook-9.9.9.apk")`, scope `Dispatchers.Unconfined`; `setContent { InstallDownloadedUpdate(updates) { opened += it } }`; `refresh(); onTap()`; `waitForIdle()` → `opened == listOf(File("cookbook-9.9.9.apk"))` and `updates.install.value == null`; recomposing does not open it again.
- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "com.homecookbook.app.update.UpdateWiringTest"` → FAIL.
- [ ] **Step 3: Implement** the manifest, file_paths, `AppContainer.updates`, `InstallUpdate.kt`, `MainActivity` call.
- [ ] **Step 4: Run** the same command → PASS; then the full suite `./gradlew :app:testDebugUnitTest` → all pass.
- [ ] **Step 5: Commit** — `git add -A app/src && git commit -m "Updates: permissions, one updater per app, installer hand-off"`

### Task 3: Settings › App updates section

**Files:**
- Create: `app/src/main/java/com/homecookbook/app/ui/settings/UpdateSection.kt`
- Modify: `app/src/main/java/com/homecookbook/app/ui/settings/SettingsScreen.kt` — new params on `SettingsScreen`:
  `update: UpdateState? = null, onUpdateTap: () -> Unit = {}`; when `update != null` show
  `Section("App updates") { UpdateSection(update, BuildConfig.VERSION_NAME, onUpdateTap) }` just above About.
  `SettingsRoute`: `val updates = appContainer().updates`, `LaunchedEffect(Unit) { updates.refresh() }`,
  collect `updates.state` with lifecycle, pass it and `updates::onTap`. About text becomes
  `"Cookbook ${BuildConfig.VERSION_NAME}. Your recipes stay on this phone: no account, no server. The app goes online only to look for and fetch updates."`
- Test: `app/src/test/java/com/homecookbook/app/ui/UpdateSectionTest.kt` (Robolectric, `w400dp-h860dp-xhdpi`)

**Interfaces:**
- Consumes: Task 1 `UpdateState`, `Release`, `readableNotes`, `megabytes`; Task 2 `AppContainer.updates`.
- Produces: `@Composable fun UpdateSection(state: UpdateState, current: String, onTap: () -> Unit)`.

Copy per state (exact; `$v` = release version, `$size` = `megabytes(apkSize)`, " ($size)" / " of $size" left out when null):

| State | Text | Button (calls `onTap`) |
|---|---|---|
| Checking | `Looking for a new version…` + small spinner | none |
| UpToDate | `You have the latest version, $current.` | `Check again` |
| Available | `Update available: $v ($size)` then `You have $current. Recipes, photos and settings stay as they are.` | `Update now` (filled) |
| Downloading | `Downloading $v · 45% of $size` (`· starting` while progress is null) + `LinearProgressIndicator` | none |
| Downloaded | `Ready to install $v. Tap Update on the screen Android shows.` | `Install` |
| Failed | `state.message` in the error colour | `Try again` |

Whenever the state carries a release with non-blank notes: a `What's new` row with a down/up arrow that shows
`readableNotes(notes)` (max 12 lines, ellipsis) when tapped; closed by default. Last line, small muted text:
`Updates come from the app's GitHub page. Nothing about you or your recipes is sent.` Style it like the other sections
(`Body` text, `OutlinedButton` 48 dp high as in Back up / Restore; `Update now` uses `Button`).

- [ ] **Step 1: Write the failing tests** (helper renders `SettingsScreen(state = SettingsUiState(), update = …, onUpdateTap = { taps++ }, …)` in `CookbookTheme`; use `performScrollTo()` before asserting):
  - `each state shows its line and button` — for every row of the table, the text and the button label exist; Checking and Downloading have no button with any of the four labels.
  - `the button does the next step` — Available: click `Update now` → `taps == 1`; Downloaded: click `Install` → `taps == 1`; Failed: click `Try again` → `taps == 1`.
  - `what's new opens on tap` — Available with notes `"### Added\n- Update from Settings"`: `• Update from Settings` not displayed; click `What's new` → displayed.
  - `no update state hides the section` — `update = null` → no node with text `App updates` (keeps the older Settings tests' setup valid).
  - `about says when the app goes online` — text containing `The app goes online only to look for and fetch updates.` exists.
  - `screenshots` — Available with notes opened, light and dark: save `build/screenshots/updates-available-light.png` and `updates-available-dark.png` the way `TitleRowTest.shot` does; also `updates-failed-dark.png`.
- [ ] **Step 2: Run** `. ./env.sh && ./gradlew :app:testDebugUnitTest --tests "com.homecookbook.app.ui.UpdateSectionTest"` → FAIL.
- [ ] **Step 3: Implement** `UpdateSection.kt` and the `SettingsScreen`/`SettingsRoute` changes.
- [ ] **Step 4: Run** the same command → PASS. Open the three PNGs and check by eye: readable in dark, nothing clipped, button not off-screen. Then the full suite → all pass.
- [ ] **Step 5: Commit** — `git add -A app/src && git commit -m "Settings: App updates section"`

### Task 4: Release tooling and docs

**Files:**
- Create: `scripts/publish-release.ps1` — port of `C:/@projects/connect-us/scripts/publish-release.ps1` with `$repo = 'umang988/CookBook'`, `$appId = 'com.homecookbook.app'`, release name `"Cookbook $version"`, asset `"cookbook-$version.apk"`, User-Agent `'cookbook-release'`. Add `[switch]$DryRun`: runs every check and prints version, build, APK path and size, tag-on-GitHub yes/no (a warning instead of a throw), and the notes; makes no API call and reads no credential.
- Create: `CHANGELOG.md` — Keep-a-Changelog style, written for the person using the app: `## [0.2.16] - <release date>` with `### Added` "Settings › App updates: …" (what it does, that recipes stay, that Android asks once to allow installs from Cookbook, that the app goes to GitHub only to look for and fetch a new version). Leave the date as `Unreleased` (`## [Unreleased]`) until Task 5.
- Modify: `README.md` and `docs/design.md` — a short "App updates (v0.2.16)" part: how it works, the release steps
  (bump → build → commit + tag → `git push --follow-tags` → `powershell -ExecutionPolicy Bypass -File scripts/publish-release.ps1`), and that releases must be built on this PC (debug signing key).

- [ ] **Step 1: Write the files.**
- [ ] **Step 2: Verify the script without publishing** — `. ./env.sh && ./gradlew :app:assembleRelease`, then
  `powershell -ExecutionPolicy Bypass -File scripts/publish-release.ps1 -DryRun` → stops with
  "CHANGELOG.md has no '## [0.2.14]' section" (not bumped yet: correct). Then `… -DryRun -Notes "test"` → prints
  version 0.2.14, build 16, the APK path and size, tag v0.2.14 on GitHub: yes, notes "test". Nothing is published.
- [ ] **Step 3: Commit** — `git add scripts CHANGELOG.md README.md docs/design.md && git commit -m "Release script, CHANGELOG, docs for app updates"`

### Task 5: Release 0.2.16 and check on the phone

Gates (stop and ask the owner if one isn't met):
- **G1:** the import's 0.2.15 is on `main` (its ledger `.worktrees/import-recipe/.superpowers/sdd/2026-12-09-import-recipe/progress.md` says released). If not, ask the owner whether to wait or to ship updates first (then this becomes 0.2.15/17 and the import moves up).
- **G2:** owner's OK before installing on the phone; check `dumpsys telephony.registry` mCallState ≠ 2 first.

- [ ] **Step 1: Merge `main` into `feature/app-updates`.** Expected conflicts: `AndroidManifest.xml` (INTERNET twice → keep one, comment names both uses), `AppContainer.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`, `README.md`, `docs/design.md`, `app/build.gradle.kts`. About text after merge: `"… The app goes online only to look for and fetch updates, and for AI import."` (update the Task 3 test). Update the import spec's anti-goal line to note the owner's 2026-12-11 decision allowing the Settings update check.
- [ ] **Step 2: Bump** `versionCode = 18`, `versionName = "0.2.16"`; CHANGELOG `## [0.2.16] - <today>`; add `## [0.2.15]` (AI import, from the import spec, owner-facing).
- [ ] **Step 3: Full suite** `./gradlew :app:testDebugUnitTest` → all pass (note the count). `./gradlew :app:assembleRelease` → OK.
- [ ] **Step 4: Ship files** — copy `app/build/outputs/apk/release/app-release.apk` to `dist/cookbook-0.2.16.apk` and `C:\Users\Umang\Downloads\cookbook-0.2.16.apk`; md5 of all three match.
- [ ] **Step 5: To main** — squash-merge to `main` as one commit `Cookbook 0.2.16 (versionCode 18)` (with the Co-Authored-By line), tag `v0.2.16`, `git push --follow-tags`.
- [ ] **Step 6: Publish** — `scripts/publish-release.ps1 -DryRun`, read the output, then without `-DryRun`. Expected: "Published https://github.com/umang988/CookBook/releases/tag/v0.2.16" and the APK size equals the local file's. Then `curl -s https://api.github.com/repos/umang988/CookBook/releases/latest` shows tag `v0.2.16` with asset `cookbook-0.2.16.apk`.
- [ ] **Step 7: Phone check (G2)** — build a copy from the same commit with `versionName = "0.2.15.9"`, `versionCode = 18` (don't commit it), `adb install -r` it. On the phone: Settings → "Update available: 0.2.16 (… MB)" → What's new shows the 0.2.16 notes → Update now → progress → Android asks to allow installs from Cookbook (owner allows) → Update → app reopens. Expected: `dumpsys package com.homecookbook.app` shows versionName 0.2.16; Home shows the same recipe count as before; Settings says "You have the latest version, 0.2.16." Leave the app on Home, no text field focused.
- [ ] **Step 8: Record** — ledger `.superpowers/sdd/2026-12-11-app-updates/progress.md` and the memory note: versions, md5, phone result.
