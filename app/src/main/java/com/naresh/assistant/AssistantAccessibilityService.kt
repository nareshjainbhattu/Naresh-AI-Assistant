package com.naresh.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * User-enabled bridge for interacting with visible app UI.
 * It does not read private app databases or send messages on its own.
 */
class AssistantAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val root = rootInActiveWindow ?: return
        val visible = StringBuilder()
        collectVisibleText(root, visible)
        getSharedPreferences("assistant_accessibility", MODE_PRIVATE)
            .edit()
            .putString("last_visible_app", pkg)
            .putString("last_visible_text", visible.toString().take(12000))
            .putLong("last_event_time", System.currentTimeMillis())
            .apply()
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo?, out: StringBuilder) {
        if (node == null || out.length >= 12000) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.append(it).append('\n') }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.append(it).append('\n') }
        for (i in 0 until node.childCount) collectVisibleText(node.getChild(i), out)
    }

    override fun onInterrupt() {}
}
