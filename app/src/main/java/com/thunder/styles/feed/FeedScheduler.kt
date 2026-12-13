package com.thunder.styles.feed

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.CalendarContract
import java.util.concurrent.TimeUnit

/** Keeps the lock screen data (weather, calendar, steps) fresh with plain JobScheduler: no WorkManager. */
object FeedScheduler {
    private const val WEATHER = 1001
    private const val CALENDAR = 1002
    private const val STEPS = 1003

    /** Called once from the app; jobs survive reboot (persisted). */
    fun start(c: Context) {
        weather(c)
        calendar(c)
        steps(c)
        refreshAll(c)
    }

    fun weather(c: Context) {
        val hours = WeatherFeed.settings(c).intervalHours.coerceAtLeast(1).toLong()
        schedule(c) {
            JobInfo.Builder(WEATHER, name(c))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(TimeUnit.HOURS.toMillis(hours))
                .setBackoffCriteria(TimeUnit.MINUTES.toMillis(5), JobInfo.BACKOFF_POLICY_LINEAR)
                .setPersisted(true).build()
        }
    }

    /** Content-URI trigger jobs cannot be persisted (JobInfo throws). It is re-armed on every app start and after each run. */
    private fun calendar(c: Context) = schedule(c) {
        JobInfo.Builder(CALENDAR, name(c))
            .addTriggerContentUri(JobInfo.TriggerContentUri(CalendarContract.CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
            .build()
    }

    private fun steps(c: Context) = schedule(c) {
        JobInfo.Builder(STEPS, name(c))
            .setPeriodic(TimeUnit.MINUTES.toMillis(15)).setPersisted(true).build()
    }

    /** Run everything once now (app start, or after a permission was granted). */
    fun refreshAll(c: Context) {
        val ctx = c.applicationContext
        Thread {
            runCatching { WeatherFeed.refresh(ctx) }
            runCatching { CalendarFeed(ctx).publish() }
            runCatching { StepsFeed(ctx).publish() }
        }.start()
    }

    private fun name(c: Context) = ComponentName(c, FeedJobService::class.java)

    /** JobInfo.build() and schedule() both validate and can throw: keep both inside runCatching so Application.onCreate never dies. */
    private fun schedule(c: Context, build: () -> JobInfo) {
        runCatching { c.getSystemService(JobScheduler::class.java)?.schedule(build()) }
            .onFailure { android.util.Log.e("FeedScheduler", "schedule failed", it) }
    }

    internal fun run(c: Context, id: Int): Boolean = when (id) {
        WEATHER -> WeatherFeed.refresh(c)
        CALENDAR -> { CalendarFeed(c).publish(); calendar(c); true }
        STEPS -> { StepsFeed(c).publish(); true }
        else -> true
    }
}

class FeedJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val ctx = applicationContext
        Thread {
            val ok = runCatching { FeedScheduler.run(ctx, params.jobId) }.getOrDefault(false)
            jobFinished(params, !ok)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
