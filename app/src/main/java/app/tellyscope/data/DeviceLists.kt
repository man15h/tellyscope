// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope.data

import app.tellyscope.BuildConfig
import app.tellyscope.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.abs

/** Where the per-TV debloat lists, the extra protected apps and the Remote's logos live: the tellyscope-devices repo. */
const val LISTS_BASE = "https://raw.githubusercontent.com/man15h/tellyscope-devices/main/"

/**
 * Where the launcher, app name and streaming lists live: `data/` in this app's own repo, on `main`.
 * `-Ptellyscope.data=<folder>` points a build elsewhere, to try a branch.
 */
val DATA_BASE: String = BuildConfig.DATA_BASE

/** One row of `index.json`. [match] is null for lists nobody has matched to a TV yet. */
data class ListEntry(
    val id: String,
    val name: String,
    val match: Map<String, List<String>>?,
    val sdk: Int?,
    val file: String,
    val sha256: String,
    val reports: Reports = Reports(),
)

/**
 * What a list says its TV reports about itself (`reports` in the index), read from the list's header,
 * so free text: compared, never trusted alone. [codes] are values the list doesn't say the property of.
 * Empty on an index without it.
 */
data class Reports(
    val model: List<String> = emptyList(),
    val device: List<String> = emptyList(),
    val product: List<String> = emptyList(),
    val codes: List<String> = emptyList(),
    val names: List<String> = emptyList(),
    val chipset: List<String> = emptyList(),
    val ramMb: List<Int> = emptyList(),
    val clientType: List<String> = emptyList(),
)

/**
 * Who makes each list's TV, by id. Lists carry no maker, so it is the name's first word, unless
 * no list's id starts with that word and the list's own id prefix is a later word in the name:
 * "Chromecast with Google TV" is Google's, while "Skyworth Coocaa K3" stays Skyworth's.
 */
fun listMakers(devices: List<ListEntry>): Map<String, String> {
    fun key(w: String) = squash(w)
    val prefixes = devices.map { it.id.substringBefore('-') }.toSet()
    return devices.associate { e ->
        val words = e.name.split(' ').filter { it.isNotBlank() }
        val prefix = e.id.substringBefore('-')
        val first = words.firstOrNull() ?: prefix
        e.id to if (key(first) in prefixes) first else words.firstOrNull { key(it) == prefix } ?: first
    }
}

