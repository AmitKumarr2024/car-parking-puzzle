package com.traffic.escape.compat.ui

import com.traffic.escape.compat.subscription.SubscriptionEntitlement
import com.traffic.escape.compat.subscription.SubscriptionEntitlementState
import com.traffic.escape.compat.subscription.SubscriptionOffer
import com.traffic.escape.compat.subscription.SubscriptionOperation
import com.traffic.escape.compat.subscription.yearlySubscriptionSavingsPercent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PremiumSubscriptionUiTest {
    @Test
    fun `premium subscription layout stays responsive and scrolls to the final actions`() {
        listOf(
            320f to 400f,
            320f to 568f,
            360f to 800f,
            720f to 1600f,
            800f to 480f
        ).forEach { (width, height) ->
            val initial = premiumSubscriptionLayout(width, height)
            val panel = initial.panel
            val viewport = initial.scrollViewport
            assertEquals(0f, panel.left)
            assertEquals(0f, panel.bottom)
            assertEquals(width, panel.width)
            assertEquals(height, panel.height)
            assertTrue(panel.left >= 0f && panel.bottom >= 0f)
            assertTrue(panel.right <= width && panel.top <= height)
            assertTrue(viewport.left >= panel.left && viewport.right <= panel.right)
            assertTrue(viewport.width <= width * 0.84f)
            assertEquals(width / 2f, viewport.left + viewport.width / 2f, absoluteTolerance = 0.1f)
            assertTrue(viewport.bottom > panel.bottom && viewport.top < panel.top)
            assertTrue(initial.footer.height >= 30f)
            assertTrue(viewport.bottom >= initial.footer.top)
            assertTrue(initial.footer.left >= panel.left && initial.footer.right <= panel.right)
            assertTrue(
                initial.hero.top <= viewport.top + 0.1f,
                "Hero ${initial.hero} exceeds viewport $viewport at ${width}x$height."
            )
            assertTrue(initial.hero.top >= viewport.bottom)
            assertTrue(initial.restoreButton.height >= MIN_UI_TOUCH_TARGET)
            assertTrue(initial.manageButton.height >= MIN_UI_TOUCH_TARGET)
            assertTrue(initial.monthlyPlan.height > initial.benefits.height)
            assertTrue(initial.yearlyPlan.height > initial.benefits.height)
            assertEquals(initial.restoreButton.width, initial.manageButton.width)
            assertTrue(initial.restoreButton.bottom > initial.manageButton.top)
            listOf(
                initial.hero,
                initial.benefits,
                initial.monthlyPlan,
                initial.yearlyPlan,
                initial.status,
                initial.subscribeButton,
                initial.restoreButton,
                initial.manageButton
            ).forEach { bounds ->
                assertTrue(
                    bounds.left >= viewport.left - 0.1f && bounds.right <= viewport.right + 0.1f,
                    "$bounds exceeds the viewport $viewport at ${width}x$height."
                )
            }

            val scrolled = premiumSubscriptionLayout(width, height, initial.maxScrollOffset)
            assertEquals(initial.maxScrollOffset, scrolled.scrollOffset)
            if (initial.maxScrollOffset > 0f) {
                assertEquals(viewport.bottom, scrolled.manageButton.bottom, absoluteTolerance = 0.01f)
                assertTrue(scrolled.restoreButton.bottom > scrolled.manageButton.top)
            } else {
                assertEquals(
                    (viewport.top + viewport.bottom) / 2f,
                    (scrolled.hero.top + scrolled.manageButton.bottom) / 2f,
                    absoluteTolerance = 0.01f
                )
            }
            assertEquals(
                initial.maxScrollOffset,
                premiumSubscriptionLayout(width, height, Float.MAX_VALUE).scrollOffset
            )
        }
    }

    @Test
    fun `yearly savings use only comparable actual billing prices`() {
        val monthly = SubscriptionOffer(
            basePlanId = SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
            localizedPrice = "\$1.00",
            priceAmountMicros = 1_000_000L,
            currencyCode = "USD",
            billingPeriod = "P1M"
        )
        val yearly = SubscriptionOffer(
            basePlanId = SubscriptionEntitlement.YEARLY_BASE_PLAN_ID,
            localizedPrice = "\$8.00",
            priceAmountMicros = 8_000_000L,
            currencyCode = "USD",
            billingPeriod = "P1Y"
        )

        assertEquals(33, yearlySubscriptionSavingsPercent(monthly, yearly))
        assertNull(yearlySubscriptionSavingsPercent(monthly, yearly.copy(currencyCode = "EUR")))
        assertNull(yearlySubscriptionSavingsPercent(monthly, yearly.copy(billingPeriod = "P1M")))
        assertNull(yearlySubscriptionSavingsPercent(monthly, yearly.copy(priceAmountMicros = 12_000_000L)))
        assertNull(yearlySubscriptionSavingsPercent(monthly.copy(priceAmountMicros = null), yearly))
    }

    @Test
    fun `plan selection falls back to available offers and honors active entitlement`() {
        val monthly = SubscriptionOffer(
            basePlanId = SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
            localizedPrice = "\$1.00"
        )
        val yearly = SubscriptionOffer(
            basePlanId = SubscriptionEntitlement.YEARLY_BASE_PLAN_ID,
            localizedPrice = "\$8.00"
        )
        assertNull(selectedSubscriptionBasePlanId(null, emptyList()))
        assertEquals(
            SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
            selectedSubscriptionBasePlanId(null, listOf(monthly))
        )
        assertEquals(
            SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
            selectedSubscriptionBasePlanId(
                SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
                listOf(monthly, yearly)
            )
        )

        val activeYearlyEntitlement = SubscriptionEntitlement(
            state = SubscriptionEntitlementState.ACTIVE,
            productId = SubscriptionEntitlement.PRODUCT_ID,
            basePlanId = SubscriptionEntitlement.YEARLY_BASE_PLAN_ID,
            expiryTimeMillis = System.currentTimeMillis() + 60_000L,
            lastVerifiedTimeMillis = System.currentTimeMillis()
        )
        assertEquals(
            SubscriptionEntitlement.YEARLY_BASE_PLAN_ID,
            selectedSubscriptionBasePlanId(
                SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
                listOf(monthly, yearly),
                activeYearlyEntitlement
            )
        )
        assertTrue(isSubscriptionOperationBusy(SubscriptionOperation.LOADING))
        assertFalse(isSubscriptionOperationBusy(SubscriptionOperation.ERROR))
    }

    @Test
    fun `premium Icons8 assets are registered for runtime loading`() {
        assertTrue(
            listOf(
                "ui/icons/premium/remove-ads.png",
                "ui/icons/premium/infinity.png",
                "ui/icons/premium/crown.png",
                "ui/icons/premium/crown-gold.png"
            ).all { it in UiAssetCatalog.assetPaths }
        )
    }
}
