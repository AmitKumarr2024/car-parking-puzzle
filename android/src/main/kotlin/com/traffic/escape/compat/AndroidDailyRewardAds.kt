package com.traffic.escape.compat

import android.app.Activity
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.OnUserEarnedRewardListener
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdCallbackGate
import com.traffic.escape.compat.ads.RewardedAdResult

class AndroidDailyRewardAds(
    private val activity: Activity
) : DailyRewardAdsGateway {
    @Volatile
    private var adAvailability = RewardedAdAvailability.DISABLED
    @Volatile
    private var privacyOptionsAreRequired = false
    private var consentInformation: ConsentInformation? = null
    private var rewardedAd: RewardedAd? = null
    private var consentRequestStarted = false
    private var sdkInitializationStarted = false
    private var sdkInitialized = false
    private var adLoadInProgress = false
    private var adPresentationInProgress = false
    private var destroyed = false

    fun start() {
        runOnMainThread {
            if (destroyed || consentRequestStarted) return@runOnMainThread
            consentRequestStarted = true
            if (BuildConfig.ADMOB_APP_ID.isBlank() ||
                BuildConfig.ADMOB_REWARDED_AD_UNIT_ID.isBlank()
            ) {
                adAvailability = RewardedAdAvailability.DISABLED
                return@runOnMainThread
            }

            val information = UserMessagingPlatform.getConsentInformation(activity)
            consentInformation = information
            information.requestConsentInfoUpdate(
                activity,
                ConsentRequestParameters.Builder().build(),
                {
                    updatePrivacyOptionsStatus()
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        formError?.let {
                            Log.w(TAG, "Consent form was not shown: ${it.message}")
                        }
                        updatePrivacyOptionsStatus()
                        initializeIfPermitted()
                    }
                },
                { error ->
                    Log.w(TAG, "Consent information update failed: ${error.message}")
                    updatePrivacyOptionsStatus()
                    initializeIfPermitted()
                }
            )
        }
    }

    override fun availability(): RewardedAdAvailability = adAvailability

    override fun showDailyReward(onResult: (RewardedAdResult) -> Unit) {
        if (destroyed || activity.isFinishing || activity.isDestroyed) {
            onResult(RewardedAdResult.UNAVAILABLE)
            return
        }
        runOnMainThread(
            action = {
                if (destroyed || !canRequestAds()) {
                    onResult(RewardedAdResult.UNAVAILABLE)
                    return@runOnMainThread
                }
                if (adPresentationInProgress) {
                    onResult(RewardedAdResult.UNAVAILABLE)
                    return@runOnMainThread
                }
                val ad = rewardedAd
                if (ad == null) {
                    loadRewardedAd()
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
            onRejected = { onResult(RewardedAdResult.UNAVAILABLE) }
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
                UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                    formError?.let {
                        Log.w(TAG, "Privacy options form failed: ${it.message}")
                    }
                    updatePrivacyOptionsStatus()
                    if (!canRequestAds()) {
                        rewardedAd = null
                        adAvailability = RewardedAdAvailability.UNAVAILABLE
                    } else {
                        loadRewardedAd()
                    }
                    onDismissed(formError == null)
                }
            },
            onRejected = { onDismissed(false) }
        )
    }

    fun onHostResume() {
        runOnMainThread {
            if (!destroyed) loadRewardedAd()
        }
    }

    fun onHostDestroyed() {
        destroyed = true
        rewardedAd = null
        consentInformation = null
        adAvailability = RewardedAdAvailability.DISABLED
    }

    private fun initializeIfPermitted() {
        if (destroyed || !canRequestAds()) {
            adAvailability = RewardedAdAvailability.UNAVAILABLE
            return
        }
        if (sdkInitializationStarted) return
        sdkInitializationStarted = true
        adAvailability = RewardedAdAvailability.LOADING
        MobileAds.initialize(activity) {
            if (destroyed) return@initialize
            sdkInitialized = true
            loadRewardedAd()
        }
    }

    private fun loadRewardedAd() {
        if (destroyed || !canRequestAds() || !sdkInitialized ||
            adLoadInProgress || adPresentationInProgress || rewardedAd != null
        ) {
            if (!canRequestAds() && !destroyed) {
                adAvailability = RewardedAdAvailability.UNAVAILABLE
            }
            return
        }
        adLoadInProgress = true
        adAvailability = RewardedAdAvailability.LOADING
        RewardedAd.load(
            activity,
            BuildConfig.ADMOB_REWARDED_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    adLoadInProgress = false
                    if (destroyed || !canRequestAds()) {
                        adAvailability = RewardedAdAvailability.UNAVAILABLE
                        return
                    }
                    rewardedAd = ad
                    adAvailability = RewardedAdAvailability.READY
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    adLoadInProgress = false
                    rewardedAd = null
                    adAvailability = RewardedAdAvailability.UNAVAILABLE
                    Log.w(TAG, "Rewarded ad load failed: ${error.message}")
                }
            }
        )
    }

    private fun finishPresentation() {
        adPresentationInProgress = false
        loadRewardedAd()
    }

    private fun canRequestAds(): Boolean =
        consentInformation?.canRequestAds() == true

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
    }
}
