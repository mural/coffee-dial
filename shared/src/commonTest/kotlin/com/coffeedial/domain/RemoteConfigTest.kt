package com.coffeedial.domain

import com.coffeedial.photos.BeanPhoto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteConfigTest {
    private val photo = BeanPhoto("11111111-1111-4111-8111-111111111111", "/9j/2Q==")

    @Test fun homePhotoNeedsFlagAndJpeg() {
        assertFalse(showHomeBeanPhoto(false, photo))
        assertFalse(showHomeBeanPhoto(true, null))
        assertFalse(showHomeBeanPhoto(true, BeanPhoto(photo.id)))
        assertTrue(showHomeBeanPhoto(true, photo))
    }

    @Test fun remoteFlagAssignsOrSplitsUsageVariant() {
        assertNull(resolveUsageVariant(null, "A") { "B" })
        assertEquals("C", resolveUsageVariant("C", "A") { "B" })
        assertEquals("A", resolveUsageVariant("split", "A") { "B" })
        assertEquals("B", resolveUsageVariant("split", null) { "B" })
        assertEquals("B", resolveUsageVariant("split", "Z") { "B" })
    }
}
