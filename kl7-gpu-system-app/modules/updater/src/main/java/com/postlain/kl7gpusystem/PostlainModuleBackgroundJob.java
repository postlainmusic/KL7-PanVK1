package com.postlain.kl7gpusystem;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Android-managed periodic signed module check without foreground service or forced restart. */
public final class PostlainModuleBackgroundJob extends JobService {
    private static final int ID=0x504f;
    public static void schedule(Context context){
        JobScheduler scheduler=context.getSystemService(JobScheduler.class);
        if(scheduler==null)return;
        JobInfo job=new JobInfo.Builder(ID,new ComponentName(context,PostlainModuleBackgroundJob.class))
            .setPersisted(false)
            .setPeriodic(15L*60*1000)
            .setRequiredNetworkType(PostlainModuleManager.wifiOnly(context)?
                JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY)
            .build();
        if(scheduler.schedule(job)==JobScheduler.RESULT_FAILURE)
            PostlainLogger.warn("modules","BACKGROUND_SCHEDULE_FAILED","Android declined the periodic job");
    }
    @Override public boolean onStartJob(JobParameters params){
        PostlainModuleManager.prefetch(getApplicationContext(),()->jobFinished(params,false));
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        return false;
    }
}
