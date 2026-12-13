package com.thunder.styles.feed

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Blocking location + geocoding. Call from a background thread only. */
class LocationSource(private val context: Context) {

    private val manager = context.getSystemService(LocationManager::class.java)

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun current(): Location? {
        if (!hasPermission() || manager == null) return null
        val recent = manager.getProviders(true)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.takeIf { System.currentTimeMillis() - it.time < FRESH_MS }
        if (recent != null) return recent
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        val latch = CountDownLatch(1)
        var found: Location? = null
        val signal = CancellationSignal()
        manager.getCurrentLocation(provider, signal, context.mainExecutor) { found = it; latch.countDown() }
        if (!latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) signal.cancel()
        return found
    }

    fun city(latitude: Double, longitude: Double): String {
        if (!Geocoder.isPresent()) return ""
        val latch = CountDownLatch(1)
        var address: Address? = null
        Geocoder(context, Locale.getDefault()).getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
            override fun onGeocode(addresses: MutableList<Address>) { address = addresses.firstOrNull(); latch.countDown() }
            override fun onError(errorMessage: String?) { latch.countDown() }
        })
        latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        val a = address
        return a?.locality ?: a?.subAdminArea ?: a?.adminArea.orEmpty()
    }

    fun search(query: String, limit: Int): List<Address> {
        if (!Geocoder.isPresent()) return emptyList()
        val latch = CountDownLatch(1)
        var found: List<Address> = emptyList()
        Geocoder(context, Locale.getDefault()).getFromLocationName(query, limit, object : Geocoder.GeocodeListener {
            override fun onGeocode(addresses: MutableList<Address>) { found = addresses.toList(); latch.countDown() }
            override fun onError(errorMessage: String?) { latch.countDown() }
        })
        latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        return found
    }

    private companion object {
        const val FRESH_MS = 30 * 60_000L
        const val TIMEOUT_MS = 15_000L
    }
}
