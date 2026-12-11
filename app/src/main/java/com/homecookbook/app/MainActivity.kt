package com.homecookbook.app

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homecookbook.app.ui.CookbookNavHost
import com.homecookbook.app.ui.theme.CookbookTheme
import com.homecookbook.app.update.InstallDownloadedUpdate
import com.homecookbook.app.update.installIntent
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as CookbookApp).container
        val settings = container.settings
        setContent {
            val choice by settings.theme.collectAsStateWithLifecycle()
            val accent by settings.accent.collectAsStateWithLifecycle()
            val dark = choice.isDark(phoneIsDark = isSystemInDarkTheme())
            // The status and navigation bar icons follow the app's theme, not only the phone's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose {}
            }
            CookbookTheme(darkTheme = dark, accent = accent) {
                CookbookNavHost()
                InstallDownloadedUpdate(container.updates, ::openInstaller)
            }
        }
    }

    /** Settings › App updates: Android's installer asks before replacing the app; recipes and photos are kept. */
    private fun openInstaller(apk: File) {
        try {
            startActivity(installIntent(this, apk))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No app on this phone can install updates", Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        // The same scrims enableEdgeToEdge() uses by default (shown only with 3-button navigation).
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
