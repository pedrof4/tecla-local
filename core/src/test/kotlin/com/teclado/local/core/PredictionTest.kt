package com.teclado.local.core

import org.junit.Assert.*
import org.junit.Test

class PredictionTest {
    private val trie = WordTrie(listOf(
        Word("hello", 10000), Word("help", 8000), Word("helmet", 800), Word("helium", 100),
        Word("world", 11000), Word("keyboard", 1500), Word("key", 1200)
    ))

    @Test fun trieFindsTerminalsAndRanksCompletions() {
        assertTrue(trie.contains("hello"))
        assertFalse(trie.contains("hel"))
        assertFalse(trie.contains("z"))
        assertEquals(listOf("hello", "help", "helmet", "helium"), trie.complete("hel").map { it.text })
        assertEquals(emptyList<Word>(), trie.complete("zz"))
    }

    @Test fun adjacentAndAccentedKeysAreCheaperThanRemoteKeys() {
        val distance = KeyboardDistance(Language.PT)
        assertEquals(0f, distance.substitution('a', 'a'), 0f)
        assertTrue(distance.substitution('ã', 'a') < distance.substitution('a', 's'))
        assertTrue(distance.substitution('a', 's') < distance.substitution('a', 'p'))
        assertTrue(distance.substitution('ç', 'l') < distance.substitution('ç', 'a'))
        assertTrue(distance.substitution('ç', 'c') < distance.substitution('ç', 'a'))
    }

    @Test fun correctsNeighboringKeyAndTranspositionWithCase() {
        val engine = Predictor(Language.EN, trie, emptyMap())
        assertEquals("hello", engine.predict(WordContext("hellp", "")).correction)
        assertEquals("Hello", engine.predict(WordContext("Hlelo", "")).correction)
        assertEquals("HELLO", engine.predict(WordContext("HELLP", "")).correction)
        assertNull(engine.predict(WordContext("hello", "")).correction)
        assertNull(engine.predict(WordContext("hell", "")).correction)
    }

    @Test fun prefersCorrectPortugueseAccents() {
        val engine = Predictor(Language.PT,
            WordTrie(listOf(Word("ação", 3000), Word("acaso", 500), Word("avisar", 120))), emptyMap())
        assertEquals("ação", engine.predict(WordContext("acao", "")).correction)
        assertEquals("Ação", engine.predict(WordContext("Aç", "")).choices.first())
        assertTrue(engine.knows("AÇÃO"))
    }

    @Test fun suggestsFollowingWordAndCompletesLearnedWord() {
        val engine = Predictor(Language.EN, trie, mapOf("hello" to listOf("world", "there")))
        assertEquals("world", engine.predict(WordContext.from("hello ")).choices.first())
        assertEquals(WordContext("wo", "hello"), WordContext.from("hello wo"))
        assertEquals("world", engine.predict(WordContext.from("hello wo")).choices.first())
        assertEquals("localword", engine.predict(WordContext("loc", ""), mapOf("localword" to 2)).choices.first())
        assertNull(engine.predict(WordContext("localword", ""), mapOf("localword" to 2)).correction)
    }
}
