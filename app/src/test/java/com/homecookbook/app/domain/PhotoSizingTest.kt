package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoSizingTest {
    @Test fun `big landscape photos shrink so the long side is the limit`() {
        assertEquals(Size(2000, 1500), PhotoSizing.fit(4000, 3000, maxSide = 2000))
    }

    @Test fun `big portrait photos shrink the same way`() {
        assertEquals(Size(1500, 2000), PhotoSizing.fit(3000, 4000, maxSide = 2000))
    }

    @Test fun `small photos are left alone`() {
        assertEquals(Size(1000, 800), PhotoSizing.fit(1000, 800, maxSide = 2000))
    }

    @Test fun `decode sample size is the largest power of two that stays above the target`() {
        assertEquals(2, PhotoSizing.sampleSize(4000, 3000, maxSide = 2000))
        assertEquals(4, PhotoSizing.sampleSize(9000, 6000, maxSide = 2000))
        assertEquals(1, PhotoSizing.sampleSize(1000, 800, maxSide = 2000))
    }
}