/** Lowercase letters and digits only, so "MiTV-AXFR0" and "mitv axfr0" compare equal. */
fun squash(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

/** How a TV's list was found: one list, lists of its maker to choose from, or none. */
sealed interface ListMatch {
    /** Picked by hand or by a hand rule, or [byValues]: the one list the TV's values agree with, which [appCheck] still has to back. */
    data class Model(val entry: ListEntry, val byValues: Boolean = false) : ListMatch

    /**
     * Lists of the TV's [maker] for the user to choose from, nothing ticked: several agree with its values,
     * or ([near]) none does and only their names are close, like "MoGo 2" for a MoGo 2 Pro.
     */
    data class Suggest(val maker: String, val entries: List<ListEntry>, val near: Boolean) : ListMatch
    data object None : ListMatch
}

/** True when [model], squashed, is a run of whole consecutive [words]: "MoGo 2" fits "XGIMI MoGo 2", "X10" doesn't fit "TCL X100". */
private fun wordsFit(model: String, words: List<String>): Boolean = words.indices.any { i ->
    var run = ""
    words.drop(i).any { w -> run += squash(w); run == model }
}

/**
 * The list makers ([makers], squashed) the TV names: one `ro.product.brand` or `ro.product.manufacturer` equals,
 * then one found in either as whole words, so "Chengdu XGIMI Tech Co., Ltd." is XGIMI's and "Acerbis" is not Acer's.
 * The brand comes first: a Toshiba made by Hisense reports Hisense as manufacturer.
 * A field holding several makers names none, and a maker under 3 letters ("TV", "Vu") counts only when equal.
 */
private fun tvMakers(makers: Map<String, String>, props: Map<String, String?>): List<String> {
    val known = makers.values.map(::squash).filter { it.isNotEmpty() }.toSet()
    val fields = listOf("brand", "manufacturer").map { props[it].orEmpty() }
    val equal = fields.map(::squash).filter { it in known }
    val within = fields.mapNotNull { f -> known.filter { it.length >= 3 && wordsFit(it, f.split(NOT_WORD)) }.singleOrNull() }
    return (equal + within).distinct()
}

private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

/** Words a TV's or list's name adds around the model: "XGIMI MoGo 2 projector" is MoGo 2. */
private val TYPE_WORDS = setOf("projector", "tv", "smart", "android", "google", "box", "streaming", "stick", "player")

/** [name]'s words without its [maker] and, with [type], without [TYPE_WORDS]. */
private fun modelWords(name: String, maker: String, type: Boolean = true): List<String> =
    name.split(NOT_WORD).filter { squash(it).let { w -> w.isNotEmpty() && w != squash(maker) && !(type && w in TYPE_WORDS) } }

/** [name] squashed without its [maker] and [TYPE_WORDS]: what two names of one model have in common. */
private fun core(name: String, maker: String): String = squash(modelWords(name, maker).joinToString(""))

/**
 * Values that agree: equal once squashed and at least [floor] characters, so "TV" or "R1" alone agrees with
 * nothing; a code equal to the list's own `device` or `product` may be two ("R4").
 */
private fun agrees(tv: String?, values: List<String>, floor: Int = 3): Boolean =
    squash(tv.orEmpty()).let { v -> v.length >= floor && values.any { squash(it) == v } }

/** A code the TV reports and the list names too, with none equal: the list is another TV's. */
private fun differs(tv: String?, values: List<String>): Boolean =
    !tv.isNullOrBlank() && values.isNotEmpty() && values.none { squash(it) == squash(tv) }

/** True when the list's index entry says nothing its TV reports: an index from before `reports`, or a header without values. */
private fun Reports.none() = model.isEmpty() && device.isEmpty() && product.isEmpty() && codes.isEmpty() && names.isEmpty()

/** [s], squashed, is whole words of [entry]'s name or `-` parts of its id, as lists without [Reports] are found. */
private fun namedAfter(s: String?, entry: ListEntry): Boolean =
    squash(s.orEmpty()).let { m -> m.length >= 3 && (wordsFit(m, entry.name.split(' ')) || wordsFit(m, entry.id.split('-'))) }

/**
 * The TV's fields that agree with [entry]'s [Reports]: its model with the list's models, codes, other
 * names or own name; its device and product with the list's codes; its device [name] with the list's
 * names. With [ruleOut], empty when the TV's device or product code differs from the list's. A list
 * without [Reports] agrees on a model or device name that is whole words of its name or id.
 */
private fun agreement(entry: ListEntry, maker: String, props: Map<String, String?>, name: String?, ruleOut: Boolean = true): Set<String> {
    val r = entry.reports
    if (r.none()) return buildSet {
        if (namedAfter(props["model"], entry)) add("model")
        if (name != null && namedAfter(name, entry)) add("name")
    }
    if (ruleOut && (differs(props["device"], r.device) || differs(props["product"], r.product))) return emptySet()
    val names = (r.names + entry.name).map { core(it, maker) }
    return buildSet {
        if (agrees(props["model"], r.model + r.codes) || core(props["model"].orEmpty(), maker).let { it.length >= 3 && it in names }) add("model")
        if (agrees(props["device"], r.device, floor = 2) || agrees(props["device"], r.codes)) add("device")
        if (agrees(props["product"], r.product, floor = 2) || agrees(props["product"], r.codes)) add("product")
        if (name != null && core(name, maker).let { it.length >= 3 && it in names }) add("name")
    }
}

/**
 * True when [entry] gives a value for [field] of [agreement], so a TV value it doesn't agree with counts against it.
 * Every list has a name; a list without [Reports] gives its name as its model too.
 */
private fun gives(entry: ListEntry, field: String): Boolean = with(entry.reports) {
    when (field) {
        "name" -> true
        "model" -> none() || model.isNotEmpty()
        "device" -> device.isNotEmpty()
        "product" -> product.isNotEmpty()
        else -> false
    }
}

/**
 * The one of [lists] a tie-break picks: the TV's TCL client type, chipset (`ro.board.platform`) or memory
 * agrees with that list, and every other one names the same field with another value. Headers are free
 * text, so a value that differs never drops a list on its own; null when no field picks, or two pick apart.
 */
private fun tiePick(lists: List<ListEntry>, props: Map<String, String?>): ListEntry? {
    fun same(tv: String) = { v: String -> squash(v) == squash(tv) }
    // Per field, what each list says: null when it names nothing, else whether it agrees with the TV.
    val fields: List<(Reports) -> Boolean?> = listOfNotNull(
        props["client_type"]?.takeIf { it.isNotBlank() }?.let { tv -> { r: Reports -> r.clientType.takeIf { it.isNotEmpty() }?.any(same(tv)) } },
        props["platform"]?.takeIf { it.isNotBlank() }?.let { tv -> { r: Reports -> r.chipset.takeIf { it.isNotEmpty() }?.any(same(tv)) } },
        props["ram_mb"]?.toIntOrNull()?.let { mb -> { r: Reports -> r.ramMb.takeIf { it.isNotEmpty() }?.any { abs(it - mb) <= it * RAM_SLACK } } },
    )
    val picks = fields.mapNotNull { field ->
        val said = lists.map { field(it.reports) }
        said.indexOf(true).takeIf { i -> i >= 0 && said.withIndex().all { (j, s) -> j == i || s == false } }?.let { lists[it] }
    }.distinct()
    return picks.singleOrNull()
}

/** How far the RAM a list gives may be from what the TV says: headers round ("about 2.4 GB", "1 GB" for 939 MB). */
private const val RAM_SLACK = 0.2

/**
 * The TV's list by what it reports, among the lists of the makers it names: a device or product code that
 * differs rules a list out, and a list loses to one that agrees on a value it [gives] otherwise. One list left:
 * the TV's, where a list alone on a value other lists hold too ("Smart TV Pro") needs a second one or a [tiePick].
 * Several left: a [tiePick] narrows them, else they are the suggestions. None agrees: lists whose names are close are, where the TV's model or device [name] is whole
 * words of the list's name or the other way round. Nothing close, or no maker: [ListMatch.None].
 */
fun byValues(devices: List<ListEntry>, props: Map<String, String?>, name: String? = null): ListMatch {
    val makers = listMakers(devices)
    val tv = tvMakers(makers, props).ifEmpty { return ListMatch.None }
    val own = devices.filter { squash(makers.getValue(it.id)) in tv }
    val maker = own.firstOrNull { squash(makers.getValue(it.id)) == tv.first() }?.let { makers.getValue(it.id) } ?: return ListMatch.None
    fun agreementOf(e: ListEntry, ruleOut: Boolean = true) = agreement(e, makers.getValue(e.id), props, name, ruleOut)
    val agreed = own.associateWith { agreementOf(it) }.filterValues { it.isNotEmpty() }
    if (agreed.isNotEmpty()) {
        val all = agreed.keys.toList()
        // A list loses to one that agrees on a value it gives otherwise, never on a value it doesn't give.
        fun beats(a: ListEntry, b: ListEntry) = agreed.getValue(a).any { it !in agreed.getValue(b) && gives(b, it) }
        val left = all.filter { b -> all.none { a -> a != b && beats(a, b) } }.ifEmpty { all }
        if (left.size > 1) return tiePick(left, props)?.let { ListMatch.Model(it, byValues = true) } ?: ListMatch.Suggest(maker, left, near = false)
        val one = left.single()
        if (all.size > 1) return ListMatch.Model(one, byValues = true)
        // Alone: sure on a second value, on one no other list holds (ruled out or not), or on a tie-break among those that do.
        val mine = agreed.getValue(one)
        val sharing = own.filter { it != one && (agreementOf(it, ruleOut = false) intersect mine).isNotEmpty() }
        val sure = mine.size >= 2 || sharing.isEmpty() || tiePick(listOf(one) + sharing, props) == one
        return if (sure) ListMatch.Model(one, byValues = true) else ListMatch.Suggest(maker, left, near = false)
    }
    // Close names, either way round: "MoGo" in "XGIMI MoGo 2 projector", or "MoGo 2" in a TV named "MoGo 2 Pro".
    val tvNames = listOfNotNull(props["model"], name).map { modelWords(it, maker, type = false) }
    fun within(a: List<String>, b: List<String>) = squash(a.joinToString("")).let { it.length >= 3 && wordsFit(it, b) }
    val near = own.filter { e ->
        (e.reports.names + e.name).any { n -> tvNames.any { t -> within(t, n.split(NOT_WORD)) || within(modelWords(n, maker), t) } }
    }
    return if (near.isEmpty()) ListMatch.None else ListMatch.Suggest(maker, near, near = true)
}

/**
 * The share of [list]'s own entries (not optional) this TV has installed, on or off; null for a list
 * without any. A list from another firmware names apps this TV never had, so it scores low. This is an idea
 * to measure: lists that share a firmware score alike, and a TV that had apps uninstalled scores lower.
 */
fun appCheck(list: DeviceList, apps: List<AppInfo>): Double? {
    val listed = list.groups.flatMap { it.packages }.filter { !it.optional }.map { it.pkg }.toSet()
    if (listed.isEmpty()) return null
    val installed = apps.mapTo(HashSet()) { it.packageName }
    return listed.count { it in installed }.toDouble() / listed.size
}

/** How much of a list [appCheck] must find installed for the list to count as this TV's. A first guess, to be measured on real TVs. */
const val APP_CHECK_AGREES = 0.75

/**
 * A maker's lists as one: groups of the same title merged, each app once, and every list's keep
 * entries together, so a keep in any of them protects the app. No tested Android, so nothing
 * gets ticked.
 */
fun merge(maker: String, lists: List<DeviceList>): DeviceList = DeviceList(
    id = "maker:" + squash(maker),
    name = maker,
    testedOs = null,
    sdk = null,
    keep = lists.flatMap { it.keep }.toSet(),
    groups = lists.flatMap { it.groups }.groupBy { it.title }.map { (title, gs) ->
        ListGroup(title, gs.flatMap { it.packages }.distinctBy { it.pkg })
    },
)

/** A file the index names outside `devices/`, checked against [sha256] like a device file. */
data class ListFile(val file: String, val sha256: String)

/**
 * [lists] by name (`launchers`, `labels`, `streaming`, `protected`) and [logos] by logo name; empty on an index
 * without them. Launcher screenshots are named in `launchers.json` ([KnownLauncher.screenshot]), not here.
 * [version] goes up with each signed `data/` index. [signed]: a signature on its line 2 verifies against the keys
 * [DeviceLists] was given and its version is no lower than the newest signed one seen, so it is the one Tellyscope published.
 */
data class ListIndex(
    val commit: String?,
    val devices: List<ListEntry>,
    val lists: Map<String, ListFile> = emptyMap(),
    val logos: Map<String, ListFile> = emptyMap(),
    val version: Long? = null,
    val signed: Boolean = false,
)

data class ListPackage(val pkg: String, val note: String?, val optional: Boolean)

data class ListGroup(val title: String, val packages: List<ListPackage>)

data class DeviceList(
    val id: String,
    val name: String,
    val testedOs: String?,
    val sdk: Int?,
    /** Packages the list says must stay on. They can only add protection. */
    val keep: Set<String>,
    val groups: List<ListGroup>,
)

data class Suggested(
    val pkg: String,
    val label: String,
    val note: String?,
    val optional: Boolean,
    val ticked: Boolean,
    /** What turning it off breaks ([AppInfo.warn]). */
    val warn: String? = null,
)

data class SuggestedGroup(val title: String, val packages: List<Suggested>)

/** What the Overview's list card shows. */
sealed interface Suggestions {
    /**
     * No index (offline and nothing cached), or the chosen list failed its checksum. [devices] is
     * every list when the index did load, for "Not this TV?".
     */
    data class Unavailable(val devices: List<ListEntry> = emptyList()) : Suggestions

    /** No list for this TV's model or maker, and none was picked: clean up by hand in Apps. */
    data class NoList(val commit: String?, val devices: List<ListEntry>) : Suggestions

    data class Ready(
        val commit: String?,
        val list: DeviceList,
        /** The TV's SDK; ticks only when it equals [DeviceList.sdk]. */
        val sdk: Int?,
        val groups: List<SuggestedGroup>,
        /** Every list, for "Not this TV?". */
        val devices: List<ListEntry>,
        /** [list] is [merge] of the maker's lists, as no list fits this model. */
        val byMaker: Boolean = false,
        /** Apps on [list] the user asked not to see again on this TV, left out of [groups]; each can come back. */
        val hidden: List<Suggested> = emptyList(),
    ) : Suggestions {
        val sdkMatches get() = sdk != null && sdk == list.sdk
    }
}

/** Same rule tellyscope-devices checks; a name goes into a `pm` shell line. */
internal val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
private val FILE = Regex("devices/[A-Za-z0-9][A-Za-z0-9._-]*\\.json")
/** Under `lists/` in tellyscope-devices, at the top of `data/`; never the index's own name. */
private val LIST_FILE = Regex("(lists/)?(?!index\\.json)[a-z]+\\.json")
private val LOGO_FILE = Regex("logos/[a-z0-9]+\\.png")
internal val IMAGE_FILE = Regex("images/${IMAGE_NAME.pattern}\\.png")
internal val SHA256 = Regex("[0-9a-f]{64}")
/** A list id goes into `picks.tsv`, one tab-separated line per TV, so no tab or newline. */
private val LIST_ID = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
private val COMMIT = Regex("[0-9a-f]{7,40}")
private const val SCHEMA = 1

/** The props a match rule may name, read from `ro.product.*`; brand also finds the maker's lists. */
val MATCH_KEYS = listOf("manufacturer", "model", "device", "brand")

/**
 * What else [byValues] compares, by key in its props, and the TV's property for each: never rule keys.
 * `ram_mb` comes from `/proc/meminfo` instead.
 */
val VALUE_PROPS = mapOf("product" to "ro.product.name", "platform" to "ro.board.platform", "client_type" to "persist.tcl.client_type")

/** A rule matches when every key in it equals one of its values, ignoring case. An empty rule never does. */
fun matches(rule: Map<String, List<String>>?, props: Map<String, String?>): Boolean =
    !rule.isNullOrEmpty() && rule.all { (key, values) ->
        val actual = props[key] ?: return@all false
        values.any { it.equals(actual, ignoreCase = true) }
    }

/**
 * Null unless it is a schema 1 index. Entries with a missing field, bad file name or checksum are
 * dropped, in `devices`, `lists` and `logos` alike. `data/`'s index has no `devices` or `logos`.
 */
fun parseIndex(text: String): ListIndex? = try {
    val o = jsonObject(text)
    if (o.optInt("schema") != SCHEMA) null else ListIndex(
        commit = o.optJSONObject("source")?.optStringOrNull("commit")?.takeIf { COMMIT.matches(it) },
        devices = o.optJSONArray("devices")?.objectsOrSkip { d ->
            ListEntry(
                id = d.getString("id"),
                name = plainText(d.getString("name"), NAME_MAX),
                match = d.optJSONObject("match")?.let { m ->
                    m.keys().asSequence().associateWith { k -> m.getJSONArray(k).strings() }
                },
                sdk = d.optIntOrNull("sdk"),
                file = d.getString("file"),
                sha256 = d.getString("sha256"),
                reports = d.optJSONObject("reports")?.let(::parseReports) ?: Reports(),
            ).takeIf { LIST_ID.matches(it.id) && it.name.isNotEmpty() && FILE.matches(it.file) && SHA256.matches(it.sha256) }
        }.orEmpty(),
        lists = o.files("lists", LIST_FILE),
        logos = o.files("logos", LOGO_FILE),
        version = o.optLong("version").takeIf { it > 0 },
    )
} catch (_: org.json.JSONException) {
    null
}

/** An entry's `reports`, each value cut to [NAME_MAX] and each key to [REPORT_VALUES_MAX] values; a key that can't be read is empty. */
private fun parseReports(o: JSONObject): Reports {
    fun texts(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.opt(it) as? String } }.orEmpty()
        .map { plainText(it, NAME_MAX) }.filter { it.isNotEmpty() }.take(REPORT_VALUES_MAX)
    return Reports(
        model = texts("model"), device = texts("device"), product = texts("product"), codes = texts("codes"),
        names = texts("names"), chipset = texts("chipset"), clientType = texts("client_type"),
        ramMb = o.optJSONArray("ram_mb")?.let { a -> (0 until a.length()).mapNotNull { a.opt(it) as? Int } }.orEmpty()
            .filter { it > 0 }.take(REPORT_VALUES_MAX),
    )
}

