package com.phoneuse.agent

import com.phoneuse.app.ControlSpeed
import com.phoneuse.app.LowRamOptimizer
import com.phoneuse.assist.HeyKairoWakeService
import com.phoneuse.ui.builder.BuilderTemplate
import com.phoneuse.ui.builder.templateHtml
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Package3UnitTest {
    @Test
    fun heyKairoWakePhraseDetection() {
        assertTrue(HeyKairoWakeService.containsWakePhrase("Hey Kairo open maps"))
        assertTrue(HeyKairoWakeService.containsWakePhrase("ok kairo"))
        assertTrue(HeyKairoWakeService.containsWakePhrase("হে কাইরো সাহায্য করো"))
        assertTrue(HeyKairoWakeService.containsWakePhrase("हे कायरो मौसम बताओ"))
        assertFalse(HeyKairoWakeService.containsWakePhrase("hello world"))
    }

    @Test
    fun artemis3LayerSelectionAndExecutionReplay() = runTest {
        assertEquals(ScreenLayer.ACCESSIBILITY, ArtemisLoop.selectScreenLayer(hasAccessibilityNodes = true, hasOcrText = true))
        assertEquals(ScreenLayer.OCR, ArtemisLoop.selectScreenLayer(hasAccessibilityNodes = false, hasOcrText = true))
        assertEquals(ScreenLayer.VISION, ArtemisLoop.selectScreenLayer(hasAccessibilityNodes = false, hasOcrText = false))

        val replay = ArtemisLoop.execute(
            task = "Open Settings",
            plannedActions = listOf("Tap Settings", "Verify header"),
            observeLayer = { ScreenLayer.ACCESSIBILITY },
            operate = { _, _ -> true },
            check = { _, _ -> true },
        )
        assertTrue(replay.succeeded)
        assertEquals(ArtemisPhase.PLANNER, replay.steps.first().phase)
        assertEquals(5, replay.steps.size) // 1 plan + 2*(operate+check)
        assertTrue(replay.summary.contains("Completed"))
        ArtemisLoop.clearReplay()
    }

    @Test
    fun lowRamAutoOptimizationThreshold() {
        assertTrue(LowRamOptimizer.isLowRam(3072L))
        assertTrue(LowRamOptimizer.isLowRam(4096L))
        assertFalse(LowRamOptimizer.isLowRam(6144L))
        assertFalse(LowRamOptimizer.isLowRam(0L))
        assertEquals(ControlSpeed.SLOW, LowRamOptimizer.recommendedSpeed(4096L))
        assertEquals(ControlSpeed.NORMAL, LowRamOptimizer.recommendedSpeed(8192L))
    }

    @Test
    fun projectBuilderEscapesCustomTitle() {
        val html = templateHtml(BuilderTemplate.MINI_GAME, "<script>alert(1)</script>")
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("<canvas"))
    }
}
