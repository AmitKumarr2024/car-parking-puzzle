package com.traffic.escape.compat

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import android.os.Handler
import android.os.Looper
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.OnUserEarnedRewardListener
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.traffic.escape.compat.ads.AdLoadRetryPolicy
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.InterstitialAdAvailability
import com.traffic.escape.compat.ads.InterstitialAdResult
import com.traffic.escape.compat.ads.InterstitialAdsGateway
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdCallbackGate
import com.traffic.escape.compat.ads.RewardedAdResult
import java.util.concurrent.atomic.AtomicBoolean

class AndroidDailyRewardAds(
    private val activity: Activity
) : DailyRewardAdsGateway, InterstitialAdsGateway {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val loadRetryPolicy = AdLoadRetryPolicy()
    private val interstitialRetryPolicy = AdLoadRetryPolicy()
    @Volatile
    private var adAvailability = RewardedAdAvailability.DISABLED
    @Volatile
    private var internetAvailable = false
    @Volatile
    private var adsAllowed = true
    @Volatile
    private var privacyOptionsAreRequired = false
    private var consentInformation: ConsentInformation? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var rewardedAd: RewardedAd? = null
    @Volatile
    private var interstitialAd: InterstitialAd? = null
    @Volatile
    private var interstitialLoadedAtMillis = 0L
    @Volatile
    private var interstitialAvailability = InterstitialAdAvailability.DISABLED
    private val fullscreenPresentationReserved = AtomicBoolean(false)
    private var started = false
    @Volatile
    private var hostResumed = false
    private var consentRequestInProgress = false
    private var consentFormInProgress = false
    private var sdkInitializationStarted = false
    private var sdkInitialized = false
    private var adLoadInProgress = false
    private var interstitialLoadInProgress = false
    private var adPresentationInProgress = false
    private var destroyed = false
    private var retryRunnable: Runnable? = null
    private var interstitialRetryRunnable: Runnable? = null
    private var consentUpdateGeneration = 0L
    private var sdkInitializationGeneration = 0L
    private var rewardedLoadGeneration = 0L
    private var interstitialLoadGeneration = 0L
    private var consentTimeoutRunnable: Runnable? = null
    private var sdkInitializationTimeoutRunnable: Runnable? = null
    private var rewardedLoadTimeoutRunnable: Runnable? = null
    private var interstitialLoadTimeoutRunnable: Runnable? = null
    private var adRequestsReadyListener: ((Boolean) -> Unit)? = null

    fun setAdRequestsReadyListener(listener: (Boolean) -> Unit) {
        adRequestsReadyListener = listener
        runOnMainThread { notifyAdRequestsReady() }
    }

    fun start() {
        runOnMainThread {
            if (destroyed || started) return@runOnMainThread
            started = true
            if (BuildConfig.ADMOB_APP_ID.isBlank() ||
                (BuildConfig.ADMOB_REWARDED_AD_UNIT_ID.isBlank() &&
                    BuildConfig.ADMOB_BANNER_AD_UNIT_ID.isBlank() &&
                    BuildConfig.ADMOB_INTERSTITIAL_AD_UNIT_ID.isBlank())
            ) {
                adAvailability = RewardedAdAvailability.DISABLED
                notifyAdRequestsReady()
                return@runOnMainThread
            }

            registerNetworkCallback()
            updateConnectivity()
        }
    }

    override fun availability(): RewardedAdAvailability = adAvailability

    override fun interstitialAvailability(): InterstitialAdAvailability {
        if (interstitialAvailability == InterstitialAdAvailability.READY &&
            System.currentTimeMillis() - interstitialLoadedAtMillis >= INTERSTITIAL_CACHE_MAX_AGE_MILLIS
        ) {
            runOnMainThread {
                if (interstitialAvailability == InterstitialAdAvailability.READY &&
                    System.currentTimeMillis() - interstitialLoadedAtMillis >=
                    INTERSTITIAL_CACHE_MAX_AGE_MILLIS
                ) {
                    interstitialAd = null
                    interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
                    loadInterstitialAd()
                }
            }
            return InterstitialAdAvailability.UNAVAILABLE
        }
        return interstitialAvailability
    }

    override fun setInterstitialAdsAllowed(allowed: Boolean) = setAdsAllowed(allowed)

    override fun showInterstitial(
        onImpression: () -> Unit,
        onFinished: (InterstitialAdResult) -> Unit
    ) {
        if (destroyed || !adsAllowed || activity.isFinishing || activity.isDestroyed ||
            !hostResumed ||
            !fullscreenPresentationReserved.compareAndSet(false, true)
        ) {
            onFinished(InterstitialAdResult.UNAVAILABLE)
            return
        }
        runOnMainThread(
            action = {
                if (destroyed || !adsAllowed || !hostResumed || !canRequestAds() ||
                    activity.isFinishing || activity.isDestroyed || adPresentationInProgress
                ) {
                    fullscreenPresentationReserved.set(false)
                    onFinished(InterstitialAdResult.UNAVAILABLE)
                    return@runOnMainThread
                }
                val ad = interstitialAd
                if (ad == null || interstitialAvailability() != InterstitialAdAvailability.READY) {
                    fullscreenPresentationReserved.set(false)
                    loadInterstitialAd()
                    onFinished(InterstitialAdResult.UNAVAILABLE)
                    return@runOnMainThread
                }

                interstitialAd = null
                interstitialAvailability = InterstitialAdAvailability.LOADING
                adPresentationInProgress = true
                val finishDelivered = AtomicBoolean(false)
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdImpression() {
                        try {
                            onImpression()
                        } catch (failure: RuntimeException) {
                            Log.e(TAG, "Interstitial impression callback failed.", failure)
                        }
                    }

                    override fun onAdDismissedFullScreenContent() {
                        if (finishDelivered.compareAndSet(false, true)) {
                            finishInterstitialPresentation(
                                onFinished,
                                InterstitialAdResult.DISMISSED
                            )
                        }
                    }

                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        Log.w(TAG, "Interstitial failed to show: ${adError.message}")
                        if (finishDelivered.compareAndSet(false, true)) {
                            finishInterstitialPresentation(
                                onFinished,
                                InterstitialAdResult.FAILED
                            )
                        }
                    }
                }
                try {
                    ad.show(activity)
                } catch (failure: RuntimeException) {
                    Log.e(TAG, "Unable to present interstitial ad.", failure)
                    if (finishDelivered.compareAndSet(false, true)) {
                        finishInterstitialPresentation(onFinished, InterstitialAdResult.FAILED)
                    }
                }
            },
            onRejected = {
                fullscreenPresentationReserved.set(false)
                onFinished(InterstitialAdResult.UNAVAILABLE)
            }
        )
    }

    override fun showDailyReward(onResult: (RewardedAdResult) -> Unit) =
        showRewardedAd(onResult)

    override fun showGameplayReward(onResult: (RewardedAdResult) -> Unit) =
        showRewardedAd(onResult)

    override fun setAdsAllowed(allowed: Boolean) {
        runOnMainThread {
            if (destroyed || adsAllowed == allowed) return@runOnMainThread
            adsAllowed = allowed
            if (!allowed) {
                rewardedAd = null
                interstitialAd = null
                cancelRetry()
                cancelInterstitialRetry()
                cancelRewardedLoadTimeout()
                cancelInterstitialLoadTimeout()
                rewardedLoadGeneration++
                interstitialLoadGeneration++
                adLoadInProgress = false
                interstitialLoadInProgress = false
                cancelInterstitialRetry()
                adAvailability = RewardedAdAvailability.DISABLED
                interstitialAvailability = InterstitialAdAvailability.DISABLED
                notifyAdRequestsReady()
            } else {
                updateConnectivity()
            }
        }
    }

    private fun showRewardedAd(onResult: (RewardedAdResult) -> Unit) {
        if (destroyed || !adsAllowed || activity.isFinishing || activity.isDestroyed ||
            !hostResumed
        ) {
            onResult(RewardedAdResult.UNAVAILABLE)
            return
        }
        if (!fullscreenPresentationReserved.compareAndSet(false, true)) {
            onResult(RewardedAdResult.UNAVAILABLE)
            return
        }
        runOnMainThread(
            action = {
                if (destroyed || !adsAllowed || !hostResumed || !canRequestAds()) {
                    fullscreenPresentationReserved.set(false)
                    onResult(RewardedAdResult.UNAVAILABLE)
                    return@runOnMainThread
                }
                if (adPresentationInProgress) {
                    fullscreenPresentationReserved.set(false)
                    onResult(RewardedAdResult.UNAVAILABLE)
                    return@runOnMainThread
                }
                val ad = rewardedAd
                if (ad == null) {
                    loadRewardedAd()
                    fullscreenPresentationReserved.set(false)
                    onResult(RewardedAdResult.UNAVAILABLE)
                    return@runOnMainThread
                }

                rewardedAd = null
                adPresentationInProgress = true
                adAvailability = RewardedAdAvailability.LOADING
                val callbackGate = RewardedAdCallbackGate(onResult)
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        callbackGate.onDismissed()
                        finishPresentation()
                    }

                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        Log.w(TAG, "Rewarded ad failed to show: ${adError.message}")
                        callbackGate.onFailedToShow()
                        finishPresentation()
                    }
                }
                try {
                    ad.show(activity, OnUserEarnedRewardListener {
                        callbackGate.onRewardEarned()
                    })
                } catch (failure: RuntimeException) {
                    Log.e(TAG, "Unable to present rewarded ad.", failure)
                    callbackGate.onFailedToShow()
                    finishPresentation()
                }
            },
            onRejected = {
                fullscreenPresentationReserved.set(false)
                onResult(RewardedAdResult.UNAVAILABLE)
            }
        )
    }

    override fun privacyOptionsRequired(): Boolean = privacyOptionsAreRequired

    override fun showPrivacyOptions(onDismissed: (Boolean) -> Unit) {
        if (destroyed || activity.isFinishing || activity.isDestroyed) {
            onDismissed(false)
            return
        }
        runOnMainThread(
            action = {
                if (destroyed || !privacyOptionsAreRequired) {
                    onDismissed(false)
                    return@runOnMainThread
                }
                try {
                    UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                        formError?.let {
                            Log.w(TAG, "Privacy options form failed: ${it.message}")
                        }
                        updatePrivacyOptionsStatus()
                        if (!canRequestAds()) {
                            rewardedAd = null
                            adAvailability = RewardedAdAvailability.UNAVAILABLE
                            notifyAdRequestsReady()
                        } else {
                            loadRewardedAd()
                            loadInterstitialAd()
                            notifyAdRequestsReady()
                        }
                        onDismissed(formError == null)
                    }
                } catch (failure: RuntimeException) {
                    Log.e(TAG, "Unable to show privacy options.", failure)
                    onDismissed(false)
                }
            },
            onRejected = { onDismissed(false) }
        )
    }

    fun onHostResume() {
        runOnMainThread {
            if (!destroyed) {
                hostResumed = true
                updateConnectivity()
            }
        }
    }

    fun onHostPause() {
        hostResumed = false
    }

    fun onHostDestroyed() {
        if (destroyed) return
        destroyed = true
        hostResumed = false
        cancelRetry()
        cancelConsentTimeout()
        cancelSdkInitializationTimeout()
        cancelRewardedLoadTimeout()
        cancelInterstitialLoadTimeout()
        consentUpdateGeneration++
        sdkInitializationGeneration++
        rewardedLoadGeneration++
        interstitialLoadGeneration++
        networkCallback?.let { callback ->
            try {
                connectivityManager?.unregisterNetworkCallback(callback)
            } catch (failure: RuntimeException) {
                Log.w(TAG, "Unable to unregister network callback.", failure)
            }
        }
        networkCallback = null
        connectivityManager = null
        rewardedAd = null
        interstitialAd = null
        consentInformation = null
        adAvailability = RewardedAdAvailability.DISABLED
        interstitialAvailability = InterstitialAdAvailability.DISABLED
        adRequestsReadyListener = null
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val manager = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (manager == null) {
            Log.e(TAG, "Connectivity service is unavailable; ads will remain optional.")
            return
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = updateConnectivity()

            override fun onLost(network: Network) = updateConnectivity()

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) = updateConnectivity()
        }
        try {
            manager.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                callback
            )
            connectivityManager = manager
            networkCallback = callback
        } catch (failure: RuntimeException) {
            Log.e(TAG, "Unable to monitor network availability.", failure)
        }
    }

    private fun updateConnectivity() {
        runOnMainThread {
            if (destroyed || !started) return@runOnMainThread
            if (!adsAllowed) {
                adAvailability = RewardedAdAvailability.DISABLED
                notifyAdRequestsReady()
                return@runOnMainThread
            }
            val wasAvailable = internetAvailable
            internetAvailable = hasInternetConnection()
            if (!internetAvailable) {
                if (wasAvailable) {
                    cancelRetry()
                    cancelInterstitialRetry()
                }
                if (rewardedAd == null && !adPresentationInProgress) {
                    adAvailability = RewardedAdAvailability.UNAVAILABLE
                }
                if (interstitialAd == null && !adPresentationInProgress) {
                    interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
                }
                notifyAdRequestsReady()
                return@runOnMainThread
            }
            if (!wasAvailable) {
                cancelRetry()
                cancelInterstitialRetry()
                loadRetryPolicy.reset()
                interstitialRetryPolicy.reset()
            }
            if (sdkInitialized && canRequestAds()) {
                if (!wasAvailable || retryRunnable == null) loadRewardedAd()
                if (!wasAvailable || interstitialRetryRunnable == null) loadInterstitialAd()
            } else if (!sdkInitializationStarted) {
                requestConsentAndInitialize()
            }
        }
    }

    private fun hasInternetConnection(): Boolean {
        val manager = connectivityManager
            ?: (activity.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)
            ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun requestConsentAndInitialize() {
        if (destroyed || !internetAvailable || consentRequestInProgress || consentFormInProgress) {
            return
        }
        if (sdkInitialized && canRequestAds()) {
            loadRewardedAd()
            loadInterstitialAd()
            return
        }
        if (sdkInitializationStarted && !sdkInitialized) return

        val information = try {
            UserMessagingPlatform.getConsentInformation(activity)
        } catch (failure: RuntimeException) {
            Log.e(TAG, "Unable to read ad consent information.", failure)
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            scheduleRetry(::requestConsentAndInitialize)
            return
        }
        consentInformation = information
        consentRequestInProgress = true
        val requestId = ++consentUpdateGeneration
        scheduleConsentTimeout(requestId)
        try {
            information.requestConsentInfoUpdate(
                activity,
                ConsentRequestParameters.Builder().build(),
                {
                    if (destroyed || requestId != consentUpdateGeneration) {
                        return@requestConsentInfoUpdate
                    }
                    cancelConsentTimeout()
                    updatePrivacyOptionsStatus()
                    consentFormInProgress = true
                    try {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                            consentFormInProgress = false
                            if (destroyed || requestId != consentUpdateGeneration) {
                                return@loadAndShowConsentFormIfRequired
                            }
                            formError?.let {
                                Log.w(TAG, "Consent form was not shown: ${it.message}")
                            }
                            updatePrivacyOptionsStatus()
                            consentRequestInProgress = false
                            initializeIfPermitted()
                        }
                    } catch (failure: RuntimeException) {
                        consentFormInProgress = false
                        consentRequestInProgress = false
                        Log.e(TAG, "Unable to show the ad consent form.", failure)
                        initializeIfPermitted()
                    }
                },
                { error ->
                    if (destroyed || requestId != consentUpdateGeneration) {
                        return@requestConsentInfoUpdate
                    }
                    cancelConsentTimeout()
                    consentRequestInProgress = false
                    Log.w(TAG, "Consent information update failed: ${error.message}")
                    updatePrivacyOptionsStatus()
                    initializeIfPermitted()
                }
            )
        } catch (failure: RuntimeException) {
            cancelConsentTimeout()
            consentUpdateGeneration++
            consentRequestInProgress = false
            Log.e(TAG, "Unable to request ad consent information.", failure)
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            scheduleRetry(::requestConsentAndInitialize)
        }
    }

    private fun initializeIfPermitted() {
        if (destroyed) return
        if (!internetAvailable || !canRequestAds()) {
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            notifyAdRequestsReady()
            if (internetAvailable) scheduleRetry(::requestConsentAndInitialize)
            return
        }
        if (sdkInitialized || sdkInitializationStarted) return
        sdkInitializationStarted = true
        adAvailability = RewardedAdAvailability.LOADING
        val initializationId = ++sdkInitializationGeneration
        scheduleSdkInitializationTimeout(initializationId)
        try {
            MobileAds.initialize(activity) {
                if (destroyed || initializationId != sdkInitializationGeneration) {
                    return@initialize
                }
                cancelSdkInitializationTimeout()
                sdkInitializationStarted = false
                sdkInitialized = true
                loadRetryPolicy.reset()
                cancelRetry()
                notifyAdRequestsReady()
                loadRewardedAd()
                loadInterstitialAd()
            }
        } catch (failure: RuntimeException) {
            cancelSdkInitializationTimeout()
            sdkInitializationGeneration++
            sdkInitializationStarted = false
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            Log.e(TAG, "Unable to initialize the ads SDK.", failure)
            scheduleRetry(::initializeIfPermitted)
        }
    }

    private fun loadRewardedAd() {
        if (!adsAllowed) {
            adAvailability = RewardedAdAvailability.DISABLED
            return
        }
        if (BuildConfig.ADMOB_REWARDED_AD_UNIT_ID.isBlank()) {
            adAvailability = RewardedAdAvailability.DISABLED
            return
        }
        if (destroyed || !canRequestAds() || !sdkInitialized ||
            adPresentationInProgress || rewardedAd != null
        ) {
            if ((!canRequestAds() || !internetAvailable) && !destroyed && rewardedAd == null) {
                adAvailability = RewardedAdAvailability.UNAVAILABLE
            }
            return
        }
        internetAvailable = hasInternetConnection()
        if (!internetAvailable) {
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            notifyAdRequestsReady()
            return
        }
        adLoadInProgress = true
        adAvailability = RewardedAdAvailability.LOADING
        val loadId = ++rewardedLoadGeneration
        scheduleRewardedLoadTimeout(loadId)
        try {
            RewardedAd.load(
                activity,
                BuildConfig.ADMOB_REWARDED_AD_UNIT_ID,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        if (loadId != rewardedLoadGeneration) return
                        cancelRewardedLoadTimeout()
                        adLoadInProgress = false
                        if (destroyed) return
                        if (!adsAllowed || !canRequestAds()) {
                            rewardedAd = null
                            adAvailability = RewardedAdAvailability.UNAVAILABLE
                            return
                        }
                        rewardedAd = ad
                        adAvailability = RewardedAdAvailability.READY
                        loadRetryPolicy.reset()
                        cancelRetry()
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        if (loadId != rewardedLoadGeneration) return
                        cancelRewardedLoadTimeout()
                        adLoadInProgress = false
                        if (destroyed) return
                        rewardedAd = null
                        adAvailability = RewardedAdAvailability.UNAVAILABLE
                        Log.w(TAG, "Rewarded ad load failed: ${error.message}")
                        scheduleRetry(::loadRewardedAd)
                    }
                }
            )
        } catch (failure: RuntimeException) {
            cancelRewardedLoadTimeout()
            rewardedLoadGeneration++
            adLoadInProgress = false
            rewardedAd = null
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            Log.e(TAG, "Unable to request a rewarded ad.", failure)
            scheduleRetry(::loadRewardedAd)
        }
    }

    private fun loadInterstitialAd() {
        if (!adsAllowed) {
            interstitialAvailability = InterstitialAdAvailability.DISABLED
            return
        }
        if (BuildConfig.ADMOB_INTERSTITIAL_AD_UNIT_ID.isBlank()) {
            interstitialAvailability = InterstitialAdAvailability.DISABLED
            return
        }
        if (destroyed || !canRequestAds() || !sdkInitialized ||
            adPresentationInProgress || interstitialAd != null
        ) {
            if ((!canRequestAds() || !internetAvailable) && !destroyed &&
                interstitialAd == null
            ) {
                interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
            }
            return
        }
        internetAvailable = hasInternetConnection()
        if (!internetAvailable) {
            interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
            return
        }
        interstitialLoadInProgress = true
        interstitialAvailability = InterstitialAdAvailability.LOADING
        val loadId = ++interstitialLoadGeneration
        scheduleInterstitialLoadTimeout(loadId)
        try {
            InterstitialAd.load(
                activity,
                BuildConfig.ADMOB_INTERSTITIAL_AD_UNIT_ID,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        if (loadId != interstitialLoadGeneration) return
                        cancelInterstitialLoadTimeout()
                        interstitialLoadInProgress = false
                        if (destroyed) return
                        if (!adsAllowed || !canRequestAds()) {
                            interstitialAd = null
                            interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
                            return
                        }
                        interstitialAd = ad
                        interstitialLoadedAtMillis = System.currentTimeMillis()
                        interstitialAvailability = InterstitialAdAvailability.READY
                        interstitialRetryPolicy.reset()
                        cancelInterstitialRetry()
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        if (loadId != interstitialLoadGeneration) return
                        cancelInterstitialLoadTimeout()
                        interstitialLoadInProgress = false
                        if (destroyed) return
                        interstitialAd = null
                        interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
                        Log.w(TAG, "Interstitial ad load failed: ${error.message}")
                        scheduleInterstitialRetry()
                    }
                }
            )
        } catch (failure: RuntimeException) {
            cancelInterstitialLoadTimeout()
            interstitialLoadGeneration++
            interstitialLoadInProgress = false
            interstitialAd = null
            interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
            Log.e(TAG, "Unable to request an interstitial ad.", failure)
            scheduleInterstitialRetry()
        }
    }

    private fun finishPresentation() {
        adPresentationInProgress = false
        fullscreenPresentationReserved.set(false)
        if (!destroyed) {
            loadRewardedAd()
            loadInterstitialAd()
        }
    }

    private fun finishInterstitialPresentation(
        onFinished: (InterstitialAdResult) -> Unit,
        result: InterstitialAdResult
    ) {
        adPresentationInProgress = false
        fullscreenPresentationReserved.set(false)
        if (!destroyed) {
            loadRewardedAd()
            loadInterstitialAd()
        }
        onFinished(result)
    }

    private fun scheduleConsentTimeout(requestId: Long) {
        cancelConsentTimeout()
        val timeout = Runnable {
            consentTimeoutRunnable = null
            if (destroyed || requestId != consentUpdateGeneration ||
                !consentRequestInProgress || consentFormInProgress
            ) return@Runnable
            consentUpdateGeneration++
            consentRequestInProgress = false
            Log.w(TAG, "Consent information update timed out.")
            initializeIfPermitted()
        }
        consentTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, OPERATION_TIMEOUT_MILLIS)
    }

    private fun scheduleSdkInitializationTimeout(initializationId: Long) {
        cancelSdkInitializationTimeout()
        val timeout = Runnable {
            sdkInitializationTimeoutRunnable = null
            if (destroyed || initializationId != sdkInitializationGeneration ||
                !sdkInitializationStarted
            ) return@Runnable
            sdkInitializationGeneration++
            sdkInitializationStarted = false
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            Log.w(TAG, "Ads SDK initialization timed out.")
            scheduleRetry(::initializeIfPermitted)
        }
        sdkInitializationTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, OPERATION_TIMEOUT_MILLIS)
    }

    private fun scheduleRewardedLoadTimeout(loadId: Long) {
        cancelRewardedLoadTimeout()
        val timeout = Runnable {
            rewardedLoadTimeoutRunnable = null
            if (destroyed || loadId != rewardedLoadGeneration || !adLoadInProgress) {
                return@Runnable
            }
            rewardedLoadGeneration++
            adLoadInProgress = false
            rewardedAd = null
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            Log.w(TAG, "Rewarded ad load timed out.")
            scheduleRetry(::loadRewardedAd)
        }
        rewardedLoadTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, OPERATION_TIMEOUT_MILLIS)
    }

    private fun scheduleInterstitialLoadTimeout(loadId: Long) {
        cancelInterstitialLoadTimeout()
        val timeout = Runnable {
            interstitialLoadTimeoutRunnable = null
            if (destroyed || loadId != interstitialLoadGeneration ||
                !interstitialLoadInProgress
            ) return@Runnable
            interstitialLoadGeneration++
            interstitialLoadInProgress = false
            interstitialAd = null
            interstitialAvailability = InterstitialAdAvailability.UNAVAILABLE
            Log.w(TAG, "Interstitial ad load timed out.")
            scheduleInterstitialRetry()
        }
        interstitialLoadTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, OPERATION_TIMEOUT_MILLIS)
    }

    private fun scheduleInterstitialRetry() {
        if (destroyed || interstitialRetryRunnable != null || !hasInternetConnection()) return
        val retry = Runnable {
            interstitialRetryRunnable = null
            if (destroyed) return@Runnable
            internetAvailable = hasInternetConnection()
            if (internetAvailable) loadInterstitialAd()
        }
        interstitialRetryRunnable = retry
        mainHandler.postDelayed(retry, interstitialRetryPolicy.nextDelayMillis())
    }

    private fun cancelConsentTimeout() {
        consentTimeoutRunnable?.let(mainHandler::removeCallbacks)
        consentTimeoutRunnable = null
    }

    private fun cancelSdkInitializationTimeout() {
        sdkInitializationTimeoutRunnable?.let(mainHandler::removeCallbacks)
        sdkInitializationTimeoutRunnable = null
    }

    private fun cancelRewardedLoadTimeout() {
        rewardedLoadTimeoutRunnable?.let(mainHandler::removeCallbacks)
        rewardedLoadTimeoutRunnable = null
    }

    private fun cancelInterstitialLoadTimeout() {
        interstitialLoadTimeoutRunnable?.let(mainHandler::removeCallbacks)
        interstitialLoadTimeoutRunnable = null
    }

    private fun scheduleRetry(action: () -> Unit) {
        if (destroyed || retryRunnable != null || !hasInternetConnection()) return
        val retry = Runnable {
            retryRunnable = null
            if (destroyed) return@Runnable
            internetAvailable = hasInternetConnection()
            if (internetAvailable) action()
        }
        retryRunnable = retry
        mainHandler.postDelayed(retry, loadRetryPolicy.nextDelayMillis())
    }

    private fun cancelRetry() {
        retryRunnable?.let(mainHandler::removeCallbacks)
        retryRunnable = null
    }

    private fun cancelInterstitialRetry() {
        interstitialRetryRunnable?.let(mainHandler::removeCallbacks)
        interstitialRetryRunnable = null
    }
    private fun canRequestAds(): Boolean =
        consentInformation?.canRequestAds() == true

    private fun notifyAdRequestsReady() {
        adRequestsReadyListener?.invoke(
            !destroyed && internetAvailable && sdkInitialized && canRequestAds()
        )
    }

    private fun updatePrivacyOptionsStatus() {
        privacyOptionsAreRequired =
            consentInformation?.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun runOnMainThread(action: () -> Unit) {
        runOnMainThread(action, {})
    }

    private fun runOnMainThread(action: () -> Unit, onRejected: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) {
            onRejected()
            return
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            action()
        } else {
            activity.runOnUiThread { action() }
        }
    }

    private companion object {
        const val TAG = "DailyRewardAds"
        const val OPERATION_TIMEOUT_MILLIS = 30_000L
        const val INTERSTITIAL_CACHE_MAX_AGE_MILLIS = 55 * 60 * 1_000L
    }
}
