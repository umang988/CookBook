package com.homecookbook.app.update

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Finding a newer Cookbook on GitHub, downloading it, and what Settings shows on the way. */
class AppUpdatesTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Trimmed from a real api.github.com/repos/…/releases/latest answer. */
    private fun releaseJson(
        tag: String = "v0.2.16",
        assetName: String = "cookbook-0.2.16.apk",
        body: String? = "\"### Added\\r\\n- Update from Settings\\r\\n\\r\\n### Fixed\\r\\n- PDF numbers\"",
        host: String = "https://github.com",
    ) = """
        {
          "tag_name": "$tag",
          "name": "Cookbook 0.2.16",
          "draft": false,
          "prerelease": false,
          "body": $body,
          "assets": [
            {"name": "checksums.txt", "size": 80, "browser_download_url": "$host/umang988/CookBook/releases/download/$tag/checksums.txt"},
            {"name": "$assetName", "size": 9682696, "content_type": "application/vnd.android.package-archive",
             "browser_download_url": "$host/umang988/CookBook/releases/download/$tag/$assetName"}
          ]
        }
    """.trimIndent()

    @Test fun readsTheApkOfTheLatestRelease() {
        val release = parseRelease(releaseJson())!!
        assertEquals("0.2.16", release.version)
        assertEquals("https://github.com/umang988/CookBook/releases/download/v0.2.16/cookbook-0.2.16.apk", release.apkUrl)
        assertEquals(9682696L, release.apkSize)
        assertEquals("### Added\n- Update from Settings\n\n### Fixed\n- PDF numbers", release.notes)
    }

    @Test fun releaseWithoutNotesOrApk() {
        assertEquals("", parseRelease(releaseJson(body = "null"))!!.notes)
        assertEquals("", parseRelease(releaseJson().replace(Regex(""""body": [^\n]*\n"""), ""))!!.notes)
        assertNull("no APK attached", parseRelease(releaseJson(assetName = "source.zip")))
        assertNull("not a version tag", parseRelease(releaseJson(tag = "latest")))
        assertNull("only https downloads", parseRelease(releaseJson(host = "http://github.com")))
        assertNull("no assets at all", parseRelease("""{"tag_name": "v0.2.16"}"""))
    }

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(isNewer("0.2.16", "0.2.15.9"))
        assertTrue(isNewer("0.2.10", "0.2.9"))
        assertTrue(isNewer("0.3.0", "0.2.16"))
        assertTrue(isNewer("1.0.0", "0.12.4"))
        assertFalse(isNewer("0.2.16", "0.2.16"))
        assertFalse(isNewer("0.2", "0.2.0"))
        assertFalse(isNewer("0.2.14", "0.2.16"))
        assertFalse(isNewer("v0.2.16", "0.2.16"))
    }

    @Test fun notesReadAsPlainText() {
        val changelog = """
            ### Added
            - Settings › App updates: **Update now** installs the new version.
            - See [the page](https://example.com) and `Settings`.



            ### Fixed
            * PDF numbers
        """.trimIndent()
        assertEquals(
            "Added\n• Settings › App updates: Update now installs the new version.\n" +
                "• See the page and Settings.\n\nFixed\n• PDF numbers",
            readableNotes(changelog),
        )
    }

    @Test fun wrappedLinesJoinTheLineAbove() {
        val changelog = """
            ### Added
            - Settings › App updates: when there is a newer version, tap
              Update now: it downloads.
            - The first time, Android asks.

            A paragraph that is
            wrapped too.
            ### Fixed
            - PDF numbers
        """.trimIndent()
        assertEquals(
            "Added\n• Settings › App updates: when there is a newer version, tap Update now: it downloads.\n" +
                "• The first time, Android asks.\n\nA paragraph that is wrapped too.\nFixed\n• PDF numbers",
            readableNotes(changelog),
        )
    }

    @Test fun sizesReadAsMegabytes() {
        assertEquals("6.1 MB", megabytes(6_100_000))
        assertEquals("9.7 MB", megabytes(9_682_696))
        assertNull(megabytes(0))
    }

    private val v0216 = Release("0.2.16", "https://example.invalid/cookbook-0.2.16.apk", 6_100_000)

    /** Downloads are real (small) files in [tmp], so "the APK is still there" means something. */
    private inner class FakeReleases(var latest: Release?, var fail: Boolean = false) : Releases {
        var downloads = 0
        var cleared = false
        override suspend fun latest(): Release? = if (fail) throw IOException("offline") else latest
        override suspend fun download(release: Release, onProgress: (Float) -> Unit): File {
            downloads++
            if (fail) throw IOException("offline")
            onProgress(0.5f)
            return File(tmp.root, "cookbook-${release.version}.apk").apply { writeText("apk") }
        }
        override suspend fun clear() {
            cleared = true
        }
    }

    /** Work runs straight away on the calling thread, so each step is finished when the call returns. */
    private fun updater(releases: Releases, current: String = "0.2.14") =
        AppUpdater(releases, current, CoroutineScope(Dispatchers.Unconfined)).apply { refresh() }

    @Test fun offersANewerVersionAndHandsItToTheInstaller() {
        val releases = FakeReleases(v0216)
        val updates = updater(releases)
        assertEquals(UpdateState.Available(v0216), updates.state.value)
        assertNull("nothing to install before the tap", updates.install.value)

        updates.onTap()
        val apk = File(tmp.root, "cookbook-0.2.16.apk")
        assertEquals(UpdateState.Downloaded(v0216, apk), updates.state.value)
        assertEquals(apk, updates.install.value)
        updates.installerOpened()
        assertNull(updates.install.value)

        // The installer was closed, or installs from Cookbook weren't allowed: tapping again reopens it without downloading again.
        updates.onTap()
        assertEquals(apk, updates.install.value)
        // Opening Settings again keeps the downloaded update instead of looking again.
        updates.refresh()
        assertEquals(UpdateState.Downloaded(v0216, apk), updates.state.value)
        assertEquals(1, releases.downloads)
    }

    @Test fun sameOrOlderVersionIsUpToDate() {
        val releases = FakeReleases(Release("0.2.14", v0216.apkUrl, 0))
        val updates = updater(releases)
        assertEquals(UpdateState.UpToDate, updates.state.value)
        assertTrue("the APK of an update already installed is deleted", releases.cleared)

        assertEquals(UpdateState.UpToDate, updater(FakeReleases(latest = null)).state.value)

        // A version published while the app was open shows up the next time Settings opens.
        releases.latest = v0216
        updates.refresh()
        assertEquals(UpdateState.Available(v0216), updates.state.value)
    }

    @Test fun offlineCheckAndDownloadCanBeTriedAgain() {
        val releases = FakeReleases(v0216, fail = true)
        val updates = updater(releases)
        val failed = updates.state.value as UpdateState.Failed
        assertNull(failed.release)
        assertEquals("Couldn't reach GitHub. Check the internet, then try again.", failed.message)

        releases.fail = false
        updates.onTap()
        assertEquals(UpdateState.Available(v0216), updates.state.value)

        releases.fail = true
        updates.onTap()
        val broken = updates.state.value as UpdateState.Failed
        assertEquals("a failed download keeps the release, so the next tap downloads", v0216, broken.release)
        assertEquals("The download didn't finish. Check the internet, then try again.", broken.message)
        releases.fail = false
        updates.onTap()
        assertTrue(updates.state.value is UpdateState.Downloaded)
    }

    @Test fun openingSettingsDuringADownloadLeavesItRunning() {
        val gate = CompletableDeferred<Unit>()
        val releases = object : Releases {
            var downloads = 0
            override suspend fun latest() = v0216
            override suspend fun download(release: Release, onProgress: (Float) -> Unit): File {
                downloads++
                onProgress(0.4f)
                gate.await()
                return File(tmp.root, "cookbook-0.2.16.apk").apply { writeText("apk") }
            }
        }
        val updates = updater(releases)
        updates.onTap()
        assertEquals(UpdateState.Downloading(v0216, 0.4f), updates.state.value)
        updates.refresh()
        updates.onTap()
        assertEquals(UpdateState.Downloading(v0216, 0.4f), updates.state.value)
        gate.complete(Unit)
        assertEquals(1, releases.downloads)
        assertTrue(updates.state.value is UpdateState.Downloaded)
    }

    @Test fun aMissingDownloadIsFetchedAgain() {
        val releases = FakeReleases(v0216)
        val updates = updater(releases)
        updates.onTap()
        val apk = (updates.state.value as UpdateState.Downloaded).apk
        updates.installerOpened()

        // Android cleared the app's cache before the owner installed it.
        apk.delete()
        updates.onTap()
        assertNull("no installer for a file that's gone", updates.install.value)
        assertEquals(UpdateState.Available(v0216), updates.state.value)

        updates.onTap()
        assertEquals(2, releases.downloads)
        updates.installerOpened()
        apk.delete()
        // Opening Settings looks again too.
        updates.refresh()
        assertEquals(UpdateState.Available(v0216), updates.state.value)
    }

    @Test fun aBusyGitHubSaysSo() {
        val updates = updater(object : Releases {
            override suspend fun latest(): Release? = throw GitHubBusyException()
            override suspend fun download(release: Release, onProgress: (Float) -> Unit): File = throw IOException()
        })
        assertEquals(UpdateState.Failed("GitHub is busy right now. Try again later."), updates.state.value)
    }

    private var server: ServerSocket? = null

    @After fun stopServer() {
        server?.close()
    }

    /** A local stand-in for GitHub: [routes] maps a path to its status and body. Returns the base URL. */
    private fun serve(vararg routes: Pair<String, Pair<Int, ByteArray>>): String {
        val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        server = socket
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                client.use {
                    val request = client.getInputStream().bufferedReader()
                    val path = request.readLine().orEmpty().split(' ').getOrElse(1) { "/" }
                    // Read the headers too: closing with them unread can reset the connection before the answer arrives.
                    while (!request.readLine().isNullOrEmpty()) Unit
                    val (code, body) = routes.toMap()[path] ?: (404 to ByteArray(0))
                    val out = client.getOutputStream()
                    out.write("HTTP/1.1 $code X\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(body)
                    out.flush()
                }
            }
        }
        return "http://127.0.0.1:${socket.localPort}"
    }

    @Test fun downloadsTheApkIntoTheCache() = runBlocking {
        val apkBytes = ByteArray(200_000) { (it % 251).toByte() }
        val base = serve(
            "/latest" to (200 to releaseJson().toByteArray()),
            "/apk" to (200 to apkBytes),
        )
        val cache = tmp.newFolder("cache")
        val releases = GitHubReleases(cache, "test", latestUrl = "$base/latest", work = Dispatchers.Unconfined)
        assertEquals("0.2.16", releases.latest()!!.version)

        val progress = mutableListOf<Float>()
        val apk = releases.download(Release("0.2.16", "$base/apk", apkBytes.size.toLong())) { progress += it }
        assertArrayEquals(apkBytes, apk.readBytes())
        assertEquals(File(cache, "updates/cookbook-0.2.16.apk"), apk)
        assertEquals(1f, progress.last())
        assertEquals("no half-finished file is left", listOf(apk.name), apk.parentFile!!.list()!!.toList())

        releases.clear()
        assertFalse(apk.exists())
    }

    @Test fun nothingPublishedAndBrokenDownloads() = runBlocking {
        val base = serve(
            "/missing" to (404 to ByteArray(0)), "/short" to (200 to ByteArray(1000)), "/busy" to (500 to ByteArray(0)),
            "/limited" to (403 to ByteArray(0)), "/toomany" to (429 to ByteArray(0)),
        )
        val cache = tmp.newFolder("cache")
        assertNull(GitHubReleases(cache, "test", latestUrl = "$base/missing", work = Dispatchers.Unconfined).latest())
        try {
            GitHubReleases(cache, "test", latestUrl = "$base/busy", work = Dispatchers.Unconfined).latest()
            fail("a GitHub error is not 'nothing published'")
        } catch (e: IOException) {
            assertFalse("a server error is not the hourly limit", e is GitHubBusyException)
        }
        for (path in listOf("/limited", "/toomany")) {
            try {
                GitHubReleases(cache, "test", latestUrl = "$base$path", work = Dispatchers.Unconfined).latest()
                fail("$path is GitHub's limit for apps without an account")
            } catch (_: GitHubBusyException) {
            }
        }

        val releases = GitHubReleases(cache, "test", work = Dispatchers.Unconfined)
        try {
            // GitHub said 5000 bytes but only 1000 came.
            releases.download(Release("0.2.16", "$base/short", 5000)) {}
            fail("a cut-off download is not kept")
        } catch (_: IOException) {
        }
        assertEquals(emptyList<String>(), File(cache, "updates").list()!!.toList())
    }
}
