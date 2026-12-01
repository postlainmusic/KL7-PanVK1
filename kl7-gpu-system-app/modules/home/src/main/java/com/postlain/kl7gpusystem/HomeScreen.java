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

/** Separate HOME presentation. Navigation and lifecycle remain owned by ConsoleHost. */
final class HomeScreen {
    private HomeScreen() {}
    static void render(ConsoleHost host){
        FrameLayout scene=new FrameLayout(host);
        scene.setClipChildren(false);scene.setClipToPadding(false);
        host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        ImageView backdrop=((MainBackground)host.mainBackground.view()).backdrop,previous=((MainBackground)host.mainBackground.view()).previous;
        HomeArtworkView ambient=((MainBackground)host.mainBackground.view()).generatedArtwork;
        LinearLayout hero=new LinearLayout(host);
        hero.setTag("postlain-home-hero");hero.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams heroParams=new FrameLayout.LayoutParams(host.ux(1100),host.uy(420),Gravity.TOP|Gravity.LEFT);
        heroParams.leftMargin=host.ux(host.experienceConfig.homeHeroLeft);heroParams.topMargin=host.uy(host.experienceConfig.homeHeroTop);scene.addView(hero,heroParams);
        TextView eyebrow=host.cinematicText(host.L("home.selected"),22,false);
        eyebrow.setTextColor(0xffaabfdf);eyebrow.setLetterSpacing(.24f);
        hero.addView(eyebrow,new LinearLayout.LayoutParams(-1,host.uy(52)));
        TextView title=host.cinematicText(host.L("home.collection"),host.experienceConfig.homeHeroTitleSize,false);
        title.setTag("postlain-home-title");
        title.setLetterSpacing(.13f);title.setShadowLayer(host.ux(22),0,host.uy(3),0x8b050915);
        hero.addView(title,new LinearLayout.LayoutParams(-1,host.uy(112)));
        TextView meta=host.cinematicText(host.L("home.platform"),27,false);
        meta.setTextColor(0xffb8c9df);hero.addView(meta,new LinearLayout.LayoutParams(-1,host.uy(50)));
        LinearLayout actions=new LinearLayout(host);actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,host.uy(103));
        ap.topMargin=host.uy(16);hero.addView(actions,ap);
        TextView play=host.v3Action("▶  "+host.L("home.play"),true);play.setId(View.generateViewId());
        actions.addView(play,new LinearLayout.LayoutParams(host.ux(245),host.uy(80)));
        TextView more=host.v3Action("···",false);
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(host.ux(94),host.uy(80));
        mp.leftMargin=host.ux(20);actions.addView(more,mp);
        List<ResolveInfo> games=host.selectedApps();
        if(games.isEmpty()){
            play.setText(host.L("home.add"));play.setOnClickListener(v->host.showAndroidAppPicker());
            more.setVisibility(View.GONE);HomeMotionEngine.clear(host);
            ((MainBackground)host.mainBackground.view()).setFallback(null,0xff26324e,false);
            TextView empty=host.cinematicText(host.L("home.empty"),32,false);
            empty.setTextColor(0xffa4b7d4);
            FrameLayout.LayoutParams ep=new FrameLayout.LayoutParams(host.ux(1100),host.uy(86),Gravity.BOTTOM|Gravity.LEFT);
            ep.leftMargin=host.ux(125);ep.bottomMargin=host.uy(200);scene.addView(empty,ep);
            return;
        }
        HorizontalScrollView scroll=new HorizontalScrollView(host);
        scroll.setTag("postlain-home-rail");
        // Clip the horizontally scrolled contents at the display edge. Focus strokes stay
        // inside each tile's own safe padding; no offscreen icons may bleed into the hero.
        scroll.setClipChildren(true);scroll.setClipToPadding(true);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        // D-pad / analog owns edge-push scrolling, not ScrollView focus-follow or touch flings.
        scroll.setSmoothScrollingEnabled(true);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,host.uy(host.experienceConfig.homeRailHeight),Gravity.BOTTOM);
        sp.bottomMargin=host.uy(host.experienceConfig.homeRailBottom);scene.addView(scroll,sp);
        LinearLayout rail=new LinearLayout(host);rail.setGravity(Gravity.CENTER_VERTICAL);
        rail.setClipChildren(false);rail.setClipToPadding(false);
        final int railStart=host.ux(host.experienceConfig.homeRailStart);
        final int step=host.ux(host.experienceConfig.homeRailStep);
        final int railTail=host.ux(host.experienceConfig.homeRailTail);
        rail.setPadding(railStart,host.uy(host.experienceConfig.homeRailTopPadding),railTail,host.uy(host.experienceConfig.homeRailBottomPadding));
        // 75% of the last tile may be occupied by a peek; reserve 25% as an affordance.
        final int[] activeIndex={0},scrollOffset={0};
        final int[] visibleCount={1};
        final boolean[] railReady={false};
        final Runnable[] updateOffset={null};
        scroll.addView(rail,new HorizontalScrollView.LayoutParams(-2,-1));
        HomeCardRenderer.Tile[] tiles=new HomeCardRenderer.Tile[games.size()];
        int initial=0;
        String preferred=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getString("focused_game","");
        for(int i=0;i<games.size();i++){
            final int index=i;ResolveInfo game=games.get(i);
            String pkg=game.activityInfo.packageName;if(preferred.equals(pkg))initial=i;
            Drawable icon=game.loadIcon(host.getPackageManager());
            Drawable banner=game.activityInfo.loadBanner(host.getPackageManager());
            if(banner==null)banner=game.activityInfo.applicationInfo.loadBanner(host.getPackageManager());
            final Drawable gameBanner=banner;
            String artwork=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getString("hero_art_"+pkg,"");
            final int tint=HomeColorEngine.edge(icon);
            HomeCardRenderer.Tile tile=HomeCardRenderer.build(host,game,icon,banner,artwork,host.ux(com.postlain.experience.ExperienceTokens.HOME_CARD_WIDTH),host.uy(com.postlain.experience.ExperienceTokens.HOME_CARD_HEIGHT));
            tiles[i]=tile;rail.addView(tile.slot,new LinearLayout.LayoutParams(host.ux(com.postlain.experience.ExperienceTokens.HOME_SLOT_WIDTH),host.uy(com.postlain.experience.ExperienceTokens.HOME_SLOT_HEIGHT)));
            FrameLayout card=tile.card;card.setId(View.generateViewId());card.setNextFocusUpId(play.getId());
            host.homeCards.add(card);
            card.setOnFocusChangeListener((view,focused)->{
                if(!focused)return;
                activeIndex[0]=index;
                if(railReady[0]&&updateOffset[0]!=null)updateOffset[0].run();
                host.cue(0);host.selected=game;play.setNextFocusDownId(card.getId());
                ambient.setGame(icon,tint,false);
                int hue=HomeColorEngine.accent(tint);
                ((MainBackground)host.mainBackground.view()).base.setAccent(hue);
                ((MainBackground)host.mainBackground.view()).atmosphere.setAccent(hue);
                boolean hasArtwork=!artwork.isEmpty()||gameBanner!=null;
                ((MainBackground)host.mainBackground.view()).atmosphere.setArtworkPresent(hasArtwork);
                ((MainBackground)host.mainBackground.view()).setFallback(icon,tint,!hasArtwork);
                title.setText(game.loadLabel(host.getPackageManager()).toString().toUpperCase(Locale.ROOT));
                meta.setText(host.L("home.platform")+"  ·  "+(host.isGame(game)?host.L("library.game"):host.L("library.app")));
                play.setOnClickListener(v->host.launch(game));
                more.setOnClickListener(v->host.showHomeOptions(game));
                HomeMotionEngine.transition(host,hero,tiles,index);
                host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).edit().putString("focused_game",pkg).apply();
                if(!artwork.isEmpty())host.loadHomeArtwork(backdrop,previous,artwork);
                else if(gameBanner!=null)HomeMotionEngine.banner(host,gameBanner);
                else HomeMotionEngine.clear(host);
                // Deliberately no center-locked smoothScrollTo here.
            });
            card.setOnClickListener(v->{if(host.selected==game)host.launch(game);else card.requestFocus();});
            card.setOnLongClickListener(v->{host.selected=game;host.showGameDetails(game);return true;});
            card.setOnKeyListener((v,key,event)->{
                if(event.getAction()==KeyEvent.ACTION_DOWN&&key==KeyEvent.KEYCODE_DPAD_DOWN){
                    host.selected=game;host.showGameDetails(game);return true;
                }return false;
            });
        }
        for(int i=0;i<tiles.length;i++){
            tiles[i].card.setNextFocusLeftId(tiles[com.postlain.experience.ExperienceFocus.move(tiles.length,tiles.length,i,com.postlain.experience.ExperienceFocus.Direction.LEFT)].card.getId());
            tiles[i].card.setNextFocusRightId(tiles[com.postlain.experience.ExperienceFocus.move(tiles.length,tiles.length,i,com.postlain.experience.ExperienceFocus.Direction.RIGHT)].card.getId());
        }
        final int selectedIndex=initial;
        activeIndex[0]=selectedIndex;
        updateOffset[0]=()->{
            // Full tiles are safe. A partial peek is never counted as visible.
            int viewport=Math.max(1,scroll.getWidth()-railStart-railTail);
            visibleCount[0]=com.postlain.experience.ExperienceFocus.visibleCount(viewport,step);
            int first=com.postlain.experience.ExperienceFocus.edgeFirst(tiles.length,visibleCount[0],scrollOffset[0],activeIndex[0]);
            if(first!=scrollOffset[0]){
                scrollOffset[0]=first;
                final int target=first*step;
                if(host.v3MotionEnabled())scroll.smoothScrollTo(target,0);
                else scroll.scrollTo(target,0);
            }
        };
        // Avoid Android's focus-follow center-scroll. The rail only shifts past its safe edge.
        scroll.setOnFocusChangeListener((v,focused)->{});
        play.setNextFocusDownId(tiles[selectedIndex].card.getId());
        scroll.post(()->{
            railReady[0]=true;
            tiles[selectedIndex].card.requestFocus();
            updateOffset[0].run();
        });
    }

    static void loadHomeArtwork(ConsoleHost host,ImageView target,ImageView previous,String source){
        final Object token=new Object();target.setTag(token);
        host.artworkWorker.execute(()->{
            Bitmap bitmap=HomeArtworkCache.decode(host,source,Math.max(1920,host.getResources().getDisplayMetrics().widthPixels));
            if(bitmap==null){host.runOnUiThread(()->{
                if(!host.isDestroyed()&&target.getTag()==token){
                    HomeMotionEngine.clear(host);
                    ((MainBackground)host.mainBackground.view()).atmosphere.setArtworkPresent(false);
                    ((MainBackground)host.mainBackground.view()).setFallback(null,0xff334569,true);
                }
            });return;}
            host.runOnUiThread(()->{
                if(host.isDestroyed()||target.getTag()!=token||!target.isAttachedToWindow())return;
                target.animate().cancel();previous.animate().cancel();
                previous.setImageDrawable(target.getDrawable());previous.setAlpha(target.getAlpha());
                target.setScaleType(ImageView.ScaleType.CENTER_CROP);target.setImageBitmap(bitmap);target.setAlpha(0f);
                target.animate().alpha(1f).setDuration(host.v3MotionEnabled()?630:0).start();
                previous.animate().alpha(0f).setDuration(host.v3MotionEnabled()?630:0).start();
            });
        });
    }
    static void loadCover(ConsoleHost host,ImageView target,String source,int width,boolean fade){
        HomeArtworkCache.load(host,target,source,width,fade);
    }

    static void showHomeOptions(ConsoleHost host, ResolveInfo game) {
        GameHub.showOptions(host,game);
    }

    static void openHomeOverlay(ConsoleHost host) {
        if(host.quickOpen)host.closeHomeOverlay();
        host.quickReturn=host.getCurrentFocus();host.quickOpen=true;
        host.stage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        host.nav.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        host.overlayHost.removeAllViews();host.overlayHost.setVisibility(View.VISIBLE);
        View dim=new View(host);dim.setBackgroundColor(0xba050a16);
        host.overlayHost.addView(dim,new FrameLayout.LayoutParams(-1,-1));
        dim.setOnClickListener(v->host.closeHomeOverlay());
    
    }

    static void closeHomeOverlay(ConsoleHost host) {
        if(!host.quickOpen)return;
        View homeHero=host.stage==null?null:host.stage.findViewWithTag("postlain-home-hero");
        View homeRail=host.stage==null?null:host.stage.findViewWithTag("postlain-home-rail");
        if(homeHero!=null){homeHero.animate().cancel();homeHero.setAlpha(1f);homeHero.setTranslationY(0f);}
        if(homeRail!=null){homeRail.animate().cancel();homeRail.setAlpha(1f);homeRail.setTranslationY(0f);}
        host.overlayHost.animate().cancel();
        host.overlayHost.removeAllViews();host.overlayHost.setAlpha(1f);
        host.overlayHost.setVisibility(View.GONE);host.quickOpen=false;
        if(host.homeFooter!=null){
            host.homeFooter.animate().cancel();host.homeFooter.setAlpha(1f);host.homeFooter.setTranslationY(0f);
            if(host.homeFooter instanceof TextView)((TextView)host.homeFooter).setText("✥  Navigate       ⓧ  Select       ◯  Back       □  Options       △  Details       L1 / R1  Tabs");
        }
        host.stage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        host.nav.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if(host.quickReturn!=null&&host.quickReturn.isAttachedToWindow())host.quickReturn.requestFocus();
        host.quickReturn=null;
    
    }

    static LinearLayout homeSheet(ConsoleHost host, String title,int w) {
        LinearLayout sheet=new LinearLayout(host);sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(host.ux(40),host.uy(20),host.ux(40),host.uy(24));
        sheet.setBackground(host.v3Glass(0xec3c5371,0xf80c1729,0x8898bce5,24));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(host.ux(w),-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin=host.uy(80);host.overlayHost.addView(sheet,lp);
        TextView heading=host.cinematicText(title,32,true);
        sheet.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(73)));
        sheet.setTranslationY(host.uy(400));sheet.animate().translationY(0).setDuration(host.v3MotionEnabled()?380:0).start();
        return sheet;
    
    }

    static void homeAction(ConsoleHost host, LinearLayout parent,String title,String subtitle,Runnable action) {
        LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(host.ux(17),0,host.ux(12),0);
        row.setBackground(host.v3Glass(0x19384b69,0x17121c30,0,11));
        TextView label=host.cinematicText(title,26,true);row.addView(label,new LinearLayout.LayoutParams(-1,host.uy(38)));
        TextView detail=host.cinematicText(subtitle,19,false);detail.setTextColor(0xffb0c3da);
        row.addView(detail,new LinearLayout.LayoutParams(-1,host.uy(30)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.uy(80));lp.bottomMargin=host.uy(6);parent.addView(row,lp);
        row.setFocusable(true);row.setClickable(true);
        row.setOnClickListener(v->{host.cue(1);action.run();});
        row.setOnFocusChangeListener((v,f)->{if(f)host.cue(0);row.setBackground(host.v3Glass(f?0x9c607ba3:0x19384b69,0x17121c30,f?0xffd5eaff:0,11));});
    
    }

    static void showGameDetails(ConsoleHost host, ResolveInfo game) {
        GameHub.showHub(host,game);
    }

}