private const val REPORT_VALUES_MAX = 16

/** The `{name: {file, sha256}}` map under [key], without entries whose file isn't [pattern] or whose checksum can't be one. */
private fun JSONObject.files(key: String, pattern: Regex): Map<String, ListFile> {
    val o = optJSONObject(key) ?: return emptyMap()
    return o.keys().asSequence().mapNotNull { k ->
        val f = o.optJSONObject(k) ?: return@mapNotNull null
        val file = ListFile(f.optString("file"), f.optString("sha256"))
        (k to file).takeIf { pattern.matches(file.file) && SHA256.matches(file.sha256) }
    }.toMap()
}

/**
 * Null unless it is a schema 1 device file for [id]. Entries that can't be read and names that
 * aren't package names are dropped.
 */
fun parseList(text: String, id: String): DeviceList? = try {
    val o = jsonObject(text)
    val tested = o.optJSONObject("tested")
    fun packages(a: JSONArray?) = a?.objectsOrSkip { ListPackage(it.getString("pkg"), it.optStringOrNull("note")?.let { n -> plainText(n, NOTE_MAX) }, it.optBoolean("optional")) }
        .orEmpty().filter { PACKAGE.matches(it.pkg) }
    if (o.optInt("schema") != SCHEMA || o.optString("id") != id) null else DeviceList(
        id = id,
        name = plainText(o.getString("name"), NAME_MAX),
        testedOs = tested?.optStringOrNull("os")?.let { plainText(it, NAME_MAX) },
        sdk = tested?.optIntOrNull("sdk"),
        keep = packages(o.optJSONArray("keep")).map { it.pkg }.toSet(),
        groups = o.getJSONArray("groups").objectsOrSkip { g ->
            ListGroup(plainText(g.optString("title"), NAME_MAX), packages(g.optJSONArray("packages")))
        }.filter { it.packages.isNotEmpty() },
    )
} catch (_: org.json.JSONException) {
    null
}

