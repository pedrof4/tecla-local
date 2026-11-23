package com.teclado.local.core

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln

data class Word(val text: String, val frequency: Int)
data class Prediction(val choices: List<String>, val correction: String? = null)

class WordTrie(input: List<Word>) {
    private val words = input.distinctBy(Word::text).sortedByDescending(Word::frequency)
    private var letters = CharArray(1024)
    private var children = IntArray(1024)
    private var siblings = IntArray(1024)
    private var terminal = IntArray(1024)
    private var best = IntArray(1024 * TOP_COUNT)
    private var size = 1

    init {
        words.forEachIndexed { index, word ->
            var node = 0
            record(node, index)
            for (letter in word.text) {
                var target = child(node, letter)
                if (target == 0) {
                    if (size == letters.size) grow()
                    target = size++
                    letters[target] = letter
                    siblings[target] = children[node]
                    children[node] = target
                }
                node = target
                record(node, index)
            }
            terminal[node] = index + 1
        }
    }

    fun contains(word: String): Boolean = nodeFor(word).let { it >= 0 && terminal[it] > 0 }

    fun complete(prefix: String): List<Word> {
        val node = nodeFor(prefix)
        if (node < 0) return emptyList()
        return (0 until TOP_COUNT).mapNotNull { slot ->
            best[node * TOP_COUNT + slot].takeIf { it > 0 }?.let { words[it - 1] }
        }
    }

    fun closest(query: String, distance: KeyboardDistance): List<Word> {
        if (query.length !in 3..24) return emptyList()
        val limit = if (query.length < 7) 1.06f else 1.41f
        val rows = Array(query.length + 3) { FloatArray(query.length + 1) }
        for (column in 0..query.length) rows[0][column] = column.toFloat()
        val candidates = ArrayList<Pair<Word, Double>>(4)
        fun walk(parent: Int, depth: Int) {
            if (depth >= rows.size) return
            var node = children[parent]
            while (node != 0) {
                val letter = letters[node]
                val row = rows[depth]
                val previous = rows[depth - 1]
                row[0] = depth.toFloat()
                var minimum = row[0]
                for (column in 1..query.length) {
                    val typed = query[column - 1]
                    var cost = minOf(previous[column] + 1f, row[column - 1] + 1f,
                        previous[column - 1] + distance.substitution(letter, typed))
                    if (depth > 1 && column > 1 && letter == query[column - 2] &&
                        letters[parent] == typed) {
                        cost = minOf(cost, rows[depth - 2][column - 2] + .65f)
                    }
                    row[column] = cost
                    minimum = minOf(minimum, cost)
                }
                val cost = row[query.length]
                if (terminal[node] > 0 && cost <= limit) {
                    val word = words[terminal[node] - 1]
                    val score = cost - ln(word.frequency + 1.0) * .042
                    val insertion = candidates.indexOfFirst { it.second > score }
                    if (insertion >= 0) candidates.add(insertion, word to score)
                    else if (candidates.size < TOP_COUNT) candidates.add(word to score)
                    if (candidates.size > TOP_COUNT) candidates.removeAt(TOP_COUNT)
                }
                if (minimum <= limit) walk(node, depth + 1)
                node = siblings[node]
            }
        }
        walk(0, 1)
        return candidates.map { it.first }
    }

    private fun nodeFor(word: String): Int {
        var node = 0
        for (letter in word) {
            node = child(node, letter)
            if (node == 0) return -1
        }
        return node
    }

    private fun child(parent: Int, letter: Char): Int {
        var node = children[parent]
        while (node != 0 && letters[node] != letter) node = siblings[node]
        return node
    }

    private fun record(node: Int, wordIndex: Int) {
        val start = node * TOP_COUNT
        for (index in start until start + TOP_COUNT) {
            if (best[index] == 0) {
                best[index] = wordIndex + 1
                return
            }
        }
    }

    private fun grow() {
        val capacity = letters.size * 2
        letters = letters.copyOf(capacity)
        children = children.copyOf(capacity)
        siblings = siblings.copyOf(capacity)
        terminal = terminal.copyOf(capacity)
        best = best.copyOf(capacity * TOP_COUNT)
    }

