package com.teclado.local

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.teclado.local.core.Language

class SettingsActivity : Activity() {
    private lateinit var preferences: KeyboardPreferences
    private lateinit var palette: Palette
    private lateinit var page: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private lateinit var choose: TextView
    private lateinit var testField: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = KeyboardPreferences(this)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        build()
    }

    override fun onResume() {
        super.onResume()
        updateWizard()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::status.isInitialized) updateWizard()
    }

    private fun build() {
        val previousScroll = if (::scroll.isInitialized) scroll.scrollY else 0
        val typed = if (::testField.isInitialized) testField.text.toString() else ""
        palette = Palette.from(this, preferences.theme)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (palette.light) {
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else 0
        @Suppress("DEPRECATION")
        window.statusBarColor = palette.background
        @Suppress("DEPRECATION")
        window.navigationBarColor = palette.background
        scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(palette.background)
        }
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusableInTouchMode = true
            setPadding(dp(20), dp(20), dp(20), dp(24))
        }
        scroll.addView(page)
        if (Build.VERSION.SDK_INT >= 35) {
            scroll.setOnApplyWindowInsetsListener { _, insets ->
                val bounds = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
                scroll.setPadding(bounds.left, bounds.top, bounds.right, maxOf(bounds.bottom, keyboard))
                insets
            }
        }
        setContentView(scroll)
        page.requestFocus()

        page.addView(text(getString(R.string.app_name), 33, palette.ink, true))
        page.addView(text(getString(R.string.settings_intro), 16, palette.muted).apply {
            setPadding(0, dp(6), 0, dp(8))
        })

        val setup = section(R.string.setup)
        status = text("", 15, palette.muted)
        setup.addView(status)
        setup.addView(button(getString(R.string.enable_ime)) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }, itemParams())
        choose = button(getString(R.string.choose_ime)) {
            getSystemService(InputMethodManager::class.java).showInputMethodPicker()
        }
        setup.addView(choose, itemParams())
        testField = EditText(this).apply {
            hint = getString(R.string.try_typing)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setText(typed)
            setTextColor(palette.ink)
            setHintTextColor(palette.muted)
            textSize = 16f
            minHeight = dp(53)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = corners(this@SettingsActivity, palette.key, 12, palette.border)
        }
        setup.addView(testField, itemParams())

        val appearance = section(R.string.appearance)
        val themes = listOf(R.string.theme_auto, R.string.theme_light, R.string.theme_dark, R.string.theme_oled)
            .map(::getString).toTypedArray()
        appearance.addView(button(getString(R.string.preference_choice, getString(R.string.theme), themes[preferences.theme])) {
            choose(R.string.theme, themes, preferences.theme) { option ->
                preferences.store.edit().putInt("theme", option).apply()
                build()
            }
        })
        slider(appearance, R.string.height, "height", 75, 135, preferences.height, "%")
        slider(appearance, R.string.font, "font", 15, 27, preferences.font, " sp")
        toggle(appearance, R.string.borders, "borders", preferences.borders)

        val typing = section(R.string.typing)
        val languages = arrayOf(getString(R.string.subtype_pt), getString(R.string.subtype_en))
        val language = text("", 16, palette.accent, true)
        fun languageTitle() {
            language.text = getString(R.string.preference_choice, getString(R.string.start_language),
                languages[preferences.language.ordinal])
        }
        language.apply {
            styleButton(this)
            setOnClickListener {
                choose(R.string.start_language, languages, preferences.language.ordinal) { index ->
                    preferences.language = Language.entries[index]
                    languageTitle()
                }
            }
        }
        languageTitle()
        typing.addView(language)
        slider(typing, R.string.haptic, "haptic", 0, 45, preferences.haptic, " ms")
        toggle(typing, R.string.preview, "preview", preferences.preview)
        toggle(typing, R.string.period, "period", preferences.doubleSpace)
        toggle(typing, R.string.autocorrect, "autocorrect", preferences.autocorrect)
        toggle(typing, R.string.learning, "learning", preferences.learning)
        typing.addView(button(getString(R.string.clear_learning)) {
            LocalPrediction.clearLearning(this)
            Toast.makeText(this, R.string.cleared_learning, Toast.LENGTH_SHORT).show()
        }, itemParams())

        updateWizard()
        scroll.post { scroll.scrollTo(0, previousScroll) }
    }

    private fun updateWizard() {
        val own = ComponentName(this, KeyboardService::class.java)
        val manager = getSystemService(InputMethodManager::class.java)
        val enabled = manager.enabledInputMethodList.any {
            ComponentName.unflattenFromString(it.id) == own
        }
        val selected = ComponentName.unflattenFromString(
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        ) == own
        status.setText(when {
            selected -> R.string.status_enabled
            enabled -> R.string.status_choose
            else -> R.string.status_enable
        })
        choose.isEnabled = enabled
        choose.alpha = if (enabled) 1f else .45f
    }

    private fun section(title: Int): LinearLayout {
        val group = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(14))
            background = corners(this@SettingsActivity, palette.surface, 20, palette.border)
            addView(text(getString(title), 19, palette.ink, true).apply {
                setPadding(0, 0, 0, dp(8))
            })
        }
        page.addView(group, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        return group
    }

    private fun itemParams() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) }

    private fun text(label: String, size: Int, color: Int, strong: Boolean = false) = TextView(this).apply {
        text = label
        textSize = size.toFloat()
        setTextColor(color)
        if (strong) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun button(label: String, action: () -> Unit) = text(label, 16, palette.accent, true).apply {
        styleButton(this)
        setOnClickListener { action() }
    }

    private fun styleButton(view: TextView) = view.apply {
        minHeight = dp(48)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(5), dp(12), dp(5))
        isFocusable = true
        background = corners(this@SettingsActivity, palette.highlight, 12)
    }

    private fun choose(title: Int, choices: Array<String>, current: Int, changed: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(choices, current) { dialog, index ->
            dialog.dismiss()
            changed(index)
        }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun slider(parent: LinearLayout, title: Int, name: String, min: Int, max: Int, current: Int, unit: String) {
        val label = text("", 15, palette.ink)
        val titleText = getString(title)
        fun show(value: Int) { label.text = getString(R.string.preference_value, titleText, value, unit) }
        show(current)
        parent.addView(label, itemParams())
        parent.addView(SeekBar(this).apply {
            this.max = max - min
            progress = current - min
            progressTintList = ColorStateList.valueOf(palette.accent)
            thumbTintList = progressTintList
            contentDescription = titleText
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    show(progress + min)
                    if (fromUser) preferences.store.edit().putInt(name, progress + min).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
        })
    }

    private fun toggle(parent: LinearLayout, title: Int, name: String, current: Boolean) {
        parent.addView(Switch(this).apply {
            setText(title)
            setTextColor(palette.ink)
            textSize = 15f
            minHeight = dp(48)
            isChecked = current
            setOnCheckedChangeListener { _, checked -> preferences.store.edit().putBoolean(name, checked).apply() }
        })
    }
}
