package com.naresh.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class WhatsAppAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile var latestVisibleText: String? = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val root = rootInActiveWindow ?: return
        val lines = linkedSetOf<String>()
        collectVisible(root, lines, 0)
        if (lines.isNotEmpty()) {
            latestVisibleText = lines.joinToString("\n").take(20000)
        }
    }

    private fun collectVisible(node: AccessibilityNodeInfo?, out: MutableSet<String>, depth: Int) {
        if (node == null || depth > 18 || out.size >= 300) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) out.add(text)
        if (desc.isNotBlank()) out.add(desc)
        for (i in 0 until node.childCount) collectVisible(node.getChild(i), out, depth + 1)
    }

    override fun onInterrupt() {}
}
