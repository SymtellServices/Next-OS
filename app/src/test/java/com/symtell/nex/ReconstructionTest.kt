package com.symtell.nex

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.*
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReconstructionTest {
    private val ctx
        get() = RuntimeEnvironment.getApplication()

    private val a = LibraryApp("test.a/test.a.Main", "Atlas", 1)
    private val b = LibraryApp("test.b/test.b.Main", "Atlas Notes", 3)
    private val c = LibraryApp("test.c/test.c.Main", "Mý Atlas", 2)
    private val all = listOf(c, b, a)
    private val day = 86400000L
    private val now = day * 100

    @Test
    fun searchRankingAndAliases() {
        val apps =
            all +
                LibraryApp("test.atlas/test.atlas.Main", "Packages") +
                LibraryApp("test.semantic/test.semantic.Main", "Other")
        assertEquals(
            listOf("Atlas", "Atlas Notes", "Mý Atlas", "Packages", "Other"),
            searchApps(apps, "  AtLÁS ", emptyMap(), mapOf(apps.last().id to "atlas")).map {
                it.label
            },
        )
        assertEquals(listOf(c), searchApps(all, "my atlas", emptyMap(), emptyMap()))
        assertEquals(listOf(b), searchApps(all, "journal", mapOf(b.id to "journal"), emptyMap()))
        assertEquals(
            1,
            searchApps(
                    listOf(a.copy(aliases = listOf("Navigate"))),
                    "navigate",
                    emptyMap(),
                    emptyMap(),
                )
                .size,
        )
        assertTrue(searchApps(all, "nothing", emptyMap(), emptyMap()).isEmpty())
    }

    @Test
    fun stableAlphaAndExplicitSorts() {
        val usage = mapOf(a.id to LaunchStats(2, now), c.id to LaunchStats(10, now - day))
        fun sorted(order: LibraryOrder) =
            libraryView(all, emptySet(), false, emptyList(), usage, order, now).all
        assertEquals(listOf(a, b, c), sorted(LibraryOrder.Alphabetical))
        assertEquals(listOf(b, c, a), sorted(LibraryOrder.Installed))
        assertEquals(listOf(c, a, b), sorted(LibraryOrder.Frequent))
        assertEquals(listOf(a, c, b), sorted(LibraryOrder.Recent))
        val ties = List(600) { a.copy(id = "test.$it/.Main") }
        assertEquals(
            ties.sortedBy { it.id },
            libraryView(
                    ties.shuffled() + ties,
                    emptySet(),
                    false,
                    emptyList(),
                    usage,
                    LibraryOrder.Alphabetical,
                    now,
                )
                .all,
        )
    }

    @Test
    fun localObservationAndDecay() {
        val store = LibraryStore(ctx)
        store.record(a.id, now)
        assertTrue(store.history().isEmpty())
        store.index.edit().putBoolean("adaptive", true).apply()
        repeat(100) { store.record(a.id, now - 70 * day) }
        store.record(b.id, now)
        store.record(c.id, now)
        val snapshot = store.history()
        assertEquals(100, snapshot.getValue(a.id).count)
        val view =
            libraryView(
                all,
                emptySet(),
                false,
                emptyList(),
                snapshot,
                LibraryOrder.Alphabetical,
                now,
            )
        assertEquals(listOf(b, c, a), view.suggested)
        store.record(a.id, now)
        assertEquals(100, snapshot.getValue(a.id).count)
        store.clear()
        assertTrue(LibraryStore(ctx).history().isEmpty())
    }

    @Test
    fun persistenceHiddenInstallRemovalAndManualOverrides() {
        val store = LibraryStore(ctx)
        store.index
            .edit()
            .putString("categories", "[\"Photography\"]")
            .putString("cat:test.a", "Photography")
            .putBoolean("hidden:" + b.id, true)
            .putBoolean("adaptive", true)
            .apply()
        store.home.edit().putString("pins", b.id).apply()
        store.pins = listOf(a.id, b.id, c.id)
        store.record(b.id, now)
        assertTrue(store.history().isEmpty())
        store.move(c.id, -1, setOf(a.id, c.id))
        val restored = LibraryStore(ctx)
        assertEquals(listOf(c.id, b.id, a.id), restored.pins)
        assertEquals(b.id, restored.home.getString("pins", null))
        fun view(apps: List<LibraryApp>, discover: Boolean = false) =
            libraryView(
                apps,
                restored.hidden(),
                discover,
                restored.pins,
                all.associate { it.id to LaunchStats(1, now) },
                LibraryOrder.Alphabetical,
                now,
            )
        assertEquals(listOf(a), view(all - c).quick)
        assertEquals(listOf(c, a), view(all).quick)
        assertTrue(view(all, true).suggested.isEmpty())
        assertTrue(searchApps(view(all).all, "notes", emptyMap(), emptyMap()).isEmpty())
        assertEquals(listOf(b), searchApps(view(all, true).all, "notes", emptyMap(), emptyMap()))
        restored.clear()
        assertEquals("Photography", restored.index.getString("cat:test.a", null))
        assertEquals("[\"Photography\"]", restored.index.getString("categories", null))
    }

    @Test
    fun rippleUsesViewportPixelsAndHonorsPower() {
        val field = HomeField()
        val point = Offset(7.25f, 627.5f)
        field.touch(point, 320, 640, 3900L)
        field.touch(Offset(-2f, 19f), 320, 640, 4000L)
        assertEquals(point, field.contact)
        assertEquals(3900L, field.touched)
        assertEquals(0, environmentFps(false, "Performance", true))
        assertEquals(0, environmentFps(true, "Ultra Saver", true))
        assertEquals(0, environmentFps(true, "Efficiency", false))
        assertEquals(30, environmentFps(true, "Efficiency", true))
        assertEquals(15, environmentFps(true, "Adaptive", false))
        for (i in 0..7) assertEquals(
            i == 7,
            motionAllowed(
                i != 0,
                i != 1,
                i != 2,
                i != 3,
                i == 4,
                if (i == 5) 20 else 85,
                if (i == 6) "Privacy" else "Standard",
                "Adaptive",
            ),
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun originalAdaptiveLayersStayInColor() {
        val icon = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.MAGENTA))
        icon.setBounds(1, 2, 3, 4)
        assertEquals(Color.MAGENTA, nativeBitmap(icon, 96).getPixel(48, 48))
        assertEquals(1, icon.bounds.left)
    }

    @Test
    fun missingTrafficIsDistinctFromAValidZero() {
        assertNull(trafficRate(-1, 0, 2000))
        assertNull(trafficRate(20, 0, 2000))
        assertEquals(0f, trafficRate(0, 0, 2000))
        assertEquals(1f, trafficRate(0, 2048, 2000))
        assertEquals(SampleState.Loading, Device().downloadState)
        assertEquals(SampleState.Valid, sampleState(true, SampleState.Loading))
        assertEquals(SampleState.Stale, sampleState(false, SampleState.Valid))
        assertEquals(SampleState.Unavailable, sampleState(false, SampleState.Loading))
        assertEquals(SampleState.Unsupported, sampleState(false, SampleState.Loading, false))
    }

    @Test
    fun forecastUnitsTimestampsAndNamingRace() {
        val raw =
            """{"timezone":"UTC","current_units":{"temperature_2m":"°F"},"current":{"time":1750000000,"temperature_2m":32,"apparent_temperature":50},"hourly":{"time":[1750000000],"temperature_2m":[68]},"daily":{"time":[1750000000],"temperature_2m_max":[86]}}"""
        val celsius = parseForecast(raw).withUnits(true)
        assertEquals(0f, celsius.degrees)
        assertEquals(10f, celsius.feels)
        assertEquals(20f, celsius.hours.single().degrees)
        assertEquals(30f, celsius.days.single().high)
        assertEquals(1750000000000L, celsius.observed)
        assertEquals(32f, celsius.withUnits(false).degrees)
        val state = PulseState(ctx)
        state.setLocation("0", "0")
        state.nameCoordinates("1", "0", "Unrelated")
        assertEquals("Manual coordinates", state.placeName)
        state.nameCoordinates("0", "0", "Named point")
        assertEquals("Named point", PulseState(ctx).placeName)
    }

    @Test
    fun packageManagerRemovalAndReinstall() = runBlocking {
        val pm = shadowOf(ctx.packageManager)
        val component = ComponentName("fixture.one", "fixture.one.Main")
        fun install() {
            val info = pm.addActivityIfNotPresent(component)
            info.exported = true
            pm.addIntentFilterForActivity(
                component,
                IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
            )
        }
        suspend fun installed() = loadLibrary(ctx).count { it.id == component.flattenToString() }
        install()
        assertEquals(1, installed())
        pm.removeActivity(component)
        assertEquals(0, installed())
        install()
        assertEquals(1, installed())
    }
}
