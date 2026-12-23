package com.traffic.escape.compat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.traffic.escape.compat.settings.ReducedMotionPreference
import com.traffic.escape.compat.screens.AboutAction
import com.traffic.escape.compat.screens.AboutActionHandler
import com.traffic.escape.compat.ui.ScreenAccessibilityRegistry

class AndroidLauncher : AndroidApplication(), AboutActionHandler {
    private var backInvokedCallback: OnBackInvokedCallback? = null
    private lateinit var dailyRewardAds: AndroidDailyRewardAds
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
        dailyRewardAds = AndroidDailyRewardAds(this)
        val gameView = initializeForView(
            TrafficEscapeGame(
                this,
                BuildConfig.DEBUG,
                BuildConfig.VERSION_NAME,
                BuildConfig.DEVELOPER_CREDIT,
                dailyRewardAds,
                reducedMotionPreference = reducedMotionPreference
            ),
            configuration
        )
        val content = AndroidAccessibilityHost(this).also { accessibilityHost = it }
        content.addView(
            gameView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(content)
        ScreenAccessibilityRegistry.setChangeListener {
            runOnUiThread { accessibilityHost?.notifyAccessibilityTreeChanged() }
        }
        dailyRewardAds.start()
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
        if (::dailyRewardAds.isInitialized) dailyRewardAds.onHostDestroyed()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback?.let(onBackInvokedDispatcher::unregisterOnBackInvokedCallback)
            backInvokedCallback = null
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refreshReducedMotionPreference()
        if (::dailyRewardAds.isInitialized) dailyRewardAds.onHostResume()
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

    override fun launch(action: AboutAction, onUnavailable: () -> Unit) {
        runOnUiThread {
            val launched = when (action) {
                AboutAction.RATE -> openRatingPage()
                AboutAction.SHARE -> shareGame()
                AboutAction.CONTACT -> openContact()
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

    private fun startExternalIntent(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
