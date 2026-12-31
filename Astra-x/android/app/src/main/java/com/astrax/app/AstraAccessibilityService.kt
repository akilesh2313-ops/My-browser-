package com.astrax.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * User-enabled accessibility bridge. It exposes only a small allowlist of
 * navigation actions; it does not inspect screen text or collect UI content.
 */
class AstraAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onDestroy() {
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var activeService: AstraAccessibilityService? = null

        fun isEnabled(): Boolean = activeService != null

        fun performAllowedAction(action: String): Boolean {
            val service = activeService ?: return false
            return when (action) {
                "BACK" -> service.performGlobalAction(GLOBAL_ACTION_BACK)
                "HOME" -> service.performGlobalAction(GLOBAL_ACTION_HOME)
                "NOTIFICATIONS" -> service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                "QUICK_SETTINGS" -> service.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                else -> false
            }
        }
    }
}
