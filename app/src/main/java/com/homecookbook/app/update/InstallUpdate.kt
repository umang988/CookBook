package com.homecookbook.app.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File

/**
 * Settings › App updates: a downloaded update goes straight to Android's installer ([open]), which asks before
 * replacing the app. Runs on any screen, and waits while the app is in the background.
 */
@Composable
fun InstallDownloadedUpdate(updates: AppUpdater, open: (File) -> Unit) {
    val apk by updates.install.collectAsStateWithLifecycle()
    LaunchedEffect(apk) {
        val file = apk ?: return@LaunchedEffect
        open(file)
        updates.installerOpened()
    }
}
