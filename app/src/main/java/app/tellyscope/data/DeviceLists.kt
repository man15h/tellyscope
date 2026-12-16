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

/** How a TV's list was found: one list for its model, every list from its maker, or none. */
sealed interface ListMatch {
    data class Model(val entry: ListEntry) : ListMatch
    data class Maker(val maker: String, val entries: List<ListEntry>) : ListMatch
    data object None : ListMatch
}

/** True when [model], squashed, is a run of whole consecutive [words]: "MoGo 2" fits "XGIMI MoGo 2", "X10" doesn't fit "TCL X100". */
private fun wordsFit(model: String, words: List<String>): Boolean = words.indices.any { i ->
    var run = ""
    words.drop(i).any { w -> run += squash(w); run == model }
}

/**
 * The list makers ([makers], squashed) the TV names: one `ro.product.manufacturer` or `ro.product.brand` equals,
 * then one found in either as whole words, so "Chengdu XGIMI Tech Co., Ltd." is XGIMI's and "Acerbis" is not Acer's.
 * A field holding several makers names none, and a maker under 3 letters ("TV", "Vu") counts only when equal.
 */
private fun tvMakers(makers: Map<String, String>, props: Map<String, String?>): List<String> {
    val known = makers.values.map(::squash).filter { it.isNotEmpty() }.toSet()
    val fields = listOf("manufacturer", "brand").map { props[it].orEmpty() }
    val equal = fields.map(::squash).filter { it in known }
    val within = fields.mapNotNull { f -> known.filter { it.length >= 3 && wordsFit(it, f.split(NOT_WORD)) }.singleOrNull() }
    return (equal + within).distinct()
}

private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

/**
 * The lists whose name (by words) or id (by `-` parts) holds the TV's Android device [name] as whole
 * words, when all are from the TV's maker and fewer than its model fits; else those that hold its model.
 * The name is the owner's to change, so "Living room", another maker's model, or a vaguer name than the
 * model leaves it to the model.
 */
private fun modelFits(devices: List<ListEntry>, makers: Map<String, String>, props: Map<String, String?>, name: String?): List<ListEntry> {
    fun fits(s: String?) = squash(s.orEmpty()).takeIf { it.length >= 3 }
        ?.let { m -> devices.filter { wordsFit(m, it.name.split(' ')) || wordsFit(m, it.id.split('-')) } }.orEmpty()
    val tv = tvMakers(makers, props)
    val model = fits(props["model"])
    return fits(name).takeIf { n -> n.isNotEmpty() && n.all { squash(makers.getValue(it.id)) in tv } && (model.isEmpty() || n.size < model.size) } ?: model
}

/**
 * The one list [modelFits] finds. Null when none or several do, or when that list's maker isn't
 * the TV's: a wrong list is worse than the maker's lists, which start unticked.
 */
fun byModel(devices: List<ListEntry>, props: Map<String, String?>, name: String? = null): ListEntry? {
    val makers = listMakers(devices)
    val fit = modelFits(devices, makers, props, name).singleOrNull() ?: return null
    return fit.takeIf { squash(makers.getValue(it.id)) in tvMakers(makers, props) }
}

/**
 * Every list from the TV's maker, by [listMakers]: its manufacturer's, else its brand's. When the
 * model fits several lists, all of that maker's, only those: a MoGo that says just "MoGo" gets the MoGo lists.
 */
fun byMaker(devices: List<ListEntry>, props: Map<String, String?>, name: String? = null): List<ListEntry> {
    val makers = listMakers(devices)
    val all = tvMakers(makers, props).firstOrNull()?.let { m -> devices.filter { squash(makers.getValue(it.id)) == m } }.orEmpty()
    return modelFits(devices, makers, props, name).takeIf { it.size > 1 && all.containsAll(it) } ?: all
}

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
            ).takeIf { LIST_ID.matches(it.id) && it.name.isNotEmpty() && FILE.matches(it.file) && SHA256.matches(it.sha256) }
        }.orEmpty(),
        lists = o.files("lists", LIST_FILE),
        logos = o.files("logos", LOGO_FILE),
        version = o.optLong("version").takeIf { it > 0 },
    )
} catch (_: org.json.JSONException) {
    null
}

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
     * [props], else the one named after its device [name] or model. Without one, every list from its maker.
     */
    fun find(index: ListIndex, key: String, props: Map<String, String?>, name: String? = null): ListMatch {
        val one = picked(key)?.let { id -> index.devices.firstOrNull { it.id == id } }
            ?: index.devices.firstOrNull { matches(it.match, props) }
            ?: byModel(index.devices, props, name)
        if (one != null) return ListMatch.Model(one)
        val maker = byMaker(index.devices, props, name)
        return if (maker.isEmpty()) ListMatch.None else ListMatch.Maker(listMakers(index.devices).getValue(maker.first().id), maker)
    }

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
