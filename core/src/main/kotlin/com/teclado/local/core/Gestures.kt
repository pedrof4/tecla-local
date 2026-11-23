package com.teclado.local.core

import kotlin.math.abs

class HorizontalGesture(private val threshold: Float, private val stepWidth: Float) {
    private var delivered = 0
    var active = false
        private set

    fun move(deltaX: Float, deltaY: Float): Int {
        if (!active) {
            if (abs(deltaX) < threshold || abs(deltaX) < abs(deltaY)) return 0
            active = true
        }
        val position = (deltaX / stepWidth).toInt()
        val steps = position - delivered
        delivered = position
        return steps
    }
}

object WordDeletion {
    fun count(beforeCursor: CharSequence, words: Int): Int {
        var cursor = beforeCursor.length
        repeat(words.coerceIn(0, 32)) {
            while (cursor > 0 && !word(Character.codePointBefore(beforeCursor, cursor))) {
                cursor -= Character.charCount(Character.codePointBefore(beforeCursor, cursor))
            }
            while (cursor > 0 && word(Character.codePointBefore(beforeCursor, cursor))) {
                cursor -= Character.charCount(Character.codePointBefore(beforeCursor, cursor))
            }
        }
        return beforeCursor.length - cursor
    }

    private fun word(codePoint: Int): Boolean {
        return Character.isLetterOrDigit(codePoint) ||
            Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt() ||
            codePoint == '\''.code || codePoint == '’'.code
    }
}