/**
 * The list cut down to this TV: only apps it actually has, still on, and not protected (built in
 * or by the list's keep), and never one of the TV's own launchers or one in [hidden]. Pre-ticked only for
 * non-optional entries with no warning, on a TV with the SDK the list was tested on. Groups with the same title become one, and an app shows once, in its first group,
 * since the screen keys rows by title and package.
 */
fun suggest(list: DeviceList, apps: List<AppInfo>, sdk: Int?, hidden: Set<String> = emptySet()): List<SuggestedGroup> {
    val installed = apps.associateBy { it.packageName }
    val tick = sdk != null && sdk == list.sdk
    val seen = mutableSetOf<String>()
    return list.groups.groupBy { it.title }.map { (title, gs) ->
        SuggestedGroup(title, gs.flatMap { it.packages }.mapNotNull { p ->
            offered(list, installed, p.pkg)?.takeIf { p.pkg !in hidden && seen.add(p.pkg) }
                ?.let { Suggested(p.pkg, it.label, p.note, p.optional, ticked = tick && !p.optional && it.warn == null, it.warn) }
        })
    }.filter { it.packages.isNotEmpty() }
}

/** The apps [suggest] leaves out for [hidden] alone, in the list's order: Debloat's "Not suggested". */
fun notSuggested(list: DeviceList, apps: List<AppInfo>, hidden: Set<String>): List<Suggested> {
    val installed = apps.associateBy { it.packageName }
    return list.groups.flatMap { it.packages }.distinctBy { it.pkg }.filter { it.pkg in hidden }.mapNotNull { p ->
        offered(list, installed, p.pkg)?.let { Suggested(p.pkg, it.label, p.note, p.optional, ticked = false, it.warn) }
    }
}

