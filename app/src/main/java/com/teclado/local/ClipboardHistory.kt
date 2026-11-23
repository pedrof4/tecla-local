package com.teclado.local

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context

internal data class Clip(val text: String, val pinned: Boolean = false)

internal class ClipboardHistory(context: Context, private val changed: () -> Unit) {
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private val history = mutableListOf<Clip>()
    private var listening = false
    private var lastSeen: ClipDescription? = null
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { refresh() }
    val items get() = history.sortedByDescending(Clip::pinned)

    fun start() {
        if (!listening) {
            listening = true
            manager.addPrimaryClipChangedListener(listener)
        }
        refresh()
    }

    fun stop() {
        if (!listening) return
        listening = false
        manager.removePrimaryClipChangedListener(listener)
    }

    fun refresh() {
        if (!listening) return
        runCatching {
            val description = manager.primaryClipDescription ?: return
            if (lastSeen?.timestamp == description.timestamp) return
            if (!description.hasMimeType("text/*") ||
                description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) {
                lastSeen = description
                return
            }
            val text = manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                ?.text?.toString()?.take(4000) ?: return
            lastSeen = description
            if (text.isBlank()) return
            val existing = history.firstOrNull { it.text == text }
            if (existing != null) history.remove(existing)
            history.add(0, existing ?: Clip(text))
            if (history.size > 20) history.removeAt(history.indexOfLast { !it.pinned })
            changed()
        }
    }

    fun pasteCurrent(): CharSequence? = runCatching {
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount == 0) null else clip.getItemAt(0).text
    }.getOrNull()

    fun pin(text: String) {
        val index = history.indexOfFirst { it.text == text }
        if (index < 0) return
        val item = history[index]
        if (!item.pinned && history.count(Clip::pinned) >= 10) return
        history[index] = item.copy(pinned = !item.pinned)
        changed()
    }

    fun clear() {
        lastSeen = runCatching { manager.primaryClipDescription }.getOrNull()
        history.clear()
        changed()
    }
}
