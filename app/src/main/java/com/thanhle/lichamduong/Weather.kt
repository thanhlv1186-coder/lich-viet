package com.thanhle.lichamduong

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class DayForecast(val date: String, val code: Int, val max: Double, val min: Double, val rain: Int)

data class Weather(
    val temp: Double,
    val feels: Double,
    val humidity: Int,
    val wind: Double,
    val code: Int,
    val isDay: Boolean,
    val daily: List<DayForecast>,
    val updated: Long,
    val place: String
) {
    val tempText get() = "${temp.roundToInt()}°"
    val desc get() = WeatherRepo.describe(code)
    val icon get() = WeatherRepo.icon(code, isDay)
    val iconRes get() = WeatherRepo.iconRes(code, isDay)
}

data class Place(val lat: Double, val lon: Double, val name: String)

/** Thời tiết từ Open-Meteo (miễn phí, không cần API key) */
object WeatherRepo {
    private const val PREF = "weather"
    private const val STALE_MS = 30 * 60 * 1000L
    val DEFAULT = Place(22.3964, 103.4582, "Lai Châu")

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun isAuto(c: Context) = prefs(c).getString("mode", "auto") == "auto"

    fun setAuto(c: Context) = prefs(c).edit().putString("mode", "auto").putLong("updated", 0).apply()

    fun setManual(c: Context, p: Place) = prefs(c).edit()
        .putString("mode", "manual")
        .putString("m_lat", p.lat.toString()).putString("m_lon", p.lon.toString())
        .putString("m_name", p.name).putLong("updated", 0).apply()

    fun saveFix(c: Context, lat: Double, lon: Double) = prefs(c).edit()
        .putString("f_lat", lat.toString()).putString("f_lon", lon.toString()).apply()

    fun isStale(c: Context) = System.currentTimeMillis() - prefs(c).getLong("updated", 0) > STALE_MS

