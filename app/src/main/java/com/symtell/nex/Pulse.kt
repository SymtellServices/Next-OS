package com.symtell.nex

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class PulseItem(
    val category: String,
    val title: String,
    val link: String = "",
    val detail: String = "",
    val time: Long = System.currentTimeMillis(),
    val source: String = "",
)

internal object NoticeStream {
    val entries = mutableStateListOf<PulseItem>()
    val active = mutableStateMapOf<String, StatusBarNotification>()
    var priority by mutableStateOf(false)
    var pulseEvent by mutableLongStateOf(0L)
    var service: PulseNotifications? = null
}

class PulseNotifications : NotificationListenerService() {
    override fun onListenerConnected() {
        NoticeStream.service = this
        NoticeStream.active.clear()
        NoticeStream.entries.clear()
        activeNotifications?.forEach { storeNotice(it, false) }
    }

    override fun onListenerDisconnected() {
        NoticeStream.service = null
        NoticeStream.active.clear()
        NoticeStream.entries.clear()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        NoticeStream.active.remove(sbn.key)
        NoticeStream.entries.removeAll { it.link == sbn.key }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        storeNotice(sbn, true)
    }

    private fun storeNotice(sbn: StatusBarNotification, animate: Boolean) {
        if (sbn.isOngoing || sbn.packageName == packageName) return
        val e = sbn.notification.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body =
            (e.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: e.getCharSequence(Notification.EXTRA_TEXT))
                ?.toString()
                .orEmpty()
        val label =
            runCatching {
                    packageManager
                        .getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0))
                        .toString()
                }
                .getOrDefault(sbn.packageName)
        val previous = NoticeStream.entries.firstOrNull { it.link == sbn.key }
        if (
            animate &&
                !title.contains("screenshot", true) &&
                (previous == null || previous.title != "$label: $title" || previous.detail != body)
        ) {
            val ranking = Ranking()
            NoticeStream.priority =
                currentRanking.getRanking(sbn.key, ranking) &&
                    ranking.importance >= android.app.NotificationManager.IMPORTANCE_HIGH
            NoticeStream.pulseEvent++
        }
        NoticeStream.active[sbn.key] = sbn
        NoticeStream.entries.removeAll { it.link == sbn.key }
        NoticeStream.entries.add(
            0,
            PulseItem("Notification", "$label: $title", sbn.key, body, sbn.postTime, label),
        )
    }
}

private fun fetch(address: String): String {
    require(address.startsWith("https://"))
    val c = URL(address).openConnection() as HttpURLConnection
    c.connectTimeout = 7000
    c.readTimeout = 7000
    c.setRequestProperty("User-Agent", "NEX-OS (https://github.com/SymtellServices/Next-OS)")
    c.setRequestProperty("Accept", "application/json, application/geo+json")
    try {
        require(c.responseCode in 200..299) { "HTTP ${c.responseCode}" }
        return c.inputStream.bufferedReader().use { r ->
            val b = CharArray(8192)
            val out = StringBuilder()
            while (out.length < 1500000) {
                val n = r.read(b)
                if (n < 0) break
                out.append(b, 0, n)
            }
            out.toString()
        }
    } finally {
        c.disconnect()
    }
}

internal data class WeatherPlace(
    val label: String,
    val lat: String,
    val lon: String,
    val country: String = "",
)

internal suspend fun findWeatherPlaces(query: String): List<WeatherPlace> =
    withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val a =
            JSONObject(
                    fetch(
                        "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=en&format=json"
                    )
                )
                .optJSONArray("results") ?: JSONArray()
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            WeatherPlace(
                listOf(o.optString("name"), o.optString("admin1"), o.optString("country"))
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", "),
                o.getDouble("latitude").toString(),
                o.getDouble("longitude").toString(),
                o.optString("country_code"),
            )
        }
    }

internal class PulseState(ctx: Context, private val download: (String) -> String = ::fetch) {
    private val prefs = ctx.getSharedPreferences("pulse", 0)
    var entries by
        mutableStateOf(
            runCatching {
                    val a = JSONArray(prefs.getString("cache", "[]"))
                    (0 until a.length()).map {
                        val o = a.getJSONObject(it)
                        PulseItem(
                            o.getString("category"),
                            o.getString("title"),
                            o.optString("link"),
                            o.optString("detail"),
                            o.optLong("time"),
                        )
                    }
                }
                .getOrDefault(emptyList())
        )
        private set

