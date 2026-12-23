// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

/** What History knows how to name and undo. */
enum class Change { Disable, Enable, Uninstall, Dns, Animations, Home, Caches, Reset }

/**
 * One change this PC made on a TV. [target] is the package or the value written; [previous] is
 * what Undo writes back, with a null for a setting that wasn't set.
 */
data class Entry(
    val id: Long,
    val at: Long,
    val tv: String,
    val change: Change,
    val target: String,
    val previous: Map<String, String?> = emptyMap(),
    val undone: Boolean = false,
)

/** The changes made from this PC, kept in [file], one per line, newest last. */
class HistoryBook(private val file: File) {
    private val entries = file.takeIf { it.exists() }?.let { f -> runCatching { f.readLines().mapNotNull(::parse) }.getOrNull() }
        .orEmpty().toMutableList()

    fun of(tv: String): List<Entry> = entries.filter { it.tv == tv }.asReversed()

    fun record(tv: String, change: Change, target: String, previous: Map<String, String?> = emptyMap()) {
        val now = System.currentTimeMillis()
        val id = maxOf(now, (entries.lastOrNull()?.id ?: 0) + 1)
        entries += Entry(id, now, tv, change, target, previous)
        while (entries.size > KEPT) entries.removeAt(0)
        save()
    }

    fun undone(id: Long) {
        val i = entries.indexOfFirst { it.id == id }
        if (i < 0) return
        entries[i] = entries[i].copy(undone = true)
        save()
    }

    fun forget(tv: String) {
        entries.removeAll { it.tv == tv }
        save()
    }

    private fun save() {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(entries.joinToString("") { line(it) + "\n" })
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

    private fun line(e: Entry) = listOf(
        e.id, e.at, enc(e.tv), e.change.name, enc(e.target),
        e.previous.entries.joinToString("&") { (k, v) -> if (v == null) enc(k) else "${enc(k)}=${enc(v)}" },
        if (e.undone) 1 else 0,
    ).joinToString("\t")

    private fun parse(line: String): Entry? = runCatching {
        val f = line.split('\t')
        val previous = f[5].split('&').filter { it.isNotEmpty() }.associate { pair ->
            val at = pair.indexOf('=')
            if (at < 0) dec(pair) to null else dec(pair.substring(0, at)) to dec(pair.substring(at + 1))
        }
        Entry(f[0].toLong(), f[1].toLong(), dec(f[2]), Change.valueOf(f[3]), dec(f[4]), previous, f[6] == "1")
    }.getOrNull()

    private companion object {
        const val KEPT = 200
    }
}
