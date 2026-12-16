package com.symtell.nex

import android.Manifest
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImmersionTest {
    private val ctx
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun classifierRegression() {
        main()
    }

    @Test
    fun missingWeatherNeverBecomesZero() {
        val wire =
            """{"timezone":"UTC","current_units":{"temperature_2m":"°C"},
            "current":{"temperature_2m":-3.2,"weather_code":0,"precipitation":0},
            "hourly":{"time":[3600,7200],"temperature_2m":[-2,null],"precipitation_probability":[null,0]},
            "daily":{"time":[0],"temperature_2m_min":[-8],"temperature_2m_max":[2]}}"""
        val data = parseForecast(wire)
        assertEquals("-3°C / High 2° / Low -8°", data.summary)
        assertEquals(3600000L, data.hours.first().time)
        assertNull(data.hours.last().degrees)
        assertNull(data.hours.first().rain)
        assertEquals(0f, data.hours.last().rain)
        assertNull(data.wind)
        assertNull(data.humidity)
        assertTrue(runCatching { parseForecast(wire.replace("-3.2", "null")) }.isFailure)
    }

    @Test
    fun ecoPolicyAndCoordinates() {
        assertEquals(5, refreshMinutes("Performance", 0))
        assertEquals(15, refreshMinutes("Adaptive", 0))
        assertEquals(30, refreshMinutes("Efficiency", 0))
        assertEquals(10, refreshMinutes("Efficiency", 10))
        assertNull(refreshMinutes("Ultra Saver", 5))
        assertNull(refreshMinutes("Performance", -1))
        assertTrue(validCoordinates("-90", "180"))
        assertFalse(validCoordinates("NaN", "1"))
        assertFalse(validCoordinates("0", "181"))
    }

    @Test
    fun candidateGPreferencesAndOfflineCacheSurvive() {
        val prefs = ctx.getSharedPreferences("pulse", Context.MODE_PRIVATE)
        prefs
            .edit()
            .putString("weather", "Saved summary")
            .putLong("weather_updated", 123L)
            .putBoolean("celsius", true)
            .putInt("interval_minutes", -1)
            .putString("lat", "0")
            .putString("lon", "0")
            .apply()
        val state = PulseState(ctx)
        runBlocking { state.refreshVisible("Adaptive", true) }
        assertEquals("Saved summary", state.weather)
        assertEquals(123L, state.lastSuccess)
        assertNull(state.forecast)
        assertTrue(state.celsius)
        assertEquals(-1, state.intervalMinutes)
        state.setLocation("91", "1")
        assertEquals("Saved summary", state.weather)
        state.setLocation("1", "0")
        assertEquals(0L, state.lastSuccess)
        assertFalse(prefs.contains("weather"))
    }

    @Test
    fun oldHistorySurvivesAndUnknownMeasurementsStayUnknown() {
        ctx.getSharedPreferences("synapse", 0)
            .edit()
            .putString("profile", "Privacy")
            .putString("history", """[{"t":1,"b":90,"m":33,"r":0,"x":2,"c":29}]""")
            .apply()
        val s = SynapseState(ctx)
        assertEquals("Privacy", s.profile)
        assertEquals(29f, s.history.single().temp)
        val d =
            Device().apply {
                battery = 60
                memory = 50
            }
        s.sample(d)
        val reloaded = SynapseState(ctx)
        assertEquals(2, reloaded.history.size)
        assertNull(reloaded.history.last().rx)
        assertNull(reloaded.history.last().temp)
        assertEquals(0f, reloaded.history.first().rx)
    }

    @Test
    fun launcherRetainsExistingSettingsOnRecreation() {
        val prefs = ctx.getSharedPreferences("nex", 0)
        val index = ctx.getSharedPreferences("index", 0)
        val quick = ctx.getSharedPreferences("quicklink", 0)
        prefs
            .edit()
            .putBoolean("motion", false)
            .putString("eco", "Ultra Saver")
            .putBoolean("context", false)
            .apply()
        index
            .edit()
            .putString("layout", "List")
            .putString("categories", "[\"Example\"]")
            .putBoolean("hidden:org.example/.Demo", true)
            .putString("cat:org.example", "Example")
            .apply()
        quick.edit().putString("pins", "org.example/.Demo").apply()
        val before = listOf(prefs.all, index.all, quick.all)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        activity.recreate()
        activity.pause().stop().destroy()
        assertEquals(before, listOf(prefs.all, index.all, quick.all))
    }

    @Test
    fun autoRulesAndManualPrivacy() {
        val s = SynapseState(ctx)
        s.resolve(10, true, "Offline")
        assertEquals("Low power", s.profile)
        s.rule("low", false)
        s.resolve(10, true, "Offline")
        assertEquals("Charging", s.profile)
        s.select("Privacy")
        s.resolve(10, true, "Offline")
        assertEquals("Privacy", s.profile)
        assertEquals("Privacy", SynapseState(ctx).profile)
    }

    @Test
    fun optionalAccessDenied() {
        shadowOf(ctx)
            .denyPermissions(
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        assertFalse(hasCalendar(ctx))
        assertFalse(notificationsAllowed(ctx))
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertFalse(activity.get().isFinishing)
        activity.pause().stop().destroy()
    }

    @Test
    fun manualRefreshRetainsForecastAcrossAlertAndProviderFailures() {
        val wire =
            """{"timezone":"UTC","current_units":{"temperature_2m":"°F"},"current":{"temperature_2m":32,"is_day":0}}"""
        var calls = 0
        var unavailable = false
        val state =
            PulseState(ctx) { url ->
                calls++
                if (unavailable || url.startsWith("https://api.weather.gov/"))
                    throw java.io.IOException()
                wire
            }
        state.setInterval(-1)
        state.setLocation("0", "0")
        runBlocking { state.refreshVisible("Ultra Saver", false) }
        assertEquals(2, calls)
        assertEquals("32°F", state.weather)
        assertEquals(false, state.forecast?.daylight)
        assertTrue(state.errors.single().contains("alerts"))
        val updated = state.lastSuccess
        runBlocking { state.refreshVisible("Ultra Saver", false) }
        assertEquals(2, calls)
        unavailable = true
        state.request()
        runBlocking { state.refreshVisible("Ultra Saver", false) }
        assertEquals(updated, state.lastSuccess)
        assertEquals("32°F", PulseState(ctx).forecast?.summary)
        assertEquals(2, state.errors.size)
    }
}
