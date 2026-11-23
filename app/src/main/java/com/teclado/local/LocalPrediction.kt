package com.teclado.local

import android.content.Context
import android.content.SharedPreferences
import com.teclado.local.core.EmbeddedDictionary
import com.teclado.local.core.Language
import com.teclado.local.core.Prediction
import com.teclado.local.core.Predictor
import com.teclado.local.core.WordContext
import java.util.concurrent.Executors
import java.util.concurrent.Future

internal class LocalPrediction(private val context: Context, private val deliver: (Runnable) -> Unit) {
    private val worker = Executors.newSingleThreadExecutor()
    private val predictors = mutableMapOf<Language, Predictor>()
    private val learningStore = learningPreferences(context)
    private var pending: Future<*>? = null

    fun warm(language: Language) {
        worker.submit { predictor(language) }
    }

    fun request(language: Language, words: WordContext, useLearning: Boolean, result: (Prediction) -> Unit) {
        pending?.cancel(false)
        pending = worker.submit {
            val prediction = predictor(language).predict(words, if (useLearning) learned(language) else emptyMap())
            deliver(Runnable { result(prediction) })
        }
    }

    fun learn(language: Language, raw: String) {
        val word = raw.lowercase(language.locale).replace('’', '\'')
        if (word.length !in 3..24 || !word.any(Char::isLetter) ||
            word.any { !it.isLetter() && it != '\'' && Character.getType(it) != Character.NON_SPACING_MARK.toInt() }) return
        val generation = learningStore.getInt(REVISION, 0)
        worker.submit {
            if (predictor(language).knows(word)) return@submit
            synchronized(learningStore) {
                if (generation != learningStore.getInt(REVISION, 0)) return@synchronized
                val values = learned(language)
                val key = "${language.name}:$word"
                val edit = learningStore.edit().putInt(key, ((values[word] ?: 0) + 1).coerceAtMost(1000))
                if (word !in values && values.size >= 300) {
                    values.minByOrNull { it.value }?.let { edit.remove("${language.name}:${it.key}") }
                }
                edit.apply()
            }
        }
    }

    fun close() {
        pending?.cancel(false)
        worker.shutdown()
    }

    private fun learned(language: Language): Map<String, Int> {
        val prefix = "${language.name}:"
        return learningStore.all.mapNotNull { (key, value) ->
            if (key.startsWith(prefix) && value is Int) key.removePrefix(prefix) to value else null
        }.toMap()
    }

    private fun predictor(language: Language): Predictor = predictors.getOrPut(language) {
        EmbeddedDictionary.load(language) { name -> context.assets.open(name) }
    }

    companion object {
        private const val REVISION = "revision"
        private fun learningPreferences(context: Context): SharedPreferences =
            context.getSharedPreferences("learned_words", Context.MODE_PRIVATE)

        fun clearLearning(context: Context) {
            val store = learningPreferences(context)
            synchronized(store) {
                store.edit().clear().putInt(REVISION, store.getInt(REVISION, 0) + 1).apply()
            }
        }
    }
}
