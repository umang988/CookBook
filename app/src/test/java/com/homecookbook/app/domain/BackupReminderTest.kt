package com.homecookbook.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupReminderTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    @Test fun `no reminder before there is anything to lose`() {
        assertFalse(BackupReminder.isDue(lastBackupAt = null, now = now, recipeCount = 0))
    }

    @Test fun `reminds when recipes were never backed up`() {
        assertTrue(BackupReminder.isDue(lastBackupAt = null, now = now, recipeCount = 1))
    }

    @Test fun `reminds once the last backup is more than thirty days old`() {
        assertFalse(BackupReminder.isDue(lastBackupAt = now - 30 * day, now = now, recipeCount = 3))
        assertTrue(BackupReminder.isDue(lastBackupAt = now - 31 * day, now = now, recipeCount = 3))
    }
}
