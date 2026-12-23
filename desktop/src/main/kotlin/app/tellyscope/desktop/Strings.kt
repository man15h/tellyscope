// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.w3c.dom.Element
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The phone app's own strings.xml files, so both say the same things in the same languages. The
 * language is the one picked in Settings, or else Windows's.
 */
object S {
    /** The languages the phone app has, by the names their speakers use. */
    val LANGUAGES = listOf(
        "en" to "English", "ar" to "العربية", "bn" to "বাংলা", "cs" to "Čeština", "es" to "Español", "hi" to "हिन्दी",
        "ja" to "日本語", "pt-BR" to "Português (Brasil)", "ru" to "Русский", "tr" to "Türkçe", "zh-CN" to "简体中文",
    )

    /** The tag picked in Settings, null to follow Windows. The app redraws when it changes. */
    var chosen by mutableStateOf<String?>(null)
        private set

    private val system = Locale.getDefault()
    private var locale = system
    private var spanish = false
    private val strings = HashMap<String, String>()
    private val plurals = HashMap<String, Map<String, String>>()

    val rtl get() = locale.language == "ar"

    private val PHONE = Regex("\\b([Pp])hone\\b")

    /** Whole lines where the phone's say something a PC doesn't do. */
    private val ENGLISH = mapOf(
        "transfers_save" to "Save to your PC",
        "remote_mode_controller_line" to "Play with a controller plugged into the PC",
        "copy_screenshot_text" to "Saves what the TV shows to your PC. Protected video, like most streaming apps, shows black.",
        "copy_screenshot_saved" to "Screenshot saved to your PC",
        "remote_touchpad_swipe" to "Drag to move",
        "remote_touchpad_tap" to "Click for OK",
        "remote_pointer_tap" to "Click to tap · Wheel to scroll",
    )
    private val SPANISH = mapOf(
        "transfers_save" to "Guardar en el PC",
        "remote_mode_controller_line" to "Juega con un mando conectado al PC",
        "copy_screenshot_text" to "Guarda en el PC lo que muestra la TV. El vídeo protegido, como el de casi todas las apps de streaming, sale en negro.",
        "copy_screenshot_saved" to "Captura guardada en el PC",
        "remote_touchpad_swipe" to "Arrastra para moverte",
        "remote_touchpad_tap" to "Clic para OK",
        "remote_pointer_tap" to "Clic para pulsar · Rueda para desplazar",
    )

    init {
        use(null)
    }

    fun use(tag: String?) {
        locale = tag?.let(Locale::forLanguageTag) ?: system
        spanish = locale.language == "es"
        val folder = when (locale.language) {
            "zh" -> "values-zh-rCN"
            "pt" -> "values-pt-rBR"
            "ar", "bn", "cs", "es", "hi", "ja", "ru", "tr" -> "values-${locale.language}"
            else -> "values"
        }
        strings.clear()
        plurals.clear()
        load("values")
        // Where the phone's words would be wrong on a PC: "phone" first, then whole lines.
        if (spanish) {
            load(folder)
            onPc(Regex("([Tt])eléfono"))
            strings.putAll(SPANISH)
        } else {
            // Only English and Spanish are reworded: the other languages show the English line there.
            val reworded = strings.filterValues(PHONE::containsMatchIn).keys +
                plurals.filterValues { forms -> forms.values.any(PHONE::containsMatchIn) }.keys + ENGLISH.keys
            onPc(PHONE)
            strings.putAll(ENGLISH)
            if (folder != "values") load(folder, skip = reworded)
        }
        chosen = tag
    }

    private fun onPc(phone: Regex) {
        for (entry in strings.entries) entry.setValue(phone.replace(entry.value, "PC"))
        for (entry in plurals.entries) entry.setValue(entry.value.mapValues { phone.replace(it.value, "PC") })
    }

    /** A line only the PC app has: in Spanish, or else in English. */
    fun own(en: String, es: String) = if (spanish) es else en

    operator fun invoke(key: String, vararg args: Any): String {
        val s = strings[key] ?: return key
        return if (args.isEmpty()) s.replace("%%", "%") else String.format(locale, s, *args)
    }

    fun plural(key: String, count: Int, vararg args: Any): String {
        val forms = plurals[key] ?: return key
        val s = forms[quantity(count)] ?: forms["other"] ?: return key
        return String.format(locale, s, *(if (args.isEmpty()) arrayOf<Any>(count) else args))
    }

    private fun quantity(n: Int): String {
        val ten = n % 10
        val hundred = n % 100
        return when (locale.language) {
            "ru" -> when {
                ten == 1 && hundred != 11 -> "one"
                ten in 2..4 && hundred !in 12..14 -> "few"
                else -> "many"
            }
            "cs" -> when (n) { 1 -> "one"; 2, 3, 4 -> "few"; else -> "other" }
            "ar" -> when {
                n == 0 -> "zero"
                n == 1 -> "one"
                n == 2 -> "two"
                hundred in 3..10 -> "few"
                hundred >= 11 -> "many"
                else -> "other"
            }
            "ja", "zh" -> "other"
            else -> if (n == 1) "one" else "other"
        }
    }

    private fun load(dir: String, skip: Set<String> = emptySet()) {
        val stream = S::class.java.getResourceAsStream("/res/$dir/strings.xml") ?: return
        val root = stream.use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it) }.documentElement
        fun elements(parent: Element, tag: String) = parent.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
        for (e in elements(root, "string")) if (e.getAttribute("name") !in skip) strings[e.getAttribute("name")] = unescape(e.textContent)
        for (p in elements(root, "plurals")) if (p.getAttribute("name") !in skip) {
            plurals[p.getAttribute("name")] = elements(p, "item").associate { it.getAttribute("quantity") to unescape(it.textContent) }
        }
    }

    /** Android's escapes and its collapsing of the file's line breaks. */
    private fun unescape(raw: String): String {
        var s = raw.trim().replace(Regex("\\s*\\n\\s*"), " ")
        if (s.length >= 2 && s.startsWith('"') && s.endsWith('"')) s = s.substring(1, s.length - 1)
        return Regex("""\\(u[0-9a-fA-F]{4}|.)""").replace(s) { m ->
            val e = m.groupValues[1]
            when {
                e == "n" -> "\n"
                e == "t" -> "\t"
                e.length == 5 -> e.substring(1).toInt(16).toChar().toString()
                else -> e
            }
        }
    }
}

fun bytes(v: Long): String = when {
    v >= 1L shl 30 -> S("copy_size_gb", v / (1L shl 30).toDouble())
    v >= 1L shl 20 -> S("copy_size_mb", v / (1L shl 20).toDouble())
    v >= 1L shl 10 -> S("copy_size_kb", v shr 10)
    else -> S.plural("copy_size_bytes", v.toInt(), v)
}

fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
    val s = ((now - at) / 1000).coerceAtLeast(0)
    return when {
        s < 10 -> S("copy_just_now")
        s < 60 -> S.plural("copy_seconds_ago", s.toInt())
        s < 3600 -> S.plural("copy_minutes_ago", (s / 60).toInt())
        s < 86_400 -> S.plural("copy_hours_ago", (s / 3600).toInt())
        else -> S.plural("copy_days_ago", (s / 86_400).toInt())
    }
}
