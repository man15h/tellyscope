// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope

import app.tellyscope.data.DeviceLists
import app.tellyscope.data.ListEntry
import app.tellyscope.data.ListMatch
import app.tellyscope.data.listMakers
import app.tellyscope.data.parseIndex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Every list is found by a TV that reports what the list's header says, not only the MoGo. The index is a copy
 * of the lists repo's `index.json` at e754a3ee2e2744c8a757d084d7cdb6e811b74009, its first with `reports`.
 * This proves the matcher finds a list from the header's values; whether a real TV reports them, only real TVs show.
 * org.json is Android's, so this runs under Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EveryListIsFoundTest {
    @get:Rule val tmp = TemporaryFolder()

    private val index = parseIndex(File("src/test/resources/fixtures/lists-index.json").readText())!!
    private val makers = listMakers(index.devices)

    private fun find(props: Map<String, String?>, name: String? = null) = DeviceLists(tmp.root).find(index, "sn:x", props, name)

    /**
     * A TV that reports [e]'s maker and its values together: the first model, device and product, a code
     * (property unknown) in the first of those the header leaves empty, and its chipset, RAM and TCL client type.
     */
    private fun tv(e: ListEntry, maker: String = makers.getValue(e.id)): Map<String, String?> {
        val r = e.reports
        val codes = ArrayDeque(r.codes)
        val values = mapOf("model" to r.model, "device" to r.device, "product" to r.product)
            .mapValues { (_, v) -> v.firstOrNull() }
            .mapValues { (_, v) -> v ?: codes.removeFirstOrNull() }
        return mapOf("manufacturer" to maker) + values + mapOf(
            "platform" to r.chipset.firstOrNull(),
            "ram_mb" to r.ramMb.firstOrNull()?.toString(),
            "client_type" to r.clientType.firstOrNull(),
        )
    }

    private fun outcome(m: ListMatch, e: ListEntry): String = when (m) {
        is ListMatch.Model -> if (m.entry.id == e.id) EXACT else "${m.entry.id} as exact"
        is ListMatch.Suggest -> if (m.entries.any { it.id == e.id }) SUGGESTED else "suggestions without it: ${m.entries.map { it.id }}"
        ListMatch.None -> NONE
    }

    @Test fun everyListIsFoundByItsOwnValues() {
        val results = index.devices.associate { it.id to outcome(find(tv(it)), it) }
        assertEquals(emptyMap<String, String>(), results.filterValues { it !in setOf(EXACT, SUGGESTED, NONE) })
        assertEquals((NO_VALUES + TOO_SHORT).keys, results.filterValues { it == NONE }.keys)
        // Pinned, so a change that turns exact into suggestions shows here.
        assertEquals(436, results.count { it.value == EXACT })
        assertEquals(93, results.count { it.value == SUGGESTED })
    }

    @Test fun everyNameAloneFindsItsList() {
        val results = index.devices.flatMap { e ->
            e.reports.names.map { n -> "${e.id}: $n" to outcome(find(mapOf("manufacturer" to makers.getValue(e.id)), n), e) }
        }.toMap()
        assertEquals(emptyMap<String, String>(), results.filterValues { it !in setOf(EXACT, SUGGESTED, NONE) })
        assertEquals(NAME_TOO_SHORT.keys, results.filterValues { it == NONE }.keys)
        assertEquals(114, results.count { it.value == EXACT })
        assertEquals(1, results.count { it.value == SUGGESTED })
    }

    @Test fun theLongCompanyNameATvSendsFindsTheSameLists() {
        val xgimi = index.devices.filter { makers.getValue(it.id) == "XGIMI" }
        assertEquals(9, xgimi.size)
        for (e in xgimi) {
            assertEquals(e.id, EXACT, outcome(find(tv(e, "Chengdu XGIMI Technology Co., Ltd.")), e))
        }
    }

    private companion object {
        const val EXACT = "exact"
        const val SUGGESTED = "among suggestions"
        const val NONE = "none"

        /** Lists whose header names only the retail name: no model, code or product for a TV to report. */
        val NO_VALUES = listOf(
            "artel-43d1200b", "candy-android-tv-dvb", "coocaa-p9-projector", "formuler-z10-neo", "haier-matrixtv-be",
            "hy320", "lumio-arc-5", "metz-40mtc6120z", "pptv-p34a4p", "rocktek-gb1", "sankey-smart-tv-hi3751v350",
            "skyworth-7t861-a23", "skyworth-7t864-h5d", "tcl-ak30a5", "walton-gsmart-2ktv",
        ).associateWith { "no values in the header" }

        /** Lists whose only value is two characters, and a value under three agrees with nothing, as "P7" doesn't. */
        val TOO_SHORT = mapOf(
            "acer-ar55ar2851udpro" to "device R4",
            "challenger-r3" to "device R3",
            "haam-hm4k75s11tnd" to "model R4",
            "nokia-r4" to "device and product R4",
        )

        /** Names that are a screen size, not a model: the lists repo's reader should drop them. */
        val NAME_TOO_SHORT = mapOf("tcl-55a300w: TCL 65" to "a screen size")
    }
}
