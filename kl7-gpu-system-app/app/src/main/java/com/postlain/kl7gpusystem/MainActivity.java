package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class MainActivity extends Activity {
    static { System.loadLibrary("kl7probe"); }
    private native String nativeSystemReport();
    private native String nativeStockSurfaceReport(String vertexShaderPath, String fragmentShaderPath, Surface surface);
    private native String nativePanvkReport(String nativeLibraryDir, String computeShaderPath,
                                           String vertexShaderPath, String fragmentShaderPath, Surface surface);

    private static final int BG = Color.rgb(4, 8, 16);
    private static final int PANEL = Color.rgb(11, 20, 35);
    private static final int TEXT = Color.rgb(244, 248, 255);
    private static final int MUTED = Color.rgb(145, 164, 190);
    private static final int BLUE = Color.rgb(105, 190, 255);
    private final List<ResolveInfo> launchableApps = new ArrayList<>();
    private LinearLayout root;
    private FrameLayout content;
    private LinearLayout libraryGrid;
    private TextView stockStatus, panvkStatus;
    private SurfaceView gpuSurface;
    private String computeShaderPath = "", vertexShaderPath = "", fragmentShaderPath = "";
    private String activeTab = "HOME";
    private ResolveInfo selectedApp;
    private String libraryFilter = "ALL";
    private boolean probeRunning = false, probeRequested = false;

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable surface(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private GradientDrawable heroSurface(ResolveInfo app) {
        int seed = app == null ? 3 : Math.abs(app.activityInfo.packageName.hashCode());
        int[][] palettes = {
            {Color.rgb(14, 45, 66), Color.rgb(8, 15, 31), Color.rgb(31, 20, 50)},
            {Color.rgb(67, 30, 40), Color.rgb(18, 13, 26), Color.rgb(43, 24, 36)},
            {Color.rgb(31, 48, 82), Color.rgb(8, 16, 33), Color.rgb(16, 34, 53)},
            {Color.rgb(62, 45, 24), Color.rgb(17, 17, 24), Color.rgb(38, 24, 20)},
            {Color.rgb(29, 58, 47), Color.rgb(7, 19, 22), Color.rgb(20, 34, 48)}
        };
        int[] p = palettes[seed % palettes.length];
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, p);
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), Color.argb(150, 87, 128, 166));
        return d;
    }

    private GradientDrawable posterSurface(ResolveInfo app) {
        int seed = app == null ? 0 : Math.abs(app.activityInfo.packageName.hashCode());
        int[][] palettes = {
            {Color.rgb(31, 91, 122), Color.rgb(8, 18, 36)},
            {Color.rgb(132, 54, 62), Color.rgb(22, 14, 29)},
            {Color.rgb(65, 91, 151), Color.rgb(10, 18, 40)},
            {Color.rgb(142, 100, 45), Color.rgb(25, 20, 23)},
            {Color.rgb(55, 119, 92), Color.rgb(8, 24, 29)}
        };
        int[] p = palettes[seed % palettes.length];
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, p);
        d.setCornerRadius(dp(13));
        d.setStroke(dp(1), Color.argb(130, 117, 157, 194));
        return d;
    }

    private TextView label(String value, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);
        t.setTypeface(android.graphics.Typeface.create("sans-serif", bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
        return t;
    }


    private void applyImmersiveMode() {
        View decor=getWindow().getDecorView();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
    }
    private static final class OrbitLoader extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        OrbitLoader(Activity a){super(a);}
        @Override protected void onDraw(Canvas c){
            float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.34f;
            RectF oval=new RectF(x-r,y-r,x+r,y+r);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(3f*getResources().getDisplayMetrics().density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<8;i++){paint.setColor(Color.argb(35+i*27,115,190,255));c.drawArc(oval,i*45f+5f,25f,false,paint);}
        }
    }
    private void showWelcomeScreen() {
        FrameLayout splash=new FrameLayout(this); splash.setBackgroundColor(Color.rgb(2,5,12));
        LinearLayout group=new LinearLayout(this); group.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams gp=new FrameLayout.LayoutParams(-2,dp(116),Gravity.CENTER); splash.addView(group,gp);
        ImageView emblem=new ImageView(this); emblem.setImageResource(R.drawable.ic_postlain_launcher);
        emblem.setScaleType(ImageView.ScaleType.FIT_CENTER); group.addView(emblem,new LinearLayout.LayoutParams(dp(88),dp(88)));
        TextView welcome=label("Welcome to POSTLAIN LAUNCHER",18,TEXT,true);
        welcome.setLetterSpacing(.075f); welcome.setAlpha(0f); welcome.setTranslationX(dp(18));
        LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-2,dp(88)); wp.leftMargin=dp(22); group.addView(welcome,wp);
        OrbitLoader loader=new OrbitLoader(this);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(46),dp(46),Gravity.CENTER_HORIZONTAL|Gravity.CENTER_VERTICAL);
        lp.topMargin=dp(132); splash.addView(loader,lp);
        android.animation.ObjectAnimator spin=android.animation.ObjectAnimator.ofFloat(loader,View.ROTATION,0f,360f);
        spin.setDuration(1450); spin.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        spin.setInterpolator(new android.view.animation.LinearInterpolator()); spin.start();
        setContentView(splash);
        emblem.setScaleX(.86f); emblem.setScaleY(.86f); emblem.setAlpha(0f);
        emblem.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(700).start();
        group.postDelayed(()->{welcome.animate().alpha(1f).translationX(0f).setDuration(650).start(); emblem.animate().translationX(-dp(7)).setDuration(650).start();},850);
        splash.postDelayed(()->{spin.cancel();loadApps();showTab("HOME");applyImmersiveMode();},3100);
    }

    private void installNativeAssets() {
        computeShaderPath = installAsset("panvk_compute.comp.spv", "panvk_compute.comp.spv");
        vertexShaderPath = installAsset("kl7_scene.vert.spv", "kl7_scene.vert.spv");
        fragmentShaderPath = installAsset("kl7_scene.frag.spv", "kl7_scene.frag.spv");
    }

    private String installAsset(String asset, String fileName) {
        File target = new File(getFilesDir(), fileName);
        try (InputStream in = getAssets().open(asset); FileOutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192]; int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return target.getAbsolutePath();
        } catch (Exception e) { return ""; }
    }

    private void loadApps() {
        launchableApps.clear();
        Intent query = new Intent(Intent.ACTION_MAIN, null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = getPackageManager().queryIntentActivities(query, PackageManager.MATCH_ALL);
        for (ResolveInfo info : found) {
            if (info.activityInfo == null || getPackageName().equals(info.activityInfo.packageName)) continue;
            launchableApps.add(info);
        }
        Collections.sort(launchableApps, Comparator.<ResolveInfo, Boolean>comparing(a -> !isGame(a))
                .thenComparing(a -> a.loadLabel(getPackageManager()).toString().toLowerCase()));
        if (selectedApp == null && !launchableApps.isEmpty()) selectedApp = launchableApps.get(0);
    }

    private void addNavButton(LinearLayout bar, String name) {
        TextView b = label(name, 12, name.equals(activeTab) ? TEXT : MUTED, name.equals(activeTab));
        b.setGravity(Gravity.CENTER);
        b.setLetterSpacing(0.13f);
        b.setPadding(dp(18), 0, dp(18), 0);
        b.setBackground(name.equals(activeTab) ? surface(Color.rgb(22, 43, 68), 12, Color.rgb(48, 91, 135)) : surface(Color.TRANSPARENT, 12, 0));
        b.setFocusable(true);
        b.setClickable(true);
        b.setOnClickListener(v -> showTab(name));
        bar.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
    }

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        FrameLayout top = new FrameLayout(this);
        top.setPadding(dp(22), dp(7), dp(22), dp(7));

        LinearLayout brandGroup = new LinearLayout(this);
        brandGroup.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(this);
        mark.setImageResource(com.postlain.kl7gpusystem.R.drawable.ic_postlain_launcher);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brandGroup.addView(mark, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView brand = label("POSTLAIN", 13, TEXT, true);
        brand.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(dp(130), ViewGroup.LayoutParams.WRAP_CONTENT);
        brandParams.leftMargin = dp(10);
        brandGroup.addView(brand, brandParams);
        FrameLayout.LayoutParams brandFrame = new FrameLayout.LayoutParams(-2, -1, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        top.addView(brandGroup, brandFrame);

        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        nav.setBackground(surface(Color.rgb(8, 15, 27), 15, Color.rgb(24, 40, 61)));
        addNavButton(nav, "HOME");
        addNavButton(nav, "LIBRARY");
        addNavButton(nav, "SYSTEM");
        FrameLayout.LayoutParams navFrame = new FrameLayout.LayoutParams(-2, dp(44), Gravity.CENTER);
        top.addView(nav, navFrame);

        TextView device = label("TECNO KL7   ·   CONSOLE", 10, MUTED, true);
        device.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        device.setLetterSpacing(0.08f);
        FrameLayout.LayoutParams deviceFrame = new FrameLayout.LayoutParams(-2, -1, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        top.addView(device, deviceFrame);
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));

        View line = new View(this);
        line.setBackgroundColor(Color.rgb(23, 38, 58));
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(4), 0, dp(5));
        TextView guide = label("×  SELECT       ○  BACK       △  OPTIONS       □  DETAILS", 9, MUTED, false);
        guide.setLetterSpacing(0.08f);
        footer.addView(guide);
        root.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));
        setContentView(root);
    }

    private void showTab(String tab) {
        activeTab = tab;
        // Rebuild the shell so the active navigation state is always in sync.
        buildShell();
        if ("HOME".equals(tab)) showHome();
        else if ("LIBRARY".equals(tab)) showLibrary();
        else showSystem();
    }

    private LinearLayout page() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(22), dp(14), dp(22), dp(10));
        return p;
    }

    private void showHome() {
        content.removeAllViews();
        LinearLayout page = page();
        page.setPadding(dp(28), dp(15), dp(28), dp(8));
        content.addView(page, new FrameLayout.LayoutParams(-1, -1));
        ResolveInfo featured = selectedApp != null ? selectedApp : (launchableApps.isEmpty() ? null : launchableApps.get(0));

        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(heroSurface(featured));
        page.addView(hero, new LinearLayout.LayoutParams(-1, 0, 1));

        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.argb(225, 5, 10, 20), Color.argb(150, 5, 10, 20), Color.argb(5, 5, 10, 20)}));
        hero.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(34), dp(20), 0, dp(20));
        FrameLayout.LayoutParams copyFrame = new FrameLayout.LayoutParams(0, -1, Gravity.LEFT);
        copyFrame.width = (int)(getResources().getDisplayMetrics().widthPixels * 0.52f);
        hero.addView(copy, copyFrame);

        TextView eyebrow = label("POSTLAIN  /  FEATURED", 10, BLUE, true);
        eyebrow.setLetterSpacing(0.24f);
        copy.addView(eyebrow);
        TextView title = label(featured == null ? "Your next adventure." :
                featured.loadLabel(getPackageManager()).toString(), 32, TEXT, true);
        title.setMaxLines(2);
        title.setPadding(0, dp(13), dp(8), dp(8));
        copy.addView(title);
        TextView description = label(featured == null ? "Your installed games will appear in this gallery." :
                "Selected for your next session.", 12, Color.rgb(190, 205, 224), false);
        copy.addView(description);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-2, dp(42));
        actionsLp.topMargin = dp(22);
        copy.addView(actions, actionsLp);
        TextView launch = label(featured == null ? "OPEN LIBRARY   ›" : "×   PLAY", 11, TEXT, true);
        launch.setGravity(Gravity.CENTER);
        launch.setLetterSpacing(0.12f);
        launch.setPadding(dp(19), 0, dp(19), 0);
        launch.setBackground(surface(Color.rgb(40, 112, 170), 9, Color.rgb(107, 178, 226)));
        actions.addView(launch, new LinearLayout.LayoutParams(-2, -1));
        launch.setOnClickListener(v -> { if (featured != null) launchApp(featured); else showTab("LIBRARY"); });
        TextView details = label("  □  DETAILS", 10, Color.rgb(199, 212, 230), true);
        details.setPadding(dp(12), 0, 0, 0);
        actions.addView(details);

        FrameLayout poster = new FrameLayout(this);
        poster.setBackground(posterSurface(featured));
        FrameLayout.LayoutParams posterLp = new FrameLayout.LayoutParams(dp(220), -1, Gravity.RIGHT);
        posterLp.setMargins(0, dp(17), dp(34), dp(17));
        hero.addView(poster, posterLp);
        View glow = new View(this);
        glow.setBackground(surface(Color.argb(48, 180, 220, 255), 100, Color.argb(100, 176, 218, 255)));
        FrameLayout.LayoutParams glowLp = new FrameLayout.LayoutParams(dp(170), dp(170), Gravity.CENTER);
        poster.addView(glow, glowLp);
        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (featured != null) icon.setImageDrawable(featured.loadIcon(getPackageManager()));
        else icon.setImageResource(R.drawable.ic_postlain_launcher);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(118), dp(118), Gravity.CENTER);
        poster.addView(icon, iconLp);
        TextView posterCaption = label(featured == null ? "GAME COLLECTION" :
                featured.loadLabel(getPackageManager()).toString().toUpperCase(), 9, TEXT, true);
        posterCaption.setGravity(Gravity.CENTER);
        posterCaption.setLetterSpacing(0.13f);
        posterCaption.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.TRANSPARENT, Color.argb(210, 3, 8, 17)}));
        FrameLayout.LayoutParams capLp = new FrameLayout.LayoutParams(-1, dp(38), Gravity.BOTTOM);
        poster.addView(posterCaption, capLp);

        TextView section = label("CONTINUE PLAYING", 10, MUTED, true);
        section.setLetterSpacing(0.2f);
        LinearLayout.LayoutParams sectionLp = new LinearLayout.LayoutParams(-1, dp(28));
        sectionLp.topMargin = dp(9);
        page.addView(section, sectionLp);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(row, new LinearLayout.LayoutParams(-1, dp(65)));
        int count = 0;
        for (ResolveInfo app : launchableApps) {
            if (!isGame(app)) continue;
            if (count == 5) break;
            addCompactGame(row, app);
            count++;
        }
        if (count == 0) {
            TextView empty = label("No games detected. Explore your installed apps in Library.", 12, MUTED, false);
            row.addView(empty);
        }
        hero.setAlpha(0f);
        hero.setTranslationY(dp(10));
        hero.animate().alpha(1f).translationY(0f).setDuration(420).start();
    }

    private void addCompactGame(LinearLayout parent, ResolveInfo app) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(8), dp(5), dp(12), dp(5));
        tile.setBackground(surface(PANEL, 10, Color.rgb(31, 48, 70)));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.loadIcon(getPackageManager()));
        tile.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView name = label(app.loadLabel(getPackageManager()).toString(), 10, TEXT, true);
        name.setMaxLines(1);
        name.setPadding(dp(8), 0, 0, 0);
        tile.addView(name);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(58), 1);
        params.rightMargin = dp(8);
        parent.addView(tile, params);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> { selectedApp = app; showHome(); });
    }

    private void showLibrary() {
        content.removeAllViews();
        LinearLayout page = page();
        content.addView(page, new FrameLayout.LayoutParams(-1, -1));
        TextView title = label("LIBRARY", 23, TEXT, true);
        title.setLetterSpacing(0.1f);
        page.addView(title);
        TextView sub = label("Every installed game and app, in one place.", 11, MUTED, false);
        sub.setPadding(0, dp(4), 0, dp(12));
        page.addView(sub);

        LinearLayout filters = new LinearLayout(this);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(filters, new LinearLayout.LayoutParams(-1, dp(38)));
        addFilter(filters, "ALL");
        addFilter(filters, "GAMES");
        addFilter(filters, "APPS");

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        libraryGrid = new LinearLayout(this);
        libraryGrid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(libraryGrid);
        populateLibrary();
    }

    private void addFilter(LinearLayout row, String filter) {
        TextView chip = label(filter, 10, filter.equals(libraryFilter) ? TEXT : MUTED, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14), 0, dp(14), 0);
        chip.setBackground(surface(filter.equals(libraryFilter) ? Color.rgb(26, 55, 84) : Color.TRANSPARENT, 9,
                filter.equals(libraryFilter) ? Color.rgb(63, 111, 157) : 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(32));
        lp.rightMargin = dp(8);
        row.addView(chip, lp);
        chip.setOnClickListener(v -> { libraryFilter = filter; showLibrary(); });
    }

    private boolean isGame(ResolveInfo app) {
        try { return app.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME; }
        catch (Exception e) { return false; }
    }

    private void populateLibrary() {
        if (libraryGrid == null) return;
        libraryGrid.removeAllViews();
        List<ResolveInfo> filtered = new ArrayList<>();
        for (ResolveInfo app : launchableApps) {
            if ("GAMES".equals(libraryFilter) && !isGame(app)) continue;
            if ("APPS".equals(libraryFilter) && isGame(app)) continue;
            filtered.add(app);
        }
        if (filtered.isEmpty()) {
            TextView empty = label("Nothing in this category yet.", 12, MUTED, false);
            empty.setPadding(dp(4), dp(24), 0, 0);
            libraryGrid.addView(empty);
            return;
        }
        int columns = 6;
        for (int start = 0; start < filtered.size(); start += columns) {
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(columns);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(10);
            libraryGrid.addView(grid, rowParams);
            for (int i = start; i < Math.min(start + columns, filtered.size()); i++) {
                ResolveInfo app = filtered.get(i);
                FrameLayout card = new FrameLayout(this);
                card.setBackground(posterSurface(app));
                ImageView icon = new ImageView(this);
                icon.setImageDrawable(app.loadIcon(getPackageManager()));
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER);
                iconLp.bottomMargin = dp(13);
                card.addView(icon, iconLp);
                View bottomShade = new View(this);
                bottomShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Color.TRANSPARENT, Color.argb(220, 3, 8, 17)}));
                card.addView(bottomShade, new FrameLayout.LayoutParams(-1, dp(54), Gravity.BOTTOM));
                TextView name = label(app.loadLabel(getPackageManager()).toString(), 10, TEXT, true);
                name.setGravity(Gravity.CENTER);
                name.setMaxLines(2);
                name.setPadding(dp(4), 0, dp(4), dp(5));
                FrameLayout.LayoutParams nameLp = new FrameLayout.LayoutParams(-1, dp(39), Gravity.BOTTOM);
                card.addView(name, nameLp);
                card.setFocusable(true);
                card.setOnClickListener(v -> launchApp(app));
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                lp.width = 0;
                lp.height = dp(126);
                lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                lp.setMargins(dp(4), dp(3), dp(4), dp(3));
                grid.addView(card, lp);
            }
        }
    }

    private void showSystem() {
        content.removeAllViews();
        LinearLayout page = page();
        content.addView(page, new FrameLayout.LayoutParams(-1, -1));
        TextView title = label("SYSTEM", 23, TEXT, true);
        title.setLetterSpacing(0.1f);
        page.addView(title);
        TextView sub = label("Device profile and graphics diagnostics.", 11, MUTED, false);
        sub.setPadding(0, dp(4), 0, dp(8));
        page.addView(sub);

        LinearLayout columns = new LinearLayout(this);
        columns.setGravity(Gravity.TOP);
        page.addView(columns, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(16), dp(12), dp(16), dp(12));
        info.setBackground(surface(PANEL, 14, Color.rgb(29, 48, 73)));
        columns.addView(info, new LinearLayout.LayoutParams(0, -1, 0.9f));
        TextView device = label("DEVICE STATUS", 10, BLUE, true);
        info.addView(device);
        TextView report = label(nativeSystemReport(), 10, TEXT, false);
        report.setGravity(Gravity.TOP);
        report.setPadding(0, dp(8), 0, 0);
        report.setLineSpacing(dp(3), 1f);
        info.addView(report);

        LinearLayout bench = new LinearLayout(this);
        bench.setOrientation(LinearLayout.VERTICAL);
        bench.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams benchParams = new LinearLayout.LayoutParams(0, -1, 1.1f);
        benchParams.leftMargin = dp(10);
        bench.setBackground(surface(Color.rgb(8, 17, 30), 14, Color.rgb(35, 62, 91)));
        columns.addView(bench, benchParams);
        TextView heading = label("VULKAN DIAGNOSTICS", 10, BLUE, true);
        bench.addView(heading);
        Button run = new Button(this);
        run.setText("RUN GRAPHICS TEST");
        run.setTextSize(10);
        run.setOnClickListener(v -> { probeRequested = true; if (gpuSurface != null && gpuSurface.getHolder().getSurface().isValid()) runSurfaceProbe(); });
        bench.addView(run, new LinearLayout.LayoutParams(-1, dp(42)));
        gpuSurface = new SurfaceView(this);
        gpuSurface.getHolder().setFormat(PixelFormat.RGBA_8888);
        bench.addView(gpuSurface, new LinearLayout.LayoutParams(-1, dp(88)));
        gpuSurface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) { if (probeRequested) runSurfaceProbe(); }
            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { if (probeRequested) runSurfaceProbe(); }
            @Override public void surfaceDestroyed(SurfaceHolder holder) { }
        });
        stockStatus = label("Stock Vulkan: waiting", 9, TEXT, false);
        stockStatus.setPadding(0, dp(4), 0, 0);
        bench.addView(stockStatus);
        panvkStatus = label("Private PanVK: waiting", 9, TEXT, false);
        panvkStatus.setPadding(0, dp(4), 0, 0);
        bench.addView(panvkStatus);
    }

    private void runSurfaceProbe() {
        if (probeRunning || gpuSurface == null) return;
        Surface surface = gpuSurface.getHolder().getSurface();
        if (surface == null || !surface.isValid()) return;
        if (computeShaderPath.isEmpty() || vertexShaderPath.isEmpty() || fragmentShaderPath.isEmpty()) {
            panvkStatus.setText("ERROR: SPIR-V shader assets are missing.");
            return;
        }
        probeRunning = true;
        stockStatus.setText("Stock Vulkan: running...");
        panvkStatus.setText("Private PanVK: running...");
        final String nativeLibraryDir = getApplicationInfo().nativeLibraryDir;
        new Thread(() -> {
            String stock, panvk;
            try {
                stock = nativeStockSurfaceReport(vertexShaderPath, fragmentShaderPath, surface);
                panvk = nativePanvkReport(nativeLibraryDir, computeShaderPath, vertexShaderPath, fragmentShaderPath, surface);
            } catch (Throwable error) {
                stock = "Stock Vulkan test aborted: " + error;
                panvk = "Private PanVK test aborted: " + error;
            }
            final String s = stock, p = panvk;
            runOnUiThread(() -> {
                if (stockStatus != null) stockStatus.setText(s);
                if (panvkStatus != null) panvkStatus.setText(p);
                probeRunning = false;
                probeRequested = false;
            });
        }, "KL7-GPU-Diagnostics").start();
    }

    private void launchApp(ResolveInfo app) {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        intent.setClassName(app.activityInfo.packageName, app.activityInfo.name);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(intent); } catch (Exception ignored) { }
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && !"HOME".equals(activeTab)) {
            showTab("HOME");
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus) applyImmersiveMode();
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyImmersiveMode(); installNativeAssets(); loadApps(); showWelcomeScreen();
    }
}
