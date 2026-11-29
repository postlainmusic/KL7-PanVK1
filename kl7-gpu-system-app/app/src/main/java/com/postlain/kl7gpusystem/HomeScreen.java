package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import android.media.AudioTrack;
import android.media.AudioFormat;
import android.media.AudioAttributes;
import java.util.*;
import java.io.*;

/** Separate HOME presentation. Navigation and lifecycle remain owned by MainActivity. */
final class HomeScreen {
    private HomeScreen() {}
    static void render(MainActivity host) {
        final FrameLayout scene=new FrameLayout(host);
        host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        final HomeGlass base=new HomeGlass(host,host.v3MotionEnabled(),false);
        scene.addView(base,new FrameLayout.LayoutParams(-1,-1));
        final HomeArtworkView generatedArtwork=new HomeArtworkView(host,host.v3MotionEnabled());
        scene.addView(generatedArtwork,new FrameLayout.LayoutParams(-1,-1));
        final ImageView previous=new ImageView(host);previous.setScaleType(ImageView.ScaleType.CENTER_CROP);scene.addView(previous,new FrameLayout.LayoutParams(-1,-1));
        final ImageView backdrop=new ImageView(host);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(host);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xf308101d,0xb8081427,0x0006101e}));
        scene.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        View bottom=new View(host);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{0xf3060c19,0x60122036,0x000a1020}));
        scene.addView(bottom,new FrameLayout.LayoutParams(-1,-1));
        HomeGlass atmosphere=new HomeGlass(host,host.v3MotionEnabled(),true);scene.addView(atmosphere,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout hero=new LinearLayout(host);hero.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(host.ux(1000),host.uy(390),Gravity.TOP|Gravity.LEFT);
        hp.leftMargin=host.ux(125);hp.topMargin=host.uy(180);scene.addView(hero,hp);
        TextView tag=host.cinematicText("SELECTED GAME",23,false);tag.setLetterSpacing(.22f);tag.setTextColor(0xffb9cbe2);hero.addView(tag,new LinearLayout.LayoutParams(-1,host.uy(48)));
        TextView title=host.cinematicText("Your collection",64,false);title.setLetterSpacing(.06f);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hero.addView(title,new LinearLayout.LayoutParams(-1,host.uy(88)));
        TextView meta=host.cinematicText("Android",28,false);meta.setTextColor(0xffa6b6ce);hero.addView(meta,new LinearLayout.LayoutParams(-1,host.uy(48)));
        LinearLayout actions=new LinearLayout(host);actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,host.uy(105));
        ap.topMargin=host.uy(12);hero.addView(actions,ap);
        TextView play=host.v3Action("▶  Play",true);play.setId(View.generateViewId());
        actions.addView(play,new LinearLayout.LayoutParams(host.ux(245),host.uy(76)));
        TextView details=host.v3Action("···",false);
        LinearLayout.LayoutParams detailsLp=new LinearLayout.LayoutParams(host.ux(92),host.uy(76));
        detailsLp.leftMargin=host.ux(22);actions.addView(details,detailsLp);

        List<ResolveInfo> games=host.selectedApps();
        if(games.isEmpty()){
            play.setText("+ Add game");
            play.setOnClickListener(v->host.showAndroidAppPicker());
            details.setVisibility(View.GONE);
            TextView empty=host.cinematicText("Build your collection",34,false);
            FrameLayout.LayoutParams ep=new FrameLayout.LayoutParams(host.ux(1000),host.uy(130),Gravity.BOTTOM|Gravity.LEFT);
            ep.leftMargin=host.ux(125);ep.bottomMargin=host.uy(160);scene.addView(empty,ep);
            return;
        }

        HorizontalScrollView scrolling=new HorizontalScrollView(host);
        scrolling.setClipChildren(false);scrolling.setClipToPadding(false);
        scrolling.setHorizontalScrollBarEnabled(false);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,host.uy(365),Gravity.BOTTOM);
        sp.bottomMargin=host.uy(125);scene.addView(scrolling,sp);
        LinearLayout rail=new LinearLayout(host);
        rail.setGravity(Gravity.CENTER_VERTICAL);rail.setClipChildren(false);rail.setClipToPadding(false);
        rail.setPadding(host.ux(108),host.uy(30),host.ux(1450),host.uy(38));
        scrolling.addView(rail);
        ArrayList<FrameLayout> tiles=new ArrayList<>();
        ArrayList<View> focusRings=new ArrayList<>();
        ArrayList<View> reflections=new ArrayList<>();ArrayList<View> glows=new ArrayList<>();
        int slotW=host.ux(410),cardW=host.ux(380),cardH=host.uy(218);
        String preferred=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getString("focused_game","");
        int initial=0;
        for(int i=0;i<games.size();i++){
            ResolveInfo game=games.get(i);
            String pkg=game.activityInfo.packageName;
            if(pkg.equals(preferred))initial=i;
            final android.graphics.drawable.Drawable iconDrawable=game.loadIcon(host.getPackageManager());
            String art=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getString("hero_art_"+pkg,"");
            FrameLayout slot=new FrameLayout(host);slot.setClipChildren(false);slot.setClipToPadding(false);
            rail.addView(slot,new LinearLayout.LayoutParams(slotW,host.uy(276)));
            final int tint=host.iconEdgeColor(iconDrawable);
            Drawable banner=game.activityInfo.loadBanner(host.getPackageManager());
            if(banner==null)banner=game.activityInfo.applicationInfo.loadBanner(host.getPackageManager());
            final Drawable gameBanner=banner;
            final FrameLayout[] reflectedCard=new FrameLayout[1];
            View reflection=new View(host){
                final Paint mask=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    FrameLayout source=reflectedCard[0];if(source==null||source.getWidth()==0)return;
                    int layer=c.saveLayer(0,0,getWidth(),getHeight(),null);
                    c.save();c.translate((getWidth()-source.getWidth()*1.12f)/2f,0);
                    c.scale(1.12f,-.42f);c.translate(0,-source.getHeight());source.draw(c);c.restore();
                    mask.setShader(new LinearGradient(0,0,0,getHeight(),new int[]{0x55ffffff,0x16ffffff,0x00ffffff},new float[]{0f,.45f,1f},Shader.TileMode.CLAMP));
                    mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));c.drawRect(0,0,getWidth(),getHeight(),mask);
                    mask.setXfermode(null);c.restoreToCount(layer);
                }
            };
            FrameLayout.LayoutParams rp=new FrameLayout.LayoutParams(host.ux(390),host.uy(100),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);rp.bottomMargin=-host.uy(48);slot.addView(reflection,rp);reflection.setAlpha(0f);reflections.add(reflection);
            FrameLayout card=new FrameLayout(host);card.setClipChildren(false);
            card.setFocusable(true);card.setFocusableInTouchMode(true);card.setClickable(true);
            card.setContentDescription(game.loadLabel(host.getPackageManager()));
            card.setBackground(host.adaptiveCard(iconDrawable,false));
            card.setClipToOutline(true);reflectedCard[0]=card;
            slot.addView(card,new FrameLayout.LayoutParams(cardW,cardH,Gravity.CENTER));

            ImageView image=new ImageView(host);
            {
                image.setImageDrawable(iconDrawable);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(cardW/3,cardW/3,Gravity.LEFT|Gravity.CENTER_VERTICAL);ip.leftMargin=host.ux(11);card.addView(image,ip);
                TextView name=host.cinematicText(game.loadLabel(host.getPackageManager()).toString(),28,false);name.setTextColor(Color.luminance(tint)>.42?0xff172033:Color.WHITE);name.setSingleLine(false);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(cardW*5/9,-1,Gravity.RIGHT);np.rightMargin=host.ux(14);name.setGravity(Gravity.CENTER_VERTICAL);card.addView(name,np);
            }/* Android apps retain their icon even when hero artwork is available. */
            if(false){
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setClipToOutline(true);
                card.addView(image,new FrameLayout.LayoutParams(-1,-1));
                if(art.isEmpty())image.setImageDrawable(gameBanner);
                else host.loadCover(image,art,cardW*2,false);
                View coverShade=new View(host);
                coverShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xaa07101c,0x0007101c}));
                card.addView(coverShade,new FrameLayout.LayoutParams(-1,-1));
                TextView coverTitle=host.cinematicText(game.loadLabel(host.getPackageManager()).toString(),26,true);
                coverTitle.setGravity(Gravity.BOTTOM);coverTitle.setPadding(host.ux(16),0,host.ux(12),host.uy(14));
                card.addView(coverTitle,new FrameLayout.LayoutParams(-1,-1));
            }
            View focusRing=new View(host){
                final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float w=getWidth(),h=getHeight(),radius=host.ux(23);
                    int red=Math.max(115,Color.red(tint)),green=Math.max(135,Color.green(tint)),blue=Math.max(165,Color.blue(tint));
                    p.setStyle(Paint.Style.STROKE);
                    for(int k=8;k>=1;k--){
                        p.setStrokeWidth(Math.max(1,host.ux(k*2)));
                        p.setColor(Color.argb(9+(9-k)*3,red,green,blue));
                        c.drawRoundRect(host.ux(5),host.uy(5),w-host.ux(5),h-host.uy(5),radius,radius,p);
                    }
                    p.setStrokeWidth(Math.max(1,host.ux(2)));
                    p.setColor(0xffdfedff);
                    c.drawRoundRect(host.ux(4),host.uy(4),w-host.ux(4),h-host.uy(4),radius,radius,p);
                    p.setStyle(Paint.Style.FILL);
                    p.setShader(new LinearGradient(0,0,w,0,
                        new int[]{0x00ffffff,0xffeaf7ff,0x00ffffff},null,Shader.TileMode.CLAMP));
                    c.drawRect(w*.20f,0,w*.80f,Math.max(1,host.uy(3)),p);
                    c.drawRect(w*.20f,h-Math.max(1,host.uy(3)),w*.80f,h,p);
                    p.setShader(null);
                }
            };focusRing.setVisibility(View.INVISIBLE);
            slot.addView(focusRing,new FrameLayout.LayoutParams(cardW+host.ux(16),cardH+host.uy(16),Gravity.CENTER));
            View glow=new View(host){final Paint p=new Paint(3);@Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();p.setShader(new RadialGradient(w*.5f,h*.78f,w*.55f,new int[]{0x777b91ff,0x227b91ff,0x007b91ff},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);}};
            slot.addView(glow,0,new FrameLayout.LayoutParams(-1,-1));glow.setAlpha(0f);glows.add(glow);
            card.setId(View.generateViewId());tiles.add(card);focusRings.add(focusRing);card.setNextFocusUpId(play.getId());
            card.setOnFocusChangeListener((view,focused)->{
                if(!focused)return;
                host.cue(0);host.selected=game;
                base.setAccent(host.ambientColor(iconDrawable));atmosphere.setAccent(host.ambientColor(iconDrawable));
                generatedArtwork.setGame(iconDrawable,tint,false);
                title.setText(game.loadLabel(host.getPackageManager()));
                meta.setText("ANDROID  ·  "+(host.isGame(game)?"GAME":"APPLICATION"));
                if(host.v3MotionEnabled()){for(int k=0;k<hero.getChildCount();k++){View child=hero.getChildAt(k);child.animate().cancel();child.setAlpha(.25f);child.setTranslationX(-host.ux(18));child.animate().alpha(1f).translationX(0).setStartDelay(k*40L).setDuration(340).start();}}
                play.setOnClickListener(v->host.launch(game));
                details.setOnClickListener(v->host.showHomeOptions(game));
                for(int j=0;j<tiles.size();j++){
                    FrameLayout target=tiles.get(j);
                    boolean active=target==card;glows.get(j).animate().alpha(active?1f:0f).setDuration(host.v3MotionEnabled()?300:0).start();
                    focusRings.get(j).setVisibility(active?View.VISIBLE:View.INVISIBLE);focusRings.get(j).setScaleX(active?1.10f:1f);focusRings.get(j).setScaleY(active?1.10f:1f);reflections.get(j).invalidate();reflections.get(j).animate().alpha(active?.55f:0f).setDuration(host.v3MotionEnabled()?300:0).start();
                    target.animate().cancel();
                    target.setElevation(active?host.ux(22):0);target.setTranslationZ(active?host.ux(8):0);target.animate().alpha(active?1f:.88f).scaleX(active?1.10f:1f).scaleY(active?1.10f:1f)
                        .setDuration(host.v3MotionEnabled()?250:0)
                        .setInterpolator(new android.view.animation.PathInterpolator(.22f,1f,.36f,1f)).start();
                }
                host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).edit().putString("focused_game",pkg).apply();
                backdrop.animate().cancel();previous.animate().cancel();
                if(art.isEmpty()&&gameBanner!=null){
                    previous.setImageDrawable(backdrop.getDrawable());previous.setAlpha(backdrop.getAlpha());
                    backdrop.setTag(null);backdrop.setImageDrawable(gameBanner);backdrop.setAlpha(0f);
                    backdrop.animate().alpha(1f).setDuration(host.v3MotionEnabled()?350:0).start();
                    previous.animate().alpha(0f).setDuration(host.v3MotionEnabled()?350:0).start();
                }else if(art.isEmpty()){
                    backdrop.setTag("");backdrop.animate().alpha(0f).setDuration(host.v3MotionEnabled()?350:0).withEndAction(()->{if("".equals(backdrop.getTag()))backdrop.setImageDrawable(null);}).start();
                    previous.animate().alpha(0f).setDuration(host.v3MotionEnabled()?350:0).start();
                }else{
                    host.loadHomeArtwork(backdrop,previous,art);
                }
                scrolling.post(()->scrolling.smoothScrollTo(Math.max(0,slot.getLeft()-(scrolling.getWidth()-slot.getWidth())/2),0));
            });
            card.setOnClickListener(v->{if(host.selected==game)host.launch(game);else card.requestFocus();});
            card.setOnLongClickListener(v->{host.selected=game;host.showGameDetails(game);return true;});
            host.homeCards.add(card);
        }
        for(int j=0;j<tiles.size();j++){View card=tiles.get(j);card.setNextFocusLeftId(tiles.get(Math.max(0,j-1)).getId());card.setNextFocusRightId(tiles.get(Math.min(tiles.size()-1,j+1)).getId());}
        if(!tiles.isEmpty())play.setNextFocusDownId(tiles.get(initial).getId());
        final int chosen=initial;
        scrolling.post(()->{
            if(chosen<tiles.size())tiles.get(chosen).requestFocus();
        });
    
    }
}
