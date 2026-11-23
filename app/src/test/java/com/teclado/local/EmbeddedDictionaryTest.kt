package com.teclado.local

import com.teclado.local.core.EmbeddedDictionary
import com.teclado.local.core.Language
import com.teclado.local.core.WordContext
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddedDictionaryTest {
    private fun load(language: Language) = EmbeddedDictionary.load(language) { name ->
        File("src/main/assets", name).inputStream()
    }

    @Test fun portugueseAssetPredictsCorrectionsAndNextWords() {
        val engine = load(Language.PT)
        assertTrue(engine.knows("teclado"))
        assertEquals("ação", engine.predict(WordContext("acao", "")).correction)
        assertEquals("dia", engine.predict(WordContext.from("bom ")).choices.first())
        assertTrue("português" in engine.predict(WordContext("portugu", "")).choices)
    }

    @Test fun englishAssetPredictsCorrectionsAndNextWords() {
        val engine = load(Language.EN)
        assertTrue(engine.knows("keyboard"))
        assertEquals("hello", engine.predict(WordContext("hellp", "")).correction)
        assertEquals("morning", engine.predict(WordContext.from("good ")).choices.first())
        assertTrue("keyboard" in engine.predict(WordContext("keyboa", "")).choices)
    }
}
