// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope

import android.net.Uri
import androidx.lifecycle.viewModelScope
import app.tellyscope.adb.ApkInfo
import app.tellyscope.adb.InstalledVersion
import app.tellyscope.adb.Progress
import app.tellyscope.adb.TvFile
import app.tellyscope.adb.TvFolder
import app.tellyscope.data.Device
import app.tellyscope.data.DeviceSource
import app.tellyscope.data.DeviceState
import app.tellyscope.data.FakeDeviceSource
import app.tellyscope.data.NotAnApp
import app.tellyscope.data.PhoneStorage
import app.tellyscope.data.PickedApp
import app.tellyscope.data.ScanHit
import app.tellyscope.data.ScanKind
import app.tellyscope.data.Snapshot
import app.tellyscope.ui.Copy
import app.tellyscope.ui.SideloadUi
import app.tellyscope.ui.TellyscopeViewModel
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import okio.Buffer
import okio.Sink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One TV, online until [state] says otherwise, whose version check fails when [unreachable]; [asked] counts the checks.
 * Its files copy over at once, or fail when [pullFails].
 */
private class VersionCheckTv : DeviceSource by FakeDeviceSource(FakeDeviceSource.Scenario.Empty, clock = { 0L }) {
    var unreachable = false
    var asked = 0
    var state = DeviceState.Online

    override suspend fun known() = listOf(Device("tv", ScanHit("tv", 5555, ScanKind.Classic, "tv", null), state, null, null, null, 0L))

    override fun live(deviceId: String) = emptyFlow<Snapshot>()

    var pullFails = false

    override suspend fun pull(deviceId: String, folder: TvFolder, file: TvFile, sink: Sink, onProgress: (Progress) -> Unit) {
        if (pullFails) throw IOException("link gone")
        sink.write(Buffer().write(ByteArray(file.size.toInt())), file.size)
        onProgress(Progress(file.size, file.size))
    }

    override suspend fun installed(deviceId: String, packageName: String): InstalledVersion? {
        asked++
        if (unreachable) throw IOException("link gone")
        return null
    }
}

/**
 * A phone whose picked file reads when [readable], and fails like a revoked or vanished file otherwise. A file copied
 * from the TV lands in [copy] and reads as an app when [anApp].
 */
private class Picked(private val readable: Boolean, private val anApp: Boolean = true) : PhoneStorage {
    val copy = Buffer()
    override suspend fun readApp(uris: List<Uri>) =
        if (readable) PickedApp(listOf(File("app.apk")), ApkInfo("com.example.app", 1, "1.0"), "Example") else throw IOException("permission revoked")
    override fun appCopy(name: String): Sink = copy
    override suspend fun readAppCopy(name: String) =
        if (anApp) PickedApp(listOf(File(name)), ApkInfo("org.xbmc.kodi", 1, "21.1"), "Kodi") else throw NotAnApp()
    override fun open(uri: Uri) = error("unused")
    override fun create(uri: Uri) = Buffer()
    override fun delete(uri: Uri) = Unit
    override fun clearApp() = Unit
}

/** A failed pick names what failed: the phone's file or the TV, never "lost partway" before anything was sent. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SideloadPickTest {
    private val dispatcher = StandardTestDispatcher()
    private val test = TestScope(dispatcher)
    private val tv = VersionCheckTv()
    private lateinit var vm: TellyscopeViewModel

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() {
        vm.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private fun TestScope.pick(phone: PhoneStorage): SideloadUi? {
        vm = TellyscopeViewModel(tv, phone, clock = { 0L })
        runCurrent()
        vm.pickedApp(listOf(Uri.parse("content://x/app.apk")))
        runCurrent()
        return vm.state.value.device.sideload
    }

    private fun TestScope.installFromTv(phone: PhoneStorage, file: TvFile = KODI): SideloadUi? {
        vm = TellyscopeViewModel(tv, phone, clock = { 0L })
        runCurrent()
        vm.installFile(file)
        runCurrent()
        return vm.state.value.device.sideload
    }

    @Test fun anAppFileOnTheTvIsCopiedToThePhoneThenReady() = with(test) {
        val phone = Picked(readable = true)
        val ui = installFromTv(phone)
        assertEquals(SideloadUi.Step.Ready, ui?.step)
        assertEquals("Kodi", ui?.app?.label)
        assertEquals(KODI.size, phone.copy.size)
        assertEquals(1, tv.asked)
    }

    @Test fun aCopyThatFailsNamesTheFileAndNeverAsksTheTv() = with(test) {
        tv.pullFails = true
        val ui = installFromTv(Picked(readable = true))
        assertEquals(SideloadUi.Step.Failed, ui?.step)
        assertEquals(Copy.getFailed(KODI.name), ui?.error)
        assertEquals(0, tv.asked)
    }

    @Test fun aTvFileThatIsntAnAppSaysSoByName() = with(test) {
        val ui = installFromTv(Picked(readable = true, anApp = false))
        assertEquals(SideloadUi.Step.Failed, ui?.step)
        assertEquals(Copy.notAnAppFile(KODI.name), ui?.error)
        assertEquals(0, tv.asked)
    }

    @Test fun aFileThePhoneCantReadSaysSoAndNeverAsksTheTv() = with(test) {
        val ui = pick(Picked(readable = false))
        assertEquals(SideloadUi.Step.Failed, ui?.step)
        assertEquals(Copy.CANT_READ, ui?.error)
        assertEquals(0, tv.asked)
    }

    @Test fun aTvThatDoesntAnswerTheVersionCheckIsUnreachableNotLost() = with(test) {
        tv.unreachable = true
        val ui = pick(Picked(readable = true))
        assertEquals(SideloadUi.Step.Failed, ui?.step)
        assertEquals(Copy.UNREACHABLE, ui?.error)
        assertEquals(1, tv.asked)
    }

    @Test fun aReadableFileOnAnAnsweringTvIsReady() = with(test) {
        val ui = pick(Picked(readable = true))
        assertEquals(SideloadUi.Step.Ready, ui?.step)
    }

    /** Back from the picker the link drops and returns, which reselects the TV: the dialog stays (#290). */
    @Test fun theDialogOutlivesTheLinkDroppingAndComingBack() = with(test) {
        pick(Picked(readable = true))
        tv.state = DeviceState.Offline
        advanceTimeBy(3_100)
        tv.state = DeviceState.Online
        advanceTimeBy(3_100)
        assertEquals(DeviceState.Online, vm.state.value.selected?.state)
        assertEquals(SideloadUi.Step.Ready, vm.state.value.device.sideload?.step)
    }
}

private val KODI = TvFile("kodi-21.1-Omega-arm64-v8a.apk", 4096, 0L)
