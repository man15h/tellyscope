// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.tellyscope.adb.Action
import app.tellyscope.adb.ActionResult
import app.tellyscope.adb.Actions
import app.tellyscope.adb.AdbSession
import app.tellyscope.adb.ApkBundle
import app.tellyscope.adb.ConnectResult
import app.tellyscope.adb.Connector
import app.tellyscope.adb.DeviceLink
import app.tellyscope.adb.Files
import app.tellyscope.adb.GamepadReport
import app.tellyscope.adb.HidDevice
import app.tellyscope.adb.HomeResult
import app.tellyscope.adb.KeyHelper
import app.tellyscope.adb.LabelHelper
import app.tellyscope.adb.LanScanner
import app.tellyscope.adb.NowPlaying
import app.tellyscope.adb.OpenFile
import app.tellyscope.adb.PairResult
import app.tellyscope.adb.Parsers
import app.tellyscope.adb.Peripheral
import app.tellyscope.adb.Peripherals
import app.tellyscope.adb.Protected
import app.tellyscope.adb.ProtectedReason
import app.tellyscope.adb.Remote
import app.tellyscope.adb.RemoteKey
import app.tellyscope.adb.ScanHit
import app.tellyscope.adb.Sideload
import app.tellyscope.adb.TvFile
import app.tellyscope.adb.TvFolder
import app.tellyscope.adb.Tweak
import app.tellyscope.adb.Tweaks
import com.flyfishxu.kadb.mdns.KadbMdnsJvm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.sink
import okio.source
import java.io.File
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.nio.file.Files as NioFiles
import org.jetbrains.skia.Image as SkiaImage

/** One app on the TV, as a row of the Apps tab shows it. */
data class TvApp(
    val packageName: String,
    val label: String,
    val system: Boolean,
    val enabled: Boolean,
    val opens: Boolean,
    val protectedReason: ProtectedReason?,
    val icon: ImageBitmap? = null,
    val tileColor: Long? = null,
    val tileAccent: Long? = null,
)

/** The TV tweaks card's facts. */
data class TweakState(val dnsHost: String?, val animationScale: String?, val sdk: Int?)

/** The launchers on the TV: the one on Home and the ones that could take over. */
data class Launchers(val current: String?, val others: List<String>)

/** A file on its way to or from the TV; [fraction] is null when it can't be told. */
data class Transfer(val title: String, val fraction: Float?)

const val FAST_ANIMATIONS = "0.5"
const val ADGUARD = "dns.adguard-dns.com"

/** The screens behind ⋮. */
enum class Page { History, Access, Advanced, Settings, Reset }

/** Gamepad report bit to Android key code. */
private val PAD_KEYS = listOf(0 to 96, 1 to 97, 3 to 99, 4 to 100, 6 to 102, 7 to 103, 10 to 109, 11 to 108, 13 to 106, 14 to 107)

class Model(internal val scope: CoroutineScope) {
    private val scanner = LanScanner(KadbMdnsJvm())
    private val saved = File(dataDir, "desktop.properties")
    private val last = Properties().apply { if (saved.exists()) saved.inputStream().use(::load) }
    private val helperDex by lazy { Model::class.java.getResourceAsStream("/label-helper.jar")?.use { it.readBytes() } }

    val snackbar = SnackbarHostState()
    var host by mutableStateOf(last.getProperty("host", ""))
    var port by mutableStateOf(last.getProperty("port", "5555"))
    /** The TV connected last time, for the connect page's one-click card. */
    val lastTv: String? get() = last.getProperty("host")?.let { "$it:${last.getProperty("port", "5555")}" }

    init {
        S.use(last.getProperty("language"))
    }

    internal val book = HistoryBook(File(dataDir, "history.tsv"))
    var history by mutableStateOf<List<Entry>>(emptyList())
        private set
    var page by mutableStateOf<Page?>(null)
    /** The setup guide is up, to add another TV while the current one stays. */
    var adding by mutableStateOf(false)
    /** The setup guide asked for this connection and hasn't seen the TV answer yet. */
    var connecting by mutableStateOf(false)
    /** The name the user gave the connected TV, on this PC only. */
    var nickname by mutableStateOf<String?>(null)
        private set

    private fun store() {
        runCatching {
            dataDir.mkdirs()
            saved.outputStream().use { last.store(it, null) }
        }
    }

