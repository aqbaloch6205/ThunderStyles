package com.thunder.styles

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.thunder.lock.data.mapper.WeatherJsonMapper
import com.thunder.lock.data.source.PrefKeys
import com.thunder.lock.domain.model.CityMatch
import com.thunder.lock.domain.model.WeatherProvider
import com.thunder.lock.domain.model.WeatherSettings
import com.thunder.lock.domain.model.WeatherStatus
import com.thunder.styles.feed.CityLookup
import com.thunder.styles.feed.FeedScheduler
import com.thunder.styles.feed.WeatherFeed

/**
 * Weather for the lock screen elements: where (device location or a city), which service, units and how often it updates.
 * Every change is saved at once; "Refresh now" fetches and publishes a new snapshot to the lock screen engine.
 */
class WeatherSettingsActivity : Activity() {
    private lateinit var pal: Pal
    private lateinit var settings: WeatherSettings
    private lateinit var status: TextView
    private lateinit var now: TextView
    private lateinit var keyBox: LinearLayout
    private lateinit var cityBox: LinearLayout
    private lateinit var results: LinearLayout
    private lateinit var permissions: LinearLayout
    private lateinit var refresh: TextView
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val night = isNight(this)
        pal = Pal(night)
        settings = WeatherFeed.settings(this)

