// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope

import app.tellyscope.data.DeviceLists
import app.tellyscope.data.ListEntry
import app.tellyscope.data.ListIndex
import app.tellyscope.data.ListMatch
import app.tellyscope.data.Reports
import app.tellyscope.data.listMakers
import app.tellyscope.data.parseIndex
import app.tellyscope.data.squash
import org.json.JSONObject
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
 * of the lists repo's `index.json` at c24bdb3cb0c94a82516f65b8b0321877db704a60, the TV's own values only.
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
     * (property unknown) in the first of those the header leaves empty.
     */
    private fun tv(e: ListEntry, maker: String = makers.getValue(e.id)): Map<String, String?> {
        val r = e.reports
        val codes = ArrayDeque(r.codes)
        val values = mapOf("model" to r.model, "device" to r.device, "product" to r.product)
            .mapValues { (_, v) -> v.firstOrNull() }
            .mapValues { (_, v) -> v ?: codes.removeFirstOrNull() }
        return mapOf("manufacturer" to maker) + values
    }

    private fun outcome(m: ListMatch, e: ListEntry): String = when (m) {
        is ListMatch.Model -> if (m.entry.id == e.id) EXACT else "${m.entry.id} as exact"
        is ListMatch.Suggest -> if (m.entries.any { it.id == e.id }) SUGGESTED else "suggestions without it: ${m.entries.map { it.id }}"
        ListMatch.None -> NONE
    }

    /** Each list's [tv], found in [index]; by list id. */
    private fun results(index: ListIndex = this.index) =
        index.devices.associate { it.id to outcome(DeviceLists(tmp.root).find(index, "sn:x", tv(it)), it) }

    /** No list lands on another list or on suggestions without it, the right ones end in none, and the counts hold. */
    private fun check(results: Map<String, String>, exact: Int, suggested: Int) {
        assertEquals(emptyMap<String, String>(), results.filterValues { it !in setOf(EXACT, SUGGESTED, NONE) })
        assertEquals((NO_VALUES + TOO_SHORT).keys, results.filterValues { it == NONE }.keys)
        // Pinned, so a change that turns exact into suggestions shows here; the message names the suggested ones.
        val among = "among suggestions: ${results.filterValues { it == SUGGESTED }.keys}"
        assertEquals(among, exact, results.count { it.value == EXACT })
        assertEquals(among, suggested, results.count { it.value == SUGGESTED })
    }

    @Test fun theIndexReadsWhole() {
        val ids = JSONObject(File("src/test/resources/fixtures/lists-index.json").readText()).getJSONArray("devices")
            .let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("id") } }
        assertEquals("not read: ${ids - index.devices.map { it.id }.toSet()}", ids.size, index.devices.size)
    }

    @Test fun everyListIsFoundByItsOwnValues() = check(results(), exact = 359, suggested = 173)

    /**
     * An index without `reports`, as published before them or in anyone's own copy of the lists, still finds what
     * the matcher before them did: a model that is whole words of exactly one list's name or id, of the TV's maker.
     */
    @Test fun anIndexWithoutReportsFindsWhatItDidBefore() {
        val bare = ListIndex(index.commit, index.devices.map { it.copy(reports = Reports()) })
        fun before(model: String, maker: String): ListEntry? {
            val m = squash(model).takeIf { it.length >= 3 } ?: return null
            return bare.devices.filter { wordsFit(m, it.name.split(' ')) || wordsFit(m, it.id.split('-')) }.singleOrNull()
                ?.takeIf { squash(makers.getValue(it.id)) == squash(maker) }
        }
        var found = 0
        for (e in index.devices) {
            val maker = makers.getValue(e.id)
            for (v in e.reports.model + e.reports.device + e.reports.product + e.reports.codes) {
                val want = before(v, maker) ?: continue
                found++
                assertEquals("${e.id}: $v", ListMatch.Model(want, byValues = true), DeviceLists(tmp.root).find(bare, "sn:x", mapOf("manufacturer" to maker, "model" to v)))
            }
        }
        assertEquals(153, found)
    }

    /** "MoGo 2" is a run of whole words in "XGIMI MoGo 2", as the matcher reads names. */
    private fun wordsFit(model: String, words: List<String>) = words.indices.any { i ->
        words.drop(i).runningFold("") { run, w -> run + squash(w) }.drop(1).any { it == model }
    }

    /**
     * TVs as Google Play's device list has them (`play-tvs.json`, whose `rule` says how they were picked): each
     * reports a Play row's brand, model and code name, and a manufacturer only where one is sourced. Counted per
     * list by its worst TV, by group. Lists whose code Play has only under other brands are named there, not run.
     */
    @Test fun everyListIsFoundByWhatPlaySaysItsTvReports() {
        val play = JSONObject(File("src/test/resources/fixtures/play-tvs.json").readText())
        val tvs = play.getJSONArray("tvs").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val byId = index.devices.associateBy { it.id }
        val wrong = mutableListOf<String>()
        val suggested = mutableSetOf<String>()
        val groups = mutableMapOf<String, MutableSet<String>>()
        for (t in tvs) {
            val e = byId.getValue(t.getString("list"))
            val props = mapOf(
                "brand" to t.getString("brand"),
                "manufacturer" to t.optString("manufacturer").takeUnless { t.isNull("manufacturer") },
                "model" to t.getString("model"),
                "device" to t.getString("device"),
            )
            when (val o = outcome(find(props), e)) {
                EXACT -> {}
                SUGGESTED -> suggested += e.id
                else -> wrong += "${e.id} from $props: $o"
            }
            groups.getOrPut(t.getString("group")) { mutableSetOf() } += e.id
        }
        assertEquals(emptyList<String>(), wrong)
        val counts = groups.mapValues { (_, ids) -> listOf(ids.size, ids.count { it !in suggested }, ids.count { it in suggested }) }
        // Lists, exact, among suggestions.
        assertEquals(
            "among suggestions: $suggested",
            mapOf("model" to listOf(151, 54, 97), "adds" to listOf(117, 82, 35), "several" to listOf(42, 21, 21), "differs" to listOf(7, 6, 1)),
            counts,
        )
        assertEquals(69, play.getJSONArray("other_brands").length())
    }

    /**
     * Fire TVs as Amazon's device list has them (`fire-tvs.json`, whose `rule` says how they were picked): each
     * reports a row's model code and its list's code name. Amazon gives no brand, so each runs twice: with the
     * list's maker as brand, and with brand and manufacturer "Amazon"; a TV reported to Tellyscope keeps the
     * manufacturer it reported. Counted per list by its worst TV. The lists whose code Amazon's pages lack run once,
     * on their header's values with maker "Amazon".
     */
    @Test fun everyFireTvListIsFoundByWhatAmazonSaysItsTvReports() {
        val fire = JSONObject(File("src/test/resources/fixtures/fire-tvs.json").readText())
        val tvs = fire.getJSONArray("tvs").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val byId = index.devices.associateBy { it.id }
        fun rank(o: String) = listOf(EXACT, SUGGESTED, NONE).indexOf(o).let { if (it < 0) 3 else it }
        fun worstPerList(brand: (ListEntry) -> Map<String, String>): Map<String, String> {
            val worst = mutableMapOf<String, String>()
            for (t in tvs) {
                val e = byId.getValue(t.getString("list"))
                val reported = t.optString("manufacturer").takeIf { it.isNotEmpty() }?.let { mapOf("manufacturer" to it) }.orEmpty()
                val props = reported + brand(e) + mapOf("model" to t.getString("model"), "device" to t.getString("device"))
                worst[e.id] = listOfNotNull(worst[e.id], outcome(find(props), e)).maxBy(::rank)
            }
            return worst
        }
        fun counts(r: Map<String, String>) = r.values.groupingBy { if (it in setOf(EXACT, SUGGESTED, NONE)) it else ANOTHER }.eachCount()

        val own = worstPerList { mapOf("brand" to makers.getValue(it.id)) }
        assertEquals(
            "among suggestions: ${own.filterValues { it == SUGGESTED }.keys}",
            mapOf(EXACT to 10, SUGGESTED to 5),
            counts(own),
        )
        val amazon = worstPerList { mapOf("brand" to "Amazon", "manufacturer" to "Amazon") }
        assertEquals(
            "among suggestions: ${amazon.filterValues { it == SUGGESTED }.keys}",
            mapOf(EXACT to 9, SUGGESTED to 6),
            counts(amazon),
        )
        val absent = fire.getJSONArray("not_in_amazon").let { a -> (0 until a.length()).map { byId.getValue(a.getJSONObject(it).getString("list")) } }
        assertEquals(
            mapOf(
                "hisense-fire-tv-55qd6qf" to SUGGESTED, "hisense-fire-tv-aftcibfbd1" to EXACT,
                "xiaomi-f2-fire-tv-aftma2857f" to SUGGESTED, "xiaomi-fire-tv-aftne4e43f" to EXACT,
            ),
            absent.associate { it.id to outcome(find(tv(it, "Amazon") + ("brand" to "Amazon")), it) },
        )
        // Issue #290's TV as its report has it, brand unknown.
        val reported = byId.getValue("insignia-ns55f301na25")
        assertEquals(EXACT, outcome(find(mapOf("manufacturer" to "Amazon", "model" to "AFTDCT31", "device" to "duckie")), reported))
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
        const val ANOTHER = "another list"

        /** Lists whose header names only the retail name: no model, code or product for a TV to report. */
        val NO_VALUES = listOf(
            "artel-43d1200b", "candy-android-tv-dvb", "coocaa-p9-projector", "formuler-z10-neo", "haier-matrixtv-be",
            "hy320", "lumio-arc-5", "metz-40mtc6120z", "pptv-p34a4p", "rocktek-gb1", "sankey-smart-tv-hi3751v350",
            "skyworth-7t861-a23", "skyworth-7t864-h5d", "tcl-ak30a5", "walton-gsmart-2ktv",
        ).associateWith { "no values in the header" }

        /** Lists whose only value is a two-character model, and a model under three agrees with nothing, as "P7" doesn't. */
        val TOO_SHORT = mapOf("haam-hm4k75s11tnd" to "model R4")

        /** Names that are a screen size, not a model: the lists repo's reader should drop them. */
        val NAME_TOO_SHORT = mapOf("tcl-55a300w: TCL 65" to "a screen size")
    }
}
