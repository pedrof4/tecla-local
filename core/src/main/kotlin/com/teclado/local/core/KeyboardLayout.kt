package com.teclado.local.core

enum class KeyKind { TEXT, SHIFT, DELETE, SPACE, ENTER, LANGUAGE, SYMBOLS, EXTENDED, ABC, EMOJI }

data class Key(
    val kind: KeyKind,
    val label: String,
    val weight: Float = 1f,
    val alternatives: List<String> = emptyList()
)

object KeyboardLayout {
    private val accents = mapOf(
        'a' to "á à â ã ä å æ", 'c' to "ç ć č", 'e' to "é ê è ë",
        'i' to "í î ì ï", 'n' to "ñ", 'o' to "ó ô õ ò ö ø œ",
        'u' to "ú ü û ù", 'y' to "ý ÿ", 's' to "ß ś", 'z' to "ž ź"
    )
    private val moreSymbols = mapOf(
        '.' to "… ·", ',' to "; :", '-' to "– — _", '"' to "“ ” « »",
        '\'' to "‘ ’ `", '$' to "€ £ ¥ ¢ ₿", '!' to "¡", '?' to "¿",
        '0' to "°", '1' to "¹ ½ ¼", '2' to "²", '3' to "³",
        '/' to "\\"
    )
    private val delete = Key(KeyKind.DELETE, "⌫", 1.3f)
    private val emoji = Key(KeyKind.EMOJI, "☺")
    private val alphabet = Key(KeyKind.ABC, "ABC", 1.4f)

    fun rows(language: Language, layer: Layer, shift: ShiftMode, policy: EditorPolicy): List<List<Key>> {
        val enter = Key(KeyKind.ENTER, when {
            policy.customAction -> "↵"
            else -> when (policy.action) {
                EditorAction.ENTER -> "↵"
                EditorAction.SEARCH -> "⌕"
                EditorAction.DONE -> "✓"
                EditorAction.SEND -> "➤"
                EditorAction.GO, EditorAction.NEXT -> "→"
                EditorAction.PREVIOUS -> "←"
            }
        }, 1.45f)
        val space = Key(KeyKind.SPACE, language.shortLabel, 4.2f)
        val languageKey = Key(KeyKind.LANGUAGE, "◎")
        val symbols = Key(KeyKind.SYMBOLS, "?123", 1.45f)
        val extended = Key(KeyKind.EXTENDED, "=\\<", 1.45f)
        fun textRow(text: String) = text.map { character ->
            val uppercase = shift != ShiftMode.LOWER && layer == Layer.LETTERS
            fun case(value: String) = if (uppercase) value.uppercase(language.locale) else value
            Key(
                KeyKind.TEXT, case(character.toString()),
                alternatives = (accents[character] ?: moreSymbols[character])
                    ?.split(' ')?.map(::case)?.filter { it != case(character.toString()) }?.distinct().orEmpty()
            )
        }
        fun bottom(start: Key) =
            listOf(start) + listOfNotNull(emoji.takeUnless { policy.sensitive }) + listOf(languageKey) + textRow(if (policy.uriOrEmail) "@" else ",") +
                space + textRow(".") + enter
        return when (layer) {
            Layer.LETTERS -> listOf(
                textRow("qwertyuiop"),
                textRow(if (language == Language.PT) "asdfghjklç" else "asdfghjkl"),
                listOf(Key(KeyKind.SHIFT, if (shift == ShiftMode.LOCKED) "⇪" else "⇧", 1.4f)) +
                    textRow("zxcvbnm") + delete,
                bottom(symbols)
            )
            Layer.SYMBOLS -> listOf(
                textRow("1234567890"),
                textRow("@#$%&*()-+"),
                listOf(extended) + textRow("/!?\"':;") + delete,
                bottom(alphabet)
            )
            Layer.EXTENDED -> listOf(
                textRow("~`|•√π÷×¶∆"),
                textRow("£¢€¥^°={}§"),
                listOf(symbols) + textRow("_\\<>[]©") + delete,
                bottom(alphabet)
            )
            Layer.PHONE -> listOf(
                textRow("123") + textRow("+"),
                textRow("456") + delete.copy(weight = 1f),
                textRow("789") + enter.copy(weight = 1f),
                textRow("*0#,").map { key ->
                    if (key.label == ",") key.copy(alternatives = listOf(";", "N")) else key
                }
            )
            Layer.NUMBER -> {
                val decimals = when {
                    !policy.decimal -> "" to ""
                    language == Language.PT -> "," to "."
                    else -> "." to ","
                }
                listOf(
                    textRow("123") + if (policy.signed) textRow("-") else listOf(delete.copy(weight = 1f)),
                    textRow("456") + if (policy.signed) textRow("+") else listOf(enter.copy(weight = 1f)),
                    textRow("789") + listOf(if (policy.signed) delete.copy(weight = 1f) else numberAux("")),
                    listOf(numberAux(decimals.first), textRow("0").single(),
                        if (policy.signed) enter.copy(weight = 1f) else numberAux(""), numberAux(decimals.second))
                )
            }
        }
    }

    private fun numberAux(label: String): Key = Key(
        KeyKind.TEXT, label, alternatives = when (label) {
            "." -> listOf(",")
            "," -> listOf(".")
            else -> emptyList()
        }
    )
}
