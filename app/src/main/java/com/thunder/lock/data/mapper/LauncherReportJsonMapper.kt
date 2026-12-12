package com.thunder.lock.data.mapper

import com.thunder.lock.domain.model.LauncherReport
import org.json.JSONObject

object LauncherReportJsonMapper {

    fun toJson(report: LauncherReport): JSONObject = JSONObject()
        .put("packageName", report.packageName)
        .put("version", report.version)
        .put("timestamp", report.timestamp)
        .put("hooked", report.hooked)
        .put("mode", report.mode)
        .put("widgets", report.widgets)
        .put("showing", report.showing)
        .put("error", report.error ?: JSONObject.NULL)

    fun fromJson(json: JSONObject): LauncherReport? {
        val packageName = json.optString("packageName").takeIf { it.isNotEmpty() } ?: return null
        return LauncherReport(
            packageName = packageName,
            version = json.optString("version"),
            timestamp = json.optLong("timestamp"),
            hooked = json.optBoolean("hooked"),
            mode = json.optString("mode"),
            widgets = json.optInt("widgets"),
            showing = json.optInt("showing"),
            error = if (json.isNull("error")) null else json.optString("error")
        )
    }

    fun fromString(json: String): LauncherReport? = try {
        fromJson(JSONObject(json))
    } catch (_: Exception) {
        null
    }
}
