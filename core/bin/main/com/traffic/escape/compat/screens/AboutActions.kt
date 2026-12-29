package com.traffic.escape.compat.screens

enum class AboutAction {
    RATE,
    SHARE,
    CONTACT,
    GOOGLE_PRIVACY_POLICY
}

fun interface AboutActionHandler {
    fun launch(action: AboutAction, onUnavailable: () -> Unit)
}

object NoOpAboutActionHandler : AboutActionHandler {
    override fun launch(action: AboutAction, onUnavailable: () -> Unit) = onUnavailable()
}
