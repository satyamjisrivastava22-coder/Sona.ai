package com.sona.ai

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class UltronAccessibility : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
