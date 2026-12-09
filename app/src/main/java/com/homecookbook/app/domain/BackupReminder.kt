package com.homecookbook.app.domain

/** With no server, a lost phone means lost recipes, so the home screen nudges for a fresh backup. */
object BackupReminder {
    private const val DAY_MS = 24L * 60 * 60 * 1000
    const val INTERVAL_DAYS = 30

    fun isDue(lastBackupAt: Long?, now: Long, recipeCount: Int): Boolean = when {
        recipeCount == 0 -> false
        lastBackupAt == null -> true
        else -> now - lastBackupAt > INTERVAL_DAYS * DAY_MS
    }
}