/** [pkg] when this TV has it, on, and Tellyscope may offer to turn it off. */
private fun offered(list: DeviceList, installed: Map<String, AppInfo>, pkg: String): AppInfo? =
    installed[pkg]?.takeIf { it.enabled && it.protectedReason == null && !it.builtInLauncher && pkg !in list.keep }

/**
 * Fetches and caches the index, device files, lists and logos under [dir], from [default] or the
 * user's own source. A failed fetch falls back to the cache; a file is only used (and cached) when
 * its sha256 matches the index. Hand picks are remembered per [historyKey]. `data/` ([DATA_BASE])
 * is read through one of these too, with its own [dir], never a source of the user's, and [keys] its index
 * must be signed with ([ListIndex.signed], [verified]).
 */
class DeviceLists(
    private val dir: File,
    private val default: String,
    private val keys: List<String>? = null,
    private val fetch: suspend (String) -> ByteArray = ::download,
) {
    /** The debloat list source, tellyscope-devices unless the user sets their own. [fetch] stays last, so it can trail. */
    constructor(dir: File, fetch: suspend (String) -> ByteArray = ::download) : this(dir, LISTS_BASE, null, fetch)

    private val lock = Mutex()
    private var index: ListIndex? = null
    private val picks = File(dir, "picks.tsv")
    private val hiddenFile = File(dir, "hidden.tsv")
    private val sourceFile = File(dir, "source.txt")
    /** The newest signed [ListIndex.version] seen: an older index, even one signed, is never [ListIndex.signed] again. */
    private val floorFile = File(dir, "version.txt")

    /** The folder holding `index.json`: one the user set, else [default]. Checked again here, so a stored address that isn't `https` is never used. */
    val base: String get() = custom()?.let(::normalize) ?: default

    /** The user's own source, or null for [default]. */
    @Synchronized
    fun custom(): String? = sourceFile.takeIf { it.exists() }?.readText()?.trim()?.ifEmpty { null }

    /**
     * Points the lists at [url], or back at [default] with null. The new source must answer
     * with a schema 1 index first; otherwise nothing changes. The cached lists are dropped, so
     * nothing from the old source lingers; picks stay, and a pick the new source lacks falls
     * back to matching. Once the new source has answered, a cancel no longer stops the switch:
     * the files, the stored address and [index] change together, and [switched] runs with them.
     */
    suspend fun setSource(url: String?, switched: () -> Unit = {}): SourceResult = lock.withLock {
        val next = if (url == null) default else normalize(url) ?: return@withLock SourceResult.NotHttps
        val text = attempt { fetch(next + "index.json") }?.decodeToString()
        // Going back to the default always works, offline too: its lists load once online.
        if (text == null && url != null) return@withLock SourceResult.Unreachable
        val parsed = text?.let(::parseIndex)
        if (text != null && parsed == null) return@withLock SourceResult.NotAList
        withContext(NonCancellable + Dispatchers.IO) {
            File(dir, "index.json").delete()
            File(dir, "devices").deleteRecursively()
            File(dir, "lists").deleteRecursively()
            File(dir, "logos").deleteRecursively()
            dir.mkdirs()
            if (text != null) File(dir, "index.json").writeText(text)
            synchronized(this@DeviceLists) {
                if (next == default) sourceFile.delete() else sourceFile.writeText(next)
            }
            index = parsed
            switched()
        }
        SourceResult.Ok
    }

    /**
     * Fetched once per process; later calls reuse it. Offline, the cached copy is returned and the
     * next call tries the network again. Null when offline with no cache. An index that isn't
     * [ListIndex.signed] never replaces a cached one that is: the cached lists are returned, not
     * signed, so the fetch still fails the check, and neither is kept for the next call.
     */
    suspend fun index(): ListIndex? = lock.withLock {
        index ?: withContext(Dispatchers.IO) {
            dir.mkdirs()
            val bytes = attempt { fetch(base + "index.json") }
            val fresh = bytes?.let(::checked)
            val cached = cachedIndex()
            when {
                bytes == null || fresh == null -> cached
                !fresh.signed && cached != null && cached.signed -> cached.copy(signed = false)
                else -> fresh.also { save(bytes, it); index = it }
            }
        }
    }

    /**
     * Refresh: forgets the index read this launch and fetches it again. False when the fetch didn't
     * give one to keep (offline, or the signature check above), and [index] goes on with the cached copy.
     */
    suspend fun reload(): Boolean {
        lock.withLock { index = null }
        index()
        return lock.withLock { index != null }
    }

    /** One index, read once, and the lists it names: whether they pass ([verified]) and what they hold ([shared]) can't come from two. */
    class Snapshot internal constructor(private val index: ListIndex?, private val read: suspend (ListFile) -> ByteArray?) {
        /**
         * Whether the index is [ListIndex.signed] and every list it names can be had and matches its sha256, so what
         * is used is what was signed. False offline with nothing cached, and for a source without keys.
         */
        suspend fun verified(): Boolean = index != null && index.signed && index.lists.values.all { read(it) != null }

        /** The list the index names [name] (`launchers`, `labels`, `streaming` or `protected`); null when it can't be had. */
        suspend fun shared(name: String): String? = index?.lists?.get(name)?.let { read(it) }?.decodeToString()
    }

    /** The [index] now, its lists from cache or the network. */
    suspend fun snapshot(): Snapshot = Snapshot(index()) { file(it.file, it.sha256) }

    /** The cached index, its signature checked again, and only lists cached; for the moment before the network answers. */
    suspend fun cachedSnapshot(): Snapshot {
        val index = lock.withLock { withContext(Dispatchers.IO) { cachedIndex() } }
        return Snapshot(index) { f -> withContext(Dispatchers.IO) { cached(f.file)?.takeIf { sha256(it) == f.sha256 } } }
    }

    /** [Snapshot.verified] of a fresh [snapshot]. */
    suspend fun verified(): Boolean = snapshot().verified()

    /** [verified] from the cache alone ([cachedSnapshot]). */
    suspend fun cachedVerified(): Boolean = cachedSnapshot().verified()

    /**
     * [bytes] read as an index; with [keys], only the bytes its signatures cover ([signedBytes]). [ListIndex.signed]
     * when its signature line ([verifyIndex]) passes and the version is no lower than [floor].
     */
    private fun checked(bytes: ByteArray): ListIndex? {
        val keys = keys ?: return parseIndex(bytes.decodeToString())
        val parsed = parseIndex(signedBytes(bytes).decodeToString()) ?: return null
        val version = parsed.version ?: return parsed
        return parsed.copy(signed = version >= floor() && verifyIndex(bytes, keys))
    }

    /** The cached index, its signature checked again rather than remembered, so an edited cache isn't trusted. */
    private fun cachedIndex(): ListIndex? {
        val bytes = File(dir, "index.json").takeIf { it.exists() }?.readBytes() ?: return null
        return checked(bytes)
    }

    private fun save(bytes: ByteArray, parsed: ListIndex) {
        File(dir, "index.json").writeBytes(bytes)
        if (parsed.signed) parsed.version?.let { floorFile.writeText(it.toString()) }
    }

    private fun floor(): Long = floorFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: 0

    /** The device file for [entry], from cache or the network. Null when the bytes don't match its sha256. */
    suspend fun list(entry: ListEntry): DeviceList? =
        file(entry.file, entry.sha256)?.let { parseList(it.decodeToString(), entry.id) }

    /** [Snapshot.shared] of a fresh [snapshot]. Null when it can't be had, so the caller keeps what it has. */
    suspend fun shared(name: String): String? = snapshot().shared(name)

    /** [name]'s list as last cached ([cachedSnapshot]), for the moment before [shared] answers. */
    suspend fun cachedShared(name: String): String? = cachedSnapshot().shared(name)

    /**
     * A logo's PNG by the name `streaming.json` gives it; null when the index has none or it can't be
     * had. Uses the index already read, never fetching it: offline, every button on screen asking at
     * once would queue one network timeout each behind [lock].
     */
    suspend fun logo(name: String): ByteArray? {
        val known = index ?: withContext(Dispatchers.IO) { File(dir, "index.json").takeIf { it.exists() }?.readText()?.let(::parseIndex) }
        return known?.logos?.get(name)?.let { file(it.file, it.sha256, Png::ok) }
    }

    /** A launcher's screenshot, as `launchers.json` names it with its sha256 ([KnownLauncher.screenshot]); never fetching the index. */
    suspend fun image(f: ListFile): ByteArray? = file(f.file, f.sha256, Picture::ok)

    /**
     * [path] under [dir] when its bytes match [sha] and pass [valid], else fetched from [base] and
     * cached if they do. Null for a path that isn't one the index may name or that leaves [dir].
     */
    private suspend fun file(path: String, sha: String, valid: (ByteArray) -> Boolean = { true }): ByteArray? = withContext(Dispatchers.IO) {
        val cache = cacheFile(path) ?: return@withContext null
        fun ok(b: ByteArray) = sha256(b) == sha && valid(b)
        cache.takeIf { it.exists() }?.readBytes()?.takeIf(::ok)
            ?: attempt { fetch(base + path) }?.takeIf(::ok)
                ?.also { cache.parentFile?.mkdirs(); cache.writeBytes(it) }
    }

    private fun cached(path: String): ByteArray? = cacheFile(path)?.takeIf { it.exists() }?.readBytes()

    /** Where [path] is cached: only a name [parseIndex] keeps, and only inside [dir] once resolved. */
    private fun cacheFile(path: String): File? {
        if (!FILE.matches(path) && !LIST_FILE.matches(path) && !LOGO_FILE.matches(path) && !IMAGE_FILE.matches(path)) return null
        val root = dir.canonicalFile
        return File(root, path).canonicalFile.takeIf { it.path.startsWith(root.path + File.separator) }
    }

    /**
     * The list for a TV: the one picked by hand for [key], else the first whose rule matches
     * [props], else [byValues]: the one its values agree with, else lists to choose from, else none.
     */
    fun find(index: ListIndex, key: String, props: Map<String, String?>, name: String? = null): ListMatch =
        (picked(key)?.let { id -> index.devices.firstOrNull { it.id == id } } ?: index.devices.firstOrNull { matches(it.match, props) })
            ?.let { ListMatch.Model(it) }
            ?: byValues(index.devices, props, name)

    @Synchronized
    fun picked(key: String): String? = readPicks()[key]

    /** Picks list [id] for [key], or with null goes back to the list that matches. */
    @Synchronized
    fun pick(key: String, id: String?) {
        dir.mkdirs()
        val all = if (id == null) readPicks() - key else readPicks() + (key to id)
        val tmp = File(dir, "picks.tsv.tmp")
        tmp.writeText(all.entries.joinToString("") { (k, v) -> "$k\t$v\n" })
        tmp.renameTo(picks)
    }

    private fun readPicks(): Map<String, String> = if (!picks.exists()) emptyMap() else
        picks.readLines().mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

    /** The apps the user asked Debloat not to suggest again on the TV [key], whichever list it uses. Kept on this phone only. */
    @Synchronized
    fun hidden(key: String): Set<String> = readHidden()[key].orEmpty()

    /** Stops suggesting [pkgs] on [key] with [hide], or suggests them again without. */
    @Synchronized
    fun hide(key: String, pkgs: Collection<String>, hide: Boolean) {
        dir.mkdirs()
        val all = readHidden()
        val now = all[key].orEmpty().let { if (hide) it + pkgs.filter(PACKAGE::matches) else it - pkgs.toSet() }
        val next = if (now.isEmpty()) all - key else all + (key to now)
        val tmp = File(dir, "hidden.tsv.tmp")
        tmp.writeText(next.entries.joinToString("") { (k, v) -> "$k\t${v.sorted().joinToString(",")}\n" })
        tmp.renameTo(hiddenFile)
    }

    private fun readHidden(): Map<String, Set<String>> = if (!hiddenFile.exists()) emptyMap() else
        hiddenFile.readLines().mapNotNull { l ->
            l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1].split(',').filter(PACKAGE::matches).toSet() }
        }.toMap()

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

