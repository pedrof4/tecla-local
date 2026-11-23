package com.teclado.local

import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import com.teclado.local.core.DoubleSpace
import com.teclado.local.core.EditorAction
import com.teclado.local.core.EditorPolicy
import com.teclado.local.core.Key
import com.teclado.local.core.KeyKind
import com.teclado.local.core.Language
import com.teclado.local.core.Layer
import com.teclado.local.core.Prediction
import com.teclado.local.core.ShiftState
import com.teclado.local.core.WordContext

class KeyboardService : InputMethodService(), KeyboardPanel.Callbacks {
    private val main = Handler(Looper.getMainLooper())
    private val editor = EditorSession { currentInputConnection }
    private val shift = ShiftState()
    private val doubleSpace = DoubleSpace()
    private lateinit var preferences: KeyboardPreferences
    private lateinit var predictor: LocalPrediction
    private lateinit var clipboard: ClipboardHistory
    private var panel: KeyboardPanel? = null
    private var language = Language.PT
    private var policy = EditorPolicy.from(1, 0)
    private var layer = Layer.LETTERS
    private var info: EditorInfo? = null
    private var strip = Strip.SUGGESTIONS
    private var emoji = false
    private var searching = false
    private var query = ""
    private var visible = false
    private var gesturing = false
    private var focusVersion = 0L
    private var pendingContext: WordContext? = null
    private var predictionContext: WordContext? = null
    private var prediction = Prediction(emptyList())

