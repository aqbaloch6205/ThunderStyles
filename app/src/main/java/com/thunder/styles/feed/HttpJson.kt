package com.thunder.styles.feed

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Blocking JSON GET. Call from a background thread only. */
internal object HttpJson {

    private const val TIMEOUT_MS = 15_000
    private const val USER_AGENT = "ThunderStyles/1.0 (Thunder OS)"

    fun get(url: String): JSONObject? = read(url)?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun getArray(url: String): JSONArray? = read(url)?.let { runCatching { JSONArray(it) }.getOrNull() }

    private fun read(url: String): String? {
        val connection = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode !in 200..299) null else connection.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
