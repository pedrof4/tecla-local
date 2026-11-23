package com.teclado.local.core

import java.io.InputStream
import java.util.zip.GZIPInputStream

object EmbeddedDictionary {
    fun load(language: Language, open: (String) -> InputStream): Predictor {
        val suffix = language.tag.substringBefore('-')
        val words = open("words-$suffix.dict").use { input ->
            GZIPInputStream(input).bufferedReader().useLines { lines ->
                lines.map { line -> Word(line.substringBefore('\t'), line.substringAfter('\t').toInt()) }.toList()
            }
        }
        val next = open("next-$suffix.tsv").bufferedReader().useLines { lines ->
            lines.associate { line -> line.split('\t').let { it.first() to it.drop(1) } }
        }
        return Predictor(language, WordTrie(words), next)
    }
}
