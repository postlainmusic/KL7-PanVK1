package com.postlain.kl7gpusystem

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/** OS-managed periodic signed-module check. */
class PostlainModuleBackgroundJob : JobService() {
    companion object {
        private const val ID = 0x504f
        @JvmStatic fun schedule(context: Context) {
            val scheduler=context.getSystemService(JobScheduler::class.java) ?: return
            val job=JobInfo.Builder(ID,ComponentName(context,PostlainModuleBackgroundJob::class.java))
                .setPersisted(false)
                .setPeriodic(15L*60*1000)
                .setRequiredNetworkType(if (PostlainModuleManager.wifiOnly(context))
                    JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                .build()
            if (scheduler.schedule(job)==JobScheduler.RESULT_FAILURE)
                PostlainLogger.warn("modules","BACKGROUND_SCHEDULE_FAILED","Android declined the periodic job")
        }
    }
    override fun onStartJob(params: JobParameters): Boolean {
        PostlainModuleManager.prefetch(applicationContext, Runnable { jobFinished(params,false) })
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean = false
}
