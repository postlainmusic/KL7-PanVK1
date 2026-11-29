package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Single master P, original animation; transition never swaps the display to blank black. */
public final class WelcomeExperience {
    private WelcomeExperience() {}

    public static void show(Activity activity, Handler handler,
                            boolean sound, Runnable play, Runnable done) {
        FrameLayout scene=new FrameLayout(activity);
        GlassMotionView glass=new GlassMotionView(activity);
        glass.setWelcome(true);
        scene.addView(glass,new FrameLayout.LayoutParams(-1,-1));
        ImageView mark=new ImageView(activity);
        mark.setImageResource(R.drawable.postlain_master);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        float d=activity.getResources().getDisplayMetrics().density;
        int size=Math.round(118*d);
        scene.addView(mark,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        mark.setAlpha(0f);mark.setScaleX(.91f);mark.setScaleY(.91f);
        activity.setContentView(scene);
        scene.post(()->{
            if(activity.isFinishing()||activity.isDestroyed())return;
            mark.animate().alpha(1).scaleX(1).scaleY(1)
                    .setStartDelay(180).setDuration(700)
                    .setInterpolator(new DecelerateInterpolator()).start();
            if(sound)handler.postDelayed(play,380);
            handler.postDelayed(()->{
                if(activity.isFinishing()||activity.isDestroyed())return;
                /*
                 * Build console behind the running welcome instead of fading to a cleared window.
                 * The logo and glass remain over it until the new scene has drawn.
                 */
                ViewGroup old=(ViewGroup)scene.getParent();
                if(old!=null)old.removeView(scene);
                done.run();
                View root=activity.findViewById(android.R.id.content);
                if(root instanceof ViewGroup){
                    ViewGroup host=(ViewGroup)root;
                    host.addView(scene,new ViewGroup.LayoutParams(-1,-1));
                    scene.bringToFront();
                    scene.animate().alpha(0f).setDuration(620)
                        .withEndAction(()->{
                            glass.stop();
                            host.removeView(scene);
                        }).start();
                }else{glass.stop();}
            },1800);
        });
    }
}
