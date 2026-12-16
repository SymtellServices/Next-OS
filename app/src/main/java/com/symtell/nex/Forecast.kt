package com.symtell.nex

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import org.json.JSONObject

internal data class Hour(val time: Long, val degrees: Float?, val rain: Float?)

internal data class Day(
    val date: String,
    val low: Float?,
    val high: Float?,
    val code: Int?,
    val rain: Float?,
)

internal data class Forecast(
    val zone: ZoneId,
    val degrees: Float,
    val unit: String,
    val condition: Int?,
    val feels: Float?,
    val humidity: Float?,
    val wind: Float?,
    val precipitation: Float?,
    val hours: List<Hour>,
    val days: List<Day>,
    val daylight: Boolean?,
    val observed: Long? = null,
) {
    val summary
        get() =
            listOfNotNull(
                    "${degrees.roundToInt()}$unit",
                    days.firstOrNull()?.high?.let { "High ${it.roundToInt()}°" },
                    days.firstOrNull()?.low?.let { "Low ${it.roundToInt()}°" },
                )
                .joinToString(" / ")
}

internal fun condition(code: Int?) =
    when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45,
        48 -> "Fog"
        51,
        53,
        55 -> "Drizzle"
        56,
        57 -> "Freezing drizzle"
        61,
        63,
        65 -> "Rain"
        66,
        67 -> "Freezing rain"
        71,
        73,
        75,
        77 -> "Snow"
        80,
        81,
        82 -> "Rain showers"
        85,
        86 -> "Snow showers"
        95,
        96,
        99 -> "Thunderstorm"
        else -> "Conditions unavailable"
    }

private fun JSONObject.read(name: String, index: Int? = null): Float? {
    val v = if (index == null) opt(name) else optJSONArray(name)?.opt(index)
    return (v as? Number)?.toFloat()?.takeIf { it.isFinite() }
}

// Unix seconds keep repeated local hours distinct and avoid using the device's time zone.
internal fun parseForecast(raw: String): Forecast {
    val root = JSONObject(raw)
    val zone = ZoneId.of(root.getString("timezone"))
    val current = root.getJSONObject("current")
    val unit = root.getJSONObject("current_units").getString("temperature_2m")
    require(unit == "°F" || unit == "°C")
    fun checkUnit(section: String, key: String, expected: String) {
        val reported = root.optJSONObject(section)?.optString(key).orEmpty()
        require(reported.isEmpty() || reported == expected)
    }
    checkUnit("hourly_units", "temperature_2m", unit)
    checkUnit("daily_units", "temperature_2m_min", unit)
    checkUnit("daily_units", "temperature_2m_max", unit)
    checkUnit("current_units", "apparent_temperature", unit)
    checkUnit("current_units", "wind_speed_10m", "km/h")
    checkUnit("current_units", "precipitation", "mm")
    val hour = root.optJSONObject("hourly")
    val daily = root.optJSONObject("daily")
    fun JSONObject?.times() = this?.optJSONArray("time")
    fun JSONObject?.millis(index: Int) =
        (this.times()?.opt(index) as? Number)?.toLong()?.times(1000L)
    val hours =
        (0 until (hour.times()?.length() ?: 0)).mapNotNull { i ->
            hour.millis(i)?.let {
                Hour(
                    it,
                    hour?.read("temperature_2m", i),
                    hour?.read("precipitation_probability", i),
                )
            }
        }
    val days =
        (0 until (daily.times()?.length() ?: 0)).mapNotNull { i ->
            daily.millis(i)?.let {
                Day(
                    Instant.ofEpochMilli(it)
                        .atZone(zone)
                        .format(DateTimeFormatter.ofPattern("EEE d")),
                    daily?.read("temperature_2m_min", i),
                    daily?.read("temperature_2m_max", i),
                    daily?.read("weather_code", i)?.toInt(),
                    daily?.read("precipitation_probability_max", i),
                )
            }
        }
    return Forecast(
        zone,
        requireNotNull(current.read("temperature_2m")),
        unit,
        current.read("weather_code")?.toInt(),
        current.read("apparent_temperature"),
        current.read("relative_humidity_2m"),
        current.read("wind_speed_10m"),
        current.read("precipitation"),
        hours,
        days,
        current.read("is_day")?.let { it == 1f },
        (current.opt("time") as? Number)?.toLong()?.times(1000L),
    )
}

internal fun refreshMinutes(eco: String, preference: Int) =
    when {
        eco == "Ultra Saver" || preference < 0 -> null
        preference > 0 -> preference
        eco == "Performance" -> 5
        eco == "Efficiency" -> 30
        else -> 15
    }

internal fun validCoordinates(lat: String, lon: String) =
    lat.toDoubleOrNull()?.let { it in -90.0..90.0 } == true &&
        lon.toDoubleOrNull()?.let { it in -180.0..180.0 } == true

internal fun Forecast.withUnits(celsius: Boolean): Forecast {
    val wanted = if (celsius) "°C" else "°F"
    if (unit == wanted) return this
    fun convert(t: Float) = if (celsius) (t - 32) * 5 / 9 else t * 9 / 5 + 32
    return copy(
        degrees = convert(degrees),
        unit = wanted,
        feels = feels?.let(::convert),
        hours = hours.map { it.copy(degrees = it.degrees?.let(::convert)) },
        days = days.map { it.copy(low = it.low?.let(::convert), high = it.high?.let(::convert)) },
    )
}