    var latitude by mutableStateOf(prefs.getString("lat", "")!!)
        private set

    var longitude by mutableStateOf(prefs.getString("lon", "")!!)
        private set

    var intervalMinutes by mutableIntStateOf(prefs.getInt("interval_minutes", 0))
        private set

    var celsius by mutableStateOf(prefs.getBoolean("celsius", false))
        private set

    fun setInterval(value: Int) {
        intervalMinutes = value
        prefs.edit().putInt("interval_minutes", value).apply()
    }

    fun setUnits(value: Boolean) {
        if (value != celsius) {
            celsius = value
            forecast = forecast?.withUnits(value)
            forecast?.let { weather = it.summary }
            prefs.edit().putBoolean("celsius", value).putString("weather", weather).apply()
            request()
        }
    }

    var errors by mutableStateOf(emptyList<String>())
        private set

    var status by mutableStateOf("Cached information / awaiting refresh")
        private set

    var refresh by mutableIntStateOf(0)
        private set

    var lastSuccess by mutableLongStateOf(prefs.getLong("weather_updated", 0L))
        private set

    var weather by mutableStateOf(prefs.getString("weather", "Weather unavailable")!!)
        private set

    fun request() {
        refresh++
    }

    var placeName by mutableStateOf(prefs.getString("place_name", "").orEmpty())
        private set

    var forecast by
        mutableStateOf(
            prefs.getString("forecast_v1", null)?.let {
                runCatching { parseForecast(it).withUnits(celsius) }.getOrNull()
            }
        )
        private set

    var alertTime by mutableLongStateOf(prefs.getLong("alerts_updated", 0))
        private set

    var alertStatus by
        mutableStateOf(if (entries.isEmpty()) "US alerts not checked" else "Saved US alerts")
        private set

    var busy by mutableStateOf(false)
        private set

    private var handled = 0
    private var retryAfter = 0L
    private var failures = 0

    fun nameCoordinates(lat: String, lon: String, name: String) {
        if (latitude == lat && longitude == lon && name.isNotBlank()) {
            placeName = name
            prefs.edit().putString("place_name", name).apply()
        }
    }

    fun setLocation(
        lat: String,
        lon: String,
        label: String = "Manual coordinates",
        country: String = "",
    ) {
        if (!validCoordinates(lat, lon)) {
            status =
                "Invalid coordinates. Latitude must be between −90 and 90, longitude between −180 and 180."
            return
        }
        latitude = lat
        longitude = lon
        placeName = label
        lastSuccess = 0L
        weather = "Weather unavailable"
        forecast = null
        entries = emptyList()
        errors = emptyList()
        alertTime = 0L
        retryAfter = 0L
        failures = 0
        alertStatus = "US alerts not checked"
        prefs
            .edit()
            .putString("lat", lat)
            .putString("lon", lon)
            .putString("place_name", label)
            .putString("country", country)
            .remove("weather_updated")
            .remove("weather")
            .remove("forecast_v1")
            .remove("alerts_updated")
            .remove("cache")
            .apply()
        request()
    }

    // A single visible lifecycle effect owns refreshes. Explicit actions also work in manual mode.
    suspend fun refreshVisible(eco: String, offline: Boolean) {
        if (!validCoordinates(latitude, longitude)) {
            status = "Choose a weather location"
            return
        }
        if (offline) {
            status = "Offline · showing saved data when available"
            return
        }
        val interval = refreshMinutes(eco, intervalMinutes)?.times(60000L)
        while (true) {
            val now = System.currentTimeMillis()
            val age = now - lastSuccess
            if (
                handled != refresh ||
                    interval != null &&
                        (forecast == null || age !in 0 until interval) &&
                        now >= retryAfter
            ) {
                val generation = refresh
                busy = true
                try {
                    update(generation)
                    if (refresh == generation) handled = generation
                } finally {
                    busy = false
                }
            } else if (errors.isEmpty())
                status = if (lastSuccess == 0L) "Manual refresh" else "Saved forecast"
            if (interval == null) return
            val due =
                (if (retryAfter > 0) retryAfter else lastSuccess + interval) -
                    System.currentTimeMillis()
            delay(due.coerceIn(1000L, maxOf(interval, 32 * 60000L)))
        }
    }

