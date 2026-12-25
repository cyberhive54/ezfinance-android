package com.ezfinance.app.ui.common

import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.ThemePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackSoundTest {

    @Test
    fun `fresh-install defaults have haptics and sounds off`() {
        val prefs = ThemePreferences()
        assertFalse(prefs.hapticsEnabled)
        assertFalse(prefs.soundsEnabled)
        assertFalse(prefs.soundSuccessEnabled)
        assertFalse(prefs.soundErrorEnabled)
        assertEquals(Palette.FOREST, prefs.palette)
        assertEquals(ThemeMode.SYSTEM, prefs.mode)
        assertEquals("INR", prefs.defaultCurrency)
        assertEquals("Asia/Kolkata", prefs.timezone)
    }

    @Test
    fun `master off silences every kind`() {
        FeedbackSound.entries.forEach { kind ->
            assertFalse(
                shouldPlayFeedbackSound(kind, soundsEnabled = false, soundSuccessEnabled = true, soundErrorEnabled = true),
            )
        }
    }

    @Test
    fun `tick needs only the master, success and error need their switches`() {
        assertTrue(shouldPlayFeedbackSound(FeedbackSound.Tick, true, soundSuccessEnabled = false, soundErrorEnabled = false))
        assertFalse(shouldPlayFeedbackSound(FeedbackSound.Success, true, soundSuccessEnabled = false, soundErrorEnabled = true))
        assertTrue(shouldPlayFeedbackSound(FeedbackSound.Success, true, soundSuccessEnabled = true, soundErrorEnabled = false))
        assertFalse(shouldPlayFeedbackSound(FeedbackSound.Error, true, soundSuccessEnabled = true, soundErrorEnabled = false))
        assertTrue(shouldPlayFeedbackSound(FeedbackSound.Error, true, soundSuccessEnabled = false, soundErrorEnabled = true))
    }
}