enum class SourceResult { Ok, NotHttps, Unreachable, NotAList }

val NOT_A_LIST: UiText = UiText(R.string.data_lists_not_a_list)

/**
 * An `https://` folder address ending in `/`, or null for anything else. A pasted `index.json`
 * address is cut back to its folder.
 */
fun normalize(url: String): String? {
    val u = url.trim().removeSuffix("index.json")
    val parsed = try {
        java.net.URI(u)
    } catch (_: java.net.URISyntaxException) {
        return null
    }
    if (!parsed.scheme.equals("https", ignoreCase = true) || parsed.host.isNullOrEmpty()) return null
    // A user:token would be saved and shown on screen.
    if (parsed.rawUserInfo != null || parsed.query != null || parsed.fragment != null) return null
    return if (u.endsWith("/")) u else "$u/"
}

/**
 * How a source reads on screen: `github.com/owner/repo` for raw GitHub addresses, with the branch
 * (and any folder) after it unless that is just `main`; else host and path.
 */
fun sourceName(base: String): String {
    val rest = base.substringAfter("://").trimEnd('/')
    val raw = "raw.githubusercontent.com/"
    if (!rest.startsWith(raw)) return rest
    val parts = rest.removePrefix(raw).split('/')
    val where = parts.drop(2).joinToString("/")
    return "github.com/" + parts.take(2).joinToString("/") + if (where == "main" || where.isEmpty()) "" else " ($where)"
}

