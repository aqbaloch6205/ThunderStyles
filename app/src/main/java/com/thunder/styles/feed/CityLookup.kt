package com.thunder.styles.feed

import android.content.Context
import android.location.Address
import com.thunder.lock.domain.model.CityMatch
import com.thunder.lock.domain.model.WeatherProvider
import com.thunder.lock.domain.model.WeatherSettings
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

internal object CityLookup {

    private const val OPEN_METEO = "https://geocoding-api.open-meteo.com/v1/search"
    private const val OPEN_WEATHER_MAP = "https://api.openweathermap.org/geo/1.0/direct"
    private const val UTF_8 = "UTF-8"
    private const val LIMIT = 6
    private const val SEPARATOR = ", "

    fun search(context: Context, query: String, settings: WeatherSettings): List<CityMatch> {
        val text = query.trim().takeIf { it.isNotEmpty() } ?: return emptyList()
        val language = Locale.getDefault().language
        val found = if (settings.provider == WeatherProvider.OPEN_WEATHER_MAP && settings.apiKey.isNotBlank()) {
            openWeatherMap(text, settings.apiKey, language)
        } else {
            emptyList()
        }.ifEmpty { openMeteo(text, language) }
            .ifEmpty { text.substringBefore(',').trim().takeIf { it.isNotEmpty() && it != text }?.let { openMeteo(it, language) }.orEmpty() }
            .ifEmpty { LocationSource(context).search(text, LIMIT).mapNotNull(::fromAddress) }
        return found.distinctBy { it.name to it.region }
    }

    private fun openMeteo(query: String, language: String): List<CityMatch> {
        val url = "$OPEN_METEO?name=${encode(query)}&count=$LIMIT&language=${encode(language)}&format=json"
        val results = HttpJson.get(url)?.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { index ->
            val result = results.optJSONObject(index) ?: return@mapNotNull null
            if (!result.has("latitude") || !result.has("longitude")) return@mapNotNull null
            val name = result.optString("name").ifEmpty { return@mapNotNull null }
            CityMatch(
                name = name,
                region = region(name, result.text("admin1"), result.text("country")),
                latitude = result.optDouble("latitude"),
                longitude = result.optDouble("longitude")
            )
        }
    }

    private fun openWeatherMap(query: String, key: String, language: String): List<CityMatch> {
        val url = "$OPEN_WEATHER_MAP?q=${encode(query)}&limit=$LIMIT&appid=${encode(key.trim())}"
        val results = HttpJson.getArray(url) ?: return emptyList()
        return (0 until results.length()).mapNotNull { index ->
            val result = results.optJSONObject(index) ?: return@mapNotNull null
            if (!result.has("lat") || !result.has("lon")) return@mapNotNull null
            val local = result.optJSONObject("local_names")?.text(language).orEmpty()
            val name = local.ifEmpty { result.text("name") }.ifEmpty { return@mapNotNull null }
            CityMatch(
                name = name,
                region = region(name, result.text("state"), countryName(result.text("country"))),
                latitude = result.optDouble("lat"),
                longitude = result.optDouble("lon")
            )
        }
    }

    private fun fromAddress(address: Address): CityMatch? {
        if (!address.hasLatitude() || !address.hasLongitude()) return null
        val name = address.locality ?: address.subAdminArea ?: address.adminArea ?: address.featureName ?: return null
        return CityMatch(
            name = name,
            region = region(name, address.adminArea.orEmpty(), address.countryName.orEmpty()),
            latitude = address.latitude,
            longitude = address.longitude
        )
    }

    private fun region(name: String, area: String, country: String): String =
        listOf(area, country).filter { it.isNotEmpty() && it != name }.distinct().joinToString(SEPARATOR)

    private fun countryName(code: String): String =
        runCatching { Locale.Builder().setRegion(code).build().displayCountry }.getOrNull()?.ifEmpty { null } ?: code

    private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

    private fun encode(value: String): String = URLEncoder.encode(value, UTF_8)
}