    private val configListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "language") {
            if (language != preferences.language) setLanguage(preferences.language, persist = false)
        } else {
            panel?.updateAppearance()
            applyNavigationBar()
            if (key == "learning") {
                invalidatePrediction()
                suggest()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = KeyboardPreferences(this)
        language = preferences.language
        predictor = LocalPrediction(this) { main.post(it) }
        predictor.warm(language)
        clipboard = ClipboardHistory(this) { toolbar() }
        preferences.store.registerOnSharedPreferenceChangeListener(configListener)
    }

    override fun onCreateInputView(): View {
        return KeyboardPanel(this, preferences, this).also {
            panel = it
            it.updateAppearance()
            render(force = true)
            applyNavigationBar()
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigureWindow(win: android.view.Window, isFullscreen: Boolean, isCandidatesOnly: Boolean) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly)
        applyNavigationBar()
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        panel?.stopTouch()
        info = attribute
        policy = editorPolicy(attribute)
        editor.start(attribute.initialSelStart, attribute.initialSelEnd, policy.sensitive)
        layer = policy.layer
        shift.reset()
        doubleSpace.reset()
        resetEmoji()
        invalidatePrediction()
        if (policy.sensitive) clipboard.stop()
        if (visible) {
            render(force = true)
            updateClipboard()
            suggest()
        }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        visible = true
        panel?.updateAppearance()
        render(force = true)
        applyNavigationBar()
        updateClipboard()
        suggest()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        visible = false
        panel?.stopTouch()
        clipboard.stop()
        resetEmoji()
        invalidatePrediction()
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        visible = false
        panel?.stopTouch()
        clipboard.stop()
        editor.start(-1, -1, true)
        info = null
        invalidatePrediction()
        super.onFinishInput()
    }

    override fun onDestroy() {
        visible = false
        panel?.stopTouch()
        clipboard.stop()
        invalidatePrediction()
        preferences.store.unregisterOnSharedPreferenceChangeListener(configListener)
        predictor.close()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        panel?.updateAppearance()
        applyNavigationBar()
        if (searching) panel?.updateEmojiQuery(query)
    }

    override fun onCurrentInputMethodSubtypeChanged(subtype: InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(subtype)
        val tag = subtype?.languageTag.orEmpty()
        if (tag.isNotEmpty() && ::preferences.isInitialized) {
            setLanguage(if (tag.startsWith("en")) Language.EN else Language.PT, persist = true)
        }
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int,
                                   newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        editor.updateSelection(newSelStart, newSelEnd)
        if (newSelStart != newSelEnd && !gesturing) doubleSpace.reset()
        suggest()
    }

    override fun key(key: Key) {
        if (key.kind != KeyKind.SPACE) doubleSpace.reset()
        if (searching) {
            when (key.kind) {
                KeyKind.TEXT -> searchAppend(key.label)
                KeyKind.SPACE -> searchAppend(" ")
                KeyKind.DELETE -> setQuery(query.dropLast(1))
                KeyKind.SHIFT -> tapShift()
                KeyKind.ENTER -> EmojiCatalog.search(query).firstOrNull()?.let { emojiInsert(it.glyph) }
                KeyKind.LANGUAGE -> changeLanguage()
                KeyKind.ABC, KeyKind.EMOJI, KeyKind.SYMBOLS, KeyKind.EXTENDED -> emojiClose()
            }
            return
        }
        when (key.kind) {
            KeyKind.TEXT -> type(key.label)
            KeyKind.SHIFT -> tapShift()
            KeyKind.DELETE -> { editor.delete(); suggest() }
            KeyKind.SPACE -> space()
            KeyKind.ENTER -> enter()
            KeyKind.LANGUAGE -> changeLanguage()
            KeyKind.SYMBOLS -> setLayer(Layer.SYMBOLS)
            KeyKind.EXTENDED -> setLayer(Layer.EXTENDED)
            KeyKind.ABC -> setLayer(Layer.LETTERS)
            KeyKind.EMOJI -> if (!policy.sensitive) {
                emoji = true
                render()
            }
        }
    }

    override fun alternate(text: String) {
        doubleSpace.reset()
        if (searching) searchAppend(text) else type(text)
    }

    override fun lockShift() {
        doubleSpace.reset()
        shift.lock()
        render()
        if (searching) panel?.updateEmojiQuery(query)
    }

    override fun changeLanguage() = setLanguage(language.other(), persist = true)

    override fun moveCursor(steps: Int) {
        doubleSpace.reset()
        editor.move(steps)
        suggest()
    }

    override fun previewDeletion(words: Int): String {
        doubleSpace.reset()
        gesturing = true
        return editor.previewDeletion(words)
    }

    override fun finishDeletion(apply: Boolean) {
        gesturing = false
        if (apply) editor.applyPreview() else editor.cancelPreview()
        suggest()
    }

    override fun vibrate() {
        val duration = preferences.haptic
        if (duration == 0) return
        val device = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        if (device.hasVibrator()) device.vibrate(VibrationEffect.createOneShot(duration.toLong(),
            VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun cycleStrip() {
        strip = Strip.entries[(strip.ordinal + 1) % Strip.entries.size]
        updateClipboard()
        toolbar()
    }

    override fun acceptSuggestion(text: String) {
        if (!policy.suggestions) return
        val context = WordContext.from(editor.before())
        if (predictionContext != context || text !in prediction.choices) {
            suggest()
            return
        }
        doubleSpace.reset()
        if (editor.commit("$text ", context.prefix.length)) learn(text)
        shift.consume()
        render()
        suggest()
    }

    override fun paste(text: String?) {
        if (policy.sensitive) return
        val pasted = text ?: clipboard.pasteCurrent()?.toString() ?: return
        doubleSpace.reset()
        editor.commit(pasted)
        suggest()
    }

    override fun pin(text: String) { if (!policy.sensitive) clipboard.pin(text) }

    override fun clearClipboard() = clipboard.clear()

    override fun undo() {
        doubleSpace.reset()
        editor.undo()
        suggest()
    }

    override fun settings() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun switchIme() {
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }

    override fun emojiSearch() {
        if (!emoji || searching) return
        searching = true
        render()
        panel?.updateEmojiQuery(query)
    }

    override fun emojiInsert(glyph: String) {
        if (!emoji || policy.sensitive) return
        editor.commit(glyph)
        doubleSpace.reset()
        emojiClose()
    }

    override fun emojiClose() {
        resetEmoji()
        render()
        suggest()
    }

    override fun emojiClearSearch() = setQuery("")

    private fun setLanguage(newLanguage: Language, persist: Boolean) {
        if (language != newLanguage) {
            language = newLanguage
            doubleSpace.reset()
            if (::predictor.isInitialized) predictor.warm(language)
            invalidatePrediction()
            render()
            if (searching) panel?.updateEmojiQuery(query)
            suggest()
        }
        if (persist && preferences.language != language) preferences.language = language
    }

    private fun setLayer(newLayer: Layer) {
        layer = newLayer
        render()
    }

    private fun tapShift() {
        shift.tap(SystemClock.uptimeMillis())
        render()
        if (searching) panel?.updateEmojiQuery(query)
    }

    private fun type(text: String) {
        val finished = if (policy.learning && preferences.learning &&
            text.none { it.isLetter() || it == '\'' || it == '’' }) WordContext.from(editor.before()).prefix else ""
        if (editor.commit(text) && finished.isNotEmpty()) learn(finished)
        if (text.any(Char::isLetter)) shift.consume()
        render()
        suggest()
    }

    private fun space() {
        val now = SystemClock.uptimeMillis()
        val before = if (policy.suggestions) editor.before() else ""
        if (policy.suggestions && preferences.doubleSpace && doubleSpace.shouldReplace(now, before)) {
            if (!editor.commit(". ", 1)) editor.commit(" ")
        } else {
            val words = WordContext.from(before)
            val correction = prediction.correction?.takeIf {
                policy.suggestions && preferences.autocorrect && words.prefix.isNotBlank() && predictionContext == words
            }
            val corrected = correction != null && editor.commit("$correction ", words.prefix.length)
            if (!corrected && editor.commit(" ") && words.prefix.isNotEmpty()) learn(words.prefix)
        }
        suggest()
    }

    private fun enter() {
        val attribute = info ?: return
        val ic = currentInputConnection ?: return
        if (!policy.customAction && policy.action == EditorAction.ENTER) {
            val prefix = if (policy.learning && preferences.learning) WordContext.from(editor.before()).prefix else ""
            if (editor.enter() && prefix.isNotEmpty()) learn(prefix)
        } else {
            val action = if (policy.customAction) attribute.actionId else policy.action.id
            if (!ic.performEditorAction(action)) editor.enter()
        }
        suggest()
    }

    private fun learn(text: String) {
        if (policy.learning && preferences.learning) predictor.learn(language, text)
    }

    private fun suggest() {
        if (!visible || !policy.suggestions || emoji || gesturing) return
        val words = WordContext.from(editor.before())
        if (pendingContext == words) return
        if (predictionContext == words) {
            if (pendingContext != null) {
                pendingContext = null
                focusVersion++
            }
            return
        }
        pendingContext = words
        val generation = ++focusVersion
        predictor.request(language, words, policy.learning && preferences.learning) { result ->
            if (generation == focusVersion && visible && policy.suggestions) {
                pendingContext = null
                predictionContext = words
                prediction = result
                toolbar()
            }
        }
    }

    private fun invalidatePrediction() {
        focusVersion++
        pendingContext = null
        predictionContext = null
        prediction = Prediction(emptyList())
        toolbar()
    }

    private fun updateClipboard() {
        if (visible && !policy.sensitive) clipboard.start() else clipboard.stop()
    }

    private fun toolbar() {
        if (!::clipboard.isInitialized) return
        panel?.setToolbar(strip, if (policy.suggestions) prediction.choices else emptyList(),
            if (policy.sensitive) emptyList() else clipboard.items)
    }

    private fun render(force: Boolean = false) {
        panel?.render(KeyboardPanel.State(language, layer, shift.mode, policy,
            info?.actionLabel?.toString()?.takeIf { policy.customAction }, emoji, searching), force)
        toolbar()
    }

    private fun searchAppend(text: String) {
        setQuery((query + text).take(48))
        if (text.any(Char::isLetter)) {
            shift.consume()
            render()
            panel?.updateEmojiQuery(query)
        }
    }

    private fun setQuery(text: String) {
        query = text
        panel?.updateEmojiQuery(query)
    }

    private fun resetEmoji() {
        emoji = false
        searching = false
        query = ""
    }

    @Suppress("DEPRECATION")
    private fun applyNavigationBar() {
        if (!::preferences.isInitialized) return
        val activeWindow = window?.window ?: return
        val palette = Palette.from(this, preferences.theme)
        activeWindow.navigationBarColor = palette.background
        if (Build.VERSION.SDK_INT >= 29) activeWindow.isNavigationBarContrastEnforced = false
        activeWindow.decorView.systemUiVisibility = if (palette.light) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
    }
}

internal fun editorPolicy(info: EditorInfo): EditorPolicy =
    EditorPolicy.from(info.inputType, info.imeOptions, info.actionLabel != null)
