package com.lera.avitov2

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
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

        fun insertTextIntoAvitoChat(text: String): Boolean {
            val service = instance ?: return false
            val roots = mutableListOf<AccessibilityNodeInfo>()
            val windows = service.windows
            if (!windows.isNullOrEmpty()) {
                for (w in windows) {
                    val root = w.root ?: continue
                    if (root.packageName?.toString() == "com.avito.android") roots.add(root)
                }
            }
            if (roots.isEmpty()) service.rootInActiveWindow?.let {
                if (it.packageName?.toString() == "com.avito.android") roots.add(it)
            }
            if (roots.isEmpty()) return false
            val candidates = mutableListOf<AccessibilityNodeInfo>()
            for (root in roots) collectEditableNodes(root, candidates)
            if (candidates.isEmpty()) return false
            val target = candidates.firstOrNull { n ->
                val id = n.viewIdResourceName ?: ""
                listOf("input", "message", "comment", "reply", "chat").any { id.contains(it, true) }
            } ?: candidates.last()
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val args = Bundle()
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }

        private fun collectEditableNodes(node: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>) {
            if (node == null) return
            if (node.isEditable && node.className?.toString()?.contains("EditText") == true) out.add(node)
            for (i in 0 until node.childCount) collectEditableNodes(node.getChild(i), out)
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