private const val MAX_BYTES = 2 shl 20 // 2 MiB; the index is ~60 KB
private const val MAX_MILLIS = 30_000L

/**
 * Plain GET with short timeouts, so a slow network falls back to the cache rather than hanging.
 * `https` only, where it ends up too: a redirect to anything else fails. A server that sends a
 * byte every few seconds still gives up after [MAX_MILLIS].
 */
internal suspend fun download(url: String): ByteArray = withContext(Dispatchers.IO) {
    require(url.startsWith("https://", ignoreCase = true)) { "not https: $url" }
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 10_000
    val start = System.nanoTime()
    try {
        check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
        check(c.url.protocol.equals("https", ignoreCase = true)) { "redirected off https" }
        check(c.contentLengthLong <= MAX_BYTES) { "too large" }
        c.inputStream.use { s ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = s.read(buf).takeIf { it >= 0 } ?: break
                out.write(buf, 0, n)
                check(out.size() <= MAX_BYTES) { "too large" }
                check(System.nanoTime() - start <= MAX_MILLIS * 1_000_000) { "too slow" }
            }
            out.toByteArray()
        }
    } finally {
        c.disconnect()
    }
}

private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

/** Real lists nest about four deep; org.json parses recursively, so a deeply nested file would overflow the stack. */
private const val MAX_DEPTH = 32

