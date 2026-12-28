package com.vaani.assistant.tools

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.vaani.assistant.data.storage.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Pure JVM parser & formatter for the zero-API-key Morning Brief feature.
 */
object MorningBriefParser {

    private val BRIEF_TRIGGERS = listOf(
        "morning brief", "daily brief", "news brief", "today's brief", "todays brief",
        "subah ki khabar", "aaj ki khabar", "aaj ka brief", "subah ka brief",
        "सुबह की खबर", "मॉर्निंग ब्रीफ", "आज की खबर", "आज की न्यूज़"
    )

    private val CITY_EXTRACT_REGEX = Regex(
        """(?i)(?:morning brief|daily brief|news brief|subah ki khabar|aaj ki khabar|मॉर्निंग ब्रीफ|सुबह की खबर)\s+(?:for|in|of|ka|ki|ke|at)?\s*([a-zA-Z\u0900-\u097F][a-zA-Z\u0900-\u097F\s-]{1,28})$"""
    )

    fun isMorningBriefRequest(input: String): Boolean {
        val low = input.trim().lowercase()
        return BRIEF_TRIGGERS.any { low.contains(it) }
    }

    fun extractCity(input: String): String? {
        val clean = input.trim().replace(Regex("[.,!?।]+$"), "").trim()
        val match = CITY_EXTRACT_REGEX.find(clean) ?: return null
        val candidate = match.groupValues[1].trim()
        val ignore = setOf("me", "my phone", "on my phone", "please", "today", "now", "batao", "sunao", "karo")
        return candidate.takeIf { it.length >= 2 && it.lowercase() !in ignore }
    }

    fun weatherCodeToLabel(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55, 56, 57 -> "Light drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Mild weather"
    }

    fun parseNewsHeadlines(rssXml: String, limit: Int = 3): List<String> {
        if (rssXml.isBlank()) return emptyList()
        val itemRegex = Regex("<item>.*?</item>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val titleRegex = Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val out = mutableListOf<String>()
        for (itemMatch in itemRegex.findAll(rssXml)) {
            if (out.size >= limit) break
            val titleRaw = titleRegex.find(itemMatch.value)?.groupValues?.get(1)?.trim() ?: continue
            val decoded = titleRaw
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace(Regex("\\s+-\\s+[^-]{2,40}$"), "")
                .trim()
            if (decoded.length > 8) out.add(decoded)
        }
        return out
    }

    fun buildBriefText(
        dayLabel: String,
        city: String?,
        tempC: Double?,
        weatherLabel: String?,
        headlines: List<String>,
        batteryPct: Int,
        isCharging: Boolean
    ): String {
        val parts = mutableListOf<String>()
        parts.add("Aaj $dayLabel hai.")
        if (tempC != null && !city.isNullOrBlank()) {
            val rounded = Math.round(tempC)
            val cond = weatherLabel?.let { ", $it" }.orEmpty()
            parts.add("$city mein ${rounded}°C$cond hai.")
        } else if (city.isNullOrBlank()) {
            parts.add("Weather ke liye ek baar bolo: \"morning brief for <your city>\" (ya Studio → AI mein city save karo).")
        }
        if (headlines.isNotEmpty()) {
            val newsLine = headlines.mapIndexed { idx, h -> "${idx + 1}. $h" }.joinToString(". ")
            parts.add("Top headlines: $newsLine.")
        }
        if (batteryPct in 1..25 && !isCharging) {
            parts.add("Battery low hai ($batteryPct%), charge pe laga lo.")
        }
        return parts.joinToString(" ")
    }
}

/**
 * Fetches weather (Open-Meteo, free, no API key) + top 3 India news headlines (Google News RSS)
 * + phone battery level.
 */
class MorningBriefProvider(
    private val context: Context,
    private val preferences: AppPreferences
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()

    suspend fun generateBrief(rawInput: String = ""): String = withContext(Dispatchers.IO) {
        val extractedCity = MorningBriefParser.extractCity(rawInput)
        if (!extractedCity.isNullOrBlank()) {
            preferences.morningBriefCity = extractedCity
        }
        val city = preferences.morningBriefCity.trim().takeIf { it.isNotEmpty() }
        val dayLabel = SimpleDateFormat("EEEE, dd MMMM", Locale.getDefault()).format(Date())

        val weather = if (city != null) fetchWeather(city) else null
        val headlines = fetchTopHeadlines(limit = 3)
        val (batteryPct, charging) = readBattery()

        MorningBriefParser.buildBriefText(
            dayLabel = dayLabel,
            city = weather?.first ?: city,
            tempC = weather?.second,
            weatherLabel = weather?.third,
            headlines = headlines,
            batteryPct = batteryPct,
            isCharging = charging
        )
    }

    private fun fetchWeather(city: String): Triple<String, Double, String>? {
        return runCatching {
            val enc = URLEncoder.encode(city, "UTF-8")
            val geoReq = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1&language=en&format=json")
                .header("User-Agent", "BhumikaAI/13.4")
                .build()
            val geoJson = client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                JSONObject(resp.body?.string().orEmpty())
            }
            val first = geoJson.optJSONArray("results")?.optJSONObject(0) ?: return null
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val resolvedName = first.optString("name", city)

            val wxReq = Request.Builder()
                .url("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code")
                .header("User-Agent", "BhumikaAI/13.4")
                .build()
            val wxJson = client.newCall(wxReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                JSONObject(resp.body?.string().orEmpty())
            }
            val current = wxJson.optJSONObject("current") ?: return null
            val temp = current.getDouble("temperature_2m")
            val code = current.optInt("weather_code", 0)
            Triple(resolvedName, temp, MorningBriefParser.weatherCodeToLabel(code))
        }.getOrNull()
    }

    private fun fetchTopHeadlines(limit: Int): List<String> {
        return runCatching {
            val req = Request.Builder()
                .url("https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en")
                .header("User-Agent", "BhumikaAI/13.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                MorningBriefParser.parseNewsHeadlines(resp.body?.string().orEmpty(), limit)
            }
        }.getOrDefault(emptyList())
    }

    private fun readBattery(): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }
}
