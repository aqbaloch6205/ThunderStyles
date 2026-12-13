package com.thunder.styles.feed

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.thunder.lock.data.mapper.WeatherJsonMapper
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.WeatherProvider
import com.thunder.lock.domain.model.WeatherSettings
import com.thunder.lock.domain.model.WeatherStatus
import com.thunder.styles.LockPrefs

/** Weather for the lock screen engine: settings and status stay in the app, only the finished snapshot goes to the mirror. */
object WeatherFeed {

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("feed_weather", Context.MODE_PRIVATE)

    fun settings(c: Context): WeatherSettings {
        val p = sp(c)
        return WeatherSettings(
            provider = p.getString(PrefKeys.WEATHER_PROVIDER, null)?.let { n -> WeatherProvider.entries.firstOrNull { it.name == n } }
                ?: WeatherProvider.OPEN_METEO,
            apiKey = p.getString(PrefKeys.WEATHER_KEY, null).orEmpty(),
            metric = p.getBoolean(PrefKeys.WEATHER_METRIC, true),
            latitude = p.getString(PrefKeys.WEATHER_LATITUDE, null)?.toDoubleOrNull(),
            longitude = p.getString(PrefKeys.WEATHER_LONGITUDE, null)?.toDoubleOrNull(),
            intervalHours = p.getInt(PrefKeys.WEATHER_INTERVAL, 1),
            locationName = p.getString(PrefKeys.WEATHER_PLACE, null).orEmpty(),
            locationRegion = p.getString(PrefKeys.WEATHER_REGION, null).orEmpty()
        )
    }

    fun save(c: Context, s: WeatherSettings) {
        sp(c).edit()
            .putString(PrefKeys.WEATHER_PROVIDER, s.provider.name)
            .putString(PrefKeys.WEATHER_KEY, s.apiKey)
            .putBoolean(PrefKeys.WEATHER_METRIC, s.metric)
            .putString(PrefKeys.WEATHER_LATITUDE, s.latitude?.toString())
            .putString(PrefKeys.WEATHER_LONGITUDE, s.longitude?.toString())
            .putInt(PrefKeys.WEATHER_INTERVAL, s.intervalHours)
            .putString(PrefKeys.WEATHER_PLACE, s.locationName)
            .putString(PrefKeys.WEATHER_REGION, s.locationRegion)
            .apply()
        FeedScheduler.weather(c)
    }

    fun status(c: Context): WeatherStatus =
        sp(c).getString(PrefKeys.WEATHER_STATUS, null)?.let { n -> WeatherStatus.entries.firstOrNull { it.name == n } } ?: WeatherStatus.IDLE

    private fun setStatus(c: Context, s: WeatherStatus) = sp(c).edit().putString(PrefKeys.WEATHER_STATUS, s.name).apply()

    /** Blocking. Returns true when a fresh snapshot was published (false = ask the scheduler to retry). */
    fun refresh(c: Context): Boolean {
        val ctx = c.applicationContext
        val s = settings(ctx)
        setStatus(ctx, WeatherStatus.UPDATING)
        val place = LocationSource(ctx)
        val (lat, lon) = if (s.hasCustomLocation) {
            s.latitude!! to s.longitude!!
        } else {
            val now = place.current()
            if (now == null) { setStatus(ctx, WeatherStatus.NO_LOCATION); return false }
            now.latitude to now.longitude
        }
        val city = s.locationName.takeIf { s.hasCustomLocation && it.isNotEmpty() } ?: place.city(lat, lon)
        val weather = when (s.provider) {
            WeatherProvider.OPEN_METEO -> null
            WeatherProvider.OPEN_WEATHER_MAP -> OpenWeatherMapSource.fetch(ctx, lat, lon, s.metric, s.apiKey, city)
        } ?: OpenMeteoSource.fetch(ctx, lat, lon, s.metric, city)
            ?: MetNorwaySource.fetch(ctx, lat, lon, s.metric, city)
        if (weather == null) {
            setStatus(ctx, if (online(ctx)) WeatherStatus.SERVICE_BUSY else WeatherStatus.NO_NETWORK)
            return false
        }
        LockPrefs.putString(ctx, PrefKeys.WEATHER_JSON, WeatherJsonMapper.toJson(weather))
        setStatus(ctx, WeatherStatus.READY)
        return true
    }

    private fun online(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
