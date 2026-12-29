package com.traffic.escape.compat

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.traffic.escape.compat.subscription.MutableSubscriptionEntitlementSource
import com.traffic.escape.compat.subscription.SubscriptionEntitlement
import com.traffic.escape.compat.subscription.SubscriptionEntitlementState
import com.traffic.escape.compat.subscription.SubscriptionManager
import com.traffic.escape.compat.subscription.SubscriptionOffer
import com.traffic.escape.compat.subscription.SubscriptionOperation
import com.traffic.escape.compat.subscription.SubscriptionPurchaseCallbackGate
import com.traffic.escape.compat.subscription.SubscriptionUiState
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

internal class AndroidSubscriptionManager(
    private val activity: Activity,
    apiBaseUrl: String
) : SubscriptionManager, PurchasesUpdatedListener {
    private val apiBaseUrl = apiBaseUrl.trim().trimEnd('/')
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cache = AndroidSubscriptionEntitlementCache(activity)
    private val cached = cache.load()
    private var cachedPurchaseTokenHash = cached.purchaseTokenHash
    private val entitlementSource = MutableSubscriptionEntitlementSource(cached.entitlement)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "subscription-verification").apply { isDaemon = true }
    }
    private val processingTokens = ConcurrentHashMap.newKeySet<String>()
    private val purchaseCallbackGate = SubscriptionPurchaseCallbackGate()
    private val billingClient = BillingClient.newBuilder(activity.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()
    private val productDetailsByBasePlan =
        mutableMapOf<String, Pair<ProductDetails, ProductDetails.SubscriptionOfferDetails>>()
    private val connectivityManager =
        activity.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    @Volatile
    override var uiState = SubscriptionUiState(entitlement = cached.entitlement)
        private set
    @Volatile
    private var internetAvailable = false
    @Volatile
    private var destroyed = false
    private var started = false
    private var billingConnecting = false
    private var billingReconnectAttempt = 0
    private var billingReconnectRunnable: Runnable? = null
    private var verificationRetryAttempt = 0
    private var verificationRetryRunnable: Runnable? = null
    private var entitlementExpiryRunnable: Runnable? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastRefreshMillis = 0L
    private var pendingRefreshSource = PURCHASE_SOURCE_LAUNCH

    override val currentEntitlement: SubscriptionEntitlement
        get() = entitlementSource.currentEntitlement

    init {
        scheduleEntitlementExpiry()
    }

    fun start() {
        runOnMainThread {
            if (destroyed || started) return@runOnMainThread
            started = true
            registerNetworkCallback()
            internetAvailable = hasValidatedInternet()
            refreshPurchases(force = true, source = PURCHASE_SOURCE_LAUNCH)
        }
    }

    fun onHostResume() {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            expireEntitlementIfNeeded()
            updateConnectivity()
            refreshPurchases(force = false, source = PURCHASE_SOURCE_LAUNCH)
        }
    }

    fun onHostDestroyed() {
        if (destroyed) return
        destroyed = true
        entitlementExpiryRunnable?.let(mainHandler::removeCallbacks)
        entitlementExpiryRunnable = null
        billingReconnectRunnable?.let(mainHandler::removeCallbacks)
        billingReconnectRunnable = null
        verificationRetryRunnable?.let(mainHandler::removeCallbacks)
        verificationRetryRunnable = null
        networkCallback?.let { callback ->
            try {
                connectivityManager?.unregisterNetworkCallback(callback)
            } catch (failure: RuntimeException) {
                Log.w(TAG, "Unable to unregister subscription network callback.", failure)
            }
        }
        networkCallback = null
        billingClient.endConnection()
        executor.shutdownNow()
    }

    override fun addEntitlementListener(
        listener: (SubscriptionEntitlement) -> Unit
    ): AutoCloseable = entitlementSource.addEntitlementListener(listener)

    override fun refresh() {
        refreshPurchases(force = true, source = PURCHASE_SOURCE_LAUNCH)
    }

    override fun purchase(basePlanId: String) {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            if (basePlanId !in SubscriptionEntitlement.SUPPORTED_BASE_PLANS) {
                updateUi(operation = SubscriptionOperation.ERROR, message = "That plan is unavailable.")
                return@runOnMainThread
            }
            if (!isValidApiBaseUrl()) {
                updateUi(
                    operation = SubscriptionOperation.ERROR,
                    message = "Purchases are unavailable until subscription verification is configured."
                )
                return@runOnMainThread
            }
            if (currentEntitlement.grantsAdFree()) {
                updateUi(
                    operation = SubscriptionOperation.IDLE,
                    message = "Ad-free access is already active. Manage it in Google Play."
                )
                return@runOnMainThread
            }
            if (!internetAvailable) {
                updateUi(
                    operation = SubscriptionOperation.ERROR,
                    message = "Connect to the internet before starting a subscription."
                )
                return@runOnMainThread
            }
            if (!billingClient.isReady) {
                updateUi(
                    operation = SubscriptionOperation.LOADING,
                    message = "Connecting to Google Play…"
                )
                startBillingConnection()
                return@runOnMainThread
            }
            val (details, offer) = productDetailsByBasePlan[basePlanId]
                ?: run {
                    updateUi(
                        operation = SubscriptionOperation.ERROR,
                        message = "Subscription plans are not available right now."
                    )
                    queryProductDetails()
                    return@runOnMainThread
                }
            val params = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .setOfferToken(offer.offerToken)
                .build()
            val result = billingClient.launchBillingFlow(
                activity,
                BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(listOf(params))
                    .build()
            )
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                updateUi(
                    operation = SubscriptionOperation.PURCHASING,
                    message = "Complete the purchase in Google Play."
                )
            } else {
                setBillingFailure("Google Play could not start the purchase.", result)
            }
        }
    }

    override fun restorePurchases() {
        refreshPurchases(force = true, source = PURCHASE_SOURCE_RESTORE)
    }

    override fun openSubscriptionManagement() {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            val uri = Uri.parse("https://play.google.com/store/account/subscriptions")
                .buildUpon()
                .appendQueryParameter("sku", SubscriptionEntitlement.PRODUCT_ID)
                .appendQueryParameter("package", activity.packageName)
                .build()
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (failure: ActivityNotFoundException) {
                Log.w(TAG, "No app can open Google Play subscription management.", failure)
                updateUi(
                    operation = SubscriptionOperation.ERROR,
                    message = "Subscription management is unavailable on this device."
                )
            }
        }
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?
    ) {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            when (billingResult.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    if (purchases.isNullOrEmpty()) {
                        refreshPurchases(force = true, source = PURCHASE_SOURCE_LAUNCH)
                    } else {
                        processPurchases(purchases, PURCHASE_SOURCE_PURCHASE_UPDATE)
                    }
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> updateUi(
                    operation = SubscriptionOperation.IDLE,
                    message = "Purchase cancelled."
                )
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                    updateUi(
                        operation = SubscriptionOperation.RESTORING,
                        message = "Checking your existing subscription."
                    )
                    refreshPurchases(force = true, source = PURCHASE_SOURCE_RESTORE)
                }
                else -> setBillingFailure("Google Play could not complete the purchase.", billingResult)
            }
        }
    }

    private fun refreshPurchases(force: Boolean, source: String) {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            val now = System.currentTimeMillis()
            if (!force && now - lastRefreshMillis < PURCHASE_REFRESH_COOLDOWN_MILLIS) return@runOnMainThread
            lastRefreshMillis = now
            pendingRefreshSource = source
            expireEntitlementIfNeeded()
            updateUi(
                operation = if (source == PURCHASE_SOURCE_RESTORE) {
                    SubscriptionOperation.RESTORING
                } else {
                    SubscriptionOperation.LOADING
                },
                message = null
            )
            if (billingClient.isReady) {
                queryProductDetails()
                queryOwnedPurchases(source)
            } else {
                startBillingConnection()
            }
        }
    }

    private fun startBillingConnection() {
        if (destroyed || billingConnecting || billingClient.isReady) return
        billingConnecting = true
        try {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    billingConnecting = false
                    if (destroyed) return
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        billingReconnectAttempt = 0
                        cancelBillingReconnect()
                        queryProductDetails()
                        queryOwnedPurchases(pendingRefreshSource)
                    } else {
                        setBillingFailure("Google Play is unavailable.", result)
                        scheduleBillingReconnect()
                    }
                }

                override fun onBillingServiceDisconnected() {
                    billingConnecting = false
                    if (!destroyed) scheduleBillingReconnect()
                }
            })
        } catch (failure: RuntimeException) {
            billingConnecting = false
            Log.e(TAG, "Unable to connect to Google Play Billing.", failure)
            updateUi(
                operation = SubscriptionOperation.ERROR,
                message = "Google Play is temporarily unavailable."
            )
            scheduleBillingReconnect()
        }
    }

    private fun queryProductDetails() {
        if (destroyed || !billingClient.isReady) return
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(SubscriptionEntitlement.PRODUCT_ID)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        try {
            billingClient.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder()
                    .setProductList(listOf(product))
                    .build()
            ) { result, queryResult ->
                if (destroyed) return@queryProductDetailsAsync
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    setBillingFailure("Subscription plans could not be loaded.", result)
                    return@queryProductDetailsAsync
                }
                val details = queryResult.productDetailsList
                    .firstOrNull { it.productId == SubscriptionEntitlement.PRODUCT_ID }
                productDetailsByBasePlan.clear()
                val offers = details?.subscriptionOfferDetails.orEmpty()
                    .filter { it.offerId == null }
                    .mapNotNull { offer ->
                        val basePlanId = offer.basePlanId
                        val pricingPhase = offer.pricingPhases.pricingPhaseList.lastOrNull()
                            ?: return@mapNotNull null
                        val price = pricingPhase.formattedPrice
                        if (
                            basePlanId !in SubscriptionEntitlement.SUPPORTED_BASE_PLANS ||
                            price.isNullOrBlank()
                        ) {
                            null
                        } else {
                            if (details != null) {
                                productDetailsByBasePlan[basePlanId] = details to offer
                            }
                            SubscriptionOffer(
                                basePlanId = basePlanId,
                                localizedPrice = price,
                                priceAmountMicros = pricingPhase.priceAmountMicros,
                                currencyCode = pricingPhase.priceCurrencyCode,
                                billingPeriod = pricingPhase.billingPeriod
                            )
                        }
                    }
                    .sortedBy { planOrder(it.basePlanId) }
                updateUi(
                    operation = if (uiState.operation == SubscriptionOperation.LOADING) {
                        SubscriptionOperation.IDLE
                    } else {
                        uiState.operation
                    },
                    message = if (offers.isEmpty()) {
                        "Subscription plans are not available right now."
                    } else if (!isValidApiBaseUrl()) {
                        "Purchases are unavailable until subscription verification is configured."
                    } else {
                        uiState.message
                    },
                    offers = offers
                )
            }
        } catch (failure: RuntimeException) {
            Log.e(TAG, "Unable to load Google Play subscription details.", failure)
            updateUi(
                operation = SubscriptionOperation.ERROR,
                message = "Subscription plans could not be loaded."
            )
        }
    }

    private fun queryOwnedPurchases(source: String) {
        if (destroyed || !billingClient.isReady) return
        try {
            billingClient.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder()
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
            ) { result, purchases ->
                if (destroyed) return@queryPurchasesAsync
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    setBillingFailure("Google Play purchases could not be refreshed.", result)
                    return@queryPurchasesAsync
                }
                processPurchases(purchases, source)
            }
        } catch (failure: RuntimeException) {
            Log.e(TAG, "Unable to query owned subscriptions.", failure)
            updateUi(
                operation = SubscriptionOperation.ERROR,
                message = "Purchases could not be refreshed."
            )
        }
    }

    private fun processPurchases(purchases: List<Purchase>, source: String) {
        val matching = purchases.filter { purchase ->
            purchase.productsList.any { product ->
                product.productId == SubscriptionEntitlement.PRODUCT_ID
            }
        }
        val purchased = matching.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        if (purchased.isNotEmpty()) {
            purchased.forEach { processPurchaseToken(it.purchaseToken, source) }
            return
        }
        if (matching.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
            updateUi(
                operation = SubscriptionOperation.IDLE,
                message = "Payment is pending. Ad-free access starts after Google confirms payment."
            )
            return
        }
        if (matching.isEmpty() && internetAvailable && currentEntitlement.grantsAdFree()) {
            updateEntitlement(
                SubscriptionEntitlement(
                    state = SubscriptionEntitlementState.UNKNOWN,
                    lastVerifiedTimeMillis = currentEntitlement.lastVerifiedTimeMillis
                ),
                tokenHash = null
            )
        }
        updateUi(
            operation = SubscriptionOperation.IDLE,
            message = if (source == PURCHASE_SOURCE_RESTORE) {
                "No subscription was found for the current Google Play account."
            } else {
                uiState.message
            }
        )
    }

    private fun processPurchaseToken(token: String, source: String) {
        if (destroyed || token.isBlank()) return
        val tokenHash = hashToken(token)
        val isPurchaseUpdate = source == PURCHASE_SOURCE_PURCHASE_UPDATE
        if (isPurchaseUpdate && !purchaseCallbackGate.tryBegin(tokenHash)) return
        if (!processingTokens.add(tokenHash)) {
            if (isPurchaseUpdate) purchaseCallbackGate.complete(tokenHash, false)
            return
        }
        if (!internetAvailable) {
            processingTokens.remove(tokenHash)
            if (isPurchaseUpdate) purchaseCallbackGate.complete(tokenHash, false)
            updateUi(
                operation = SubscriptionOperation.IDLE,
                message = "Offline. Verified access remains available until its saved expiry."
            )
            return
        }
        if (!isValidApiBaseUrl()) {
            processingTokens.remove(tokenHash)
            if (isPurchaseUpdate) purchaseCallbackGate.complete(tokenHash, false)
            updateUi(
                operation = SubscriptionOperation.ERROR,
                message = "Subscription verification is not configured."
            )
            return
        }

        updateUi(
            operation = SubscriptionOperation.VERIFYING,
            message = "Verifying subscription with Google Play."
        )
        try {
            executor.execute {
                var verificationSucceeded = false
                try {
                    val entitlement = requestBackendVerification(token, source)
                    verificationSucceeded = true
                    runOnMainThread {
                        if (!destroyed) {
                            verificationRetryAttempt = 0
                            cancelVerificationRetry()
                            updateEntitlement(entitlement, tokenHash)
                            updateUi(
                                operation = SubscriptionOperation.IDLE,
                                message = if (entitlement.grantsAdFree()) {
                                    "Ad-free access is active."
                                } else {
                                    "The subscription is not currently active."
                                }
                            )
                        }
                    }
                } catch (failure: SubscriptionApiException) {
                    Log.w(TAG, "Subscription verification failed with HTTP ${failure.statusCode}.")
                    runOnMainThread {
                        if (!destroyed) {
                            if (
                                failure.statusCode == 422 &&
                                cachedPurchaseTokenHash == tokenHash
                            ) {
                                updateEntitlement(
                                    SubscriptionEntitlement(
                                        state = SubscriptionEntitlementState.EXPIRED,
                                        productId = currentEntitlement.productId,
                                        basePlanId = currentEntitlement.basePlanId,
                                        expiryTimeMillis = currentEntitlement.expiryTimeMillis,
                                        lastVerifiedTimeMillis = currentEntitlement.lastVerifiedTimeMillis
                                    ),
                                    tokenHash
                                )
                            }
                            updateUi(
                                operation = SubscriptionOperation.ERROR,
                                message = if (failure.statusCode == 422) {
                                    "Google Play could not verify this purchase."
                                } else {
                                    "Verification is temporarily unavailable. Your saved access has not been changed."
                                }
                            )
                            if (failure.statusCode >= 500 && internetAvailable) {
                                scheduleVerificationRetry()
                            }
                        }
                    }
                } catch (failure: Exception) {
                    Log.w(TAG, "Subscription verification is temporarily unavailable.", failure)
                    runOnMainThread {
                        if (!destroyed) {
                            updateUi(
                                operation = SubscriptionOperation.ERROR,
                                message = "Verification is temporarily unavailable. Your saved access has not been changed."
                            )
                            if (internetAvailable) scheduleVerificationRetry()
                        }
                    }
                } finally {
                    processingTokens.remove(tokenHash)
                    if (isPurchaseUpdate) {
                        purchaseCallbackGate.complete(tokenHash, verificationSucceeded)
                    }
                }
            }
        } catch (failure: RejectedExecutionException) {
            processingTokens.remove(tokenHash)
            if (isPurchaseUpdate) purchaseCallbackGate.complete(tokenHash, false)
            Log.w(TAG, "Subscription verification executor is shutting down.", failure)
            updateUi(
                operation = SubscriptionOperation.ERROR,
                message = "Subscription verification is temporarily unavailable."
            )
        }
    }

    private fun requestBackendVerification(token: String, source: String): SubscriptionEntitlement {
        val cachedHash = cachedPurchaseTokenHash
        val useStatusEndpoint =
            source != PURCHASE_SOURCE_PURCHASE_UPDATE && cachedHash == hashToken(token)
        val endpoint = if (useStatusEndpoint) {
            "$apiBaseUrl/api/subscription/status"
        } else {
            "$apiBaseUrl/api/subscription/verify"
        }
        val connection = URL(endpoint).openConnection() as? HttpsURLConnection
            ?: throw IOException("The subscription endpoint must use HTTPS.")
        try {
            connection.connectTimeout = HTTP_TIMEOUT_MILLIS
            connection.readTimeout = HTTP_TIMEOUT_MILLIS
            connection.useCaches = false
            connection.requestMethod = if (useStatusEndpoint) "GET" else "POST"
            connection.setRequestProperty("Accept", "application/json")
            if (useStatusEndpoint) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            } else {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val body = JSONObject()
                    .put("purchaseToken", token)
                    .put("productId", SubscriptionEntitlement.PRODUCT_ID)
                    .put(
                        "purchaseContext",
                        JSONObject()
                            .put("packageName", activity.packageName)
                            .put("source", source)
                    )
                    .toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: "{}"
            if (statusCode !in 200..299) throw SubscriptionApiException(statusCode)
            val payload = JSONObject(responseBody).getJSONObject("entitlement")
            val state = SubscriptionEntitlementState.valueOf(payload.getString("state"))
            val productId = payload.optString("productId").takeUnless { it.isBlank() || it == "null" }
            val basePlanId = payload.optString("basePlanId").takeUnless { it.isBlank() || it == "null" }
            val expiry = payload.optLong("expiryTimeMillis")
                .takeIf { payload.has("expiryTimeMillis") && !payload.isNull("expiryTimeMillis") }
            val verifiedAt = payload.optLong("lastVerifiedTimeMillis")
                .takeIf { payload.has("lastVerifiedTimeMillis") && !payload.isNull("lastVerifiedTimeMillis") }
            return if (
                productId == SubscriptionEntitlement.PRODUCT_ID &&
                basePlanId in SubscriptionEntitlement.SUPPORTED_BASE_PLANS
            ) {
                SubscriptionEntitlement(
                    state = state,
                    productId = productId,
                    basePlanId = basePlanId,
                    expiryTimeMillis = expiry,
                    lastVerifiedTimeMillis = verifiedAt,
                    schemaVersion = payload.optInt(
                        "schemaVersion",
                        SubscriptionEntitlement.CURRENT_SCHEMA_VERSION
                    )
                )
            } else {
                SubscriptionEntitlement(
                    state = SubscriptionEntitlementState.UNKNOWN,
                    lastVerifiedTimeMillis = verifiedAt
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun updateEntitlement(entitlement: SubscriptionEntitlement, tokenHash: String?) {
        entitlementSource.update(entitlement)
        cache.save(entitlement, tokenHash)
        cachedPurchaseTokenHash = tokenHash
        scheduleEntitlementExpiry()
        updateUi(entitlement = entitlement)
    }

    private fun scheduleEntitlementExpiry() {
        entitlementExpiryRunnable?.let(mainHandler::removeCallbacks)
        entitlementExpiryRunnable = null
        val entitlement = currentEntitlement
        if (!entitlement.grantsAdFree()) return
        val expiry = entitlement.expiryTimeMillis ?: return
        val runnable = Runnable {
            entitlementExpiryRunnable = null
            expireEntitlementIfNeeded()
        }
        entitlementExpiryRunnable = runnable
        mainHandler.postDelayed(
            runnable,
            (expiry - System.currentTimeMillis()).coerceAtLeast(1L)
        )
    }

    private fun expireEntitlementIfNeeded() {
        val entitlement = currentEntitlement
        val expiry = entitlement.expiryTimeMillis ?: return
        if (
            entitlement.state in ENTITLED_STATES &&
            expiry <= System.currentTimeMillis()
        ) {
            updateEntitlement(
                entitlement.copy(state = SubscriptionEntitlementState.EXPIRED),
                cachedPurchaseTokenHash
            )
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null || connectivityManager == null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = updateConnectivity()

            override fun onLost(network: Network) = updateConnectivity()

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) = updateConnectivity()
        }
        try {
            connectivityManager.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                callback
            )
            networkCallback = callback
        } catch (failure: RuntimeException) {
            Log.e(TAG, "Unable to monitor subscription network availability.", failure)
        }
    }

    private fun updateConnectivity() {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            val wasAvailable = internetAvailable
            internetAvailable = hasValidatedInternet()
            if (!wasAvailable && internetAvailable) {
                refreshPurchases(force = true, source = PURCHASE_SOURCE_RESTORE)
            }
        }
    }

    private fun hasValidatedInternet(): Boolean {
        val manager = connectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun scheduleBillingReconnect() {
        if (destroyed || billingReconnectRunnable != null) return
        val delay = minOf(
            MAX_BILLING_RECONNECT_DELAY_MILLIS,
            INITIAL_BILLING_RECONNECT_DELAY_MILLIS shl billingReconnectAttempt.coerceAtMost(5)
        )
        billingReconnectAttempt = (billingReconnectAttempt + 1).coerceAtMost(5)
        val retry = Runnable {
            billingReconnectRunnable = null
            startBillingConnection()
        }
        billingReconnectRunnable = retry
        mainHandler.postDelayed(retry, delay)
    }

    private fun cancelBillingReconnect() {
        billingReconnectRunnable?.let(mainHandler::removeCallbacks)
        billingReconnectRunnable = null
    }

    private fun scheduleVerificationRetry() {
        if (
            destroyed ||
            verificationRetryRunnable != null ||
            verificationRetryAttempt >= MAX_VERIFICATION_RETRIES
        ) {
            return
        }
        val delay = minOf(
            MAX_VERIFICATION_RETRY_DELAY_MILLIS,
            INITIAL_VERIFICATION_RETRY_DELAY_MILLIS shl verificationRetryAttempt
        )
        verificationRetryAttempt++
        val retry = Runnable {
            verificationRetryRunnable = null
            refreshPurchases(force = true, source = PURCHASE_SOURCE_LAUNCH)
        }
        verificationRetryRunnable = retry
        mainHandler.postDelayed(retry, delay)
    }

    private fun cancelVerificationRetry() {
        verificationRetryRunnable?.let(mainHandler::removeCallbacks)
        verificationRetryRunnable = null
    }

    private fun setBillingFailure(message: String, result: BillingResult) {
        Log.w(TAG, "$message Response code: ${result.responseCode}")
        updateUi(operation = SubscriptionOperation.ERROR, message = message)
    }

    private fun updateUi(
        operation: SubscriptionOperation = uiState.operation,
        message: String? = uiState.message,
        offers: List<SubscriptionOffer> = uiState.offers,
        entitlement: SubscriptionEntitlement = currentEntitlement
    ) {
        uiState = SubscriptionUiState(
            entitlement = entitlement,
            offers = offers,
            operation = operation,
            message = message
        )
    }

    private fun isValidApiBaseUrl(): Boolean {
        if (apiBaseUrl.isBlank()) return false
        return try {
            val uri = Uri.parse(apiBaseUrl)
            uri.scheme == "https" && !uri.host.isNullOrBlank()
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun runOnMainThread(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else if (!activity.isFinishing && !activity.isDestroyed) {
            activity.runOnUiThread(action)
        }
    }

    private fun hashToken(token: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun planOrder(basePlanId: String): Int =
        if (basePlanId == SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID) 0 else 1

    private class SubscriptionApiException(val statusCode: Int) :
        IOException("Subscription API returned HTTP $statusCode.")

    private companion object {
        const val TAG = "SubscriptionManager"
        const val HTTP_TIMEOUT_MILLIS = 8_000
        const val PURCHASE_REFRESH_COOLDOWN_MILLIS = 5 * 60 * 1000L
        const val INITIAL_BILLING_RECONNECT_DELAY_MILLIS = 5_000L
        const val MAX_BILLING_RECONNECT_DELAY_MILLIS = 60_000L
        const val INITIAL_VERIFICATION_RETRY_DELAY_MILLIS = 15_000L
        const val MAX_VERIFICATION_RETRY_DELAY_MILLIS = 120_000L
        const val MAX_VERIFICATION_RETRIES = 5
        const val PURCHASE_SOURCE_LAUNCH = "launch"
        const val PURCHASE_SOURCE_RESTORE = "restore"
        const val PURCHASE_SOURCE_PURCHASE_UPDATE = "purchase_update"
        val ENTITLED_STATES = setOf(
            SubscriptionEntitlementState.ACTIVE,
            SubscriptionEntitlementState.IN_GRACE_PERIOD,
            SubscriptionEntitlementState.CANCELED_BUT_ACTIVE
        )
    }
}
