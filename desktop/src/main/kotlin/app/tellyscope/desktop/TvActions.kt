// SPDX-License-Identifier: GPL-3.0-only
// What the ⋮ menu's screens do on the TV: History's undo, Reset TV and Who has access.
package app.tellyscope.desktop

import app.tellyscope.adb.Access
import app.tellyscope.adb.Action
import app.tellyscope.adb.ActionResult
import app.tellyscope.adb.Actions
import app.tellyscope.adb.AdbSession
import app.tellyscope.adb.AllowedKey
import app.tellyscope.adb.Connector
import app.tellyscope.adb.HomeResult
import app.tellyscope.adb.Parsers
import app.tellyscope.adb.Reset
import app.tellyscope.adb.Tweak
import app.tellyscope.adb.Tweaks
import java.net.NetworkInterface

/** History's line for [e]. */
fun Model.describe(e: Entry): String = when (e.change) {
    Change.Disable -> S("copy_done_disable", label(e.target))
    Change.Enable -> S("copy_done_enable", label(e.target))
    Change.Uninstall -> S("copy_done_uninstall", label(e.target))
    Change.Dns -> if (e.target.isEmpty()) S("data_history_dns_automatic") else S("data_history_dns_host", e.target)
    Change.Animations -> when (e.target) {
        "1.0" -> S("data_history_animations_normal")
        else -> S("data_history_animations_scale", e.target)
    }
    Change.Home -> S("copy_done_home", label(e.target))
    Change.Caches -> S("copy_caches_title")
    Change.Reset -> S.plural("data_history_reset", e.target.toIntOrNull() ?: 0)
}

/** Why [e] has no Undo button, or null when it has one. */
fun noUndo(e: Entry): String? = when (e.change) {
    Change.Uninstall -> S("history_no_undo_uninstall")
    Change.Caches -> S("history_no_undo_caches")
    Change.Home -> if (e.previous["from"] == null) S("history_no_undo") else null
    else -> null
}

private fun list(e: Entry, key: String) = e.previous[key]?.split(',')?.filter { it.isNotEmpty() }.orEmpty()

private suspend fun Model.undoOne(s: AdbSession, e: Entry): Boolean {
    val actions = Actions(s)
    val tweaks = Tweaks(s)
    fun settings(tweak: Tweak) = e.previous.filterKeys { it in tweak.keys }

    // The TV's own launcher may have been turned off by the switch: this turns it on again too.
    suspend fun home(from: String): Boolean {
        val pkg = from.substringBefore('/')
        val before = actions.currentHome()?.substringBefore('/')
        if (before != pkg && actions.homeBack(pkg, from.takeIf { '/' in it }) !is HomeResult.Switched) return false
        e.previous["service"]?.let { actions.setService(it, true) }
        actions.handOff(before, from)
        return true
    }
    return when (e.change) {
        Change.Disable -> actions.run(Action.ENABLE, e.target) is ActionResult.Done
        Change.Enable -> actions.run(Action.DISABLE, e.target) is ActionResult.Done
        Change.Dns -> settings(Tweak.PRIVATE_DNS).let { it.isEmpty() || tweaks.write(Tweak.PRIVATE_DNS, it) }
        Change.Animations -> settings(Tweak.ANIMATIONS).let { it.isEmpty() || tweaks.write(Tweak.ANIMATIONS, it) }
        Change.Home -> e.previous["from"]?.let { home(it) } == true
        // Home first: the TV's own launcher can't go off while it's still Home.
        Change.Reset -> {
            var ok = e.previous["from"]?.let { home(it) } != false
            val reset = Reset(s)
            for (pkg in list(e, "on")) ok = runCatchingCancellable { reset.turnOff(pkg) } && ok
            for (pkg in list(e, "back")) ok = runCatchingCancellable { reset.remove(pkg) } && ok
            for (tweak in Tweak.entries) settings(tweak).takeIf { it.isNotEmpty() }?.let { ok = tweaks.write(tweak, it) && ok }
            ok
        }
        Change.Uninstall, Change.Caches -> false
    }
}

/** One change back, or with [all] every one that can be undone, newest first. */
fun Model.undo(entry: Entry, all: List<Entry>? = null) = change("undo") { s ->
    var failed = 0
    for (e in all ?: listOf(entry)) {
        if (e.undone || noUndo(e) != null) continue
        if (runCatchingCancellable { check(undoOne(s, e)) }) book.undone(e.id) else failed++
    }
    refreshHistory()
    loadApps()
    refreshTweaks()
    say(if (failed == 0) S("history_undone") else S("data_tv_refused"))
}

private inline fun runCatchingCancellable(task: () -> Unit): Boolean = try {
    task()
    true
} catch (e: kotlin.coroutines.cancellation.CancellationException) {
    throw e
} catch (_: Exception) {
    false
}