        val root = FrameLayout(this)
        root.addView(Aurora(this, night), FrameLayout.LayoutParams(-1, -1))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(32))
        }
        col.addView(text("Weather", 30f, pal.text, bold = true).apply { setPadding(dp(4), dp(8), 0, dp(4)) })
        col.addView(text("Used by the weather elements on your lock screen.", 14f, pal.sub).apply { setPadding(dp(4), 0, 0, dp(14)) })

        // status + refresh
        val head = card()
        now = text("", 17f, pal.text, bold = true)
        status = text("", 13f, pal.sub)
        refresh = pill("Refresh now", pal.accent, Color.WHITE) { refreshNow() }
        head.addView(now)
        head.addView(status, lp(top = 2))
        head.addView(refresh, lp(top = 12, w = -2))
        col.addView(head, cardLp())

        // service
        val service = card()
        service.addView(title("Service"))
        service.addView(segments(listOf("Open-Meteo", "OpenWeatherMap"), if (settings.provider == WeatherProvider.OPEN_METEO) 0 else 1) {
            save(settings.copy(provider = if (it == 0) WeatherProvider.OPEN_METEO else WeatherProvider.OPEN_WEATHER_MAP))
            keyBox.visibility = if (it == 1) View.VISIBLE else View.GONE
        })
        keyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (settings.provider == WeatherProvider.OPEN_WEATHER_MAP) View.VISIBLE else View.GONE
        }
        keyBox.addView(text("API key (free key from openweathermap.org)", 12f, pal.sub), lp(top = 12))
        keyBox.addView(input("API key", settings.apiKey, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) { v ->
            save(settings.copy(apiKey = v.trim()))
        }, lp(top = 6))
        service.addView(keyBox)
        service.addView(text("Open-Meteo needs no key. If a service is busy the other one is used.", 12f, pal.sub), lp(top = 10))
        col.addView(service, cardLp())

        // units
        val units = card()
        units.addView(title("Units"))
        units.addView(segments(listOf("Celsius", "Fahrenheit"), if (settings.metric) 0 else 1) { save(settings.copy(metric = it == 0)) })
        col.addView(units, cardLp())

        // location
        val place = card()
        place.addView(title("Location"))
        place.addView(segments(listOf("This phone", "A city"), if (settings.hasCustomLocation) 1 else 0) {
            if (it == 0) save(settings.copy(latitude = null, longitude = null, locationName = "", locationRegion = ""))
            cityBox.visibility = if (it == 1) View.VISIBLE else View.GONE
            if (it == 1) cityLabel()
        })
        cityBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (settings.hasCustomLocation) View.VISIBLE else View.GONE
        }
        val chosen = text("", 14f, pal.text, bold = true)
        chosen.tag = "chosen"
        cityBox.addView(chosen, lp(top = 12))
        val search = input("Search a city", "", InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH, submit = { q -> findCity(q) })
        cityBox.addView(search, lp(top = 8))
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cityBox.addView(results, lp(top = 6))
        place.addView(cityBox)
        place.addView(text("\"This phone\" uses the coarse location permission, only to find the weather.", 12f, pal.sub), lp(top = 10))
        col.addView(place, cardLp())

        // interval
        val every = card()
        every.addView(title("Update every"))
        val hours = listOf(1, 3, 6, 12)
        every.addView(segments(hours.map { "$it h" }, hours.indexOf(settings.intervalHours).coerceAtLeast(0)) { save(settings.copy(intervalHours = hours[it])) })
        col.addView(every, cardLp())

        // permissions
        permissions = card()
        col.addView(permissions, cardLp())

        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            fitsSystemWindows = true
            addView(col, ViewGroup.LayoutParams(-1, -2))
        }, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        barsFor(night)
        cityLabel()
        showStatus()
        showPermissions()
    }

    override fun onResume() {
        super.onResume()
        showStatus()
        showPermissions()
    }

    private fun save(next: WeatherSettings) {
        settings = next
        WeatherFeed.save(this, next)
    }

    // ---- status ------------------------------------------------------------------------------------------------------

    private fun showStatus() {
        val w = WeatherJsonMapper.fromJson(LockPrefs.string(this, PrefKeys.WEATHER_JSON))
        now.text = if (w == null) "No weather yet" else "${w.temperature}°  ${w.condition}"
        val st = when (WeatherFeed.status(this)) {
            WeatherStatus.IDLE -> if (w == null) "Tap Refresh now" else "${w.location}"
            WeatherStatus.UPDATING -> "Updating…"
            WeatherStatus.READY -> w?.location?.let { "$it · updated" } ?: "Updated"
            WeatherStatus.NO_LOCATION -> "No location. Allow location or pick a city."
            WeatherStatus.NO_NETWORK -> "No internet connection."
            WeatherStatus.SERVICE_BUSY -> "The weather service is busy. Try again soon."
        }
        status.text = st
        refresh.alpha = if (busy) 0.5f else 1f
        refresh.text = if (busy) "Updating…" else "Refresh now"
    }

    private fun refreshNow() {
        if (busy) return
        busy = true
        showStatus()
        val app = applicationContext
        Thread {
            WeatherFeed.refresh(app)
            runOnUiThread {
                busy = false
                if (!isDestroyed) showStatus()
            }
        }.start()
    }

    // ---- city ----------------------------------------------------------------------------------------------------------

    private fun cityLabel() {
        val view = cityBox.findViewWithTag<TextView>("chosen") ?: return
        view.text = if (settings.hasCustomLocation) listOf(settings.locationName, settings.locationRegion).filter { it.isNotEmpty() }.joinToString(", ") else "Search below"
    }

    private fun findCity(query: String) {
        results.removeAllViews()
        results.addView(text("Searching…", 13f, pal.sub))
        val s = settings
        val app = applicationContext
        Thread {
            val found = try { CityLookup.search(app, query, s) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                results.removeAllViews()
                if (found.isEmpty()) results.addView(text("No city found", 13f, pal.sub))
                found.forEach { results.addView(cityRow(it)) }
            }
        }.start()
    }

    private fun cityRow(c: CityMatch): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(pal.chip, 16)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        addView(text(c.name, 15f, pal.text, bold = true))
        if (c.region.isNotEmpty()) addView(text(c.region, 12f, pal.sub))
        layoutParams = lp(top = 6)
        pressScale()
        setOnClickListener {
            save(settings.copy(latitude = c.latitude, longitude = c.longitude, locationName = c.name, locationRegion = c.region))
            results.removeAllViews()
            cityLabel()
            refreshNow()
        }
    }

    // ---- permissions -------------------------------------------------------------------------------------------------

    private class Need(val label: String, val permission: String)

    private val needs = listOf(
        Need("Location (weather for this phone)", Manifest.permission.ACCESS_COARSE_LOCATION),
        Need("Calendar (events on the lock screen)", Manifest.permission.READ_CALENDAR),
        Need("Physical activity (step count)", Manifest.permission.ACTIVITY_RECOGNITION)
    )

    private fun showPermissions() {
        if (!::permissions.isInitialized) return
        permissions.removeAllViews()
        permissions.addView(title("Permissions"))
        needs.forEach { n ->
            val ok = checkSelfPermission(n.permission) == PackageManager.PERMISSION_GRANTED
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(2))
            }
            row.addView(text(n.label, 14f, pal.text), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(if (ok) text("Allowed", 13f, pal.sub) else pill("Allow", pal.chip, pal.text) { requestPermissions(arrayOf(n.permission), REQ) })
            permissions.addView(row)
        }
    }

    @Deprecated("Permission result without AndroidX")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        showPermissions()
        FeedScheduler.refreshAll(applicationContext)
    }

    // ---- small views ---------------------------------------------------------------------------------------------------

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(pal.card, 26)
        setPadding(dp(18), dp(16), dp(18), dp(18))
    }

    private fun cardLp() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }

    private fun lp(top: Int = 0, w: Int = -1) = LinearLayout.LayoutParams(w, -2).apply { topMargin = dp(top) }

    private fun title(t: String): TextView = text(t, 13f, pal.sub, bold = true).apply { setPadding(0, 0, 0, dp(10)) }

    private fun text(t: String, sp: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        text = t
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun pill(t: String, fill: Int, ink: Int, onTap: () -> Unit): TextView = text(t, 14f, ink, bold = true).apply {
        gravity = Gravity.CENTER
        background = rounded(fill, 22)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        pressScale()
        setOnClickListener { onTap() }
    }

    private fun segments(titles: List<String>, on: Int, onPick: (Int) -> Unit): View {
        val row = LinearLayout(this).apply { background = rounded(pal.chip, 22) }
        val tabs = ArrayList<TextView>()
        fun paint(sel: Int) = tabs.forEachIndexed { i, t ->
            t.background = rounded(if (i == sel) pal.accent else 0, 22)
            t.setTextColor(if (i == sel) Color.WHITE else pal.text)
        }
        titles.forEachIndexed { i, t ->
            val tab = text(t, 14f, pal.text, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener {
                    paint(i)
                    onPick(i)
                }
            }
            tabs += tab
            row.addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
        }
        paint(on)
        return row
    }

    private fun input(hint: String, value: String, type: Int, action: Int = EditorInfo.IME_ACTION_DONE, submit: (String) -> Unit): EditText =
        EditText(this).apply {
            this.hint = hint
            setText(value)
            inputType = type
            imeOptions = action
            setSingleLine()
            setTextColor(pal.text)
            setHintTextColor(pal.sub)
            background = rounded(pal.chip, 16)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnEditorActionListener { v, _, _ ->
                submit(v.text.toString())
                true
            }
            setOnFocusChangeListener { v, focused -> if (!focused && action == EditorInfo.IME_ACTION_DONE) submit((v as EditText).text.toString()) }
        }

    private companion object {
        const val REQ = 7
    }
}
