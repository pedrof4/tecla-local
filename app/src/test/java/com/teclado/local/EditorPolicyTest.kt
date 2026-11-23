package com.teclado.local

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.teclado.local.core.EditorAction
import com.teclado.local.core.EditorPolicy
import com.teclado.local.core.Layer
import org.junit.Assert.*
import org.junit.Test

class EditorPolicyTest {
    @Test fun mapsAndroidEditorActions() {
        val actions = mapOf(
            EditorInfo.IME_ACTION_SEARCH to EditorAction.SEARCH,
            EditorInfo.IME_ACTION_SEND to EditorAction.SEND,
            EditorInfo.IME_ACTION_DONE to EditorAction.DONE,
            EditorInfo.IME_ACTION_NEXT to EditorAction.NEXT,
            EditorInfo.IME_ACTION_PREVIOUS to EditorAction.PREVIOUS,
            EditorInfo.IME_ACTION_GO to EditorAction.GO
        )
        for ((options, action) in actions) {
            assertEquals(action, EditorPolicy.from(InputType.TYPE_CLASS_TEXT, options).action)
        }
        val options = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        assertEquals(EditorAction.ENTER, EditorPolicy.from(InputType.TYPE_CLASS_TEXT, options).action)
        assertTrue(EditorPolicy.from(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_NONE, true).customAction)
        assertFalse(EditorPolicy.from(InputType.TYPE_CLASS_TEXT, options, true).customAction)
    }

    @Test fun textAndNumericPasswordsDisablePrivateFeatures() {
        val passwords = listOf(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        )
        for (type in passwords) {
            val policy = EditorPolicy.from(type, EditorInfo.IME_ACTION_DONE)
            assertTrue(policy.sensitive)
            assertFalse(policy.suggestions)
            assertFalse(policy.learning)
        }
    }

    @Test fun mapsNumberAndPhoneFieldsAndTheirModifiers() {
        val number = EditorPolicy.from(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED or
            InputType.TYPE_NUMBER_FLAG_DECIMAL, EditorInfo.IME_ACTION_DONE)
        assertEquals(Layer.NUMBER, number.layer)
        assertTrue(number.signed)
        assertTrue(number.decimal)
        assertFalse(number.suggestions)
        assertEquals(Layer.PHONE, EditorPolicy.from(InputType.TYPE_CLASS_PHONE, 0).layer)
    }

    @Test fun honorsNoLearningNoSuggestionsAndEmail() {
        val noLearning = EditorPolicy.from(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        assertTrue(noLearning.suggestions)
        assertFalse(noLearning.learning)
        assertFalse(EditorPolicy.from(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 0).suggestions)
        val email = EditorPolicy.from(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 0)
        assertTrue(email.uriOrEmail)
        assertFalse(email.suggestions)
    }
}
