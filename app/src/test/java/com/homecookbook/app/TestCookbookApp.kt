package com.homecookbook.app

import com.homecookbook.app.update.Release
import com.homecookbook.app.update.Releases
import java.io.File
import java.io.IOException

/**
 * The app every Robolectric test runs (src/test/resources/robolectric.properties): the real one, except that
 * Settings › App updates asks [releases] instead of GitHub, so tests never go online.
 */
class TestCookbookApp : CookbookApp() {
    val releases = CountingReleases()

    override fun createContainer() = AppContainer(this, releases)
}

/** Nothing is published; counts how often the app looked. */
class CountingReleases : Releases {
    var checks = 0
        private set

    override suspend fun latest(): Release? {
        checks++
        return null
    }

    override suspend fun download(release: Release, onProgress: (Float) -> Unit): File =
        throw IOException("tests don't download")
}
