package com.teclado.local.core

import org.junit.Assert.*
import org.junit.Test

class EditingTest {
    @Test fun shiftOnceIsConsumedAndDoubleTapLocks() {
        val shift = ShiftState()
        shift.tap(20)
        assertEquals(ShiftMode.ONCE, shift.mode)
        shift.consume()
        assertEquals(ShiftMode.LOWER, shift.mode)
        shift.tap(100)
        shift.tap(180)
        assertEquals(ShiftMode.LOCKED, shift.mode)
        shift.consume()
        assertEquals(ShiftMode.LOCKED, shift.mode)
        shift.tap(200)
        assertEquals(ShiftMode.LOWER, shift.mode)
    }

    @Test fun slowShiftTapRetractsAndLongPressTogglesLock() {
        val shift = ShiftState()
        shift.tap(0)
        shift.tap(400)
        assertEquals(ShiftMode.LOWER, shift.mode)
        shift.lock()
        assertEquals(ShiftMode.LOCKED, shift.mode)
        shift.reset()
        assertEquals(ShiftMode.LOWER, shift.mode)
    }

    @Test fun doubleSpaceRequiresRecentTapAndTrailingWord() {
        val spaces = DoubleSpace()
        assertFalse(spaces.shouldReplace(0, "teste"))
        assertTrue(spaces.shouldReplace(125, "teste "))
        assertFalse(spaces.shouldReplace(140, "teste. "))
        assertFalse(spaces.shouldReplace(170, "teste.  "))
        assertFalse(spaces.shouldReplace(800, "teste "))
        spaces.reset()
        assertFalse(spaces.shouldReplace(850, "teste "))
    }

    @Test fun horizontalGestureIsQuantizedReversibleAndIgnoresVerticalDrift() {
        val cursor = HorizontalGesture(12f, 12f)
        assertEquals(0, cursor.move(9f, 0f))
        assertEquals(0, cursor.move(19f, 35f))
        assertFalse(cursor.active)
        assertEquals(-2, cursor.move(-27f, 3f))
        assertEquals(0, cursor.move(-35f, 3f))
        assertTrue(cursor.active)
        assertEquals(3, cursor.move(14f, 0f))
        assertEquals(-1, cursor.move(0f, 0f))
    }

    @Test fun backspaceDragExpandsAndShrinksWholeWordPreview() {
        val drag = HorizontalGesture(12f, 20f)
        val text = "olá mundo, ação! "
        var steps = drag.move(-25f, 2f)
        assertEquals("ação! ", text.takeLast(WordDeletion.count(text, -steps)))
        steps += drag.move(-43f, 2f)
        assertEquals("mundo, ação! ", text.takeLast(WordDeletion.count(text, -steps)))
        steps += drag.move(-23f, 1f)
        assertEquals("ação! ", text.takeLast(WordDeletion.count(text, -steps)))
        steps += drag.move(0f, 0f)
        assertEquals(0, WordDeletion.count(text, -steps))
    }

    @Test fun wordDeletionPreservesUnicodeBoundariesAndContractions() {
        val beforeCursor = "Eu digo não e café, 🫶 "
        assertEquals("café, 🫶 ", beforeCursor.takeLast(WordDeletion.count(beforeCursor, 1)))
        val combining = "x cafe\u0301"
        assertEquals("cafe\u0301", combining.takeLast(WordDeletion.count(combining, 1)))
        val english = "I don't "
        assertEquals("don't ", english.takeLast(WordDeletion.count(english, 1)))
        assertEquals(0, WordDeletion.count("", 3))
    }

    @Test fun portugueseLayoutIncludesCWithCedillaAndAccentsInBothCases() {
        val text = EditorPolicy.from(1, 0)
        val pt = KeyboardLayout.rows(Language.PT, Layer.LETTERS, ShiftMode.LOWER, text).flatten()
        val en = KeyboardLayout.rows(Language.EN, Layer.LETTERS, ShiftMode.LOWER, text).flatten()
        val upper = KeyboardLayout.rows(Language.PT, Layer.LETTERS, ShiftMode.LOCKED, text).flatten()
        assertTrue(pt.any { it.label == "ç" })
        assertFalse(en.any { it.label == "ç" })
        assertTrue(upper.any { it.label == "Ç" })
        assertTrue(upper.first { it.label == "A" }.alternatives.containsAll(listOf("Á", "À", "Â", "Ã")))
        assertTrue(pt.first { it.label == "o" }.alternatives.contains("õ"))
    }

    @Test fun everySpecializedLayerKeepsBackspaceAndEditorAction() {
        for (layer in Layer.entries) {
            val editor = EditorPolicy.from(if (layer == Layer.NUMBER) 0x3002 else 1, 3)
            val layout = KeyboardLayout.rows(Language.PT, layer, ShiftMode.LOWER, editor).flatten()
            assertTrue(layout.any { it.kind == KeyKind.DELETE })
            assertEquals("⌕", layout.single { it.kind == KeyKind.ENTER }.label)
            if (layer == Layer.NUMBER || layer == Layer.PHONE) {
                for (digit in '0'..'9') assertTrue(layout.any { it.label == digit.toString() })
            }
        }
    }
}
