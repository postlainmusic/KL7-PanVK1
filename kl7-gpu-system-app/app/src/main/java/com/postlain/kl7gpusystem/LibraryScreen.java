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

/** Separate LIBRARY presentation. Navigation and lifecycle remain owned by MainActivity. */
final class LibraryScreen {
    private LibraryScreen() {}
    static void render(MainActivity host) {
        FrameLayout scene=new FrameLayout(host);
        host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        host.v3GlassBackdrop(scene,true);
        ImageView libraryArt=new ImageView(host);libraryArt.setScaleType(ImageView.ScaleType.CENTER_CROP);scene.addView(libraryArt,new FrameLayout.LayoutParams(-1,-1));
        View libraryShade=new View(host);libraryShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xe4071020,0xbf0b1425,0x790b1628}));scene.addView(libraryShade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout page=new LinearLayout(host);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(host.ux(92),host.uy(118),host.ux(92),host.uy(94));
        scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(header,new LinearLayout.LayoutParams(-1,host.uy(103)));
        TextView heading=host.cinematicText("Library",51,false);
        header.addView(heading,new LinearLayout.LayoutParams(0,-1,1));
        List<ResolveInfo> games=host.selectedApps();
        TextView count=host.cinematicText(games.size()+" titles",24,false);
        count.setTextColor(0xffb6c8db);header.addView(count);
        LinearLayout controls=new LinearLayout(host);controls.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams filters=new LinearLayout.LayoutParams(-1,host.uy(105));
        filters.bottomMargin=host.uy(21);page.addView(controls,filters);
        TextView all=host.v3Action("All games",false),recent=host.v3Action("Recent",false);
        TextView searchButton=host.v3Action("Search",false),add=host.v3Action("+ Add game",true);
        TextView remove=host.v3Action("− Remove",false);
        TextView[] actions={all,recent,searchButton,add,remove};
        int[] widths={210,190,196,255,220};
        remove.setOnClickListener(v->{if(host.selected!=null&&host.selectedPackages.contains(host.selected.activityInfo.packageName))host.showGameDetails(host.selected);else host.showInfo("Remove game","Select a game first.");});
        for(int i=0;i<actions.length;i++){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(host.ux(widths[i]),host.uy(65));
            lp.rightMargin=host.ux(17);controls.addView(actions[i],lp);
        }
        all.setOnClickListener(v->{host.filter="NAME";host.search="";host.showTab("LIBRARY");});
        recent.setOnClickListener(v->{host.filter="RECENT";host.showTab("LIBRARY");});
        searchButton.setOnClickListener(v->{
            EditText query=new EditText(host);query.setTextColor(Color.WHITE);
            query.setSingleLine(true);query.setText(host.search);query.setHint("Search titles");
            LinearLayout form=new LinearLayout(host);form.setOrientation(LinearLayout.VERTICAL);
            form.addView(query,new LinearLayout.LayoutParams(-1,host.dp(55)));
            android.app.Dialog d=host.panel("Search library",form);
            TextView submit=host.v3Action("Search",true);
            form.addView(submit,new LinearLayout.LayoutParams(-1,host.dp(52)));
            submit.setOnClickListener(button->{host.search=query.getText().toString().trim();d.dismiss();host.showTab("LIBRARY");});
            d.show();
        });
        add.setOnClickListener(v->host.showAndroidAppPicker());
        if("RECENT".equals(host.filter))games.sort(Comparator.comparingLong(
            (ResolveInfo g)->host.getPreferences(host.MODE_PRIVATE).getLong("played_"+g.activityInfo.packageName,0)).reversed());
        games.removeIf(g->!g.loadLabel(host.getPackageManager()).toString().toLowerCase(Locale.ROOT)
            .contains(host.search.toLowerCase(Locale.ROOT)));
        if(games.isEmpty()){
            TextView empty=host.cinematicText(host.search.isEmpty()?"Your library is empty. Add a game to begin.":"No matching games",30,false);
            empty.setGravity(Gravity.CENTER);page.addView(empty,new LinearLayout.LayoutParams(-1,0,1));return;
        }
        ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);scroll.setClipChildren(false);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        GridLayout grid=new GridLayout(host);grid.setColumnCount(4);grid.setClipChildren(false);
        grid.setClipToPadding(false);scroll.addView(grid);
        int available=host.getResources().getDisplayMetrics().widthPixels-host.ux(184);
        int cellW=(available-host.ux(24)*4)/4;
        int cardH=Math.round(cellW*.47f);
        for(ResolveInfo game:games){
            String pkg=game.activityInfo.packageName;
            String name=game.loadLabel(host.getPackageManager()).toString();
            LinearLayout cell=new LinearLayout(host);cell.setOrientation(LinearLayout.VERTICAL);
            cell.setFocusable(true);cell.setFocusableInTouchMode(true);cell.setClickable(true);
            GridLayout.LayoutParams gp=new GridLayout.LayoutParams();
            gp.width=cellW;gp.height=cardH+host.uy(35);gp.setMargins(host.ux(12),host.uy(12),host.ux(12),host.uy(13));
            grid.addView(cell,gp);
            FrameLayout card=new FrameLayout(host);card.setClipChildren(false);
            android.graphics.drawable.Drawable appIcon=game.loadIcon(host.getPackageManager());
            card.setBackground(host.adaptiveCard(appIcon,false));
            card.setClipToOutline(true);
            cell.addView(card,new LinearLayout.LayoutParams(-1,cardH));
            String art=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getString("hero_art_"+pkg,"");
            ImageView image=new ImageView(host);
            // Art is a subtle backdrop. The actual installed application's icon remains visible.
            if(!art.isEmpty()){
                ImageView cover=new ImageView(host);
                cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                card.addView(cover,new FrameLayout.LayoutParams(-1,-1));
                cover.setAlpha(.42f);
                host.loadCover(cover,art,cellW*2,false);
                View scrim=new View(host);
                scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xc7152038,0x65152236,0x9c0c1427}));
                card.addView(scrim,new FrameLayout.LayoutParams(-1,-1));
            }
            image.setImageDrawable(appIcon);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(cellW/3,cellW/3,Gravity.LEFT|Gravity.CENTER_VERTICAL);
            ip.leftMargin=host.ux(14);card.addView(image,ip);
            TextView label=host.cinematicText(name,25,true);
            label.setSingleLine(false);label.setMaxLines(2);label.setGravity(Gravity.CENTER_VERTICAL);
            label.setTextColor(Color.luminance(host.iconEdgeColor(appIcon))>.42?0xff132033:Color.WHITE);
            FrameLayout.LayoutParams titlePos=new FrameLayout.LayoutParams(cellW*5/9,-1,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            titlePos.rightMargin=host.ux(14);card.addView(label,titlePos);
            TextView platform=host.cinematicText(host.isGame(game)?"Android game":"Android app",17,false);
            platform.setTextColor(0xff9cb5ce);
            cell.addView(platform,new LinearLayout.LayoutParams(-1,host.uy(35)));
            cell.setOnClickListener(v->{host.selected=game;host.showGameDetails(game);});
            cell.setOnLongClickListener(v->{host.selected=game;host.showGameDetails(game);return true;});
            cell.setOnFocusChangeListener((v,focus)->{
                if(focus){host.cue(0);host.selected=game;((GlassMotionView)scene.getChildAt(0)).setBaseColor(host.ambientColor(appIcon));libraryArt.animate().cancel();if(art.isEmpty()){libraryArt.setTag("");libraryArt.setImageDrawable(null);}else{libraryArt.setAlpha(0f);host.loadCover(libraryArt,art,1920,true);}}
                card.setBackground(host.adaptiveCard(appIcon,focus));
                cell.animate().scaleX(focus?1.055f:1f).scaleY(focus?1.055f:1f)
                    .setDuration(host.v3MotionEnabled()?220:0).start();
            });
        }
    
    }

    static void showAndroidAppPicker(MainActivity host) {
        host.scanApps();host.openHomeOverlay();
        LinearLayout sheet=host.homeSheet("ADD TO LIBRARY",1100);
        ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
        sheet.addView(scroll,new LinearLayout.LayoutParams(-1,host.uy(490)));
        LinearLayout list=new LinearLayout(host);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);
        int count=0;
        for(ResolveInfo game:host.apps){
            String pkg=game.activityInfo.packageName;if(host.selectedPackages.contains(pkg))continue;count++;
            LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(host.ux(18),0,host.ux(18),0);row.setFocusable(true);row.setClickable(true);
            ImageView icon=new ImageView(host);icon.setImageDrawable(game.loadIcon(host.getPackageManager()));
            row.addView(icon,new LinearLayout.LayoutParams(host.uy(60),host.uy(60)));
            TextView label=host.cinematicText(game.loadLabel(host.getPackageManager()).toString(),26,true);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.leftMargin=host.ux(22);
            row.addView(label,lp);TextView plus=host.cinematicText("+",30,false);row.addView(plus);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,host.uy(84));rp.bottomMargin=host.uy(5);list.addView(row,rp);
            row.setBackground(host.v3Glass(0x17324b67,0x10151e30,0,12));
            row.setOnFocusChangeListener((v,f)->{if(f)host.cue(0);row.setBackground(host.v3Glass(f?0x865e7e9c:0x17324b67,0x10151e30,f?0xffd9e8ff:0,12));});
            row.setOnClickListener(v->{host.cue(1);host.selectedPackages.add(pkg);host.persistSelectedApps();
                host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).edit().putString("focused_game",pkg).apply();
                host.closeHomeOverlay();host.showTab("HOME");});
        }
        if(count==0)host.homeAction(list,"No more apps","Every available app is already added",host::closeHomeOverlay);
        host.homeAction(sheet,"○  Back","Close library picker",host::closeHomeOverlay);
        View focus=host.firstFocusable(list);if(focus!=null)focus.requestFocus();
    
    }

}
