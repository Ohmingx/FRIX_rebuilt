package com.example.frictionapp

object Constants {
    const val INSTAGRAM_PACKAGE = "com.instagram.android"

    const val PREFS_NAME = "frix_prefs"
    const val KEY_USAGE_SECONDS = "instagram_usage_seconds"
    const val KEY_USAGE_LIMIT_SECONDS = "instagram_limit_seconds"
    const val KEY_IS_MONITORING = "is_monitoring"
    const val KEY_AUTO_BLOCK_TRIGGERED = "auto_block_triggered"

    const val MIN_LIMIT_MINUTES = 1
    const val MAX_LIMIT_MINUTES = 50
    const val DEFAULT_LIMIT_MINUTES = 30
    const val DEFAULT_LIMIT_SECONDS = 1800L

    const val MONITOR_POLL_INTERVAL_MS = 3000L
    const val UNLOCK_CODE = "314159"
}
