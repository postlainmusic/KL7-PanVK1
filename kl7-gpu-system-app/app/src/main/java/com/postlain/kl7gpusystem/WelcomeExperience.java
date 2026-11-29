package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Minimal animated console ident. No labels, bars, or fake boot status. */
public final class WelcomeExperience {
    private WelcomeExperience() {}

    public static void show(Activity activity, Handler handler,
                            boolean sound, Runnable play, Runnable done) {
        FrameLayout scene = new FrameLayout(activity);
        GlassMotionView glass = new GlassMotionView(activity);
        glass.setWelcome(true);
        scene.addView(glass,new FrameLayout.LayoutParams(-1,-1));
        ImageView mark = new ImageView(activity);
        mark.setImageResource(R.drawable.postlain_master);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        float d = activity.getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams centered = new FrameLayout.LayoutParams(
                Math.round(120*d),Math.round(120*d),Gravity.CENTER);
        scene.addView(mark,centered);
        scene.setAlpha(1f);
        mark.setAlpha(0f);
        mark.setScaleX(.94f);
        mark.setScaleY(.94f);
        activity.setContentView(scene);
        scene.post(() -> {
            if(activity.isFinishing() || activity.isDestroyed())return;
            mark.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setStartDelay(180).setDuration(680).start();
            if(sound)handler.postDelayed(play,350);
            handler.postDelayed(() -> {
                if(activity.isFinishing() || activity.isDestroyed())return;
                scene.animate().alpha(0f).setDuration(550).withEndAction(() -> {
                    glass.stop();
                    if(!activity.isFinishing() && !activity.isDestroyed())done.run();
                }).start();
            },1650);
        });
    }
}
