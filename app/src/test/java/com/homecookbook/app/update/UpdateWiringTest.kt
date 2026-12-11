package com.homecookbook.app.update

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser
import java.io.File

/** What lets a downloaded update reach Android's installer: permissions, the shared folder, and the hand-off. */
@RunWith(RobolectricTestRunner::class)
class UpdateWiringTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun `the app may use the internet and ask to install updates`() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val asked = info.requestedPermissions.orEmpty().toList()
        assertTrue(asked.toString(), Manifest.permission.INTERNET in asked)
        assertTrue(asked.toString(), Manifest.permission.REQUEST_INSTALL_PACKAGES in asked)
    }

    @Test fun `downloaded updates can be shared with the installer`() {
        val parser = context.resources.getXml(R.xml.file_paths)
        val cachePaths = mutableListOf<Pair<String?, String?>>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "cache-path") {
                cachePaths += parser.getAttributeValue(null, "name") to parser.getAttributeValue(null, "path")
            }
        }
        assertTrue(cachePaths.toString(), ("updates" to "updates/") in cachePaths)
    }

    /** A real file: the updater only reopens the installer for an APK that is still there. */
    private val apk = File.createTempFile("cookbook-9.9.9", ".apk").apply { deleteOnExit() }

    private val releases = object : Releases {
        override suspend fun latest() = Release("9.9.9", "https://example.invalid/a.apk", 1)
        override suspend fun download(release: Release, onProgress: (Float) -> Unit) = apk
    }

    @Test fun `a finished download opens the installer once`() {
        val updates = AppUpdater(releases, "0.2.16", CoroutineScope(Dispatchers.Unconfined))
        val opened = mutableListOf<File>()
        val recompose = mutableIntStateOf(0)
        compose.setContent {
            recompose.intValue
            InstallDownloadedUpdate(updates) { opened += it }
        }
        updates.refresh()
        updates.onTap()
        compose.waitForIdle()
        assertEquals(listOf(apk), opened)
        assertNull(updates.install.value)

        recompose.intValue++
        compose.waitForIdle()
        assertEquals("recomposing doesn't open it again", listOf(apk), opened)

        // Tapping Install after the installer was closed opens it again.
        updates.onTap()
        compose.waitForIdle()
        assertEquals(listOf(apk, apk), opened)
    }
}