    private suspend fun update(generation: Int) {
        val lat = latitude.toDouble()
        val lon = longitude.toDouble()
        val units = if (celsius) "celsius" else "fahrenheit"
        status = "Refreshing forecast…"
        val issues = mutableListOf<String>()
        try {
            val (json, data) =
                withContext(Dispatchers.IO) {
                    val raw =
                        download(
                            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                                "&current=temperature_2m,weather_code,is_day,apparent_temperature,wind_speed_10m,relative_humidity_2m,precipitation" +
                                "&temperature_unit=$units&wind_speed_unit=kmh&precipitation_unit=mm" +
                                "&hourly=temperature_2m,precipitation_probability" +
                                "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max" +
                                "&forecast_days=7&timeformat=unixtime&timezone=auto"
                        )
                    raw to parseForecast(raw)
                }
            if (generation != refresh) return
            forecast = data.withUnits(celsius)
            weather = requireNotNull(forecast).summary
            lastSuccess = System.currentTimeMillis()
            prefs
                .edit()
                .putString("forecast_v1", json)
                .putString("weather", weather)
                .putLong("weather_updated", lastSuccess)
                .apply()
            failures = 0
            retryAfter = 0
            handled = generation
            status = "Forecast updated"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation != refresh) return
            issues.add("Forecast unavailable · saved readings retained")
            failures = (failures + 1).coerceAtMost(5)
            retryAfter = System.currentTimeMillis() + 60000L * (1 shl failures)
            status = "Forecast refresh failed"
        }
        val country = prefs.getString("country", "").orEmpty()
        if (country.isNotBlank() && country !in setOf("US", "PR", "GU", "VI", "AS", "MP")) {
            alertStatus = "NWS alerts unavailable outside the US and its territories"
        } else
            try {
                val alerts =
                    withContext(Dispatchers.IO) {
                        val a =
                            JSONObject(
                                    download(
                                        "https://api.weather.gov/alerts/active?point=$lat,$lon"
                                    )
                                )
                                .getJSONArray("features")
                        (0 until minOf(a.length(), 20)).map { i ->
                            val p = a.getJSONObject(i).getJSONObject("properties")
                            PulseItem(
                                "Weather alert",
                                p.optString("headline", p.optString("event")),
                                detail = p.optString("description"),
                            )
                        }
                    }
                if (generation != refresh) return
                entries = alerts
                alertTime = System.currentTimeMillis()
                alertStatus =
                    if (alerts.isEmpty()) "No alerts returned by US NWS" else "US NWS alerts"
                prefs
                    .edit()
                    .putLong("alerts_updated", alertTime)
                    .putString(
                        "cache",
                        JSONArray(
                                alerts.map {
                                    JSONObject()
                                        .put("category", it.category)
                                        .put("title", it.title)
                                        .put("detail", it.detail)
                                        .put("time", it.time)
                                }
                            )
                            .toString(),
                    )
                    .apply()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != refresh) return
                alertStatus = "US NWS unavailable · any alerts below are cached"
                issues.add("Could not check US alerts")
            }
        errors = issues
    }
}

