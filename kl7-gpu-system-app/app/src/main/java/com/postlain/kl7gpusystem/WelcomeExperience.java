package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class WelcomeExperience {
    private WelcomeExperience() {}

    public static void show(Activity activity, Handler handler, boolean sound, Runnable play, Runnable done) {
        FrameLayout scene = new FrameLayout(activity);
        scene.setBackgroundResource(R.drawable.postlain_horizon);
        LinearLayout identity = new LinearLayout(activity);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(activity);
        mark.setImageResource(R.drawable.postlain_master);
        float density = activity.getResources().getDisplayMetrics().density;
        int size = Math.round(65 * density);
        identity.addView(mark, new LinearLayout.LayoutParams(size, size));
        TextView name = new TextView(activity);
        name.setText("Welcome to Postlain Launcher");
        name.setTextColor(Color.WHITE);
        name.setTextSize(20);
        name.setPadding(Math.round(12*density),0,0,0);
        name.setAlpha(0);
        identity.addView(name);
        scene.addView(identity,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        identity.setAlpha(0);
        activity.setContentView(scene);
        identity.post(() -> {
            identity.setTranslationX((identity.getWidth()-mark.getWidth())/2f);
            identity.animate().alpha(1).setDuration(240).start();
            if(sound)play.run();
            handler.postDelayed(() -> {
                identity.animate().translationX(0).setDuration(500).start();
                name.animate().alpha(1).setStartDelay(100).setDuration(400).start();
            },350);
            handler.postDelayed(() -> {
                if(!activity.isFinishing() && !activity.isDestroyed())done.run();
            },1250);
        });
    }
}
