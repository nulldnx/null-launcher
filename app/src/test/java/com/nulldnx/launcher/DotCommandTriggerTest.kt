package com.nulldnx.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class DotCommandTriggerTest {

    private fun isThemeTrigger(query: String): Boolean {
        val lower = query.trim().lowercase(Locale.ROOT)
        return lower == ".tema" || lower == ".temas"
    }

    private fun isHiddenTrigger(query: String): Boolean {
        val lower = query.trim().lowercase(Locale.ROOT)
        return lower == ".oculta" || lower == ".ocultas"
    }

    @Test
    fun testThemeTriggerExclusivity() {
        // Valid triggers
        assertTrue(isThemeTrigger(".tema"))
        assertTrue(isThemeTrigger(".temas"))
        assertTrue(isThemeTrigger(".TEMA"))
        assertTrue(isThemeTrigger("  .tema  "))

        // Invalid triggers: normal search queries must NEVER trigger the theme button
        assertFalse(isThemeTrigger("tema"))
        assertFalse(isThemeTrigger("temas"))
        assertFalse(isThemeTrigger("theme"))
        assertFalse(isThemeTrigger("themes"))
        assertFalse(isThemeTrigger(".t"))
        assertFalse(isThemeTrigger(".te"))
        assertFalse(isThemeTrigger(".tem"))
        assertFalse(isThemeTrigger(".theme"))
        assertFalse(isThemeTrigger("ajustes"))
        assertFalse(isThemeTrigger("settings"))
    }

    @Test
    fun testHiddenAppsTriggerExclusivity() {
        // Valid triggers
        assertTrue(isHiddenTrigger(".oculta"))
        assertTrue(isHiddenTrigger(".ocultas"))
        assertTrue(isHiddenTrigger(".OCULTA"))
        assertTrue(isHiddenTrigger("  .oculta  "))

        // Invalid triggers: normal search queries must NEVER expose the hidden drawer
        assertFalse(isHiddenTrigger("oculta"))
        assertFalse(isHiddenTrigger("ocultas"))
        assertFalse(isHiddenTrigger("ocul"))
        assertFalse(isHiddenTrigger("hid"))
        assertFalse(isHiddenTrigger("hidden"))
        assertFalse(isHiddenTrigger(".o"))
        assertFalse(isHiddenTrigger(".oc"))
        assertFalse(isHiddenTrigger(".ocu"))
        assertFalse(isHiddenTrigger("secret"))
        assertFalse(isHiddenTrigger("bóveda"))
    }

    @Test
    fun testMutualExclusion() {
        // Theme trigger must not trigger hidden apps
        assertFalse(isHiddenTrigger(".tema"))
        assertFalse(isHiddenTrigger(".temas"))

        // Hidden apps trigger must not trigger theme
        assertFalse(isThemeTrigger(".oculta"))
        assertFalse(isThemeTrigger(".ocultas"))
    }
}
