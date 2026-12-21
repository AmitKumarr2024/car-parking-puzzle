package com.traffic.escape.compat.settings

fun interface ReducedMotionPreference {
    fun isReducedMotionEnabled(): Boolean
}

object NoReducedMotionPreference : ReducedMotionPreference {
    override fun isReducedMotionEnabled() = false
}
