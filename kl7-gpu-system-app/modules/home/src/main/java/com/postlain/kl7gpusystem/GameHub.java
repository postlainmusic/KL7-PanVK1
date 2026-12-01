package com.postlain.kl7gpusystem;

import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Native, controller-first Game Hub. Intentionally lives above the shared persistent
 * background, not in an Android Dialog. Only transforms/alpha are animated.
 */
final class GameHub {
    private GameHub() {}
    private static android.graphics.Bitmap glassSnapshot;
    private static final String HUB = "postlain-gamehub";
    private static final String DRAWER = "postlain-options-drawer";
    private static final PathInterpolator EASE = new PathInterpolator(.22f,1f,.36f,1f);

    static boolean isOpen(FeatureHost h) {
        return h.featureOverlayHost() != null && h.featureOverlayHost().findViewWithTag(HUB) != null;
    }
    static boolean hasDrawer(FeatureHost h) {
        return h.featureOverlayHost() != null && h.featureOverlayHost().findViewWithTag(DRAWER) != null;
    }
    static boolean dismissDrawer(FeatureHost h) {
        if(!hasDrawer(h))return false;
        View wrapper=h.featureOverlayHost().findViewWithTag(DRAWER);
        ((ViewGroup)wrapper.getParent()).removeView(wrapper);
        if(!isOpen(h))h.closeHomeOverlay();
        else {
            View primary=h.featureOverlayHost().findViewWithTag("postlain-hub-play");
            if(primary!=null)primary.requestFocus();
        }
        h.cue(2);
        return true;
    }