@Composable
internal fun WeatherSettings(state: PulseState, ctx: Context) {
    var lat by remember(state.latitude) { mutableStateOf(state.latitude) }
    var lon by remember(state.longitude) { mutableStateOf(state.longitude) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexCard { WeatherLocationPicker(state, ctx) }
        NexCard {
            Section("Manual coordinates")
            OutlinedTextField(lat, { lat = it }, label = { Text("Latitude") }, singleLine = true)
            OutlinedTextField(lon, { lon = it }, label = { Text("Longitude") }, singleLine = true)
            Button(onClick = { state.setLocation(lat.trim(), lon.trim()) }) {
                Text("Save location")
            }
            Text(state.status, color = if (state.status.startsWith("Invalid")) Amber else Mist)
        }
        Section("Temperature units")
        listOf("Fahrenheit", "Celsius").forEachIndexed { index, name ->
            Choice(name, state.celsius == (index == 1), Modifier.fillMaxWidth()) {
                state.setUnits(index == 1)
            }
        }
        Section("Refresh interval")
        Caption("Ultra Saver always uses manual refresh.")
        listOf(0, 5, 10, 15, 30, 60, -1).forEach { n ->
            Choice(
                when (n) {
                    0 -> "Managed by ECO"
                    -1 -> "Manual only"
                    else -> "$n minutes"
                },
                state.intervalMinutes == n,
                Modifier.fillMaxWidth(),
            ) {
                state.setInterval(n)
            }
        }
    }
}

@Composable
private fun WeatherLocationPicker(state: PulseState, ctx: Context) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<WeatherPlace>()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun locate() {
        val manager = ctx.getSystemService(android.location.LocationManager::class.java)
        val location =
            runCatching {
                    manager
                        .getProviders(true)
                        .mapNotNull { provider ->
                            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                        }
                        .maxByOrNull { it.time }
                }
                .getOrNull()
        if (location != null && System.currentTimeMillis() - location.time < 3600000L) {
            state.setLocation(
                location.latitude.toString(),
                location.longitude.toString(),
                "Approximate device location",
            )
            message = "Saved recent device location"
        } else message = "No recent device location. Search for a city instead."
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) locate()
            else message = "Location permission declined. City search is available."
        }
    Text("Weather location", color = Cyan)
    Text(state.placeName.ifBlank { "No named location" })
    if (
        validCoordinates(state.latitude, state.longitude) && android.location.Geocoder.isPresent()
    ) {
        Caption(
            "Looking up a place name may send the saved coordinates to Android’s location provider."
        )
        TextButton(
            enabled = !busy,
            onClick = {
                val lat = state.latitude
                val lon = state.longitude
                scope.launch {
                    busy = true
                    try {
                        val name =
                            withContext(Dispatchers.IO) {
                                @Suppress("DEPRECATION")
                                runCatching {
                                        android.location
                                            .Geocoder(ctx)
                                            .getFromLocation(lat.toDouble(), lon.toDouble(), 1)
                                            ?.firstOrNull()
                                            ?.let {
                                                listOfNotNull(
                                                        it.locality ?: it.subAdminArea,
                                                        it.adminArea,
                                                        it.countryName,
                                                    )
                                                    .distinct()
                                                    .joinToString(", ")
                                            }
                                    }
                                    .getOrNull()
                            }
                        if (!name.isNullOrBlank()) state.nameCoordinates(lat, lon, name)
                        message = if (name.isNullOrBlank()) "No place name available" else ""
                    } finally {
                        busy = false
                    }
                }
            },
        ) {
            Text("Look up saved coordinates")
        }
    }
    Text(
        "Search sends the entered place to Open-Meteo. Saved coordinates go to Open-Meteo and, for US or unverified locations, the US National Weather Service.",
        fontSize = 12.sp,
    )
    OutlinedTextField(
        query,
        { query = it },
        label = { Text("City or postal code") },
        singleLine = true,
    )
    Button(
        enabled = !busy && query.trim().length >= 2,
        onClick = {
            scope.launch {
                busy = true
                results = emptyList()
                message = "Searching…"
                try {
                    results = findWeatherPlaces(query.trim())
                    message =
                        if (results.isEmpty()) "No matches. Try a city name."
                        else "Select a location"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = "Search unavailable. Try again."
                } finally {
                    busy = false
                }
            }
        },
    ) {
        Text("Search locations")
    }
    results.forEach { place ->
        TextButton(
            onClick = {
                state.setLocation(place.lat, place.lon, place.label, place.country)
                results = emptyList()
                message = "Location saved"
            }
        ) {
            Text(place.label)
        }
    }
    TextButton(
        onClick = {
            if (
                ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
            )
                locate()
            else permission.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    ) {
        Text("Use recent device location")
    }
    Text(message, fontSize = 12.sp)
}
