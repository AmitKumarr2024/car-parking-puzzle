package com.traffic.escape.compat.subscription

import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt

enum class SubscriptionEntitlementState {
    ACTIVE,
    IN_GRACE_PERIOD,
    CANCELED_BUT_ACTIVE,
    EXPIRED,
    ON_HOLD,
    PAUSED,
    PENDING,
    UNKNOWN
}

data class SubscriptionEntitlement(
    val state: SubscriptionEntitlementState = SubscriptionEntitlementState.UNKNOWN,
    val productId: String? = null,
    val basePlanId: String? = null,
    val expiryTimeMillis: Long? = null,
    val lastVerifiedTimeMillis: Long? = null,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    init {
        require(schemaVersion > 0)
    }

    fun grantsAdFree(nowMillis: Long = System.currentTimeMillis()): Boolean =
        state in AD_FREE_STATES &&
            productId == PRODUCT_ID &&
            basePlanId in SUPPORTED_BASE_PLANS &&
            lastVerifiedTimeMillis?.let {
                it > 0L && it <= nowMillis + MAX_VERIFICATION_CLOCK_SKEW_MILLIS
            } == true &&
            expiryTimeMillis?.let { it > nowMillis } == true

    companion object {
        const val PRODUCT_ID = "ad_free_premium"
        const val MONTHLY_BASE_PLAN_ID = "monthly"
        const val YEARLY_BASE_PLAN_ID = "yearly"
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAX_VERIFICATION_CLOCK_SKEW_MILLIS = 5 * 60 * 1000L

        val SUPPORTED_BASE_PLANS = setOf(
            MONTHLY_BASE_PLAN_ID,
            YEARLY_BASE_PLAN_ID
        )

        private val AD_FREE_STATES = setOf(
            SubscriptionEntitlementState.ACTIVE,
            SubscriptionEntitlementState.IN_GRACE_PERIOD,
            SubscriptionEntitlementState.CANCELED_BUT_ACTIVE
        )
    }
}

data class SubscriptionOffer(
    val basePlanId: String,
    val localizedPrice: String,
    val priceAmountMicros: Long? = null,
    val currencyCode: String? = null,
    val billingPeriod: String? = null
)

internal fun yearlySubscriptionSavingsPercent(
    monthlyOffer: SubscriptionOffer?,
    yearlyOffer: SubscriptionOffer?
): Int? {
    val monthly = monthlyOffer ?: return null
    val yearly = yearlyOffer ?: return null
    if (monthly.billingPeriod != "P1M" || yearly.billingPeriod != "P1Y") return null
    if (monthly.currencyCode.isNullOrBlank() ||
        !monthly.currencyCode.equals(yearly.currencyCode, ignoreCase = true)
    ) {
        return null
    }

    val monthlyPrice = monthly.priceAmountMicros?.takeIf { it > 0L } ?: return null
    val yearlyPrice = yearly.priceAmountMicros?.takeIf { it > 0L } ?: return null
    val twelveMonthlyPayments = monthlyPrice.toDouble() * 12.0
    if (yearlyPrice.toDouble() >= twelveMonthlyPayments) return null

    val savingsPercent =
        ((twelveMonthlyPayments - yearlyPrice.toDouble()) / twelveMonthlyPayments * 100.0)
            .roundToInt()
    return savingsPercent.takeIf { it > 0 }
}

enum class SubscriptionOperation {
    IDLE,
    LOADING,
    PURCHASING,
    RESTORING,
    VERIFYING,
    ERROR
}

data class SubscriptionUiState(
    val entitlement: SubscriptionEntitlement = SubscriptionEntitlement(),
    val offers: List<SubscriptionOffer> = emptyList(),
    val operation: SubscriptionOperation = SubscriptionOperation.IDLE,
    val message: String? = null
)

interface SubscriptionEntitlementSource {
    val currentEntitlement: SubscriptionEntitlement

    fun addEntitlementListener(listener: (SubscriptionEntitlement) -> Unit): AutoCloseable
}

class MutableSubscriptionEntitlementSource(
    initialEntitlement: SubscriptionEntitlement = SubscriptionEntitlement()
) : SubscriptionEntitlementSource {
    private val listeners = CopyOnWriteArrayList<(SubscriptionEntitlement) -> Unit>()

    @Volatile
    override var currentEntitlement: SubscriptionEntitlement = initialEntitlement
        private set

    override fun addEntitlementListener(
        listener: (SubscriptionEntitlement) -> Unit
    ): AutoCloseable {
        listeners += listener
        return AutoCloseable { listeners -= listener }
    }

    fun update(entitlement: SubscriptionEntitlement) {
        if (currentEntitlement == entitlement) return
        currentEntitlement = entitlement
        listeners.forEach { it(entitlement) }
    }
}

object NoSubscriptionEntitlement : SubscriptionEntitlementSource {
    override val currentEntitlement: SubscriptionEntitlement =
        SubscriptionEntitlement()

    override fun addEntitlementListener(
        listener: (SubscriptionEntitlement) -> Unit
    ): AutoCloseable = AutoCloseable {}
}

class SubscriptionPurchaseCallbackGate {
    private val inFlightTokenHashes = mutableSetOf<String>()
    private val verifiedTokenHashes = mutableSetOf<String>()

    @Synchronized
    fun tryBegin(tokenHash: String): Boolean {
        require(tokenHash.isNotBlank())
        return tokenHash !in verifiedTokenHashes && inFlightTokenHashes.add(tokenHash)
    }

    @Synchronized
    fun complete(tokenHash: String, verificationSucceeded: Boolean) {
        inFlightTokenHashes.remove(tokenHash)
        if (verificationSucceeded) verifiedTokenHashes.add(tokenHash)
    }
}

interface SubscriptionManager : SubscriptionEntitlementSource {
    val uiState: SubscriptionUiState

    fun refresh()

    fun purchase(basePlanId: String)

    fun restorePurchases()

    fun openSubscriptionManagement()
}
