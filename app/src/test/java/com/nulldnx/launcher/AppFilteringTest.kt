package com.nulldnx.launcher

import com.nulldnx.launcher.model.AppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFilteringTest {

    private val app1 = AppInfo("com.whatsapp", "MainActivity", "WhatsApp", null, isHidden = false)
    private val app2 = AppInfo("com.secret.vault", "VaultActivity", "Secret Vault", null, isHidden = false)
    private val app3 = AppInfo("org.telegram.messenger", "TelegramActivity", "Telegram", null, isHidden = false)

    @Test
    fun testHiddenAppsFilteredOutFromSearch() {
        val allApps = listOf(app1, app2, app3)
        val hiddenPackages = setOf("com.secret.vault")

        val query = "vault"
        val results = allApps.filter {
            !it.isHidden && !hiddenPackages.contains(it.packageName) &&
            it.label.contains(query, ignoreCase = true)
        }

        assertTrue(results.isEmpty())
    }

    @Test
    fun testVisibleAppsReturnedWhenNotHidden() {
        val allApps = listOf(app1, app2, app3)
        val hiddenPackages = setOf("com.secret.vault")

        val query = "whats"
        val results = allApps.filter {
            !it.isHidden && !hiddenPackages.contains(it.packageName) &&
            it.label.contains(query, ignoreCase = true)
        }

        assertEquals(1, results.size)
        assertEquals("WhatsApp", results.first().label)
    }
}
