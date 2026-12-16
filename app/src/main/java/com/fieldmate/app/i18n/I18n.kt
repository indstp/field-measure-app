package com.fieldmate.app.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * The app's own translations. Screens call [tr] with the English text; the translation comes from
 * assets/i18n/<code>.tsv (one "English<TAB>translation" pair per line). Missing lines stay English,
 * so a new screen never shows a blank. Changing [lang] redraws every screen at once.
 */
object I18n {
    /** Languages with a translation file, in the order the picker shows them. */
    val LANGUAGES = listOf(
        "en" to "English",
        "hi" to "हिन्दी (Hindi)",
        "pa" to "ਪੰਜਾਬੀ (Punjabi)",
        "mr" to "मराठी (Marathi)",
        "gu" to "ગુજરાતી (Gujarati)",
        "bn" to "বাংলা (Bengali)",
        "or" to "ଓଡ଼ିଆ (Odia)",
        "te" to "తెలుగు (Telugu)",
        "ta" to "தமிழ் (Tamil)",
        "kn" to "ಕನ್ನಡ (Kannada)",
        "ur" to "اردو (Urdu)",
        "ne" to "नेपाली (Nepali)",
        "es" to "Español (Spanish)",
        "pt" to "Português (Portuguese)",
        "fr" to "Français (French)",
        "id" to "Bahasa Indonesia (Indonesian)",
        "vi" to "Tiếng Việt (Vietnamese)",
        "sw" to "Kiswahili (Swahili)",
    )

    /** Languages written right to left. */
    private val RTL = setOf("ur")

    /** True when the chosen language is written right to left (screens are mirrored). */
    val isRtl: Boolean get() = lang in RTL

    var lang by mutableStateOf("en")
        private set
    private val tables = HashMap<String, Map<String, String>>()
    private var appContext: Context? = null

    fun init(context: Context, chosen: String) {
        appContext = context.applicationContext
        apply(chosen)
    }

    /** Switches language; "" follows the phone's language when FieldMate has it, otherwise English. */
    fun apply(chosen: String) {
        val code = chosen.ifBlank { Locale.getDefault().language.let { if (it == "in") "id" else it } }.let { c -> if (LANGUAGES.any { it.first == c }) c else "en" }
        if (code != "en") table(code)
        lang = code
    }

    private fun table(code: String): Map<String, String> = tables.getOrPut(code) {
        runCatching {
            appContext!!.assets.open("i18n/$code.tsv").bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val i = line.indexOf('\t')
                    if (i <= 0 || line.startsWith("#")) null
                    else unescape(line.substring(0, i)) to unescape(line.substring(i + 1))
                }.toMap()
            }
        }.getOrDefault(emptyMap())
    }

    private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\t", "\t")

    fun t(english: String): String {
        val code = lang
        if (code == "en") return english
        val table = tables[code] ?: return english
        table[english]?.let { return it }
        // Keep spaces around pieces that are joined with other text ("Area " + value).
        val trimmed = english.trim()
        if (trimmed != english) table[trimmed]?.let { return english.replace(trimmed, it) }
        return english
    }
}

/** The text in the app's chosen language (English when there is no translation yet). */
fun tr(english: String): String = I18n.t(english)
