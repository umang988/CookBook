package com.homecookbook.app.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** A version of the app published on GitHub, with the APK that installs it. */
data class Release(
    /** "0.2.16", from the tag "v0.2.16". */
    val version: String,
    val apkUrl: String,
    /** In bytes, or 0 when GitHub does not say. */
    val apkSize: Long,
    /** What changed, as written on the release page (the version's CHANGELOG section). */
    val notes: String = "",
)

/** The newest release of the app's GitHub repository. Drafts and pre-releases are never "latest". */
const val LATEST_RELEASE_URL = "https://api.github.com/repos/umang988/CookBook/releases/latest"

/** Folder in the app's cache that downloaded APKs go to; res/xml/file_paths.xml shares it with the installer. */
private const val UPDATE_DIR = "updates"

/** The release in GitHub's release JSON, or null when it has no version tag or no APK attached. */
fun parseRelease(json: String): Release? {
    val release = Json.parseToJsonElement(json).jsonObject
    val version = release.text("tag_name").removePrefix("v").removePrefix("V")
    if (version.none(Char::isDigit)) return null
    val assets = release["assets"] as? JsonArray ?: return null
    val apk = assets
        .mapNotNull { it as? JsonObject }
        .firstOrNull { it.text("name").endsWith(".apk", ignoreCase = true) }
        ?: return null
    val url = apk.text("browser_download_url")
    if (!url.startsWith("https://")) return null
    val size = (apk["size"] as? JsonPrimitive)?.longOrNull ?: 0L
    return Release(version, url, size, release.text("body").replace("\r", ""))
}

/** The string at [key], or "" when it is missing, null or not a string. */
private fun JsonObject.text(key: String): String =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()

/** Whether version [candidate] ("0.2.10") comes after [current] ("0.2.9"). Parts compare as numbers; a missing part is 0. */
fun isNewer(candidate: String, current: String): Boolean {
    val a = versionParts(candidate)
    val b = versionParts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

private fun versionParts(version: String): List<Int> =
    version.trim().removePrefix("v").split('.').map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

/** "6.1 MB" for 6,100,000 bytes; null when the size isn't known. */
fun megabytes(bytes: Long): String? =
    if (bytes <= 0) null else String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)

/**
 * Release notes as plain text for Settings. The notes are the version's CHANGELOG section in Markdown:
 * "### Added" becomes "Added", "- item" becomes "• item", a wrapped line joins the item or paragraph above it,
 * and bold, code and link marks are dropped.
 */
fun readableNotes(markdown: String): String {
    val out = mutableListOf<String>()
    // Whether the last line was an item or paragraph text, which a following plain line continues.
    var continues = false
    for (raw in markdown.lines()) {
        val line = raw.trim()
        val heading = line.startsWith("#")
        val item = line.startsWith("- ") || line.startsWith("* ")
        val text = when {
            heading -> line.trimStart('#').trim()
            item -> "• " + line.substring(2).trim()
            else -> line
        }
            .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
            .replace("**", "")
            .replace("`", "")
        val plain = line.isNotEmpty() && !heading && !item
        if (plain && continues) out[out.lastIndex] = out.last() + " " + text else out += text
        continues = line.isNotEmpty() && !heading
    }
    return out.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
}

/**
 * GitHub refused because of its hourly limit for apps that don't sign in (403 or 429). Phone networks often share
 * one address between many people, so this can happen while the internet works.
 */
class GitHubBusyException : IOException("GitHub's hourly limit")

/** Where new versions of the app come from. */
interface Releases {
    /** The newest published release, or null when nothing with an APK is published. Throws when it cannot be reached. */
    suspend fun latest(): Release?

    /** Fetches the APK of [release] and returns the file. [onProgress] gets 0..1 when the size is known. */
    suspend fun download(release: Release, onProgress: (Float) -> Unit): File

    /** Deletes a downloaded APK that is no longer needed. */
    suspend fun clear() {}
}

/** Releases published on GitHub, downloaded into [cacheDir]. Only the release JSON and the APK are fetched. */
class GitHubReleases(
    private val cacheDir: File,
    /** GitHub refuses requests without one. */
    private val userAgent: String,
    private val latestUrl: String = LATEST_RELEASE_URL,
    private val work: CoroutineDispatcher = Dispatchers.IO,
) : Releases {
    private val dir get() = File(cacheDir, UPDATE_DIR)

    override suspend fun latest(): Release? = withContext(work) {
        val connection = open(latestUrl)
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> parseRelease(connection.inputStream.bufferedReader().use { it.readText() })
                // Nothing published yet.
                HttpURLConnection.HTTP_NOT_FOUND -> null
                HttpURLConnection.HTTP_FORBIDDEN, 429 -> throw GitHubBusyException()
                else -> throw IOException("GitHub answered $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(release: Release, onProgress: (Float) -> Unit): File = withContext(work) {
        val dir = dir.apply { deleteRecursively(); mkdirs() }
        val apk = File(dir, "cookbook-${release.version}.apk")
        val partial = File(dir, "${apk.name}.part")
        // GitHub sends the file from another host; HttpURLConnection follows https-to-https redirects.
        val connection = open(release.apkUrl)
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("The download answered $code")
            // The size GitHub lists for the file is what must arrive; the server's own length is the fallback.
            val total = release.apkSize.takeIf { it > 0 } ?: connection.contentLengthLong
            var done = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceAtMost(1f))
                    }
                }
            }
            // A cut-off download is not an APK the installer can read.
            if (total > 0 && done != total) throw IOException("Got $done of $total bytes")
            if (!partial.renameTo(apk)) throw IOException("Cannot keep the download")
            apk
        } catch (e: Throwable) {
            partial.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun clear() {
        withContext(work) { dir.deleteRecursively() }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", userAgent)
    }
}

/**
 * Opens Android's own installer on a downloaded [apk]. It asks before updating, and the first time it asks the owner
 * to allow installs from Cookbook. Recipes, photos and settings are kept: only the app is replaced.
 */
fun installIntent(context: Context, apk: File): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
    return Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}
