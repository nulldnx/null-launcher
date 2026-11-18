package com.nulldnx.launcher

import com.nulldnx.launcher.util.DotCommands
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DotCommandTriggerTest {

    @Test
    fun testThemeCommandStrictMatching() {
        // Only exact command .theme is accepted
        assertTrue(DotCommands.isTheme(".theme"))
        assertTrue(DotCommands.isTheme(".THEME"))
        assertTrue(DotCommands.isTheme("  .theme  "))

        // Plural, Spanish, or partial variations must be strictly rejected
        assertFalse(DotCommands.isTheme(".themes"))
        assertFalse(DotCommands.isTheme(".THEMES"))
        assertFalse(DotCommands.isTheme(".tema"))
        assertFalse(DotCommands.isTheme(".temas"))
        assertFalse(DotCommands.isTheme("theme"))
        assertFalse(DotCommands.isTheme("themes"))
        assertFalse(DotCommands.isTheme(".t"))
        assertFalse(DotCommands.isTheme(".th"))
        assertFalse(DotCommands.isTheme(".theme1"))
    }

    @Test
    fun testHiddenCommandStrictMatching() {
        // Only exact command .hidden is accepted
        assertTrue(DotCommands.isHidden(".hidden"))
        assertTrue(DotCommands.isHidden(".HIDDEN"))
        assertTrue(DotCommands.isHidden("  .hidden  "))

        // Plural, Spanish, or partial variations must be strictly rejected
        assertFalse(DotCommands.isHidden(".hiddens"))
        assertFalse(DotCommands.isHidden(".HIDDENS"))
        assertFalse(DotCommands.isHidden(".oculta"))
        assertFalse(DotCommands.isHidden(".ocultas"))
        assertFalse(DotCommands.isHidden("hidden"))
        assertFalse(DotCommands.isHidden("hiddens"))
        assertFalse(DotCommands.isHidden(".h"))
        assertFalse(DotCommands.isHidden(".hid"))
        assertFalse(DotCommands.isHidden(".hidden1"))
    }

    @Test
    fun testPowerCommandStrictMatching() {
        // Only exact command .power is accepted
        assertTrue(DotCommands.isPower(".power"))
        assertTrue(DotCommands.isPower(".POWER"))
        assertTrue(DotCommands.isPower("  .power  "))

        // Plural, Spanish, or partial variations must be strictly rejected
        assertFalse(DotCommands.isPower(".powers"))
        assertFalse(DotCommands.isPower(".POWERS"))
        assertFalse(DotCommands.isPower(".apagar"))
        assertFalse(DotCommands.isPower(".reiniciar"))
        assertFalse(DotCommands.isPower("power"))
        assertFalse(DotCommands.isPower("powers"))
        assertFalse(DotCommands.isPower(".p"))
        assertFalse(DotCommands.isPower(".pow"))
        assertFalse(DotCommands.isPower(".power1"))
    }

    @Test
    fun testMutualExclusionBetweenCommands() {
        assertFalse(DotCommands.isTheme(".hidden"))
        assertFalse(DotCommands.isTheme(".power"))

        assertFalse(DotCommands.isHidden(".theme"))
        assertFalse(DotCommands.isHidden(".power"))

        assertFalse(DotCommands.isPower(".theme"))
        assertFalse(DotCommands.isPower(".hidden"))
    }
}
