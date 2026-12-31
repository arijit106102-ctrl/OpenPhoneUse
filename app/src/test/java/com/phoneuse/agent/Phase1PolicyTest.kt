package com.phoneuse.agent

import com.phoneuse.app.ControlSpeed
import com.phoneuse.risk.RiskCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1PolicyTest {

    @Test
    fun executionSpeedProfilesMatchRequirements() {
        assertEquals(0.7, ControlSpeed.FAST.waitScale, 0.0)
        assertEquals(1.0, ControlSpeed.NORMAL.waitScale, 0.0)
        assertEquals(1.6, ControlSpeed.SLOW.waitScale, 0.0)

        assertFalse(ControlSpeed.FAST.reducedMotion)
        assertFalse(ControlSpeed.NORMAL.reducedMotion)
        assertTrue(ControlSpeed.SLOW.reducedMotion)
        assertTrue(ControlSpeed.SLOW.maxScreenshotSide < ControlSpeed.NORMAL.maxScreenshotSide)
    }

    @Test
    fun moneySecurityAndDeleteAlwaysRequireConfirmation() {
        for (cat in listOf(RiskCategory.MONEY, RiskCategory.SECURITY, RiskCategory.DELETE)) {
            assertTrue(ConfirmPolicy.asks(cat, confirmSend = false, confirmChange = false))
            assertTrue(ConfirmPolicy.asks(cat, confirmSend = true, confirmChange = true))
        }
    }

    @Test
    fun sendAndChangeHaveIndependentToggles() {
        assertTrue(ConfirmPolicy.asks(RiskCategory.SEND, confirmSend = true, confirmChange = false))
        assertFalse(ConfirmPolicy.asks(RiskCategory.CHANGE, confirmSend = true, confirmChange = false))

        assertFalse(ConfirmPolicy.asks(RiskCategory.SEND, confirmSend = false, confirmChange = true))
        assertTrue(ConfirmPolicy.asks(RiskCategory.CHANGE, confirmSend = false, confirmChange = true))
    }

    @Test
    fun confirmPolicyGateRespectsSeparateSendAndChangeLambdas() = runTest {
        val inner = FakeUserGate().apply { confirmResult = true }
        val gate = ConfirmPolicyGate(
            inner = inner,
            claimed = true,
            confirmChange = { true },
            confirmSend = { false },
        )
        // SEND skips when claimed and confirmSend is false.
        assertTrue(gate.confirm(RiskCategory.SEND, "send"))
        assertTrue(inner.confirms.isEmpty())

        // CHANGE still asks because confirmChange is true.
        assertTrue(gate.confirm(RiskCategory.CHANGE, "change"))
        assertEquals(listOf(RiskCategory.CHANGE), inner.confirms.map { it.first })

        // MONEY, SECURITY, DELETE always ask.
        assertTrue(gate.confirm(RiskCategory.MONEY, "pay"))
        assertTrue(gate.confirm(RiskCategory.SECURITY, "otp"))
        assertTrue(gate.confirm(RiskCategory.DELETE, "delete"))
        assertEquals(
            listOf(RiskCategory.CHANGE, RiskCategory.MONEY, RiskCategory.SECURITY, RiskCategory.DELETE),
            inner.confirms.map { it.first },
        )
    }
}