    companion object {
        private const val TOP_COUNT = 4
    }
}

class KeyboardDistance(language: Language) {
    private data class Point(val x: Float, val y: Int)
    private val positions: Map<Char, Point> = buildMap {
        val middle = if (language == Language.PT) "asdfghjklç" else "asdfghjkl"
        listOf("qwertyuiop", middle, "zxcvbnm").forEachIndexed { row, keys ->
            val offset = when (row) {
                0 -> 0f
                1 -> if (language == Language.PT) 0f else .5f
                else -> 1.25f
            }
            keys.forEachIndexed { column, char -> put(char, Point(column + offset, row)) }
        }
    }
    private val basic = "áàâãäåéêèëíîìïñóôõòöøúüûùýÿćčśžź"
        .associateWith { SearchText.fold(it.toString()).first() }

    fun substitution(expected: Char, typed: Char): Float {
        if (expected == typed) return 0f
        val a = basic[expected] ?: expected
        val b = basic[typed] ?: typed
        if (a == b || (a == 'ç' && b == 'c') || (a == 'c' && b == 'ç')) return .30f
        val from = positions[a] ?: return 1.28f
        val to = positions[b] ?: return 1.28f
        return if (abs(from.y - to.y) <= 1 && abs(from.x - to.x) <= 1.18f) .58f else 1.28f
    }
}

object SearchText {
    private val marks = Regex("\\p{M}+")
    fun fold(text: String): String {
        return marks.replace(Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD), "")
    }
}

data class WordContext(val prefix: String, val previous: String) {
    companion object {
        private val tail = Regex("[\\p{L}\\p{M}’']+$")
        private val prior = Regex("([\\p{L}\\p{M}’']+) +$")
        fun from(beforeCursor: String): WordContext {
            val match = tail.find(beforeCursor)
            val beforePrefix = if (match == null) beforeCursor else beforeCursor.substring(0, match.range.first)
            return WordContext(match?.value.orEmpty(), prior.find(beforePrefix)?.groupValues?.get(1).orEmpty())
        }
    }
}

class Predictor(
    private val language: Language,
    private val trie: WordTrie,
    private val nextWords: Map<String, List<String>>
) {
    private val distance = KeyboardDistance(language)

    fun predict(context: WordContext, learned: Map<String, Int> = emptyMap()): Prediction {
        val raw = context.prefix
        val prefix = normalize(raw)
        if (prefix.length > 24 || (prefix.isNotEmpty() && prefix.none(Char::isLetter))) {
            return Prediction(emptyList())
        }
        val next = nextWords[normalize(context.previous)].orEmpty()
        val completion = trie.complete(prefix).map(Word::text)
        val personal = if (prefix.isEmpty()) emptyList() else learned.entries.asSequence()
            .filter { it.key.startsWith(prefix) }.sortedByDescending { it.value }.take(3).map { it.key }.toList()
        val recognized = prefix.isEmpty() || trie.contains(prefix) || learned.containsKey(prefix)
        val alternatives = if (recognized) emptyList() else trie.closest(prefix, distance).map(Word::text)
        val candidate = alternatives.firstOrNull()
        // If the text is a prefix of a known word, a separator intentionally keeps the prefix.
        val correction = candidate?.takeIf {
            prefix.length >= 4 && completion.isEmpty() &&
                (candidate.length == prefix.length || prefix.length >= 5)
        }
        val choices = if (prefix.isEmpty()) next + completion else
            listOfNotNull(correction) + next.filter { it.startsWith(prefix) } + personal +
                completion + alternatives
        fun withCase(word: String): String = when {
            raw.length > 1 && raw.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase(language.locale)
            raw.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.titlecase(language.locale) }
            else -> word
        }
        return Prediction(choices.asSequence().distinct().take(3).map(::withCase).toList(),
            correction?.let(::withCase))
    }

    fun knows(text: String): Boolean = trie.contains(normalize(text))

    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(language.locale).replace('’', '\''), Normalizer.Form.NFC)
}
