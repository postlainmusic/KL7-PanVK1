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
    static void render(ConsoleHost host) {
        final FrameLayout scene=new FrameLayout(host);
        host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        final HomeArtworkView generatedArtwork=host.mainBackground.generatedArtwork;
        final ImageView previous=host.mainBackground.previous;
        final ImageView backdrop=host.mainBackground.backdrop;

        LinearLayout hero=new LinearLayout(host);hero.setTag("postlain-home-hero");hero.setOrientation(LinearLayout.VERTICAL);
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

        HorizontalScrollView scrolling=new HorizontalScrollView(host);scrolling.setTag("postlain-home-rail");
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
        int slotW=host.ux(450),cardW=host.ux(410),cardH=host.uy(236);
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
            final int accent=Color.rgb(Math.min(255,Color.red(tint)+36),Math.min(255,Color.green(tint)+38),Math.min(255,Color.blue(tint)+60));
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

            // Icon occupies one-third. An app-defined banner or selected artwork becomes the card's cinematic surface.
            final boolean cinematicCard=!art.isEmpty()||gameBanner!=null;
            if(cinematicCard){
                ImageView cover=new ImageView(host);
                cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                if(art.isEmpty())cover.setImageDrawable(gameBanner);
                else host.loadCover(cover,art,cardW*2,false);
                card.addView(cover,new FrameLayout.LayoutParams(-1,-1));
                View coverShade=new View(host);
                coverShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x66071120,0x9e080b18,0xc008101d}));
                card.addView(coverShade,new FrameLayout.LayoutParams(-1,-1));
            }
            ImageView image=new ImageView(host);
            image.setImageDrawable(iconDrawable);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(cardW/3,cardW/3,Gravity.LEFT|Gravity.CENTER_VERTICAL);
            ip.leftMargin=host.ux(18);card.addView(image,ip);
            TextView name=host.cinematicText(game.loadLabel(host.getPackageManager()).toString(),32,true);
            name.setTextColor(cinematicCard?Color.WHITE:(Color.luminance(tint)>.42?0xff172033:Color.WHITE));
            name.setSingleLine(false);name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(cardW*5/9,-1,Gravity.RIGHT);
            np.rightMargin=host.ux(15);name.setGravity(Gravity.CENTER_VERTICAL);card.addView(name,np);
            View focusRing=new View(host){
                final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float w=getWidth(),h=getHeight(),radius=host.ux(23);
                    int red=Color.red(accent),green=Color.green(accent),blue=Color.blue(accent);
                    p.setStyle(Paint.Style.STROKE);
                    for(int k=8;k>=1;k--){
                        p.setStrokeWidth(Math.max(1,host.ux(k*2)));
                        p.setColor(Color.argb(9+(9-k)*3,red,green,blue));
                        c.drawRoundRect(host.ux(5),host.uy(5),w-host.ux(5),h-host.uy(5),radius,radius,p);
                    }
                    p.setStrokeWidth(Math.max(1,host.ux(2)));
                    p.setColor(Color.argb(245,red,green,blue));
                    c.drawRoundRect(host.ux(4),host.uy(4),w-host.ux(4),h-host.uy(4),radius,radius,p);
                    p.setStyle(Paint.Style.FILL);
                    p.setShader(new LinearGradient(0,0,w,0,
                        new int[]{0x00ffffff,0xe9eaf7ff,0x00ffffff},null,Shader.TileMode.CLAMP));
                    c.drawRect(w*.20f,0,w*.80f,Math.max(1,host.uy(3)),p);
                    c.drawRect(w*.20f,h-Math.max(1,host.uy(3)),w*.80f,h,p);
                    p.setShader(null);
                }
            };focusRing.setVisibility(View.INVISIBLE);
            slot.addView(focusRing,new FrameLayout.LayoutParams(cardW+host.ux(16),cardH+host.uy(16),Gravity.CENTER));
            View glow=new View(host){final Paint p=new Paint(3);@Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();p.setShader(new RadialGradient(w*.5f,h*.78f,w*.55f,new int[]{Color.argb(145,Color.red(accent),Color.green(accent),Color.blue(accent)),Color.argb(36,Color.red(accent),Color.green(accent),Color.blue(accent)),0x00000000},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);}};
            slot.addView(glow,0,new FrameLayout.LayoutParams(-1,-1));glow.setAlpha(0f);glows.add(glow);
            card.setId(View.generateViewId());tiles.add(card);focusRings.add(focusRing);card.setNextFocusUpId(play.getId());
            card.setOnFocusChangeListener((view,focused)->{
                if(!focused)return;
                host.cue(0);host.selected=game;
                host.mainBackground.base.setAccent(host.ambientColor(iconDrawable));host.mainBackground.atmosphere.setAccent(host.ambientColor(iconDrawable));
                generatedArtwork.setGame(iconDrawable,tint,false);
                host.mainBackground.setFallback(iconDrawable,tint,art.isEmpty()&&gameBanner==null);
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
                    target.setElevation(active?host.ux(22):0);target.setTranslationZ(active?host.ux(8):0);target.setCameraDistance(host.ux(7800));
                    target.animate().rotationY(active?-2.0f:0f).rotationX(active?1.3f:0f)
                        .alpha(active?1f:.90f).scaleX(active?1.13f:1f).scaleY(active?1.13f:1f)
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
            card.setOnKeyListener((v,key,event)->{
                if(event.getAction()==KeyEvent.ACTION_DOWN && key==KeyEvent.KEYCODE_DPAD_DOWN){
                    host.selected=game;host.showGameDetails(game);return true;
                }
                return false;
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

    static void loadHomeArtwork(ConsoleHost host, ImageView target,ImageView previous,String source) {
        Object token=new Object();target.setTag(token);
        java.util.function.Consumer<Bitmap> display=bitmap->{
            if(target.getTag()!=token||!target.isAttachedToWindow()||host.isDestroyed())return;
            target.animate().cancel();previous.animate().cancel();
            previous.setImageDrawable(target.getDrawable());previous.setAlpha(target.getAlpha());
            target.setImageBitmap(bitmap);target.setAlpha(0f);
            long duration=host.v3MotionEnabled()?350:0;
            target.animate().alpha(1f).setDuration(duration).start();
            previous.animate().alpha(0f).setDuration(duration).withEndAction(()->{if(target.getTag()==token)previous.setImageDrawable(null);}).start();
        };
        String key=source+"@1920";Bitmap cached=host.images.get(key);
        if(cached!=null){target.post(()->display.accept(cached));return;}
        host.artworkWorker.execute(()->{
            try{
                android.net.Uri uri=android.net.Uri.parse(source);
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                try(InputStream in=host.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
                o.inJustDecodeBounds=false;o.inSampleSize=1;
                while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1920)o.inSampleSize*=2;
                Bitmap b;try(InputStream in=host.getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}
                if(b!=null){host.images.put(key,b);host.runOnUiThread(()->display.accept(b));}
            }catch(IOException|RuntimeException e){android.util.Log.w("Postlain","Home artwork unavailable",e);}
        });
    
    }

    static void loadCover(ConsoleHost host, ImageView target, String source, int width, boolean fade) {
        target.setTag(source);
        String cacheKey=source+"@"+width;
        Bitmap cached=host.images.get(cacheKey);
        if(cached!=null){target.setScaleType(ImageView.ScaleType.CENTER_CROP);target.setImageBitmap(cached);target.animate().cancel();if(fade){target.setAlpha(0f);target.animate().alpha(1f).setDuration(host.v3MotionEnabled()?480:0).start();}else target.setAlpha(1f);return;}
        host.artworkWorker.execute(() -> {
            android.net.Uri uri = android.net.Uri.parse(source);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try {
                try (InputStream input = host.getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(input, null, options);
                }
                options.inJustDecodeBounds = false;
                options.inSampleSize = 1;
                while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > width * 2)
                    options.inSampleSize *= 2;
                try (InputStream input = host.getContentResolver().openInputStream(uri)) {
                    Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
                    if (bitmap == null) return;
                    host.images.put(cacheKey,bitmap);
                    host.runOnUiThread(() -> {
                        if (!source.equals(target.getTag()) || host.isDestroyed()) return;
                        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        target.setImageBitmap(bitmap);
                        if (fade) {
                            target.setAlpha(0f);
                            target.animate().alpha(1f).setDuration(host.v3MotionEnabled()?480:0).start();
                        }
                    });
                }
            } catch (IOException | RuntimeException unavailable) {
                android.util.Log.w("Postlain", "Artwork unavailable", unavailable);
            }
        });
    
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
        long restore=host.v3MotionEnabled()?350:0;
        if(homeHero!=null){homeHero.animate().cancel();homeHero.animate().alpha(1f).translationY(0)
                .setDuration(restore).start();}
        if(homeRail!=null){homeRail.animate().cancel();homeRail.animate().translationY(0)
                .setDuration(restore).start();}
        host.overlayHost.removeAllViews();host.overlayHost.setVisibility(View.GONE);host.quickOpen=false;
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
