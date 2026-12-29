package com.traffic.escape.compat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.traffic.escape.compat.dev.PerformanceProfiler
import com.traffic.escape.compat.settings.ReducedMotionPreference
import com.traffic.escape.compat.ads.AdConfiguration
import com.traffic.escape.compat.ads.AdManager
import com.traffic.escape.compat.ads.CappedAdManager
import com.traffic.escape.compat.ads.DummyAdManager
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.screens.AboutAction
import com.traffic.escape.compat.screens.AboutActionHandler
import com.traffic.escape.compat.screens.PrivacyPolicyContent
import com.traffic.escape.compat.ui.ScreenAccessibilityRegistry
import com.traffic.escape.compat.notifications.AndroidLocalNotificationManager
import com.traffic.escape.compat.notifications.NOTIFICATION_PERMISSION_REQUEST_CODE

class AndroidLauncher : AndroidApplication(), AboutActionHandler {
    private var backInvokedCallback: OnBackInvokedCallback? = null
    private var dailyRewardAds: AndroidDailyRewardAds? = null
    private var bannerAds: AndroidBannerAdsGateway? = null
    private var subscriptionManager: AndroidSubscriptionManager? = null
    private var localNotifications: AndroidLocalNotificationManager? = null
    private lateinit var adManager: AdManager
    private var accessibilityHost: AndroidAccessibilityHost? = null
    @Volatile
    private var systemAnimationsReduced = false
    private val reducedMotionPreference = ReducedMotionPreference { systemAnimationsReduced }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshReducedMotionPreference()
        val configuration = AndroidApplicationConfiguration().apply {
            useImmersiveMode = true
            numSamples = 4
        }
        val adConfiguration = when {
            BuildConfig.DEBUG ->
                AdConfiguration.development(BuildConfig.ADMOB_USE_DUMMY_ADS)
            BuildConfig.PERFORMANCE_PROFILING ->
                AdConfiguration.development(useDummyAds = true)
            else -> AdConfiguration.production()
        }
        val adGateway: DailyRewardAdsGateway = if (adConfiguration.useDummyAds) {
            DummyAdManager()
        } else {
            AndroidDailyRewardAds(this).also { dailyRewardAds = it }
        }
        val bannerGateway = AndroidBannerAdsGateway(
            this,
            adConfiguration.useDummyAds,
            BuildConfig.ADMOB_BANNER_AD_UNIT_ID
        ).also { bannerAds = it }
        val subscription = AndroidSubscriptionManager(
            this,
            BuildConfig.SUBSCRIPTION_API_BASE_URL
        ).also { subscriptionManager = it }
        val notifications = AndroidLocalNotificationManager(this, this).also { localNotifications = it }
        adManager = CappedAdManager(
            adGateway,
            adConfiguration,
            bannerAds = bannerGateway,
            subscription = subscription,
            interstitialStateStore = AndroidInterstitialAdStateStore(this)
        )
        val performanceProfiler = if (BuildConfig.PERFORMANCE_PROFILING) {
            PerformanceProfiler(AndroidPerformanceSampler::sample)
        } else {
            null
        }
        val gameView = initializeForView(
            TrafficEscapeGame(
                this,
                BuildConfig.DEBUG,
                installedVersionName(),
                BuildConfig.DEVELOPER_CREDIT,
                adManager,
                reducedMotionPreference = reducedMotionPreference,
                subscriptionManager = subscription,
                localNotificationGateway = notifications,
                developerSupportEmail = getString(R.string.contact_email),
                performanceProfiler = performanceProfiler
            ),
            configuration
        )
        val content = AndroidAccessibilityHost(this).also { accessibilityHost = it }
        val bannerSlot = FrameLayout(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(
                content,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )
            addView(
                bannerSlot,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0
                )
            )
        }
        bannerGateway.attach(root, bannerSlot)
        content.addView(
            gameView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(root)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            root.requestApplyInsets()
        }
        ScreenAccessibilityRegistry.setChangeListener {
            runOnUiThread { accessibilityHost?.notifyAccessibilityTreeChanged() }
        }
        dailyRewardAds?.setAdRequestsReadyListener(bannerGateway::setAdRequestsReady)
        dailyRewardAds?.start()
        subscription.start()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback = OnBackInvokedCallback {
                Gdx.app.postRunnable {
                    if (Gdx.input.inputProcessor?.keyDown(Input.Keys.BACK) != true) {
                        Gdx.app.exit()
                    }
                }
            }.also {
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    it
                )
            }
        }
    }

    override fun onDestroy() {
        ScreenAccessibilityRegistry.setChangeListener(null)
        accessibilityHost = null
        adManager.close()
        subscriptionManager?.onHostDestroyed()
        subscriptionManager = null
        bannerAds?.onHostDestroyed()
        bannerAds = null
        dailyRewardAds?.onHostDestroyed()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback?.let(onBackInvokedDispatcher::unregisterOnBackInvokedCallback)
            backInvokedCallback = null
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refreshReducedMotionPreference()
        bannerAds?.onHostResume()
        dailyRewardAds?.onHostResume()
        subscriptionManager?.onHostResume()
        localNotifications?.onHostResume()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            localNotifications?.onHostResume()
        }
    }

    override fun onPause() {
        localNotifications?.onHostPause()
        dailyRewardAds?.onHostPause()
        bannerAds?.onHostPause()
        super.onPause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        bannerAds?.onConfigurationChanged()
    }

    private fun refreshReducedMotionPreference() {
        systemAnimationsReduced = listOf(
            Settings.Global.ANIMATOR_DURATION_SCALE,
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            Settings.Global.WINDOW_ANIMATION_SCALE
        ).any { setting ->
            Settings.Global.getFloat(contentResolver, setting, 1f) <= 0f
        }
    }

    private fun installedVersionName(): String {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        return packageInfo.versionName.orEmpty()
    }

    override fun launch(action: AboutAction, onUnavailable: () -> Unit) {
        runOnUiThread {
            val launched = when (action) {
                AboutAction.RATE -> openRatingPage()
                AboutAction.SHARE -> shareGame()
                AboutAction.CONTACT -> openContact()
                AboutAction.GOOGLE_PRIVACY_POLICY -> openGooglePrivacyPolicy()
            }
            if (!launched) onUnavailable()
        }
    }

    private fun openRatingPage(): Boolean {
        val appId = packageName
        if (startExternalIntent(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appId")))) {
            return true
        }
        return startExternalIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$appId"))
        )
    }

    private fun shareGame(): Boolean {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Check out Car Parking Puzzle! https://play.google.com/store/apps/details?id=$packageName"
            )
        }
        return startExternalIntent(Intent.createChooser(shareIntent, "Share Car Parking Puzzle"))
    }

    private fun openContact(): Boolean {
        val email = getString(R.string.contact_email).trim()
        if (email.isEmpty()) return false
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email, null)).apply {
            putExtra(Intent.EXTRA_SUBJECT, "Car Parking Puzzle feedback")
        }
        return startExternalIntent(intent)
    }

    private fun openGooglePrivacyPolicy(): Boolean {
        if (!hasValidatedInternetConnection()) return false
        return startExternalIntent(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse(PrivacyPolicyContent.GOOGLE_PRIVACY_POLICY_URL)
            )
        )
    }

    private fun hasValidatedInternetConnection(): Boolean {
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return false
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun startExternalIntent(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
