package com.postlain.kl7gpusystem;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.graphics.Color;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

/**
 * Shared tab transition engine, independent of content modules and native GPU drivers.
 * The persistent MainBackground is never recreated between tab switches.
 * Animations are interruptible: each new navigation cancels the previous reveal.
 */
final class ConsoleTabTransition {
    private static final long COLOR_MS=390L;
    private static final long REVEAL_DELAY_MS=170L;
    private static final long REVEAL_MS=360L;
    private static final int HOME=0xff345a9a;
    private static final int CINEMA=0xff7944b6;
    private static final int LIBRARY=0xff287d82;
    private static final int SYSTEM=0xff6c7789;
    private final ConsoleHost host;
    private final MainBackground background;
    private ValueAnimator colorAnimator;
    private FrameLayout stage;
    private String currentTab="";
    private long generation;
    private int currentColor=HOME;

    ConsoleTabTransition(ConsoleHost host,MainBackground background){
        this.host=host;this.background=background;
    }

    boolean isCurrent(String name){return name!=null&&name.equals(currentTab);}

    private int palette(String tab){
        if("CINEMA".equals(tab))return CINEMA;
        if("LIBRARY".equals(tab))return LIBRARY;
        if("SYSTEM".equals(tab))return SYSTEM;
        return HOME;
    }

    private void stopRunning(){
        generation++;
        if(colorAnimator!=null){colorAnimator.cancel();colorAnimator=null;}
        if(stage!=null){stage.animate().cancel();stage.setTranslationY(0f);}
        background.tabTint.animate().cancel();
        background.setTranslationX(0f);
        background.setTranslationY(0f);
        background.animate().cancel();
    }

    void cancel(){stopRunning();stage=null;}

    void enter(String target,FrameLayout content,boolean motionEnabled,boolean changing){
        stopRunning();
        final long token=generation;
        stage=content;
        currentTab=target;
        final int next=palette(target);
        if(!motionEnabled){
            currentColor=next;
            background.tabTint.setBackgroundColor(next);
            background.tabTint.setAlpha("HOME".equals(target)?.16f:.27f);
            content.setAlpha(1f);
            content.setTranslationY(0f);
            return;
        }
        // Color shift starts before any content reveal. The previous tint is
        // retained so repeated R1/L1 presses continue smoothly, never flash black.
        final int from=currentColor;
        final float fromOpacity=background.tabTint.getAlpha();
        final float opacity="HOME".equals(target)?.16f:.27f;
        background.tabTint.setBackgroundColor(from);
        colorAnimator=ValueAnimator.ofFloat(0f,1f);
        colorAnimator.setDuration(COLOR_MS);
        colorAnimator.setInterpolator(new DecelerateInterpolator());
        colorAnimator.addUpdateListener(a->{
            if(token!=generation)return;
            float p=(float)a.getAnimatedValue();
            currentColor=(Integer)ArgbEvaluator.getInstance().evaluate(p,from,next);
            background.tabTint.setBackgroundColor(currentColor);
            background.tabTint.setAlpha(fromOpacity+(opacity-fromOpacity)*p);
        });
        colorAnimator.start();

        // Parallax uses transform-only animation on the existing background.
        if(changing){
            float drift=host.ux(14);
            background.setTranslationX(-drift);
            background.setTranslationY(host.uy(6));
            background.animate().translationX(0f).translationY(0f)
                .setDuration(540).setInterpolator(new DecelerateInterpolator()).start();
        }

        // The screen is built once. Its reveal is delayed until the palette
        // change is visible; never schedule a stale completion callback.
        content.setAlpha(changing?0f:1f);
        content.setTranslationY(changing?host.uy(13):0f);
        if(changing){
            content.animate().alpha(1f).translationY(0f)
                .setStartDelay(REVEAL_DELAY_MS).setDuration(REVEAL_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
        }
    }
}
