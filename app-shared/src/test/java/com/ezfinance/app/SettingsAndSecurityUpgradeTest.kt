package com.ezfinance.app

import com.ezfinance.app.data.SECURITY_QUESTIONS_CATALOG
import com.ezfinance.app.data.SecurityQuestionEntry
import com.ezfinance.app.data.hashSecurityAnswer
import com.ezfinance.app.data.newPinSalt
import com.ezfinance.app.data.normalizeSecurityAnswer
import com.ezfinance.app.data.parseSecurityQuestions
import com.ezfinance.app.data.serializeSecurityQuestions
import com.ezfinance.app.data.verifySecurityAnswers
import com.ezfinance.app.ui.feature.settings.SETTINGS_SECTIONS
import com.ezfinance.app.ui.feature.settings.SETTINGS_SECTIONS_ONLINE
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.DockShape
import com.ezfinance.app.ui.theme.PuckStyle
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.clampBorderOpacityPct
import com.ezfinance.app.ui.theme.clampDockBorderWidthDp
import com.ezfinance.app.ui.theme.clampPuckBorderWidthDp
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.ezfinance.app.ui.theme.parseDockShape
import com.ezfinance.app.ui.theme.parsePuckStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndSecurityUpgradeTest {

    @Test
    fun securityQuestionsCatalogHasAtLeastTenQuestionsWithUniqueIds() {
        assertTrue(SECURITY_QUESTIONS_CATALOG.size >= 10)
        assertEquals(SECURITY_QUESTIONS_CATALOG.size, SECURITY_QUESTIONS_CATALOG.map { it.id }.toSet().size)
    }

    @Test
    fun securityAnswersNormalizeHashVerifyTwoOfThreeAndRoundTrip() {
        assertEquals("st mary school", normalizeSecurityAnswer("  St   Mary   School "))

        val entries = listOf(
            "first_school" to "Springfield Elementary",
            "first_pet" to "Bruno",
            "birth_city" to "Pune",
        ).map { (id, ans) ->
            val salt = newPinSalt()
            SecurityQuestionEntry(id, salt, hashSecurityAnswer(ans, salt))
        }

        // Round-trip serialization
        val parsed = parseSecurityQuestions(serializeSecurityQuestions(entries))
        assertEquals(entries, parsed)

        // 2 of 3 correct (with varied casing & spacing) passes
        assertTrue(
            verifySecurityAnswers(
                parsed,
                mapOf(
                    "first_school" to "  springfield   elementary ",
                    "first_pet" to "BRUNO",
                    "birth_city" to "wrong",
                ),
                requiredCorrect = 2,
            ),
        )

        // Only 1 of 3 correct fails
        assertFalse(
            verifySecurityAnswers(
                parsed,
                mapOf(
                    "first_school" to "springfield elementary",
                    "first_pet" to "wrong",
                    "birth_city" to "wrong",
                ),
                requiredCorrect = 2,
            ),
        )
    }

    @Test
    fun dockCustomisationEnumsHaveExpectedPresetsAndFallbacks() {
        assertEquals(6, DockMaterial.entries.size)
        assertEquals(2, DockShape.entries.size)
        assertEquals(5, PuckStyle.entries.size)

        assertEquals(DockMaterial.FROSTED, parseDockMaterial("FROSTED"))
        assertEquals(DockMaterial.TINTED, parseDockMaterial("TINTED"))
        assertEquals(DockMaterial.REFRACTIVE, parseDockMaterial("unknown"))

        assertEquals(DockShape.SQUIRCLE, parseDockShape("SQUIRCLE"))
        assertEquals(DockShape.CAPSULE, parseDockShape(null))

        assertEquals(PuckStyle.SOLID_ACCENT, parsePuckStyle("SOLID_ACCENT"))
        assertEquals(PuckStyle.MATCH_BAR, parsePuckStyle("invalid"))

        val defaults = ThemePreferences()
        assertTrue(defaults.dockBorderEnabled)
        assertEquals(1f, defaults.dockBorderWidthDp, 0.001f)
        assertEquals(80, defaults.dockBorderOpacityPct)
        assertTrue(defaults.puckBorderEnabled)
        assertEquals(1f, defaults.puckBorderWidthDp, 0.001f)
        assertEquals(80, defaults.puckBorderOpacityPct)

        assertEquals(0.5f, clampDockBorderWidthDp(0.1f), 0.001f)
        assertEquals(3f, clampDockBorderWidthDp(5f), 0.001f)
        assertEquals(0.5f, clampPuckBorderWidthDp(0.1f), 0.001f)
        assertEquals(2.5f, clampPuckBorderWidthDp(4f), 0.001f)
        assertEquals(20, clampBorderOpacityPct(5))
        assertEquals(100, clampBorderOpacityPct(150))
    }

    @Test
    fun settingsHubReorganizationAndStatusBadgesMatchSpec() {
        val ids = SETTINGS_SECTIONS.map { it.id }.toSet()
        // Removed from Settings hub
        assertFalse("modules" in ids)
        assertFalse("categories" in ids)
        assertFalse("priorities" in ids)
        assertFalse("policy" in ids)
        assertFalse("licences" in ids)
        // Offline OSS hub stays login-free: no account, Pro, security, exchange, support-centre, updates or request sections.
        assertFalse("account" in ids)
        assertFalse("pro" in ids)
        assertFalse("security" in ids)
        assertFalse("exchange" in ids)
        assertFalse("updates" in ids)
        assertFalse("request" in ids)
        assertFalse("support_center" in ids)

        // Offline Help & About group keeps Help Centre + App Guide + About.
        val byId = SETTINGS_SECTIONS.associateBy { it.id }
        assertTrue("help" in byId)
        assertEquals("Help & About", byId.getValue("help").group)
        assertTrue("guide" in byId)
        assertEquals("Help & About", byId.getValue("guide").group)
        assertTrue("about" in byId)
        assertEquals("Help & About", byId.getValue("about").group)
        // Built screens no longer carry a misleading "Coming soon" badge.
        assertNull(byId.getValue("guide").statusBadge)
        assertNull(byId.getValue("help").statusBadge)
        assertNull(byId.getValue("notifications").statusBadge)
        assertNull(byId.getValue("import").statusBadge)
        assertNull(byId.getValue("export-backup").statusBadge)

        // Online sections keep Pro/Security/Exchange; standalone Updates is folded into About.
        val onlineById = SETTINGS_SECTIONS_ONLINE.associateBy { it.id }
        assertFalse("updates" in onlineById.keys)
        assertNull(onlineById.getValue("security").statusBadge)
        assertEquals("In review", onlineById.getValue("exchange").statusBadge)
        assertEquals("Help & About", onlineById.getValue("about").group)
    }
}
