package com.phoneuse.security

import com.phoneuse.agent.ElderAutoFix
import com.phoneuse.agent.ElderFixAction
import com.phoneuse.phone.ProactiveNotificationHub
import com.phoneuse.phone.StoredNotification
import com.phoneuse.routine.SmartReminder
import com.phoneuse.ui.browser.BrowserAgentBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Package2UnitTest {
    @Test
    fun lostPhoneTriggerChecksCodeStrictly() {
        assertFalse(LostPhoneGuard.isTriggered("1234", ""))
        assertFalse(LostPhoneGuard.isTriggered("abc", "abc")) // < 4 chars rejected
        assertTrue(LostPhoneGuard.isTriggered("FIND99", "FIND99"))
        assertTrue(LostPhoneGuard.isTriggered("  FIND99 please lock ", "FIND99"))
        assertFalse(LostPhoneGuard.isTriggered("FIND99X", "FIND99"))
        assertFalse(LostPhoneGuard.isTriggered("find99", "FIND99"))
    }

    @Test
    fun smartReminderParsesEnglishBengaliHindi() {
        val en = SmartReminder.parse("remind me in 15 minutes to drink water", nowMs = 1_000L)
        assertNotNull(en)
        assertEquals(1_000L + 15 * 60_000L, en!!.triggerAtMillis)
        assertEquals("drink water", en.message)

        val bn = SmartReminder.parse("10 মিনিট পরে মনে করিয়ে দাও ওষুধ খেতে", nowMs = 1_000L)
        assertNotNull(bn)
        assertEquals(1_000L + 10 * 60_000L, bn!!.triggerAtMillis)

        val hi = SmartReminder.parse("2 घंटे बाद याद दिलाना मीटिंग", nowMs = 1_000L)
        assertNotNull(hi)
        assertEquals(1_000L + 2 * 3_600_000L, hi!!.triggerAtMillis)
    }

    @Test
    fun elderAutoFixMatchesMultilingualIssues() {
        assertEquals(ElderFixAction.NAV_MODE_SETTINGS, ElderAutoFix.match("bring back 3-button navigation")?.action)
        assertEquals(ElderFixAction.VOLUME_UP, ElderAutoFix.match("সাউন্ড বাড়াও")?.action)
        assertEquals(ElderFixAction.FONT_BIGGER, ElderAutoFix.match("बड़े अक्षर करो")?.action)
        assertEquals(ElderFixAction.WIFI_SETTINGS, ElderAutoFix.match("wifi not working")?.action)
        assertNull(ElderAutoFix.match("tell me a joke"))
    }

    @Test
    fun proactiveNotificationHubGatesOnEnabledAndImportance() {
        ProactiveNotificationHub.enabled = false
        val urgent = StoredNotification(
            key = "k1",
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            title = "Mom",
            text = "Urgent call me back",
            postedAt = 123L,
        )
        assertNull(ProactiveNotificationHub.evaluate(urgent))

        ProactiveNotificationHub.enabled = true
        val alert = ProactiveNotificationHub.evaluate(urgent)
        assertNotNull(alert)
        assertEquals("WhatsApp", alert!!.appLabel)
        ProactiveNotificationHub.enabled = false
    }

    @Test
    fun browserBridgeNormalizesUrlsAndBuildsScripts() {
        assertEquals("https://example.com", BrowserAgentBridge.normalizeUrl("example.com"))
        assertEquals("https://example.com/a", BrowserAgentBridge.normalizeUrl("https://example.com/a"))
        assertTrue(BrowserAgentBridge.normalizeUrl("openphoneuse docs").contains("google.com/search?q="))
        assertTrue(BrowserAgentBridge.buildClickJs("3").contains("data-kairo-idx"))
        assertTrue(BrowserAgentBridge.buildTypeJs("#email", "a@b.com").contains("dispatchEvent"))
    }
}
