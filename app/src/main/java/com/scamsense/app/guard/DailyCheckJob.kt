package com.scamsense.app.guard

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Twice a day, in the background: look for newly installed risky apps, send the weekly
 * caregiver summary when it is due, and check that in-call listening still works. Persisted, so it survives reboots.
 */
class DailyCheckJob : JobService() {

    @Volatile private var worker: Thread? = null

    override fun onStartJob(params: JobParameters): Boolean {
        worker = Thread {
            runCatching { runChecks(applicationContext) }
            jobFinished(params, false)
        }.apply { start() }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        worker?.interrupt()
        return true
    }

    companion object {
        private const val JOB_ID = 7301
        private const val PERIOD_MS = 12L * 60 * 60 * 1000

        fun schedule(context: Context) {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            if (js.allPendingJobs.any { it.id == JOB_ID }) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, DailyCheckJob::class.java))
                .setPeriodic(PERIOD_MS)
                .setPersisted(true)
                .build()
            runCatching { js.schedule(job) }
        }

        /** Blocking. Also run when the app opens. */
        fun runChecks(context: Context) {
            runCatching {
                val scan = AppScanner.scan(context)
                AppScanNotifier.notifyRisky(context, AppScanner.newlyFound(context, scan.risky))
            }
            WeeklySummary.sendIfDue(context)
            runCatching { com.scamsense.app.livecall.ListenHealth.runCheck(context) }
        }
    }
}
