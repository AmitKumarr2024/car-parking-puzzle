package com.traffic.escape.compat

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.traffic.escape.compat.ads.AdLoadRetryPolicy
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.traffic.escape.compat.ads.BannerAdsGateway
import com.traffic.escape.compat.ads.BannerPlacement
import kotlin.math.max
import kotlin.math.roundToInt

internal class AndroidBannerAdsGateway(
    private val activity: Activity,
    private val useDummyAds: Boolean,
    private val adUnitId: String
) : BannerAdsGateway {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val loadRetryPolicy = AdLoadRetryPolicy()
    private var root: LinearLayout? = null
    private var bannerSlot: FrameLayout? = null
    private var activePlacement: BannerPlacement? = null
    private var adRequestsReady = useDummyAds
    private var adsAllowed = true
    private var hostPaused = false
    private var destroyed = false
    private var currentWidthDp = 0
    private var adaptiveHeightPx = 0
    private var baseRootPaddingTopPx = 0
    private var safeLeftPx = 0
    private var safeRightPx = 0
    private var safeTopPx = 0
    private var safeBottomPx = 0
    private var adView: AdView? = null
    private var dummyBanner: TextView? = null
    private var reconciling = false
    private var loadGeneration = 0L
    private var loadTimeoutRunnable: Runnable? = null
    private var retryRunnable: Runnable? = null

    fun attach(root: LinearLayout, bannerSlot: FrameLayout) {
        runOnMainThread {
            this.root = root
            this.bannerSlot = bannerSlot
            baseRootPaddingTopPx = root.paddingTop
            bannerSlot.visibility = View.GONE
            root.setOnApplyWindowInsetsListener { _, insets ->
                updateSafeInsets(insets)
                reconcile()
                insets
            }
            root.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (right - left != oldRight - oldLeft) reconcile()
            }
            reconcile()
        }
    }

    override fun setActivePlacement(placement: BannerPlacement?) {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            if (activePlacement == placement) {
                reconcile()
                return@runOnMainThread
            }
            activePlacement = placement
            if (placement == null) {
                cancelRetry()
                destroyAdView(clearSlot = true)
                dummyBanner = null
                bannerSlot?.let(::hideSlot)
            }
            reconcile()
        }
    }

    override fun setAdsAllowed(allowed: Boolean) {
        runOnMainThread {
            if (destroyed || adsAllowed == allowed) return@runOnMainThread
            adsAllowed = allowed
            if (!allowed) {
                cancelRetry()
                destroyAdView(clearSlot = true)
                dummyBanner = null
                bannerSlot?.let(::hideSlot)
            } else {
                reconcile()
            }
        }
    }

    fun setAdRequestsReady(ready: Boolean) {
        runOnMainThread {
            if (destroyed) return@runOnMainThread
            adRequestsReady = ready
            if (!ready) {
                cancelRetry()
                destroyAdView(clearSlot = true)
            }
            reconcile()
        }
    }

    fun onHostPause() {
        hostPaused = true
        adView?.pause()
    }

    fun onHostResume() {
        if (destroyed) return
        hostPaused = false
        reconcile()
        if (activePlacement != null && bannerSlot?.visibility == View.VISIBLE) {
            adView?.resume()
        }
    }

    fun onConfigurationChanged() {
        runOnMainThread { reconcile() }
    }

    fun onHostDestroyed() {
        destroyed = true
        cancelRetry()
        destroyAdView(clearSlot = true)
        dummyBanner = null
        bannerSlot = null
        root = null
        baseRootPaddingTopPx = 0
    }

    private fun reconcile() {
        if (destroyed || reconciling) return
        val currentRoot = root ?: return
        val slot = bannerSlot ?: return
        val placement = activePlacement
        val canShow = adsAllowed && placement != null &&
            (useDummyAds || (adRequestsReady && adUnitId.isNotBlank()))
        if (!canShow) {
            hideSlot(slot)
            return
        }
        val safeWidthPx = currentRoot.width - safeLeftPx - safeRightPx
        if (safeWidthPx <= 0) return

        reconciling = true
        try {
            val density = activity.resources.displayMetrics.density.coerceAtLeast(1f)
            val widthDp = (safeWidthPx / density).roundToInt().coerceAtLeast(1)
            if (useDummyAds) {
                showDummyBanner(slot, widthDp, placement!!)
            } else {
                showAdMobBanner(slot, widthDp, placement!!)
            }
        } finally {
            reconciling = false
        }
    }

    private fun showDummyBanner(
        slot: FrameLayout,
        widthDp: Int,
        placement: BannerPlacement
    ) {
        val heightPx = (DUMMY_BANNER_HEIGHT_DP *
            activity.resources.displayMetrics.density.coerceAtLeast(1f)).roundToInt()
        if (dummyBanner == null) {
            cancelRetry()
            destroyAdView(clearSlot = true)
            dummyBanner = TextView(activity).apply {
                text = "DUMMY TEST BANNER - NO AD IMPRESSION"
                contentDescription = "Dummy development banner. No advertisement is being shown."
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 12f
                setBackgroundColor(Color.rgb(35, 54, 75))
                isClickable = false
                isFocusable = false
            }.also {
                slot.addView(
                    it,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        heightPx,
                        Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    )
                )
            }
        }
        ensureSlotSize(slot, widthDp, heightPx)
        dummyBanner?.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            heightPx,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        )
        dummyBanner?.contentDescription = "Dummy $placement development banner. No ad impression."
        slot.visibility = View.VISIBLE
    }

    private fun showAdMobBanner(
        slot: FrameLayout,
        widthDp: Int,
        placement: BannerPlacement
    ) {
        val size = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp)
        val heightPx = size.getHeightInPixels(activity)
        if (heightPx <= 0) {
            hideSlot(slot)
            return
        }
        val mustRecreate = adView == null || currentWidthDp != widthDp ||
            adaptiveHeightPx != heightPx
        if (adView == null && retryRunnable != null) {
            ensureSlotSize(slot, widthDp, heightPx)
            slot.visibility = View.VISIBLE
            return
        }
        if (mustRecreate) {
            cancelRetry()
            destroyAdView(clearSlot = true)
            ensureSlotSize(slot, widthDp, heightPx)
            dummyBanner = null
            val attemptId = ++loadGeneration
            val createdAdView = AdView(activity)
            createdAdView.setAdSize(size)
            createdAdView.setAdUnitId(this@AndroidBannerAdsGateway.adUnitId)
            createdAdView.contentDescription = "$placement banner advertisement"
            createdAdView.adListener = object : AdListener() {
                override fun onAdLoaded() {
                    if (!isCurrentLoad(attemptId, createdAdView)) return
                    cancelLoadTimeout()
                    loadRetryPolicy.reset()
                    Log.d(TAG, "Banner loaded for $placement.")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (!isCurrentLoad(attemptId, createdAdView)) return
                    Log.w(TAG, "Banner failed to load for $placement: ${error.message}")
                    handleLoadFailure(attemptId, createdAdView)
                }
            }
            slot.addView(
                createdAdView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    heightPx,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                )
            )
            adView = createdAdView
            currentWidthDp = widthDp
            adaptiveHeightPx = heightPx
            scheduleLoadTimeout(attemptId, createdAdView)
            try {
                createdAdView.loadAd(AdRequest.Builder().build())
            } catch (failure: RuntimeException) {
                Log.e(TAG, "Unable to request a banner ad.", failure)
                handleLoadFailure(attemptId, createdAdView)
            }
        } else {
            ensureSlotSize(slot, widthDp, heightPx)
            requireNotNull(adView).contentDescription = "$placement banner advertisement"
        }
        slot.visibility = View.VISIBLE
        adView?.let { if (hostPaused) it.pause() else it.resume() }
    }

    private fun ensureSlotSize(slot: FrameLayout, widthDp: Int, heightPx: Int) {
        val topClearancePx = (BANNER_CLEARANCE_DP *
            activity.resources.displayMetrics.density.coerceAtLeast(1f)).roundToInt()
        val safeHeight = heightPx + topClearancePx + safeBottomPx
        currentWidthDp = widthDp
        adaptiveHeightPx = heightPx
        slot.setPadding(safeLeftPx, topClearancePx, safeRightPx, safeBottomPx)
        val params = slot.layoutParams as? LinearLayout.LayoutParams
        if (params == null || params.height != safeHeight ||
            params.width != LinearLayout.LayoutParams.MATCH_PARENT
        ) {
            slot.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                safeHeight
            )
        }
    }

    private fun hideSlot(slot: FrameLayout) {
        adView?.pause()
        slot.visibility = View.GONE
        val params = slot.layoutParams as? LinearLayout.LayoutParams
        if (params != null && params.height != 0) {
            params.height = 0
            slot.layoutParams = params
        }
    }

    private fun isCurrentLoad(attemptId: Long, view: AdView): Boolean =
        !destroyed && loadGeneration == attemptId && adView === view

    private fun scheduleLoadTimeout(attemptId: Long, view: AdView) {
        cancelLoadTimeout()
        val timeout = Runnable {
            loadTimeoutRunnable = null
            if (isCurrentLoad(attemptId, view)) {
                Log.w(TAG, "Banner load timed out.")
                handleLoadFailure(attemptId, view)
            }
        }
        loadTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, AD_LOAD_TIMEOUT_MILLIS)
    }

    private fun handleLoadFailure(attemptId: Long, view: AdView) {
        if (!isCurrentLoad(attemptId, view)) return
        cancelLoadTimeout()
        view.destroy()
        bannerSlot?.removeView(view)
        adView = null
        currentWidthDp = 0
        adaptiveHeightPx = 0
        scheduleRetry()
    }

    private fun scheduleRetry() {
        if (destroyed || hostPaused || activePlacement == null || !adsAllowed ||
            !adRequestsReady || useDummyAds || adUnitId.isBlank() || retryRunnable != null
        ) return

        val retry = Runnable {
            retryRunnable = null
            if (!destroyed && !hostPaused && activePlacement != null &&
                adsAllowed && adRequestsReady
            ) {
                reconcile()
            }
        }
        retryRunnable = retry
        mainHandler.postDelayed(retry, loadRetryPolicy.nextDelayMillis())
    }

    private fun cancelRetry() {
        retryRunnable?.let(mainHandler::removeCallbacks)
        retryRunnable = null
    }

    private fun cancelLoadTimeout() {
        loadTimeoutRunnable?.let(mainHandler::removeCallbacks)
        loadTimeoutRunnable = null
    }

    private fun destroyAdView(clearSlot: Boolean) {
        cancelLoadTimeout()
        loadGeneration++
        adView?.destroy()
        adView = null
        currentWidthDp = 0
        adaptiveHeightPx = 0
        if (clearSlot) bannerSlot?.removeAllViews()
    }

    private fun updateSafeInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val safe = insets.getInsetsIgnoringVisibility(
                WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()
            )
            safeLeftPx = safe.left
            safeRightPx = safe.right
            safeTopPx = safe.top
            safeBottomPx = safe.bottom
        } else {
            val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                insets.displayCutout
            } else {
                null
            }
            safeLeftPx = max(
                max(insets.systemWindowInsetLeft, insets.stableInsetLeft),
                cutout?.safeInsetLeft ?: 0
            )
            safeRightPx = max(
                max(insets.systemWindowInsetRight, insets.stableInsetRight),
                cutout?.safeInsetRight ?: 0
            )
            safeTopPx = cutout?.safeInsetTop ?: 0
            safeBottomPx = max(
                max(insets.systemWindowInsetBottom, insets.stableInsetBottom),
                cutout?.safeInsetBottom ?: 0
            )
        }
        root?.let { host ->
            val topPadding = baseRootPaddingTopPx + safeTopPx
            if (host.paddingTop != topPadding) {
                host.setPadding(host.paddingLeft, topPadding, host.paddingRight, host.paddingBottom)
            }
        }
    }

    private fun runOnMainThread(action: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            action()
        } else if (!activity.isFinishing && !activity.isDestroyed) {
            activity.runOnUiThread(action)
        }
    }

    private companion object {
        const val DUMMY_BANNER_HEIGHT_DP = 50
        const val BANNER_CLEARANCE_DP = 4
        const val AD_LOAD_TIMEOUT_MILLIS = 30_000L
        const val TAG = "BannerAds"
    }
}
