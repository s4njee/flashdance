package dev.flashdance.android

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Sends what is new after Flashdance has left the screen, as soon as there is a network. Android runs it also
 * when the app has been closed by then, and again later when it fails.
 */
class SyncJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(parameters: JobParameters): Boolean {
        val app = application as FlashdanceApplication
        work =
            app.scope.launch {
                val isDone = app.graph.syncInBackground()
                jobFinished(parameters, !isDone)
            }
        return true
    }

    /** The network went, or the time is up: another attempt is wanted. A pass may end anywhere. */
    override fun onStopJob(parameters: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 1

        /** A minute, in milliseconds; Android doubles it with every failure. */
        private const val RETRY = 60_000L

        /** Without sync it has nothing to do, and ends at once. */
        fun plan(context: Context) {
            val job =
                JobInfo
                    .Builder(ID, ComponentName(context, SyncJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setBackoffCriteria(RETRY, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }
    }
}