    static void showHub(FeatureHost h, ResolveInfo app) {
        if(app==null)return;
        if(h.featureQuickOpen())h.closeHomeOverlay();
        h.featureSetSelected(app);
        h.openHomeOverlay();
        h.featureOverlayHost().removeAllViews(); // Full-width console overlay, never a centered modal.
        h.featureOverlayHost().setClipChildren(false);h.featureOverlayHost().setClipToPadding(false);
        glassSnapshot=FrostedGlass.capture(h.featureBackgroundView());
        int accent=h.iconEdgeColor(app.loadIcon(h.getPackageManager()));
        final boolean motion=h.v3MotionEnabled();

        if("HOME".equals(h.featureTab())){
            View hero=h.featureStage().findViewWithTag("postlain-home-hero");
            View rail=h.featureStage().findViewWithTag("postlain-home-rail");
            if(hero!=null)hero.animate().cancel();
            if(rail!=null)rail.animate().cancel();
            // Hub expands below. Keep the carousel composed instead of cutting cards in half.
            if(hero!=null)hero.animate().alpha(.55f).translationY(-h.uy(64))
                    .setDuration(motion?370:0).setInterpolator(EASE).start();
            if(rail!=null)rail.animate().alpha(.92f).translationY(-h.uy(85))
                    .setDuration(motion?460:0).setInterpolator(EASE).start();
        }

        FrameLayout hub=new FrameLayout(h);
        hub.setTag(HUB);hub.setClipChildren(false);
        hub.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x08060c18,0xe5091425,0xfc070e1d}));
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-1,h.uy(690),Gravity.BOTTOM);
        hp.leftMargin=0;hp.rightMargin=0;
        h.featureOverlayHost().addView(hub,hp);
        // Full-bleed Hub, never place a downscaled 384x216 blurred rectangle over the whole screen.
        hub.setClipToOutline(false);

        TextView section=txt(h,"GAME HUB  /  "+(h.isGame(app)?"GAME":"APPLICATION"),21,true,0xffc0dcfb);
        section.setLetterSpacing(.21f);
        place(hub,section,h.ux(50),h.uy(46),h.ux(1100),h.uy(38));

        ImageView icon=new ImageView(h);
        icon.setImageDrawable(app.loadIcon(h.getPackageManager()));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setBackground(new GlassSurface(h,accent,false,false));
        icon.setPadding(h.ux(12),h.uy(12),h.ux(12),h.uy(12));
        place(hub,icon,h.ux(50),h.uy(106),h.ux(98),h.uy(98));

        TextView name=txt(h,app.loadLabel(h.getPackageManager()).toString(),50,true,Color.WHITE);
        place(hub,name,h.ux(176),h.uy(103),h.ux(1010),h.uy(72));

        long last=h.getPreferences(h.MODE_PRIVATE)
                .getLong("played_"+app.activityInfo.packageName,0L);
        String recent=last==0?"NOT YET OPENED THROUGH POSTLAIN":
                "LAST OPENED  "+new SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(new Date(last));
        TextView details=txt(h,(h.isGame(app)?"ANDROID GAME":"ANDROID APPLICATION")+"     ·     "+recent,23,false,0xffc2d4e9);
        place(hub,details,h.ux(178),h.uy(171),h.ux(1090),h.uy(42));

        TextView launch=headerButton(h,"▶  PLAY",true,accent);
        launch.setTag("postlain-hub-header");
        place(hub,launch,h.ux(1500),h.uy(121),h.ux(200),h.uy(74));
        launch.setOnClickListener(v->{h.closeHomeOverlay();h.launch(app);});

        TextView options=headerButton(h,"•••",false,accent);
        options.setTag("postlain-hub-header");
        place(hub,options,h.ux(1720),h.uy(121),h.ux(94),h.uy(74));
        options.setOnClickListener(v->showOptions(h,app));
        launch.setNextFocusRightId(options.getId());options.setNextFocusLeftId(launch.getId());

        View separator=new View(h);
        separator.setBackgroundColor(0x3daac9ee);
        place(hub,separator,h.ux(50),h.uy(230),h.ux(1820),Math.max(1,h.uy(1)));

        LinearLayout strip=new LinearLayout(h);strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setClipChildren(false);strip.setClipToPadding(false);
        place(hub,strip,h.ux(50),h.uy(263),h.ux(1820),h.uy(231));
        View[] cards=new View[4];
        cards[0]=card(h,strip,1.55f,"PLAY","Launch application",0,accent,true,()->
                {h.closeHomeOverlay();h.launch(app);});
        cards[1]=card(h,strip,1.13f,"CUSTOMIZE ARTWORK","Set cinematic background",1,accent,false,()->
                {h.closeHomeOverlay();h.chooseHeroArtwork();});
        cards[2]=card(h,strip,1.22f,"GRAPHICS & PERFORMANCE","Diagnostics and settings",2,accent,false,()->
                {h.closeHomeOverlay();h.openSystemSection("GAME BOOSTER");});
        cards[3]=card(h,strip,1.06f,"REMOVE FROM LIBRARY","Keep installed app",3,accent,false,()->
                confirmRemoval(h,app,accent));

        for(int i=0;i<cards.length;i++){
            cards[i].setNextFocusLeftId(cards[Math.max(0,i-1)].getId());
            cards[i].setNextFocusRightId(cards[Math.min(cards.length-1,i+1)].getId());
            cards[i].setNextFocusUpId(i==3?options.getId():launch.getId());
        }
        launch.setNextFocusDownId(cards[0].getId());
        options.setNextFocusDownId(cards[3].getId());

        // One controller prompt bar only: the persistent shell footer owns it.
        if(h.featureHomeFooter() instanceof TextView){
            ((TextView)h.featureHomeFooter()).setText("◀ ▶  Navigate       ✕  Select / Enter       ↑  Quick actions       ◯  Back       □  Options");
        }
        hub.setTranslationY(h.uy(190));hub.setAlpha(0f);
        hub.animate().alpha(1f).translationY(0).setDuration(motion?470:0)
                .setInterpolator(EASE).start();
        if(h.featureHomeFooter()!=null){h.featureHomeFooter().animate().cancel();h.featureHomeFooter().setAlpha(1f);h.featureHomeFooter().bringToFront();}
        cards[0].requestFocus();
    }

    static void showOptions(FeatureHost h, ResolveInfo app) {
        if(app==null)return;
        if(!h.featureQuickOpen()){h.featureSetSelected(app);h.openHomeOverlay();}
        if(hasDrawer(h))return;
        if(glassSnapshot==null)glassSnapshot=FrostedGlass.capture(h.featureBackgroundView());
        int accent=h.iconEdgeColor(app.loadIcon(h.getPackageManager()));
        FrameLayout cover=new FrameLayout(h);cover.setTag(DRAWER);
        cover.setBackgroundColor(0x58050a14);
        h.featureOverlayHost().addView(cover,new FrameLayout.LayoutParams(-1,-1));
        cover.setOnClickListener(v->dismissDrawer(h));

        LinearLayout drawer=new LinearLayout(h);drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setPadding(h.ux(37),h.uy(48),h.ux(37),h.uy(32));
        drawer.setBackground(new GlassSurface(h,accent,false,false));
        FrameLayout.LayoutParams dp=new FrameLayout.LayoutParams(h.ux(620),-1,Gravity.RIGHT);
        dp.topMargin=h.uy(100);dp.bottomMargin=h.uy(45);dp.rightMargin=h.ux(40);
        FrameLayout glassContainer=new FrameLayout(h);
        glassContainer.setBackground(new GlassSurface(h,accent,false,false));
        cover.addView(glassContainer,dp);
        FrostedGlass.attach(glassContainer,glassSnapshot);
        drawer.setBackgroundColor(0x18132233);
        glassContainer.addView(drawer,new FrameLayout.LayoutParams(-1,-1));
        drawer.setOnClickListener(v->{});
        TextView caption=txt(h,"OPTIONS  /  "+app.loadLabel(h.getPackageManager()),27,true,Color.WHITE);
        caption.setLetterSpacing(.05f);
        drawer.addView(caption,new LinearLayout.LayoutParams(-1,h.uy(95)));
        View[] entries=new View[4];
        entries[0]=drawerItem(h,drawer,"PLAY","Launch this title",0,accent,()->
                {h.closeHomeOverlay();h.launch(app);});
        entries[1]=drawerItem(h,drawer,"CUSTOMIZE ARTWORK","Import a local image",1,accent,()->
                {h.closeHomeOverlay();h.chooseHeroArtwork();});
        entries[2]=drawerItem(h,drawer,"GRAPHICS & PERFORMANCE","Open real device diagnostics",2,accent,()->
                {h.closeHomeOverlay();h.openSystemSection("GAME BOOSTER");});
        entries[3]=drawerItem(h,drawer,"REMOVE FROM LIBRARY","Confirmation required",3,accent,()->
                confirmRemoval(h,app,accent));
        for(int i=0;i<entries.length;i++){
            entries[i].setNextFocusUpId(entries[Math.max(0,i-1)].getId());
            entries[i].setNextFocusDownId(entries[Math.min(entries.length-1,i+1)].getId());
        }
        TextView hint=txt(h,"◯  Back     ✕  Select",21,false,0xffc0d7f0);
        drawer.addView(hint,new LinearLayout.LayoutParams(-1,h.uy(70)));
        drawer.setTranslationX(h.ux(140));drawer.setAlpha(0f);
        drawer.animate().translationX(0).alpha(1f).setDuration(h.v3MotionEnabled()?330:0)
                .setInterpolator(EASE).start();
        entries[0].requestFocus();
    }

    private static void confirmRemoval(FeatureHost h,ResolveInfo app,int accent){
        if(hasDrawer(h))dismissDrawer(h);
        if(!h.featureQuickOpen())h.openHomeOverlay();
        FrameLayout cover=new FrameLayout(h);
        cover.setTag(DRAWER);cover.setBackgroundColor(0x66030914);
        h.featureOverlayHost().addView(cover,new FrameLayout.LayoutParams(-1,-1));
        cover.setOnClickListener(v->dismissDrawer(h));
        LinearLayout drawer=new LinearLayout(h);drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setPadding(h.ux(40),h.uy(58),h.ux(40),h.uy(34));
        drawer.setBackground(new GlassSurface(h,accent,false,true));
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(h.ux(640),-1,Gravity.RIGHT);
        pos.topMargin=h.uy(100);pos.bottomMargin=h.uy(45);pos.rightMargin=h.ux(40);
        FrameLayout glassContainer=new FrameLayout(h);
        glassContainer.setBackground(new GlassSurface(h,accent,false,true));
        cover.addView(glassContainer,pos);
        FrostedGlass.attach(glassContainer,glassSnapshot);
        drawer.setBackgroundColor(0x18132233);
        glassContainer.addView(drawer,new FrameLayout.LayoutParams(-1,-1));
        drawer.setOnClickListener(v->{});
        TextView heading=txt(h,"REMOVE FROM LIBRARY?",36,true,Color.WHITE);
        drawer.addView(heading,new LinearLayout.LayoutParams(-1,h.uy(105)));
        TextView explanation=txt(h,
                app.loadLabel(h.getPackageManager())+" will disappear from POSTLAIN. The application stays installed on Android.",
                25,false,0xffdce7f5);
        explanation.setSingleLine(false);explanation.setMaxLines(5);
        drawer.addView(explanation,new LinearLayout.LayoutParams(-1,h.uy(205)));
        View cancel=drawerItem(h,drawer,"KEEP IN LIBRARY","Return without changes",4,accent,()->
                dismissDrawer(h));
        View remove=drawerItem(h,drawer,"CONFIRM REMOVE","Remove from POSTLAIN only",3,accent,()->{
            String pkg=app.activityInfo.packageName;
            h.featureSelectedPackages().remove(pkg);h.persistSelectedApps();
            if(pkg.equals(h.getSharedPreferences(h.featurePrefs(),h.MODE_PRIVATE)
                    .getString("focused_game","")))
                h.getSharedPreferences(h.featurePrefs(),h.MODE_PRIVATE).edit()
                    .remove("focused_game").apply();
            h.featureSetSelected(null);
            h.closeHomeOverlay();h.showTab(h.featureTab());
        });
        cancel.setNextFocusDownId(remove.getId());remove.setNextFocusUpId(cancel.getId());
        cancel.requestFocus();
    }

    private static View drawerItem(FeatureHost h,LinearLayout parent,String name,String detail,
                                   int glyph,int accent,Runnable action){
        FrameLayout row=cardContent(h,name,detail,glyph,accent,false,true,action);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,h.uy(112));
        lp.bottomMargin=h.uy(13);parent.addView(row,lp);
        return row;
    }

    private static View card(FeatureHost h,LinearLayout rail,float weight,String title,String subtitle,
                             int symbol,int accent,boolean primary,Runnable action){
        FrameLayout item=cardContent(h,title,subtitle,symbol,accent,primary,false,action);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,weight);
        lp.leftMargin=h.ux(12);lp.rightMargin=h.ux(12);rail.addView(item,lp);
        return item;
    }

    private static FrameLayout cardContent(FeatureHost h,String title,String subtitle,int symbol,
                                           int accent,boolean primary,boolean compact,Runnable action){
        FrameLayout tile=new FrameLayout(h);
        tile.setId(View.generateViewId());tile.setFocusable(true);tile.setClickable(true);
        tile.setBackground(new GlassSurface(h,accent,primary,false));
        tile.setElevation(h.ux(7));
        FrostedGlass.attach(tile,glassSnapshot);
        Glyph icon=new Glyph(h,symbol,primary?0xfff3f9ff:0xffcfdef3);
        TextView heading=txt(h,title,primary?36:28,true,Color.WHITE);
        TextView detail=txt(h,subtitle,21,false,0xffdbe6f4);
        FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(h.ux(compact?56:58),h.uy(compact?56:58),
                compact?Gravity.LEFT|Gravity.CENTER_VERTICAL:Gravity.TOP|Gravity.LEFT);
        ip.leftMargin=h.ux(compact?24:23);
        if(!compact)ip.topMargin=h.uy(24);
        tile.addView(icon,ip);
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,h.uy(compact?43:51));
        tp.leftMargin=h.ux(compact?105:25);tp.rightMargin=h.ux(15);
        tp.topMargin=h.uy(compact?16:108);
        tile.addView(heading,tp);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,h.uy(compact?34:42));
        sp.leftMargin=h.ux(compact?105:25);sp.rightMargin=h.ux(15);
        sp.topMargin=h.uy(compact?61:160);
        tile.addView(detail,sp);
        tile.setOnClickListener(v->{h.cue(1);action.run();});
        tile.setOnFocusChangeListener((v,focus)->{
            if(focus)h.cue(0);
            tile.setBackground(new GlassSurface(h,accent,focus||primary,false));
            tile.animate().cancel();
            tile.setCameraDistance(h.ux(7500));
            tile.animate().rotationY(focus?-2.4f:0f).rotationX(focus?1.4f:0f)
                .scaleX(focus?1.045f:1f).scaleY(focus?1.045f:1f)
                .translationY(focus?-h.uy(6):0)
                .setDuration(h.v3MotionEnabled()?250:0).setInterpolator(EASE).start();
            tile.setElevation(focus?h.ux(22):h.ux(7));
        });
        return tile;
    }
    private static TextView headerButton(FeatureHost h,String title,boolean primary,int accent){
        TextView t=txt(h,title,27,true,Color.WHITE);
        t.setId(View.generateViewId());
        t.setGravity(Gravity.CENTER);t.setFocusable(true);t.setClickable(true);
        t.setBackground(new GlassSurface(h,accent,primary,false));
        t.setOnFocusChangeListener((v,f)->{
            if(f)h.cue(0);
            t.setBackground(new GlassSurface(h,accent,f||primary,false));
            t.animate().scaleX(f?1.05f:1f).scaleY(f?1.05f:1f)
                    .setDuration(h.v3MotionEnabled()?240:0).setInterpolator(EASE).start();
        });
        return t;
    }
    private static TextView txt(FeatureHost h,String value,int size,boolean bold,int color){
        TextView t=h.cinematicText(value,size,bold);t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private static void place(FrameLayout root,View v,int x,int y,int w,int height){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,height,Gravity.TOP|Gravity.LEFT);
        p.leftMargin=x;p.topMargin=y;root.addView(v,p);
    }

    /** GPU-friendly translucent glass + diagonal gradient hairline. Not a bitmap blur. */
    private static final class GlassSurface extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int accent;final boolean highlight,danger;
        GlassSurface(FeatureHost h,int accent,boolean highlight,boolean danger){
            this.accent=accent;this.highlight=highlight;this.danger=danger;
        }
        @Override public void draw(Canvas c){
            Rect b=getBounds();float w=b.width(),z=b.height();if(w<=0||z<=0)return;
            RectF r=new RectF(1,1,w-1,z-1);
            float rad=Math.max(9f,Math.min(w,z)*.075f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0,0,w,z,
                    new int[]{highlight?0xda294965:0xcc14283e,
                        highlight?0xcf172943:0xd8081529},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(r,rad,rad,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(highlight?2.2f:1.25f);
            int a=danger?0xffffa9ad:(highlight?0xfff5fbff:0x889ab8d7);
            int accentLine=highlight?Color.rgb(Math.max(128,Color.red(accent)),
                    Math.max(163,Color.green(accent)),Math.max(204,Color.blue(accent))):0x665b86b9;
            p.setShader(new LinearGradient(0,0,w,z,
                new int[]{a,accentLine,highlight?0xffab8cff:0x667b72bd},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(r,rad,rad,p);
            p.setShader(null);p.setStyle(Paint.Style.FILL);
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(android.graphics.ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }

    /** Consistent stroked symbols, drawn locally without a third-party icon font. */
    private static final class Glyph extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int kind,color;
        Glyph(FeatureHost h,int kind,int color){super(h);this.kind=kind;this.color=color;}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float s=Math.min(getWidth(),getHeight()),x=(getWidth()-s)/2f,y=(getHeight()-s)/2f;
            c.save();c.translate(x,y);c.scale(s/64f,s/64f);
            p.setColor(color);p.setStrokeWidth(3f);p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
            Path q=new Path();
            if(kind==0){q.moveTo(20,12);q.lineTo(49,32);q.lineTo(20,52);q.close();c.drawPath(q,p);}
            else if(kind==1){
                c.drawRoundRect(10,14,54,50,5,5,p);
                q.moveTo(16,43);q.lineTo(28,29);q.lineTo(36,36);q.lineTo(42,29);q.lineTo(49,42);
                c.drawPath(q,p);c.drawCircle(43,23,3,p);
            }else if(kind==2){
                c.drawRoundRect(9,13,55,51,5,5,p);
                q.moveTo(15,43);q.lineTo(25,35);q.lineTo(32,39);q.lineTo(39,25);q.lineTo(49,20);
                c.drawPath(q,p);
            }else if(kind==3){c.drawCircle(32,32,22,p);c.drawLine(21,32,43,32,p);}
            else {c.drawCircle(32,32,22,p);q.moveTo(21,32);q.lineTo(29,40);q.lineTo(44,23);c.drawPath(q,p);}
            c.restore();
        }
    }
}
