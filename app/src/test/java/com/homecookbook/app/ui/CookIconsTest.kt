package com.homecookbook.app.ui

import android.graphics.drawable.VectorDrawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.ui.components.CookIcons
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CookIconsTest {
    @Test fun `every icon resource inflates as a vector`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertTrue(CookIcons.all.isNotEmpty())
        CookIcons.all.forEach { id ->
            val drawable = ContextCompat.getDrawable(context, id)
            assertTrue("${context.resources.getResourceEntryName(id)} is not a vector", drawable is VectorDrawable)
        }
    }
}