    /** Null follows Windows. */
    fun setLanguage(tag: String?) {
        if (tag == null) last.remove("language") else last["language"] = tag
        store()
        S.use(tag)
    }

    fun rename(name: String) {
        val tv = link?.host ?: return
        val clean = name.trim()
        if (clean.isEmpty()) last.remove("name.$tv") else last["name.$tv"] = clean
        nickname = clean.ifEmpty { null }
        store()
    }

    /** Forgets the connected TV: its name, its history and the one-click reconnect. Nothing changes on it. */
    fun forget() {
        val tv = link?.host ?: return
        disconnect()
        last.remove("name.$tv")
        if (last.getProperty("host") == tv) {
            last.remove("host")
            last.remove("port")
        }
        book.forget(tv)
        store()
        host = ""
        port = "5555"
    }

    /** Keeps the connected TV as the one to open next time. */
    fun remember() {
        val tv = link ?: return
        last["host"] = tv.host
        last["port"] = tv.port.toString()
        store()
    }

    fun refreshHistory() {
        history = link?.host?.let(book::of).orEmpty()
    }

    internal fun record(change: Change, target: String, previous: Map<String, String?> = emptyMap()) {
        val tv = link?.host ?: return
        book.record(tv, change, target, previous)
        refreshHistory()
    }
    var link by mutableStateOf<DeviceLink?>(null)
        private set
    val found = mutableStateListOf<ScanHit>()
    var scanning by mutableStateOf(false)
        private set

    var apps by mutableStateOf<List<TvApp>?>(null)
    var peripherals by mutableStateOf<List<Peripheral>?>(null)
    var folder by mutableStateOf(TvFolder.DOWNLOAD)
        private set
    var files by mutableStateOf<List<TvFile>?>(null)
    var tweaks by mutableStateOf<TweakState?>(null)
    var launchers by mutableStateOf<Launchers?>(null)
    var nowPlaying by mutableStateOf<NowPlaying?>(null)

    /** What is changing on the TV now: a package or a task's name. One at a time. */
    var busy by mutableStateOf<String?>(null)
        private set
    var transfer by mutableStateOf<Transfer?>(null)
        private set
    private var transferJob: Job? = null

    var remoteOpen by mutableStateOf(false)
    var controllerOpen by mutableStateOf(false)
    /** Whether the TV takes a virtual mouse and gamepad; null until asked. */
    var uhid by mutableStateOf<Boolean?>(null)
        private set

    private var helper: KeyHelper? = null
    private var scanJob: Job? = null

    /** Keyboard presses, in order. Short, so a held key can't queue up moves the TV makes long after. */
    private val typed = Channel<RemoteKey>(capacity = 2, onBufferOverflow = BufferOverflow.DROP_LATEST)

    init {
        scope.launch { for (key in typed) press(key) }
    }