internal fun jsonObject(text: String): JSONObject {
    if (depth(text) > MAX_DEPTH) throw org.json.JSONException("nested deeper than $MAX_DEPTH")
    return JSONObject(text)
}

/** Deepest `{`/`[` nesting outside strings. */
internal fun depth(text: String): Int {
    var depth = 0
    var max = 0
    var inString = false
    var escaped = false
    for (c in text) {
        when {
            escaped -> escaped = false
            inString -> when (c) {
                '\\' -> escaped = true
                '"' -> inString = false
            }
            c == '"' -> inString = true
            c == '{' || c == '[' -> { depth++; if (depth > max) max = depth }
            c == '}' || c == ']' -> depth--
        }
    }
    return max
}

internal const val NAME_MAX = 80
internal const val NOTE_MAX = 300

/**
 * Fetched text as it may be shown: no control characters, no bidi controls that would make it
 * read in another order ("\u202Egnp.exe"), no line breaks of Unicode's own, at most [max]
 * characters, trimmed.
 */
internal fun plainText(s: String, max: Int): String {
    val clean = s.filterNot { Character.getType(it) == Character.CONTROL.toInt() || it in BIDI || it == '\u2028' || it == '\u2029' }.trim()
    if (clean.length <= max) return clean
    // Never half a surrogate pair at the cut.
    val end = if (Character.isHighSurrogate(clean[max - 1])) max - 1 else max
    return clean.substring(0, end).trimEnd()
}

private val BIDI = setOf('\u061C', '\u200E', '\u200F') + ('\u202A'..'\u202E') + ('\u2066'..'\u2069')

/** [f] over each element, leaving out any that isn't an object or that [f] can't read. */
internal fun <T : Any> JSONArray.objectsOrSkip(f: (JSONObject) -> T?): List<T> = (0 until length()).mapNotNull {
    try {
        f(getJSONObject(it))
    } catch (_: org.json.JSONException) {
        null
    }
}
private fun JSONArray.strings() = (0 until length()).map { getString(it) }
internal fun JSONObject.optStringOrNull(k: String) = if (isNull(k)) null else optString(k)
private fun JSONObject.optIntOrNull(k: String) = if (isNull(k)) null else optInt(k)
