package com.teclado.local

import android.icu.text.BreakIterator
import android.os.Build
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import com.teclado.local.core.WordDeletion

internal class EditorSession(private val connection: () -> InputConnection?) {
    private data class Edit(val before: String, val after: String, val left: String)
    private data class Selection(val start: Int, val end: Int)
    private data class Snapshot(val anchor: Selection, val before: String, val selected: String)
    private data class Preview(val anchor: Selection, val before: String, val selected: String, var count: Int = 0,
                               var highlighted: Boolean = false)

    private var selection = Selection(-1, -1)
    private var preview: Preview? = null
    private var undo: Edit? = null
    private var sensitive = false
    private val graphemes = BreakIterator.getCharacterInstance()

    fun start(initialStart: Int, initialEnd: Int, sensitive: Boolean) {
        cancelPreview()
        selection = Selection(initialStart, initialEnd)
        this.sensitive = sensitive
        undo = null
    }

    fun updateSelection(start: Int, end: Int) {
        selection = Selection(start, end)
    }

    fun before(limit: Int = 120): String = connection()?.getTextBeforeCursor(limit, 0)?.toString().orEmpty()

    fun commit(text: String, replaceBefore: Int = 0): Boolean {
        val ic = connection() ?: return false
        val snapshot = if (sensitive) null else snapshot(ic, replaceBefore + 32)
        val preceding = snapshot?.before.orEmpty()
        val selected = snapshot?.selected.orEmpty()
        if (replaceBefore > 0 && (preceding.length < replaceBefore || selected.isNotEmpty())) return false
        val removed = if (replaceBefore > 0) preceding.takeLast(replaceBefore) else selected
        val changed = transaction(ic) {
            if (replaceBefore > 0 && !ic.deleteSurroundingText(replaceBefore, 0)) return@transaction false
            if (text.isNotEmpty() || removed.isEmpty() || selected.isNotEmpty()) {
                val committed = ic.commitText(text, 1)
                if (!committed && replaceBefore > 0) ic.commitText(removed, 1)
                committed
            } else true
        }
        if (changed) {
            undo = if (sensitive) null else Edit(removed, text, preceding.dropLast(replaceBefore))
            return true
        }
        if (replaceBefore != 0 || text.isEmpty()) return false
        val events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray())
            ?: return false
        undo = null
        return events.map(ic::sendKeyEvent).any { it }
    }

    fun delete(): Boolean {
        val ic = connection() ?: return false
        if (sensitive) {
            if (selection.start >= 0 && selection.end >= 0 && selection.start != selection.end) {
                return ic.commitText("", 1)
            }
            return ic.deleteSurroundingTextInCodePoints(1, 0) || sendPair(ic, KeyEvent.KEYCODE_DEL)
        }
        if (!ic.getSelectedText(0).isNullOrEmpty()) return commit("")
        val preceding = before(96)
        if (preceding.isEmpty()) return sendPair(ic, KeyEvent.KEYCODE_DEL)
        graphemes.setText(preceding)
        val start = graphemes.preceding(preceding.length)
        val count = preceding.length - start.coerceAtLeast(0)
        return commit("", count) || sendPair(ic, KeyEvent.KEYCODE_DEL)
    }

    fun move(steps: Int) {
        val ic = connection() ?: return
        undo = null
        val key = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(kotlin.math.abs(steps).coerceAtMost(24)) { sendPair(ic, key) }
    }

    fun enter(): Boolean {
        val ic = connection() ?: return false
        return if (sensitive) sendPair(ic, KeyEvent.KEYCODE_ENTER) else commit("\n") ||
            sendPair(ic, KeyEvent.KEYCODE_ENTER)
    }

    fun undo(): Boolean {
        if (sensitive) return false
        val ic = connection() ?: return false
        val edit = undo ?: return false
        if (!ic.getSelectedText(0).isNullOrEmpty()) return false
        val expected = edit.left + edit.after
        if (expected.isEmpty()) {
            if (before(1).isNotEmpty()) return false
        } else if (!before(expected.length).endsWith(expected)) return false
        val changed = transaction(ic) {
            if (edit.after.isNotEmpty() && !ic.deleteSurroundingText(edit.after.length, 0)) {
                return@transaction false
            }
            if (edit.before.isEmpty()) true else ic.commitText(edit.before, 1).also { restored ->
                if (!restored && edit.after.isNotEmpty()) ic.commitText(edit.after, 1)
            }
        }
        if (changed) undo = null
        return changed
    }

    fun previewDeletion(words: Int): String {
        if (sensitive) return ""
        val ic = connection() ?: return ""
        val state = preview ?: run {
            val snapshot = snapshot(ic, 500)
            Preview(snapshot.anchor, snapshot.before, snapshot.selected).also { preview = it }
        }
        state.count = WordDeletion.count(state.before, words)
        if (state.anchor.start >= state.count && state.anchor.start == state.anchor.end) {
            state.highlighted = ic.setSelection(state.anchor.start - state.count, state.anchor.end) || state.highlighted
        }
        return state.before.takeLast(state.count) + if (state.count > 0) state.selected else ""
    }

    fun applyPreview(): Boolean {
        val state = preview ?: return false
        cancelPreview()
        if (state.count == 0) return false
        val ic = connection() ?: return false
        if (state.selected.isNotEmpty()) {
            val preceding = state.before.takeLast(state.count)
            if (!before(state.count).endsWith(preceding) || ic.getSelectedText(0)?.toString() != state.selected) {
                return false
            }
            val changed = transaction(ic) {
                if (!ic.deleteSurroundingText(state.count, 0)) return@transaction false
                if (ic.commitText("", 1)) true else {
                    ic.commitText(preceding + state.selected, 1)
                    false
                }
            }
            if (changed) undo = Edit(preceding + state.selected, "", state.before.dropLast(state.count))
            return changed
        }
        if (!before(state.count).endsWith(state.before.takeLast(state.count))) return false
        return commit("", state.count)
    }

    fun cancelPreview() {
        val state = preview ?: return
        preview = null
        if (state.highlighted) connection()?.setSelection(state.anchor.start, state.anchor.end)
    }

    private fun snapshot(ic: InputConnection, limit: Int): Snapshot {
        if (Build.VERSION.SDK_INT >= 31) {
            val nearby = ic.getSurroundingText(limit, 0, 0)
            if (nearby != null) {
                val anchor = if (nearby.offset >= 0) {
                    Selection(nearby.offset + nearby.selectionStart, nearby.offset + nearby.selectionEnd)
                } else selection
                return Snapshot(anchor, nearby.text.substring(0, nearby.selectionStart),
                    nearby.text.substring(nearby.selectionStart, nearby.selectionEnd))
            }
        }
        return Snapshot(selection, before(limit), ic.getSelectedText(0)?.toString().orEmpty())
    }

    private inline fun transaction(ic: InputConnection, operation: () -> Boolean): Boolean {
        ic.beginBatchEdit()
        return try { operation() } finally { ic.endBatchEdit() }
    }

    private fun sendPair(ic: InputConnection, code: Int): Boolean {
        val down = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        val up = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return down || up
    }
}