    fun say(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    internal suspend fun <T> attempt(task: suspend () -> T): T? = try {
        task()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        say("Error: ${e.message ?: e.javaClass.simpleName}")
        null
    }

    fun scan() {
        scanJob?.cancel()
        found.clear()
        scanning = true
        scanJob = scope.launch {
            try {
                val hosts = withContext(Dispatchers.IO) { LanScanner.lanHosts() }
                attempt { scanner.scan(hosts).collect { found.add(it) } }
            } finally {
                scanning = false
            }
        }
    }

    /** [service]: the mDNS name of a wireless-debugging TV, whose port changes after a restart. */
    fun connect(service: String? = null) {
        val address = host.trim()
        val number = port.trim().toIntOrNull()
        if (address.isEmpty() || number == null) {
            say(S.own("Type the TV's IP address and a valid port", "Escribe la IP de la TV y un puerto válido"))
            return
        }
        disconnect()
        link = DeviceLink(
            address,
            number,
            scope,
            open = { h, p -> Connector.connect(h, p).also { if (it is ConnectResult.Unreachable) say(it.reason) } },
            findPort = { service?.let { scanner.connectPort(address, it) } },
        ).also { it.connect(asked = true) }
        nickname = last.getProperty("name.$address")
        refreshHistory()
    }

    /** A connection asked for by the setup guide, which follows it until the TV answers. */
    fun setUp(service: String? = null) {
        connect(service)
        adding = false
        connecting = link != null
    }

    /** The TV of last time, as the phone app opens on its TV. */
    fun connectSaved() {
        host = last.getProperty("host") ?: return
        port = last.getProperty("port", "5555")
        connect()
    }

    fun disconnect() {
        scanJob?.cancel()
        link?.disconnect()
        link = null
        helper?.close()
        helper = null
        apps = null
        peripherals = null
        files = null
        tweaks = null
        launchers = null
        nowPlaying = null
        uhid = null
        remoteOpen = false
        controllerOpen = false
        page = null
        connecting = false
    }

    fun pair(pairingPort: String, code: String, then: () -> Unit = {}) {
        scope.launch {
            val number = pairingPort.trim().toIntOrNull()
                ?: return@launch say(S.own("That pairing port isn't valid", "Puerto de vinculación no válido"))
            say(S.own("Pairing…", "Vinculando…"))
            when (val r = Connector.pair(host.trim(), number, code.trim())) {
                PairResult.Paired -> {
                    say(S.own("Paired. Now connect with the Wireless debugging port.", "Vinculado. Ahora conecta con el puerto de Depuración inalámbrica."))
                    then()
                }
                is PairResult.WrongCode -> say("${S("copy_wrong_code")} (${r.reason})")
                is PairResult.Unreachable -> say("${S("copy_unreachable")} (${r.reason})")
            }
        }
    }

    internal val session: AdbSession? get() = link?.session

    /** The helper for this connection: it stays running on the TV, so a key takes milliseconds. */
    private fun helper(s: AdbSession): KeyHelper? {
        helper?.takeIf { it.session === s }?.let { return it }
        helper?.close()
        return helperDex?.let { KeyHelper(s, it) }.also { helper = it }
    }

    private fun remote(s: AdbSession) = Remote(s, helper(s))

    suspend fun press(key: RemoteKey): Boolean {
        val s = session ?: return false
        return attempt { remote(s).press(key) } == true
    }

    fun key(key: RemoteKey) {
        typed.trySend(key)
    }

    /**
     * A key under the mouse button: sent now, then over and over while [held] if it repeats. It runs
     * here, not on the screen's scope: cutting a send off halfway would restart the helper.
     */
    fun hold(key: RemoteKey, held: () -> Boolean) {
        scope.launch {
            press(key)
            if (!key.repeats) return@launch
            delay(400)
            while (held()) {
                if (!press(key)) break
                delay(30)
            }
        }
    }

    /** Starts the helper and asks about virtual devices, so the first key doesn't pay for it. */
    fun warmUp() {
        val s = session ?: return
        scope.launch { uhid = attempt { remote(s).uhid() } }
    }

    fun volume(key: RemoteKey) {
        val s = session ?: return
        scope.launch { attempt { remote(s).volume(key, 1) } }
    }

    fun type(text: String) {
        val s = session ?: return
        scope.launch {
            if (attempt { remote(s).type(text) } == false) say(S.own("The TV didn't take that text", "La TV no aceptó el texto"))
        }
    }

    fun screen(on: Boolean) {
        val s = session ?: return
        scope.launch {
            if (attempt { remote(s).screen(on) } == false) say(S.own("This TV doesn't allow it", "Esta TV no lo permite"))
        }
    }

    fun restart() {
        val s = session ?: return
        scope.launch {
            if (attempt { remote(s).reboot() } == true) say(S("remote_restarting"))
            remoteOpen = false
        }
    }

    fun hid(device: HidDevice?) {
        val s = session ?: return
        scope.launch { attempt { helper(s)?.hid(device) } }
    }

    suspend fun mouse(dx: Int, dy: Int, buttons: Int, wheel: Int) {
        val s = session ?: return
        attempt { helper(s)?.mouse(dx, dy, buttons, wheel) }
    }

    /**
     * Adds the gamepad to the TV and sends it whatever the returned channel is given, newest first
     * come: a report still waiting is replaced. Closing the channel takes the gamepad away. A TV that
     * takes no virtual device gets the buttons as key presses instead ([onVirtual] false).
     */
    fun gamepad(onVirtual: (Boolean) -> Unit): SendChannel<GamepadReport> {
        val reports = Channel<GamepadReport>(Channel.CONFLATED)
        val s = session
        if (s != null) scope.launch {
            attempt {
                val h = helper(s) ?: return@attempt
                val virtual = h.hid(HidDevice.GAMEPAD) == true
                onVirtual(virtual)
                var before = GamepadReport()
                for (report in reports) {
                    if (virtual) {
                        h.gamepad(report)
                    } else {
                        val was = keysOf(before)
                        val now = keysOf(report)
                        for (code in was - now) h.gamepadKey(code, false)
                        for (code in now - was) h.gamepadKey(code, true)
                    }
                    before = report
                }
                if (virtual) h.hid(null)
            }
        }
        return reports
    }

    /** The key codes a report holds down, for a TV without the virtual gamepad. */
    private fun keysOf(r: GamepadReport): Set<Int> = buildSet {
        for ((bit, code) in PAD_KEYS) if (r.buttons and (1 shl bit) != 0) add(code)
        if (r.hat in listOf(7, 0, 1)) add(RemoteKey.UP.code)
        if (r.hat in 1..3) add(RemoteKey.RIGHT.code)
        if (r.hat in 3..5) add(RemoteKey.DOWN.code)
        if (r.hat in 5..7) add(RemoteKey.LEFT.code)
    }

    fun openUpdates() {
        val s = session ?: return
        scope.launch {
            val opened = attempt { remote(s).openUpdates(link?.stats?.value?.fireOsVersion != null) }
            if (opened != null) say(S("copy_updates_opened"))
        }
    }

    suspend fun refreshNowPlaying() {
        val s = session ?: return
        nowPlaying = runQuietly { Remote(s).nowPlaying(apps.orEmpty().map { it.packageName }.toSet()) }
    }

    private suspend fun <T> runQuietly(task: suspend () -> T): T? = try {
        task()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Everything the tabs show that the stats stream doesn't bring. */
    /** Side by side: the app list with its icons is the slow one, and the cards shouldn't wait for it. */
    suspend fun load(): Unit = coroutineScope {
        launch { loadApps() }
        launch { refreshPeripherals() }
        launch { refreshTweaks() }
    }

    suspend fun refreshPeripherals() {
        val s = session ?: return
        peripherals = attempt { Peripherals(s).read() }
    }

    /** The list first, under package names; then the TV's own names and icons over it. */
    suspend fun loadApps() {
        val s = session ?: return
        attempt {
            suspend fun names(flag: String) = Parsers.packages(s.shell("pm list packages $flag").output).map { it.name }.toSet()
            val all = names("")
            val user = names("-3")
            val off = names("-d")
            val actions = Actions(s)
            val home = actions.homePackages()
            val opens = actions.launchable()
            val known = apps.orEmpty().associateBy { it.packageName }
            apps = all.map { p ->
                val old = known[p]
                TvApp(
                    packageName = p,
                    label = old?.label ?: p,
                    system = p !in user,
                    enabled = p !in off,
                    opens = p !in off && opens?.contains(p) != false,
                    protectedReason = when {
                        p in off -> null
                        home != null -> Protected.reason(p, home, userApp = p in user)
                        else -> ProtectedReason.UNKNOWN_HOME
                    },
                    icon = old?.icon,
                    tileColor = old?.tileColor,
                    tileAccent = old?.tileAccent,
                )
            }
            if (apps.orEmpty().any { it.label == it.packageName }) {
                val dex = helperDex ?: return@attempt
                val labels = LabelHelper(s, dex).describe(all) ?: return@attempt
                val described = withContext(Dispatchers.Default) {
                    labels.associate { l ->
                        val icon = l.iconPng?.takeIf { it.size <= 256 * 1024 }
                            ?.let { runCatching { SkiaImage.makeFromEncoded(it).toComposeImageBitmap() }.getOrNull() }
                        l.packageName to (l to icon)
                    }
                }
                apps = apps?.map { a ->
                    val (l, icon) = described[a.packageName] ?: return@map a
                    a.copy(label = l.label, icon = icon, tileColor = l.tileColor, tileAccent = l.tileAccent)
                }
            }
        }
    }

    /** Runs one change at a time on the TV. */
    internal fun change(id: String, task: suspend (AdbSession) -> Unit) {
        if (busy != null) return
        val s = session ?: return say(S("copy_state_offline"))
        busy = id
        link?.gate?.checking?.value = false
        scope.launch {
            try {
                attempt { task(s) }
            } finally {
                busy = null
            }
        }
    }

    fun act(action: Action, app: TvApp) = change(app.packageName) { s ->
        when (val r = Actions(s).run(action, app.packageName)) {
            is ActionResult.Done -> {
                when (action) {
                    Action.DISABLE -> record(Change.Disable, app.packageName)
                    Action.ENABLE -> record(Change.Enable, app.packageName)
                    Action.UNINSTALL -> record(Change.Uninstall, app.packageName)
                    Action.STOP, Action.OPEN -> {}
                }
                say(S("copy_done_" + action.name.lowercase(), app.label))
            }
            is ActionResult.Refused -> say(reasonText(r.reason))
            is ActionResult.Failed -> say(r.output)
        }
        if (action != Action.OPEN) loadApps()
    }

    fun select(folder: TvFolder) {
        if (folder == this.folder) return
        this.folder = folder
        files = null
    }

    suspend fun loadFiles() {
        val s = session ?: return
        val from = folder
        val list = attempt { Files(s).list(from) }
        if (from == folder) files = list.orEmpty()
    }

    private fun move(title: String, task: suspend (AdbSession) -> Unit) {
        if (transferJob?.isActive == true) return
        val s = session ?: return say(S("copy_state_offline"))
        transfer = Transfer(title, null)
        transferJob = scope.launch {
            try {
                attempt { task(s) }
            } finally {
                transfer = null
            }
        }
    }

    fun cancelTransfer() {
        transferJob?.cancel()
    }

    fun send(picked: List<File>) {
        val to = folder
        move(S.own("Sending to the TV", "Enviando a la TV")) { s ->
            for (file in picked) {
                file.source().use { src ->
                    Files(s).push(src, file.length(), file.name, to) { transfer = Transfer(file.name, it.fraction) }
                }
            }
            loadFiles()
        }
    }

    /** Downloads next to [target] first, so a failed transfer leaves a file already there as it was. */
    fun save(file: TvFile, target: File) {
        val from = folder
        move(file.name) { s ->
            val part = File.createTempFile("tellyscope", ".part", target.absoluteFile.parentFile)
            try {
                part.sink().use { out -> Files(s).pull(from, file, out) { transfer = Transfer(file.name, it.fraction) } }
                NioFiles.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                say(S.own("Saved to ", "Guardado en ") + target.path)
            } finally {
                part.delete()
            }
        }
    }

    fun delete(file: TvFile) {
        val from = folder
        change("delete") { s ->
            Files(s).delete(from, file)
            loadFiles()
        }
    }

    fun openOnTv(file: TvFile, mime: String) {
        val from = folder
        change("open") { s ->
            if (!OpenFile(s).open(from, file.name, mime, null)) say(S.own("The TV has nothing that opens it", "La TV no tiene con qué abrirlo"))
        }
    }

    /** One APK, the parts of a split app, or one bundle (.apks, .xapk, .apkm). */
    fun install(picked: List<File>) = move(S("tabs_install_app")) { s ->
        var unpacked: File? = null
        try {
            val name = picked.first().name
            transfer = Transfer(name, null)
            val apks = withContext(Dispatchers.IO) {
                val single = picked.singleOrNull()
                if (single != null && !ApkBundle.isApk(single)) {
                    ApkBundle.unpack(single, NioFiles.createTempDirectory("tellyscope").toFile().also { unpacked = it })
                } else {
                    ApkBundle.baseFirst(picked)
                }
            }
            installApks(s, apks, name)
            say(S.own("Installed ", "Instalado: ") + name)
            loadApps()
        } finally {
            unpacked?.deleteRecursively()
        }
    }

    /** Installs a file already in one of the TV's folders: it comes to the PC, then goes in like any other. */
    fun installFromTv(file: TvFile) {
        val from = folder
        move(file.name) { s ->
            val dir = withContext(Dispatchers.IO) { NioFiles.createTempDirectory("tellyscope").toFile() }
            try {
                val local = File(dir, Files.safeName(file.name))
                local.sink().use { out -> Files(s).pull(from, file, out) { transfer = Transfer(file.name, it.fraction) } }
                val apks = withContext(Dispatchers.IO) {
                    if (ApkBundle.isApk(local)) listOf(local) else ApkBundle.unpack(local, File(dir, "parts"))
                }
                installApks(s, apks, file.name)
                say(S.own("Installed ", "Instalado: ") + file.name)
                loadApps()
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    private suspend fun installApks(s: AdbSession, apks: List<File>, name: String) {
        try {
            runInterruptible(Dispatchers.IO) {
                val apk = apks.singleOrNull()
                if (apk != null) {
                    apk.source().use { s.install(progress(it, apk.length(), name), apk.length(), "-r") }
                } else {
                    s.installMultiple(apks, "-r")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = e.message.orEmpty()
            throw IllegalStateException("${Sideload.refusal(detail)}: $detail", e)
        }
    }

    private fun progress(source: Source, size: Long, name: String): Source = object : ForwardingSource(source) {
        private var done = 0L
        override fun read(sink: Buffer, byteCount: Long): Long = super.read(sink, byteCount).also {
            if (it > 0 && size > 0) {
                done += it
                transfer = Transfer(name, done.toFloat() / size)
            }
        }
    }

    suspend fun refreshTweaks() {
        val s = session ?: return
        attempt {
            val t = Tweaks(s)
            val dns = t.read(Tweak.PRIVATE_DNS)
            val animations = t.read(Tweak.ANIMATIONS)
            val sdk = s.shell("getprop ro.build.version.sdk").output.trim().toIntOrNull()
            tweaks = TweakState(
                dnsHost = dns["private_dns_specifier"].takeIf { dns["private_dns_mode"] == "hostname" },
                animationScale = animations["window_animation_scale"],
                sdk = sdk,
            )
            val home = Actions(s).homeOptions()
            // A built-in launcher that was turned off is still a way back.
            val off = apps.orEmpty().filter { !it.enabled && it.system && Protected.reason(it.packageName) == ProtectedReason.HOME_SCREEN }
            launchers = home?.let { Launchers(it.current, (it.others + off.map { a -> a.packageName }).distinct().filter { p -> p != it.current }) }
        }
    }

    /** Strict Private DNS can take the TV offline, so a provider that doesn't answer is undone. */
    fun setDns(host: String?) = change(Tweak.PRIVATE_DNS.name) { s ->
        val t = Tweaks(s)
        val before = t.read(Tweak.PRIVATE_DNS)
        val values = if (host == null) mapOf("private_dns_mode" to "off")
        else mapOf("private_dns_specifier" to host, "private_dns_mode" to "hostname")
        var keep = false
        try {
            keep = t.write(Tweak.PRIVATE_DNS, values) && (host == null || (t.resolves() && t.dnsValidated(host) != false))
        } finally {
            if (!keep) withContext(kotlinx.coroutines.NonCancellable) { t.write(Tweak.PRIVATE_DNS, before) }
        }
        if (keep) record(Change.Dns, host.orEmpty(), before)
        else say(S.own("The TV couldn't use it, so it was put back", "La TV no pudo usarlo, así que se deshizo"))
        refreshTweaks()
    }

    fun setFastAnimations(on: Boolean) = change(Tweak.ANIMATIONS.name) { s ->
        val values = Tweak.ANIMATIONS.keys.associateWith { if (on) FAST_ANIMATIONS else "1.0" }
        val t = Tweaks(s)
        val before = t.read(Tweak.ANIMATIONS)
        if (t.write(Tweak.ANIMATIONS, values)) record(Change.Animations, if (on) FAST_ANIMATIONS else "1.0", before)
        else say(S.own("The TV refused", "La TV no lo permitió"))
        delay(300)
        refreshTweaks()
    }

    fun clearCaches() = change("caches") { s ->
        val freed = Tweaks(s).clearCaches()
        record(Change.Caches, "")
        say(if (freed == null) S("copy_caches_cleared") else S("copy_caches_cleared_freed", bytes(freed * 1024)))
    }

    fun screenshot(target: File) = change("screenshot") { s ->
        target.sink().use { Tweaks(s).screenshot(it) }
        say(S("copy_screenshot_saved"))
    }

    fun makeHome(pkg: String) = change("home") { s ->
        val actions = Actions(s)
        val disabled = apps?.firstOrNull { it.packageName == pkg }?.enabled == false
        val result = if (disabled) actions.homeBack(pkg) else actions.makeHome(pkg)
        when (result) {
            is HomeResult.Switched -> {
                record(Change.Home, pkg, mapOf("from" to result.from))
                val failed = actions.handOff(result.from?.substringBefore('/'), result.to)
                say(failed?.reason ?: (S.own("New home screen: ", "Nueva pantalla de inicio: ") + label(pkg)))
            }
            is HomeResult.Refused -> say(reasonText(result.reason))
            is HomeResult.Failed -> say(result.output)
        }
        loadApps()
        refreshTweaks()
    }

    fun label(pkg: String): String = apps?.firstOrNull { it.packageName == pkg }?.label ?: pkg
}

fun reasonText(r: ProtectedReason): String = S("data_protected_" + r.name.lowercase())
