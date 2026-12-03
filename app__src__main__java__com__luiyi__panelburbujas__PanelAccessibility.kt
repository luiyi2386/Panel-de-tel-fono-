package com.luiyi.panelburbujas

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class PanelAccessibility : AccessibilityService() {
    companion object { var inst: PanelAccessibility? = null }

    override fun onServiceConnected() { inst = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { inst = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