    fun hasLocationPermission(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun cached(c: Context): Weather? {
        val p = prefs(c)
        val json = p.getString("json", null) ?: return null
        return try {
            parse(json, p.getLong("updated", 0), p.getString("place", "") ?: "")
        } catch (e: Exception) {
            null
        }
    }

    /** Gọi trên luồng nền */
    fun refresh(c: Context): Weather? {
        val place = resolvePlace(c)
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&timezone=auto&forecast_days=7"
        val json = httpGet(url)
        val now = System.currentTimeMillis()
        val w = parse(json, now, place.name)
        prefs(c).edit().putString("json", json).putLong("updated", now).putString("place", place.name).apply()
        return w
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(c: Context): Location? {
        if (!hasLocationPermission(c)) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        var best: Location? = null
        for (p in lm.getProviders(true)) {
            try {
                val l = lm.getLastKnownLocation(p) ?: continue
                if (best == null || l.time > best.time) best = l
            } catch (e: Exception) {
            }
        }
        return best
    }

    private fun resolvePlace(c: Context): Place {
        val p = prefs(c)
        if (!isAuto(c)) {
            val lat = p.getString("m_lat", null)?.toDoubleOrNull()
            val lon = p.getString("m_lon", null)?.toDoubleOrNull()
            if (lat != null && lon != null) return Place(lat, lon, p.getString("m_name", "") ?: "")
        }
        lastKnown(c)?.let { saveFix(c, it.latitude, it.longitude) }
        val lat = p.getString("f_lat", null)?.toDoubleOrNull()
        val lon = p.getString("f_lon", null)?.toDoubleOrNull()
        if (lat == null || lon == null) return DEFAULT
        return Place(lat, lon, placeName(c, lat, lon))
    }

    private fun placeName(c: Context, lat: Double, lon: Double): String {
        val p = prefs(c)
        val key = "%.2f,%.2f".format(Locale.US, lat, lon)
        if (p.getString("geo_key", null) == key) p.getString("geo_name", null)?.let { return it }
        var name = "Vị trí của bạn"
        try {
            if (Geocoder.isPresent()) {
                @Suppress("DEPRECATION")
                val a = Geocoder(c, Locale.forLanguageTag("vi")).getFromLocation(lat, lon, 1)?.firstOrNull()
                val n = a?.locality ?: a?.subAdminArea ?: a?.adminArea
                if (!n.isNullOrBlank()) {
                    name = n
                    p.edit().putString("geo_key", key).putString("geo_name", n).apply()
                }
            }
        } catch (e: Exception) {
        }
        return name
    }

    /** Tìm thành phố – gọi trên luồng nền */
    fun searchCity(q: String): List<Place> {
        val url = "https://geocoding-api.open-meteo.com/v1/search?count=8&language=vi&format=json&name=" +
            URLEncoder.encode(q, "UTF-8")
        val o = JSONObject(httpGet(url))
        val arr = o.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Place>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val parts = listOf(r.optString("name"), r.optString("admin1"), r.optString("country"))
                .filter { it.isNotBlank() }.distinct()
            out.add(Place(r.getDouble("latitude"), r.getDouble("longitude"), parts.joinToString(", ")))
        }
        return out
    }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(json: String, updated: Long, place: String): Weather {
        val o = JSONObject(json)
        val cur = o.getJSONObject("current")
        val d = o.getJSONObject("daily")
        val time = d.getJSONArray("time")
        val codes = d.getJSONArray("weather_code")
        val mx = d.getJSONArray("temperature_2m_max")
        val mn = d.getJSONArray("temperature_2m_min")
        val rain = d.optJSONArray("precipitation_probability_max")
        val days = ArrayList<DayForecast>()
        for (i in 0 until time.length()) {
            days.add(
                DayForecast(
                    time.getString(i), codes.optInt(i, 0), mx.optDouble(i, 0.0), mn.optDouble(i, 0.0),
                    rain?.optInt(i, 0) ?: 0
                )
            )
        }
        return Weather(
            temp = cur.getDouble("temperature_2m"),
            feels = cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")),
            humidity = cur.optInt("relative_humidity_2m", 0),
            wind = cur.optDouble("wind_speed_10m", 0.0),
            code = cur.optInt("weather_code", 0),
            isDay = cur.optInt("is_day", 1) == 1,
            daily = days,
            updated = updated,
            place = place
        )
    }

    fun describe(code: Int) = when (code) {
        0 -> "Trời quang"
        1 -> "Ít mây"
        2 -> "Có mây"
        3 -> "Nhiều mây"
        45, 48 -> "Sương mù"
        51, 53, 55 -> "Mưa phùn"
        56, 57 -> "Mưa phùn lạnh"
        61 -> "Mưa nhỏ"
        63 -> "Mưa vừa"
        65 -> "Mưa to"
        66, 67 -> "Mưa lạnh"
        71, 73, 75, 77 -> "Có tuyết"
        80, 81 -> "Mưa rào"
        82 -> "Mưa rào lớn"
        85, 86 -> "Mưa tuyết"
        95 -> "Dông"
        96, 99 -> "Dông, mưa đá"
        else -> "—"
    }

    /** Icon 3D (PNG) cho widget & app */
    fun iconRes(code: Int, isDay: Boolean = true): Int = when (code) {
        0 -> if (isDay) R.drawable.wx_sun else R.drawable.wx_moon
        1, 2 -> if (isDay) R.drawable.wx_partly else R.drawable.wx_moon_partly
        3, 45, 48 -> R.drawable.wx_cloud
        51, 53, 55, 61, 80, 81 -> R.drawable.wx_showers
        56, 57, 63, 65, 66, 67, 71, 73, 75, 77, 85, 86 -> R.drawable.wx_rain
        82, 95, 96, 99 -> R.drawable.wx_storm
        else -> R.drawable.wx_cloud
    }

    fun icon(code: Int, isDay: Boolean = true) = when (code) {
        0 -> if (isDay) "☀️" else "🌙"
        1 -> if (isDay) "🌤️" else "🌙"
        2 -> if (isDay) "⛅" else "☁️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 61, 80, 81 -> "🌦️"
        56, 57, 63, 65, 66, 67 -> "🌧️"
        71, 73, 75, 77 -> "❄️"
        85, 86 -> "🌨️"
        82, 95, 96, 99 -> "⛈️"
        else -> "🌡️"
    }
}