/** What Reset TV found, before anything changes. */
data class ResetPlan(
    val turnOn: List<String>,
    val bringBack: List<String>,
    val shippedOff: Int,
    val homeFrom: String?,
    val homeTo: String?,
    val dns: Map<String, String?>?,
    val animations: Map<String, String?>?,
) {
    val changes get() = turnOn.size + bringBack.size + listOfNotNull(homeTo, dns, animations).size
}

enum class ResetPart { TurnOn, BringBack, Home, Dns, Animations }

data class ResetProgress(val part: ResetPart, val done: Int, val of: Int)

suspend fun resetPlan(s: AdbSession): ResetPlan {
    val scan = Reset(s).scan()
    val options = Actions(s).homeOptions()
    val system = Parsers.packages(s.shell("pm list packages -s").output).map { it.name }.toSet()
    // Home is a launcher the user added: the TV's own takes it back.
    val added = options?.takeIf { it.default }?.current?.takeIf { it !in system }
    val own = options?.others.orEmpty().firstOrNull { it in system } ?: scan.turnOn.firstOrNull { "launcher" in it }
    val tweaks = Tweaks(s)
    val dns = tweaks.read(Tweak.PRIVATE_DNS).takeIf { v -> v["private_dns_mode"].let { it != null && it != "opportunistic" } }
    val animations = tweaks.read(Tweak.ANIMATIONS).takeIf { v -> v.values.any { it != null && it.toFloatOrNull() != 1f } }
    return ResetPlan(scan.turnOn, scan.bringBack, scan.shippedOff.size, added.takeIf { own != null }, own.takeIf { added != null }, dns, animations)
}

/**
 * Runs [plan] in order: apps first, so the TV's own launcher is on before it takes Home, then the
 * two settings. A step that fails doesn't stop the rest; [stop] is looked at between steps. Returns
 * what failed. What was done goes to History as one entry, even when cut off partway.
 */
suspend fun Model.runReset(s: AdbSession, plan: ResetPlan, stop: () -> Boolean, progress: (ResetProgress) -> Unit): List<String> {
    val failed = mutableListOf<String>()
    val done = mutableMapOf<String, String?>()
    val on = mutableListOf<String>()
    val back = mutableListOf<String>()
    var changes = 0
    val reset = Reset(s)
    val actions = Actions(s)
    val tweaks = Tweaks(s)

    suspend fun apps(part: ResetPart, list: List<String>, done: MutableList<String>, change: suspend (String) -> Unit) {
        for ((i, pkg) in list.withIndex()) {
            if (stop()) return
            progress(ResetProgress(part, i, list.size))
            if (runCatchingCancellable { change(pkg) }) {
                done += pkg
                changes++
            } else failed += label(pkg)
        }
    }

    suspend fun setting(part: ResetPart, tweak: Tweak, before: Map<String, String?>?) {
        if (before == null || stop()) return
        progress(ResetProgress(part, 0, 1))
        if (tweaks.write(tweak, tweak.keys.associateWith { null })) {
            done += before
            changes++
        } else failed += S(if (part == ResetPart.Dns) "copy_reset_dns" else "copy_reset_animations")
    }

    try {
        apps(ResetPart.TurnOn, plan.turnOn, on, reset::turnOn)
        apps(ResetPart.BringBack, plan.bringBack, back, reset::bringBack)
        val to = plan.homeTo
        if (to != null && !stop()) {
            progress(ResetProgress(ResetPart.Home, 0, 1))
            val result = actions.homeBack(to)
            if (result is HomeResult.Switched) {
                done["from"] = result.from
                done["to"] = result.to
                changes++
                // An added launcher that holds Home with an accessibility service would take it straight back.
                val service = plan.homeFrom?.let { actions.homeService(it) }?.takeIf { actions.serviceOn(it) }
                if (service != null && actions.setService(service, false)) done["service"] = service
                actions.handOff(plan.homeFrom, result.to)
            } else failed += label(to)
        }
        setting(ResetPart.Dns, Tweak.PRIVATE_DNS, plan.dns)
        setting(ResetPart.Animations, Tweak.ANIMATIONS, plan.animations)
    } finally {
        if (changes > 0) {
            if (on.isNotEmpty()) done["on"] = on.joinToString(",")
            if (back.isNotEmpty()) done["back"] = back.joinToString(",")
            record(Change.Reset, changes.toString(), done)
        }
    }
    return failed
}

/** Who can use ADB on the TV; a null list is a TV that wouldn't say, not an empty one. */
data class TvAccess(val connected: List<Pair<String, Int>>?, val allowed: List<AllowedKey>?, val here: Set<String>, val fingerprint: String?)

suspend fun readAccess(s: AdbSession, port: Int): TvAccess {
    val access = Access(s)
    val here = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.map { it.hostAddress.substringBefore('%') }.toSet()
    }.getOrDefault(emptySet())
    val connected = access.clients(port)?.groupBy { it.address }?.map { (address, rows) -> address to rows.size }
    val mine = Connector.fingerprint()
    return TvAccess(connected, access.keys()?.sortedByDescending { it.fingerprint == mine }, here, mine)
}
