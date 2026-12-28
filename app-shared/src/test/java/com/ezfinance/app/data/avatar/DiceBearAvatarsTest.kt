package com.ezfinance.app.data.avatar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiceBearAvatarsTest {

    @Test
    fun `bundled styles are the four verified CC0 DiceBear styles`() {
        assertEquals(
            listOf("thumbs", "lorelei", "notionists", "shape-face"),
            DiceBearAvatars.STYLES.map { it.id },
        )
        assertEquals(listOf("Thumbs", "Lorelei", "Notionists", "Shape Face"), DiceBearAvatars.STYLES.map { it.label })
    }

    @Test
    fun `five preset names are offered`() {
        assertEquals(5, DiceBearAvatars.NAMES.size)
        assertEquals(5, DiceBearAvatars.NAMES.toSet().size)
        assertTrue(DiceBearAvatars.NAMES.all { it.isNotBlank() })
    }

    @Test
    fun `file naming and selection round trip`() {
        val path = "/data/user/0/com.ezfinance.app/files/avatars/avatar_lorelei_ananya.png"
        assertEquals("avatar_lorelei_ananya.png", DiceBearAvatars.fileName("lorelei", "Ananya"))
        assertEquals("lorelei", DiceBearAvatars.selectedStyleFromPath(path))
        assertTrue(DiceBearAvatars.isSelected(path, "lorelei", "Ananya"))
        assertFalse(DiceBearAvatars.isSelected(path, "thumbs", "Ananya"))
        assertFalse(DiceBearAvatars.isSelected(path, "lorelei", "Meera"))
        assertNull(DiceBearAvatars.selectedStyleFromPath(""))
    }
}
