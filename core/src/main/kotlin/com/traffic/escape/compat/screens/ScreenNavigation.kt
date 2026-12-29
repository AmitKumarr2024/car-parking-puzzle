package com.traffic.escape.compat.screens

import com.traffic.escape.compat.ads.BannerPlacement

enum class ScreenRoute {
    HOME,
    DAILY_CHALLENGES,
    LIVE_EVENTS,
    AWARDS,
    LEVELS,
    TUTORIAL,
    ABOUT,
    GAMEPLAY,
    PAUSE,
    VICTORY,
    PACK_UNLOCK,
    SETTINGS,
    PRIVACY_POLICY,
    LOADING
}

internal fun ScreenRoute.bannerPlacement(): BannerPlacement? = when (this) {
    ScreenRoute.DAILY_CHALLENGES -> BannerPlacement.DAILY_CHALLENGES
    ScreenRoute.AWARDS -> BannerPlacement.AWARDS
    else -> null
}

internal fun dispatchBackAction(
    keycode: Int,
    backKeycode: Int,
    escapeKeycode: Int,
    action: () -> Unit
): Boolean {
    if (keycode != backKeycode && keycode != escapeKeycode) return false
    action()
    return true
}

class ScreenNavigation(initialRoute: ScreenRoute = ScreenRoute.HOME) {
    private val history = mutableListOf(initialRoute)

    val current: ScreenRoute
        get() = history.last()

    val previous: ScreenRoute?
        get() = history.getOrNull(history.lastIndex - 1)

    val isGameplayPaused: Boolean
        get() = current == ScreenRoute.PAUSE ||
            (current == ScreenRoute.SETTINGS && previous == ScreenRoute.PAUSE) ||
            ((current == ScreenRoute.ABOUT || current == ScreenRoute.PRIVACY_POLICY) &&
                ScreenRoute.PAUSE in history.dropLast(1))

    fun navigate(route: ScreenRoute) {
        if (route != current) history += route
    }

    fun replace(route: ScreenRoute) {
        history[history.lastIndex] = route
    }

    fun back(): ScreenRoute {
        if (history.size > 1) history.removeAt(history.lastIndex)
        return current
    }

    fun goHome() {
        history.clear()
        history += ScreenRoute.HOME
    }
}
