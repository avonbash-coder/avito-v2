package com.lera.avitov2

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ScreenReaderService : AccessibilityService() {
    companion object {
        var instance: ScreenReaderService? = null
        val collectedMessages = LinkedHashSet<String>()

        private val stopPhrases = setOf(
            "Купить с доставкой", "Написать сообщение", "Сообщение", "Позвонить",
            "В сети", "Был(а) в сети", "Отправить", "Авито Доставка", "Показать ещё"
        )

        fun clearHistory() {
            collectedMessages.clear()
        }

        fun grabAvitoChatText(): String {
            val service = instance
            if (service != null) {
                val windows = service.windows
                if (!windows.isNullOrEmpty()) {
                    for (w in windows) {
                        val root = w.root ?: continue
                        if (root.packageName?.toString() == "com.avito.android") collectText(root)
                    }
                } else {
                    service.rootInActiveWindow?.let { collectText(it) }
                }
            }
            return collectedMessages.joinToString("\n")
        }

        private fun collectText(node: AccessibilityNodeInfo?) {
            if (node == null) return
            val txt = node.text?.toString()?.trim()
            if (!txt.isNullOrEmpty() && txt.length > 2 && !stopPhrases.contains(txt)) {
                if (!txt.matches(Regex("^\\d{2}:\\d{2}$"))) collectedMessages.add(txt)
            }
            for (i in 0 until node.childCount) collectText(node.getChild(i))
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() == "com.avito.android") grabAvitoChatText()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }
}
