package com.postlain.kl7gpusystem;

import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

/**
 * Shared per-tab environment controller. It animates parameters in the existing
 * background shaders and procedural artwork, never a colored fullscreen overlay.
 * Every navigation resumes from the current interpolated environment.
 */
final class ConsoleTabTransition {
    private static final long ENVIRONMENT_MS=440L;
    private static final long CONTENT_DELAY_MS=160L;
    private static final long CONTENT_MS=350L;
    interface EnvironmentSink { void setEnvironment(int color,float phase,float energy); }
    private final EnvironmentSink sink;
    private final float verticalShift;
    private ValueAnimator environmentAnimator;
    private FrameLayout content;
    private String currentTab="";
    private int color=0xff345a9a;
    private float phase=0f,energy=1f;
    private boolean initialized;
    private long generation;

    ConsoleTabTransition(EnvironmentSink sink,float verticalShift){
        this.sink=sink;
        this.verticalShift=verticalShift;
    }

    boolean isCurrent(String tab){return tab!=null&&tab.equals(currentTab);}

    private int palette(String name){
        if("CINEMA".equals(name))return 0xff8150bf;  // native violet ambient light
        if("LIBRARY".equals(name))return 0xff32838a;
        if("SYSTEM".equals(name))return 0xff718293;
        return 0xff345a9a;
    }

    private float phase(String name){
        if("CINEMA".equals(name))return 1.15f;
        if("LIBRARY".equals(name))return 2.05f;
        if("SYSTEM".equals(name))return 2.90f;
        return .15f;
    }

    private float energy(String name){
        if("CINEMA".equals(name))return 1.22f;
        if("LIBRARY".equals(name))return .97f;
        if("SYSTEM".equals(name))return .72f;
        return 1f;
    }

    private static int interpolateColor(int from,int to,float t){
        int a=(int)(android.graphics.Color.alpha(from)+(android.graphics.Color.alpha(to)-android.graphics.Color.alpha(from))*t);
        int r=(int)(android.graphics.Color.red(from)+(android.graphics.Color.red(to)-android.graphics.Color.red(from))*t);
        int g=(int)(android.graphics.Color.green(from)+(android.graphics.Color.green(to)-android.graphics.Color.green(from))*t);
        int b=(int)(android.graphics.Color.blue(from)+(android.graphics.Color.blue(to)-android.graphics.Color.blue(from))*t);
        return android.graphics.Color.argb(a,r,g,b);
    }

    private void stop(){
        ++generation;
        if(environmentAnimator!=null){
            environmentAnimator.cancel();
            environmentAnimator=null;
        }
        if(content!=null){content.animate().cancel();content.setTranslationY(0f);}
    }

    void cancel(){stop();content=null;}

    void enter(String target,FrameLayout stage,boolean allowMotion,boolean changing){
        stop();
        final long token=generation;
        content=stage;
        currentTab=target;
        int toColor=palette(target);
        float toPhase=phase(target),toEnergy=energy(target);
        // Source environment is held as fields so new input during transition
        // starts from the exact current visual state, not the previous tab.
        if(!initialized || !allowMotion || !changing){
            color=toColor;phase=toPhase;energy=toEnergy;
            sink.setEnvironment(color,phase,energy);
            initialized=true;
            stage.setAlpha(1f);stage.setTranslationY(0f);
            return;
        }

        final int fromColor=color;
        final float fromPhase=phase,fromEnergy=energy;
        environmentAnimator=ValueAnimator.ofFloat(0f,1f);
        environmentAnimator.setDuration(ENVIRONMENT_MS);
        environmentAnimator.setInterpolator(new DecelerateInterpolator());
        environmentAnimator.addUpdateListener(animation->{
            if(token!=generation)return;
            float p=(float)animation.getAnimatedValue();
            color=interpolateColor(fromColor,toColor,p);
            phase=fromPhase+(toPhase-fromPhase)*p;
            energy=fromEnergy+(toEnergy-fromEnergy)*p;
            sink.setEnvironment(color,phase,energy);
        });
        environmentAnimator.start();

        // Content waits until the environment is visibly changing. Repeated
        // L1/R1 presses cancel the previous reveal, with no stale callbacks.
        stage.setAlpha(0f);
        stage.setTranslationY(verticalShift);
        stage.animate().alpha(1f).translationY(0f)
            .setStartDelay(CONTENT_DELAY_MS).setDuration(CONTENT_MS)
            .setInterpolator(new DecelerateInterpolator()).start();
    }
}
