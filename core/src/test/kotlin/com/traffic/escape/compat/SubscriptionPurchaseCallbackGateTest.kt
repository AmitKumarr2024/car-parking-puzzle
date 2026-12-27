package com.traffic.escape.compat

import com.traffic.escape.compat.subscription.SubscriptionPurchaseCallbackGate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubscriptionPurchaseCallbackGateTest {
    @Test
    fun `duplicate purchase callbacks are blocked while verifying and after confirmation`() {
        val gate = SubscriptionPurchaseCallbackGate()
        val tokenHash = "a".repeat(64)

        assertTrue(gate.tryBegin(tokenHash))
        assertFalse(gate.tryBegin(tokenHash))
        gate.complete(tokenHash, verificationSucceeded = false)
        assertTrue(gate.tryBegin(tokenHash))
        gate.complete(tokenHash, verificationSucceeded = true)

        assertFalse(gate.tryBegin(tokenHash))
    }
}
