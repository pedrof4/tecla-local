package com.teclado.local.core

import java.util.Locale

enum class Language(val tag: String, val shortLabel: String, val locale: Locale) {
    PT("pt-BR", "PT", Locale.forLanguageTag("pt-BR")),
    EN("en-US", "EN", Locale.US);

    fun other() = if (this == PT) EN else PT
}

enum class Layer { LETTERS, SYMBOLS, EXTENDED, NUMBER, PHONE }

enum class EditorAction(val id: Int) {
    ENTER(1), GO(2), SEARCH(3), SEND(4), NEXT(5), DONE(6), PREVIOUS(7)
}

data class EditorPolicy(
    val layer: Layer,
    val action: EditorAction,
    val customAction: Boolean,
    val suggestions: Boolean,
    val learning: Boolean,
    val sensitive: Boolean,
    val signed: Boolean,
    val decimal: Boolean,
    val uriOrEmail: Boolean
) {
    companion object {
        // Public InputType and EditorInfo bit fields, kept in the JVM module for plain unit tests.
        fun from(inputType: Int, imeOptions: Int, hasCustomAction: Boolean = false): EditorPolicy {
            val inputClass = inputType and 0x0f
            val variation = inputType and 0x0ff0
            val text = inputClass == 1
            val number = inputClass == 2
            val sensitive = (text && variation in setOf(0x80, 0x90, 0xe0)) ||
                (number && variation == 0x10)
            val uriOrEmail = text && variation in setOf(0x10, 0x20, 0xd0)
            val structuredText = uriOrEmail || (text && variation == 0xb0)
            val suggestions = text && !sensitive && !structuredText && inputType and 0x80000 == 0
            val allowsAction = imeOptions and 0x40000000 == 0
            val action = if (allowsAction) {
                EditorAction.entries.firstOrNull { it.id == imeOptions and 0xff }
            } else null
            return EditorPolicy(
                layer = when (inputClass) {
                    2, 4 -> Layer.NUMBER
                    3 -> Layer.PHONE
                    else -> Layer.LETTERS
                },
                action = action ?: EditorAction.ENTER,
                customAction = allowsAction && hasCustomAction,
                suggestions = suggestions,
                learning = suggestions && imeOptions and 0x01000000 == 0,
                sensitive = sensitive,
                signed = number && inputType and 0x1000 != 0,
                decimal = inputClass == 4 || (number && inputType and 0x2000 != 0),
                uriOrEmail = uriOrEmail
            )
        }
    }
}

enum class ShiftMode { LOWER, ONCE, LOCKED }

class ShiftState(private val doubleTapMs: Long = 350) {
    var mode: ShiftMode = ShiftMode.LOWER
        private set
    private var lastTap: Long? = null

    fun tap(now: Long) {
        mode = when (mode) {
            ShiftMode.LOWER -> ShiftMode.ONCE
            ShiftMode.ONCE -> if (lastTap?.let { now - it in 0..doubleTapMs } == true) {
                ShiftMode.LOCKED
            } else ShiftMode.LOWER
            ShiftMode.LOCKED -> ShiftMode.LOWER
        }
        lastTap = if (mode == ShiftMode.ONCE) now else null
    }

    fun lock() {
        mode = if (mode == ShiftMode.LOCKED) ShiftMode.LOWER else ShiftMode.LOCKED
        lastTap = null
    }

    fun consume() {
        if (mode == ShiftMode.ONCE) mode = ShiftMode.LOWER
        lastTap = null
    }

    fun reset() {
        mode = ShiftMode.LOWER
        lastTap = null
    }
}

class DoubleSpace(private val intervalMs: Long = 450) {
    private var lastSpace: Long? = null

    fun shouldReplace(now: Long, beforeCursor: String): Boolean {
        val previous = lastSpace
        val replace = previous != null && now - previous in 0..intervalMs &&
            beforeCursor.endsWith(' ') && beforeCursor.length > 1 &&
            Character.isLetterOrDigit(beforeCursor.codePointBefore(beforeCursor.length - 1))
        lastSpace = if (replace) null else now
        return replace
    }

    fun reset() { lastSpace = null }
}
