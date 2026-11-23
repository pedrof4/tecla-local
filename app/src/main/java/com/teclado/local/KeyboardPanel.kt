package com.teclado.local

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.teclado.local.core.EditorAction
import com.teclado.local.core.EditorPolicy
import com.teclado.local.core.HorizontalGesture
import com.teclado.local.core.Key
import com.teclado.local.core.KeyKind
import com.teclado.local.core.KeyboardLayout
import com.teclado.local.core.Language
import com.teclado.local.core.Layer
import com.teclado.local.core.ShiftMode
import kotlin.math.max

internal enum class Strip(val icon: String, val label: Int) {
    SUGGESTIONS("✦", R.string.strip_suggestions),
    CLIPBOARD("▤", R.string.strip_clipboard),
    TOOLS("⋯", R.string.strip_tools)
}

@SuppressLint("ViewConstructor")
internal class KeyboardPanel(
    context: Context,
    private val preferences: KeyboardPreferences,
    private val callbacks: Callbacks
) : LinearLayout(context) {

    interface Callbacks {
        fun key(key: Key)
        fun alternate(text: String)
        fun lockShift()
        fun changeLanguage()
        fun moveCursor(steps: Int)
        fun previewDeletion(words: Int): String
        fun finishDeletion(apply: Boolean)
        fun vibrate()
        fun cycleStrip()
        fun acceptSuggestion(text: String)
        fun paste(text: String? = null)
        fun pin(text: String)
        fun clearClipboard()
        fun undo()
        fun settings()
        fun switchIme()
        fun emojiSearch()
        fun emojiInsert(glyph: String)
        fun emojiClose()
        fun emojiClearSearch()
    }

    private val bar = horizontal()
    private val body = vertical()
    private val rows = vertical()
    private val emojiResults = horizontalScroll()
    private var preview: PopupWindow? = null
    private var alternatives: PopupWindow? = null
    private var options = emptyList<TextView>()
    private var deletePreview = ""
    private var cancelActiveTouch: (() -> Unit)? = null
    private var strip = Strip.SUGGESTIONS
    private var suggestions = emptyList<String>()
    private var clips = emptyList<Clip>()
    private var state: State? = null
    private var emojiCategory = R.string.emoji_faces
    private var palette = Palette.from(context, preferences.theme)
    private var rowHeight = context.dp(49)
    private val adjustNavigation = Runnable {
        if (Build.VERSION.SDK_INT >= 30 && isAttachedToWindow && height > 0) {
            val metrics = context.getSystemService(WindowManager::class.java).currentWindowMetrics
            val navigation = WindowInsets.Type.navigationBars()
            val inset = max(
                metrics.windowInsets.getInsetsIgnoringVisibility(navigation).bottom,
                rootWindowInsets?.getInsets(navigation)?.bottom ?: 0
            )
            val position = IntArray(2).also(::getLocationOnScreen)
            val safeBottom = metrics.bounds.bottom - inset
            val overlap = (position[1] + height - safeBottom).coerceIn(0, inset)
            val bottom = context.dp(4) + overlap
            if (paddingBottom != bottom) setPadding(paddingLeft, paddingTop, paddingRight, bottom)
        }
    }

    data class State(
        val language: Language,
        val layer: Layer,
        val shift: ShiftMode,
        val policy: EditorPolicy,
        val actionLabel: String?,
        val emoji: Boolean,
        val searching: Boolean
    )

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        setPadding(context.dp(3), context.dp(3), context.dp(3), context.dp(4))
        addView(bar, LayoutParams(-1, context.dp(42)))
        addView(body, LayoutParams(-1, -2))
        if (Build.VERSION.SDK_INT >= 30) {
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> scheduleNavigationInset() }
            setOnApplyWindowInsetsListener { _, insets ->
                scheduleNavigationInset()
                insets
            }
        }
    }

    private fun scheduleNavigationInset() {
        removeCallbacks(adjustNavigation)
        post(adjustNavigation)
    }

    fun updateAppearance() {
        palette = Palette.from(context, preferences.theme)
        setBackgroundColor(palette.background)
        val height = context.resources.configuration.screenHeightDp
        val natural = 51f * preferences.height / 100f
        rowHeight = context.dp(if (height < 500) minOf(natural, max(29f, (height * .66f - 46) / 4)) else natural)
        state?.let { render(it, force = true) }
    }

    fun render(state: State, force: Boolean = false) {
        if (!force && this.state == state) return
        dismissPopups()
        val priorState = this.state
        this.state = state
        if (force || priorState == null || priorState.emoji != state.emoji ||
            priorState.searching != state.searching || priorState.policy != state.policy) renderStrip()
        body.removeAllViews()
        rows.removeAllViews()
        if (state.emoji && !state.searching) {
            buildEmojiBrowser()
            return
        }
        if (state.searching) {
            (emojiResults.parent as? LinearLayout)?.removeView(emojiResults)
            body.addView(emojiResults, LayoutParams(-1, context.dp(43)))
        }
        body.addView(rows, LayoutParams(-1, -2))
        val editorPolicy = if (state.searching) state.policy.copy(
            layer = Layer.LETTERS, action = EditorAction.SEARCH, customAction = false, uriOrEmail = false
        ) else state.policy
        val layoutRows = KeyboardLayout.rows(state.language, if (state.searching) Layer.LETTERS else state.layer,
            state.shift, editorPolicy)
        layoutRows.forEachIndexed { index, keys ->
            val row = horizontal()
            row.isMotionEventSplittingEnabled = false
            val inset = if ((state.layer == Layer.LETTERS || state.searching) &&
                state.language == Language.EN && index == 1) context.dp(14) else 0
            row.setPadding(inset, 0, inset, 0)
            for (key in keys) {
                val params = LayoutParams(0, -1, key.weight).apply {
                    setMargins(context.dp(2), context.dp(2), context.dp(2), context.dp(3))
                }
                row.addView(KeyButton(key, state), params)
            }
            rows.addView(row, LayoutParams(-1, if (state.searching) rowHeight - context.dp(8) else rowHeight))
        }
    }

    fun setToolbar(mode: Strip, suggestions: List<String>, clips: List<Clip>) {
        if (strip == mode && this.suggestions == suggestions && this.clips == clips) return
        strip = mode
        this.suggestions = suggestions
        this.clips = clips
        if (state?.emoji != true && deletePreview.isEmpty()) renderStrip()
    }

    fun showDeletion(text: String) {
        if (deletePreview == text) return
        deletePreview = text
        renderStrip()
    }

    fun updateEmojiQuery(query: String) {
        bar.findViewWithTag<TextView>("emoji-query")?.apply {
            text = query.ifBlank { context.getString(R.string.emoji_search) }
            contentDescription = context.getString(R.string.emoji_search) + if (query.isEmpty()) "" else " $query"
        }
        emojiResults.removeAllViews()
        val contents = horizontal()
        val matches = if (query.isBlank()) EmojiCatalog.categories.getValue(emojiCategory) else EmojiCatalog.search(query)
        if (matches.isEmpty()) contents.addView(status(context.getString(R.string.emoji_empty)))
        matches.forEach { addEmoji(contents, it) }
        emojiResults.addView(contents)
        emojiResults.scrollTo(0, 0)
    }

    fun stopTouch() {
        cancelActiveTouch?.invoke()
        dismissPopups()
        showDeletion("")
    }

    private fun renderStrip() {
        bar.removeAllViews()
        bar.gravity = Gravity.CENTER_VERTICAL
        val current = state ?: return
        if (current.emoji) {
            bar.addView(chip("‹", context.getString(R.string.emoji_close), callbacks::emojiClose), LayoutParams(context.dp(42), -1))
            val query = chip(context.getString(R.string.emoji_search),
                context.getString(R.string.emoji_search), callbacks::emojiSearch).apply { tag = "emoji-query" }
            bar.addView(query, LayoutParams(0, -1, 1f))
            if (current.searching) bar.addView(chip("×", context.getString(R.string.emoji_clear_search),
                callbacks::emojiClearSearch), LayoutParams(context.dp(43), -1))
            return
        }
        if (deletePreview.isNotEmpty()) {
            bar.addView(status(context.getString(R.string.delete_preview, deletePreview.replace('\n', ' '))),
                LayoutParams(-1, -1))
            return
        }
        val toolbar = chip(strip.icon, context.getString(R.string.strip_next, context.getString(strip.label)),
            callbacks::cycleStrip)
        toolbar.setOnLongClickListener { callbacks.switchIme(); true }
        bar.addView(toolbar, LayoutParams(context.dp(41), -1))
        when (strip) {
            Strip.SUGGESTIONS -> if (!current.policy.suggestions || suggestions.isEmpty()) {
                val message = if (current.policy.sensitive) R.string.private_input else R.string.no_suggestions
                bar.addView(status(context.getString(message)), LayoutParams(0, -1, 1f))
            } else {
                for (word in suggestions) {
                    bar.addView(chip(word, word) { callbacks.acceptSuggestion(word) }, LayoutParams(0, -1, 1f))
                }
            }
            Strip.CLIPBOARD -> {
                if (current.policy.sensitive || clips.isEmpty()) {
                    val message = if (current.policy.sensitive) R.string.private_input else R.string.no_clip
                    bar.addView(status(context.getString(message)), LayoutParams(0, -1, 1f))
                } else {
                    val scroll = horizontalScroll()
                    val items = horizontal()
                    for (item in clips) {
                        val label = (if (item.pinned) "★ " else "") + item.text.replace('\n', ' ').take(70)
                        items.addView(chip(label, label) { callbacks.paste(item.text) }.apply {
                            maxWidth = context.dp(153)
                            tooltipText = context.getString(R.string.clip_help)
                            setOnLongClickListener { callbacks.pin(item.text); true }
                        }, LayoutParams(-2, -1))
                    }
                    items.addView(chip(context.getString(R.string.clip_clear), action = callbacks::clearClipboard))
                    scroll.addView(items, LayoutParams(-2, -1))
                    bar.addView(scroll, LayoutParams(0, -1, 1f))
                }
            }
            Strip.TOOLS -> {
                val buttons = listOf(
                    chip("←", context.getString(R.string.left)) { callbacks.moveCursor(-1) },
                    chip("→", context.getString(R.string.right)) { callbacks.moveCursor(1) },
                    chip(context.getString(R.string.paste)) { callbacks.paste() }.apply {
                        isEnabled = !current.policy.sensitive
                        if (!isEnabled) alpha = .45f
                    },
                    chip("↶", context.getString(R.string.undo), callbacks::undo).apply {
                        isEnabled = !current.policy.sensitive
                        if (!isEnabled) alpha = .45f
                    },
                    chip("⚙", context.getString(R.string.settings), callbacks::settings)
                )
                for (button in buttons) bar.addView(button, LayoutParams(0, -1, 1f))
            }
        }
    }

    private fun buildEmojiBrowser() {
        val tabs = horizontalScroll()
        val buttons = horizontal()
        for (category in EmojiCatalog.categories.keys) {
            val label = context.getString(category)
            buttons.addView(chip(label, label) {
                emojiCategory = category
                body.removeAllViews()
                buildEmojiBrowser()
            }.apply {
                if (category == emojiCategory) setTextColor(palette.accent)
            }, LayoutParams(-2, -1))
        }
        tabs.addView(buttons, LayoutParams(-2, -1))
        body.addView(tabs, LayoutParams(-1, context.dp(39)))
        val scroll = ScrollView(context)
        val list = vertical()
        val columns = (context.resources.configuration.screenWidthDp / 51).coerceIn(5, 13)
        EmojiCatalog.categories.getValue(emojiCategory).chunked(columns).forEach { group ->
            val row = horizontal()
            group.forEach { addEmoji(row, it, equal = true) }
            repeat(columns - group.size) { row.addView(View(context), LayoutParams(0, -1, 1f)) }
            list.addView(row, LayoutParams(-1, context.dp(43)))
        }
        scroll.addView(list)
        body.addView(scroll, LayoutParams(-1, rowHeight * 4 - context.dp(39)))
    }

    private fun addEmoji(row: LinearLayout, emoji: Emoji, equal: Boolean = false) {
        row.addView(chip(emoji.glyph, emoji.keywords) { callbacks.emojiInsert(emoji.glyph) }.apply {
            textSize = 23f
        }, if (equal) LayoutParams(0, -1, 1f) else LayoutParams(context.dp(44), -1))
    }

    private fun horizontal() = LinearLayout(context).apply { orientation = HORIZONTAL }
    private fun vertical() = LinearLayout(context).apply { orientation = VERTICAL }
    private fun horizontalScroll() = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }

    private fun status(text: String) = TextView(context).apply {
        this.text = text
        textSize = 13f
        setTextColor(palette.muted)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        setPadding(context.dp(5), 0, context.dp(5), 0)
    }

    private fun chip(text: String, description: String = text, action: () -> Unit) = TextView(context).apply {
        this.text = text
        textSize = 15f
        contentDescription = description
        setTextColor(palette.ink)
        isFocusable = true
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(context.dp(8), 0, context.dp(8), 0)
        background = buttonBackground(Color.TRANSPARENT, bordered = false)
        setOnClickListener { action() }
    }

    private fun buttonBackground(color: Int, bordered: Boolean) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), corners(context, palette.highlight, 9, palette.accent))
        addState(intArrayOf(android.R.attr.state_focused), corners(context, palette.highlight, 9, palette.accent))
        addState(intArrayOf(), corners(context, color, 9, palette.border.takeIf { bordered }))
    }

    private fun showPreview(anchor: View, label: String) {
        preview?.dismiss()
        val bubble = status(label).apply {
            textSize = 27f
            setTextColor(palette.ink)
            background = corners(context, palette.highlight, 13, palette.accent)
        }
        preview = popup(anchor, bubble, max(context.dp(50), anchor.width + context.dp(17)), context.dp(51), false)
    }

    private fun showOptions(anchor: KeyButton, values: List<String>) {
        dismissPopups()
        val items = horizontal().apply {
            setPadding(context.dp(3), context.dp(3), context.dp(3), context.dp(3))
            background = corners(context, palette.surface, 12, palette.accent)
        }
        val width = minOf(context.dp(43), (this.width - context.dp(8)) / values.size)
        options = values.map { value ->
            chip(value) {
                dismissPopups()
                callbacks.alternate(value)
            }.apply { textSize = 19f }.also { items.addView(it, LayoutParams(width, -1)) }
        }
        alternatives = popup(anchor, items, width * options.size + context.dp(6), context.dp(49), true)
    }

    private fun popup(anchor: View, content: View, width: Int, height: Int, touchable: Boolean): PopupWindow {
        val x = IntArray(2).also(anchor::getLocationOnScreen)[0]
        val visible = Rect().also(anchor::getWindowVisibleDisplayFrame)
        val left = if (visible.width() >= width) {
            (x + (anchor.width - width) / 2).coerceIn(visible.left, visible.right - width)
        } else x
        return PopupWindow(content, width, height, false).apply {
            isTouchable = touchable
            isOutsideTouchable = touchable
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            elevation = context.dp(7).toFloat()
            if (anchor.isShown && anchor.windowToken != null) {
                showAsDropDown(anchor, left - x, -anchor.height - height - context.dp(1), Gravity.START)
            }
        }
    }

    private fun optionAt(rawX: Float, rawY: Float): TextView? = options.firstOrNull { button ->
        val position = IntArray(2).also(button::getLocationOnScreen)
        rawX >= position[0] && rawX < position[0] + button.width &&
            rawY >= position[1] && rawY < position[1] + button.height
    }

    private fun dismissPopups() {
        preview?.dismiss()
        alternatives?.dismiss()
        preview = null
        alternatives = null
        options = emptyList()
    }

    private inner class KeyButton(private val key: Key, private val state: State) : TextView(context) {
        private var gesture: HorizontalGesture? = null
        private var startX = 0f
        private var startY = 0f
        private var deleteSteps = 0
        private var handledLong = false
        private var pointer = false
        private var trackingTap = false
        private val gestureKey = !state.searching && (key.kind == KeyKind.SPACE ||
            (key.kind == KeyKind.DELETE && !state.policy.sensitive))
        private val longAction = when {
            key.alternatives.isNotEmpty() -> { { showOptions(this, key.alternatives) } }
            key.kind == KeyKind.SPACE && !state.searching -> callbacks::changeLanguage
            key.kind == KeyKind.SHIFT -> callbacks::lockShift
            key.kind == KeyKind.LANGUAGE -> callbacks::switchIme
            else -> null
        }
        private val longPress = Runnable {
            if (pointer) {
                if (key.kind == KeyKind.DELETE) {
                    preview?.dismiss()
                    handledLong = true
                    callbacks.key(key)
                    postDelayed(repeater, 65)
                } else if (longAction != null) {
                    handledLong = true
                    preview?.dismiss()
                    longAction.invoke()
                }
            }
        }
        private val repeater = object : Runnable {
            override fun run() {
                if (!pointer) return
                callbacks.key(key)
                postDelayed(this, 65)
            }
        }

        init {
            text = if (key.kind == KeyKind.ENTER && !state.searching && !state.actionLabel.isNullOrBlank()) {
                state.actionLabel
            } else key.label
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(palette.ink)
            textSize = if (text.length > 1 || key.kind == KeyKind.SPACE) max(12f, preferences.font * .66f)
                else preferences.font.toFloat()
            includeFontPadding = false
            isClickable = key.label.isNotEmpty()
            isFocusable = isClickable
            isLongClickable = longAction != null
            contentDescription = describe(key, state)
            val utility = key.kind != KeyKind.TEXT && key.kind != KeyKind.SPACE
            val fill = when {
                key.label.isEmpty() -> Color.TRANSPARENT
                key.kind == KeyKind.ENTER || key.kind == KeyKind.SHIFT && state.shift != ShiftMode.LOWER ->
                    palette.highlight
                utility -> palette.utility
                preferences.borders -> palette.key
                else -> Color.TRANSPARENT
            }
            background = buttonBackground(fill, preferences.borders && key.label.isNotEmpty())
        }

        override fun performClick(): Boolean {
            super.performClick()
            callbacks.key(key)
            return true
        }

        override fun performLongClick(): Boolean {
            val action = longAction ?: return super.performLongClick()
            action()
            return true
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!isClickable) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancelActiveTouch?.invoke()
                    cancelActiveTouch = { finishTouch(false, null) }
                    dismissPopups()
                    pointer = true
                    handledLong = false
                    trackingTap = true
                    deleteSteps = 0
                    startX = event.rawX
                    startY = event.rawY
                    gesture = if (gestureKey) HorizontalGesture(context.dp(14).toFloat(),
                        context.dp(if (key.kind == KeyKind.SPACE) 14 else 22).toFloat()) else null
                    isPressed = true
                    callbacks.vibrate()
                    if (preferences.preview && key.kind == KeyKind.TEXT && !state.policy.sensitive) {
                        showPreview(this, key.label)
                    }
                    if (longAction != null || key.kind == KeyKind.DELETE) {
                        postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = event.rawX - startX
                    val deltaY = event.rawY - startY
                    if (!handledLong) {
                        val motion = gesture
                        val steps = motion?.move(deltaX, deltaY) ?: 0
                        if (motion?.active == true) {
                            removeCallbacks(longPress)
                            isPressed = false
                            if (steps != 0 && key.kind == KeyKind.SPACE) callbacks.moveCursor(steps)
                            if (steps != 0 && key.kind == KeyKind.DELETE) {
                                deleteSteps += steps
                                showDeletion(callbacks.previewDeletion((-deleteSteps).coerceIn(0, 12)))
                            }
                        } else if (event.x < -context.dp(12) || event.x > width + context.dp(12) ||
                            event.y < -context.dp(16) || event.y > height + context.dp(16)) {
                            trackingTap = false
                            isPressed = false
                            removeCallbacks(longPress)
                            preview?.dismiss()
                        }
                    } else if (alternatives?.isShowing == true) {
                        val hit = optionAt(event.rawX, event.rawY)
                        for (option in options) option.isPressed = option == hit
                    }
                }
                MotionEvent.ACTION_UP -> if (finishTouch(true, event)) performClick()
                MotionEvent.ACTION_CANCEL -> finishTouch(false, null)
            }
            return true
        }

        private fun finishTouch(release: Boolean, event: MotionEvent?): Boolean {
            if (!pointer) return false
            pointer = false
            cancelActiveTouch = null
            removeCallbacks(longPress)
            removeCallbacks(repeater)
            isPressed = false
            preview?.dismiss()
            if (gesture?.active == true) {
                if (key.kind == KeyKind.DELETE) callbacks.finishDeletion(release)
                showDeletion("")
            } else if (release && handledLong && event != null && alternatives?.isShowing == true) {
                val hit = optionAt(event.rawX, event.rawY)
                if (hit != null) hit.performClick()
                else for (option in options) option.isPressed = false
            } else if (release && !handledLong && trackingTap) {
                return true
            }
            if (!release) dismissPopups()
            return false
        }
    }

    private fun describe(key: Key, state: State): String? {
        if (key.label.isEmpty()) return null
        return when (key.kind) {
            KeyKind.TEXT -> key.label
            KeyKind.SPACE -> context.getString(R.string.space, state.language.shortLabel)
            KeyKind.SHIFT -> context.getString(if (state.shift == ShiftMode.LOCKED) R.string.caps else R.string.shift)
            KeyKind.DELETE -> context.getString(R.string.delete)
            KeyKind.LANGUAGE -> context.getString(R.string.change_language)
            KeyKind.SYMBOLS -> context.getString(R.string.symbols)
            KeyKind.EXTENDED -> context.getString(R.string.more_symbols)
            KeyKind.ABC -> context.getString(R.string.letters)
            KeyKind.EMOJI -> context.getString(R.string.emoji)
            KeyKind.ENTER -> if (state.searching) context.getString(R.string.emoji_search)
                else state.actionLabel ?: context.getString(when (state.policy.action) {
                    EditorAction.ENTER -> R.string.action_enter
                    EditorAction.SEARCH -> R.string.action_search
                    EditorAction.SEND -> R.string.action_send
                    EditorAction.DONE -> R.string.action_done
                    EditorAction.GO -> R.string.action_go
                    EditorAction.NEXT -> R.string.action_next
                    EditorAction.PREVIOUS -> R.string.action_prev
                })
        }
    }
}
