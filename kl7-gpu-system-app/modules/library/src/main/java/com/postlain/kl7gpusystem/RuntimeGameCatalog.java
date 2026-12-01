package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.documentfile.provider.DocumentFile;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class RuntimeGameCatalog {
    private static final int REQUEST_FOLDER = 4928;
    private static final String PREFS = "postlain_game_folders";
    private static final String KEY = "tree_uris";
    private RuntimeGameCatalog(){}

    static void choose(ConsoleHost host){
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { host.startActivityForResult(intent, REQUEST_FOLDER); }
        catch (RuntimeException error) {
            host.showInfo("GAME IMPORT", host.configText(
                    "Android cannot open the folder picker.", "Không mở được trình chọn thư mục."));
        }
    }

    static boolean onFolderResult(ConsoleHost host,int code,int result,Intent data){
        if(code != REQUEST_FOLDER)return false;
        if(result != Activity.RESULT_OK || data == null || data.getData() == null)return true;
        Uri uri = data.getData();
        int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if(flags == 0){
            host.showInfo("GAME IMPORT", "Folder read access was not granted.");
            return true;
        }
        try { host.getContentResolver().takePersistableUriPermission(uri, flags); }
        catch (SecurityException error){
            host.showInfo("GAME IMPORT", "Android did not persist the folder permission.");
            return true;
        }
        new Thread(()->{
            String failure=null;
            try {
                DocumentFile folder=DocumentFile.fromTreeUri(host,uri);
                if(folder == null || !folder.isDirectory() || !folder.canRead())
                    throw new IllegalArgumentException("Selected folder is not accessible");
                if(folder.listFiles().length==0)
                    throw new IllegalArgumentException("Selected folder is empty");
                Set<String> saved = new HashSet<>(
                    host.getSharedPreferences(PREFS,0).getStringSet(KEY,new HashSet<>()));
                saved.add(uri.toString());
                host.getSharedPreferences(PREFS,0).edit().putStringSet(KEY,saved).apply();
            } catch (RuntimeException error) {
                failure=error.getMessage()==null?"Import failed":error.getMessage();
            }
            String message=failure;
            host.runOnUiThread(()->{
                if(host.isFinishing() || host.isDestroyed())return;
                if(message!=null)host.showInfo("GAME IMPORT",message);
                else if("LIBRARY".equals(host.tab))host.showTab("LIBRARY");
            });
        },"Postlain-Folder-Import").start();
        return true;
    }

    private static boolean hasReadPermission(ConsoleHost host,Uri uri){
        for(UriPermission permission:host.getContentResolver().getPersistedUriPermissions()){
            if(permission.isReadPermission() && uri.equals(permission.getUri()))return true;
        }
        return false;
    }

    static void mount(ConsoleHost host,LinearLayout page){
        LinearLayout section=new LinearLayout(host);
        section.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,host.uy(170));
        area.bottomMargin=host.uy(12);
        page.addView(section,area);
        TextView heading=host.cinematicText(
            host.configText("FOLDER GAMES","GAME TỪ THƯ MỤC"),24,true);
        section.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(35)));
        HorizontalScrollView shelf=new HorizontalScrollView(host);
        shelf.setHorizontalScrollBarEnabled(false);
        section.addView(shelf,new LinearLayout.LayoutParams(-1,host.uy(125)));
        LinearLayout cards=new LinearLayout(host);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        shelf.addView(cards);
        TextView loading=host.cinematicText(
            host.configText("Reading game folders…","Đang đọc thư mục game…"),20,false);
        cards.addView(loading);
        new Thread(()->{
            List<FolderItem> entries=new ArrayList<>();
            Set<String> saved=host.getSharedPreferences(PREFS,0)
                .getStringSet(KEY,new HashSet<>());
            for(String raw:saved){
                try {
                    Uri uri=Uri.parse(raw);
                    boolean allowed=hasReadPermission(host,uri);
                    DocumentFile folder=allowed?DocumentFile.fromTreeUri(host,uri):null;
                    String name=folder!=null?folder.getName():null;
                    if(name==null || name.trim().isEmpty())name="Unavailable folder";
                    entries.add(new FolderItem(raw,name,allowed&&folder!=null&&folder.isDirectory()));
                } catch(RuntimeException ignored) {
                    entries.add(new FolderItem(raw,"Unavailable folder",false));
                }
            }
            entries.sort((a,b)->a.name.compareToIgnoreCase(b.name));
            host.runOnUiThread(()->{
                if(host.isDestroyed()||host.isFinishing()||!section.isAttachedToWindow())return;
                cards.removeAllViews();
                if(entries.isEmpty()){
                    TextView empty=host.cinematicText(host.configText(
                        "Use IMPORT FOLDER to add game data","Chọn NHẬP THƯ MỤC để thêm dữ liệu game"),21,false);
                    empty.setTextColor(0xffaebfd5);
                    cards.addView(empty);
                    return;
                }
                boolean any=false;
                for(FolderItem item:entries){
                    if(!item.name.toLowerCase(Locale.ROOT)
                        .contains(host.search.toLowerCase(Locale.ROOT)))continue;
                    any=true;
                    LinearLayout card=new LinearLayout(host);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setGravity(Gravity.CENTER_VERTICAL);
                    card.setPadding(host.ux(16),host.uy(8),host.ux(12),host.uy(8));
                    card.setFocusable(true);
                    card.setClickable(true);
                    card.setBackground(host.v3Glass(0x3b47617d,0x30203044,0,10));
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(host.ux(325),host.uy(110));
                    lp.rightMargin=host.ux(14);
                    cards.addView(card,lp);
                    TextView name=host.cinematicText(item.name,24,true);
                    card.addView(name,new LinearLayout.LayoutParams(-1,host.uy(52)));
                    TextView status=host.cinematicText(item.available?
                        host.configText("ENGINE REQUIRED","CẦN ENGINE"):
                        host.configText("ACCESS LOST","MẤT QUYỀN"),17,false);
                    status.setTextColor(item.available?0xffc9d8ec:0xffffa7a7);
                    card.addView(status);
                    card.setOnClickListener(v->details(host,item));
                    card.setOnFocusChangeListener((v,focused)->{
                        if(focused)host.cue(0);
                        card.setBackground(host.v3Glass(focused?0x6688a8c5:0x3b47617d,
                            0x30203044,focused?0xffe4f1ff:0,10));
                    });
                }
                if(!any){
                    TextView empty=host.cinematicText(host.configText(
                        "No matching folder games","Không có thư mục game phù hợp"),21,false);
                    cards.addView(empty);
                }
            });
        },"Postlain-Folder-Catalog").start();
    }

    private static void details(ConsoleHost host,FolderItem item){
        LinearLayout panel=new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        TextView description=host.cinematicText(host.configText(
            "This folder is registered. Playing non-APK game data requires a compatible native engine. No engine is installed by this importer.",
            "Đã thêm thư mục. Cần engine native tương thích để chơi game không phải APK. Tính năng nhập chưa cài engine."),22,false);
        description.setSingleLine(false);
        description.setMaxLines(8);
        panel.addView(description,new LinearLayout.LayoutParams(-1,host.uy(160)));
        TextView remove=host.v3Action(host.configText(
            "REMOVE FROM LIBRARY","XÓA KHỎI THƯ VIỆN"),false);
        panel.addView(remove,new LinearLayout.LayoutParams(-1,host.uy(70)));
        android.app.Dialog dialog=host.panel(item.name,panel);
        remove.setOnClickListener(v->{
            Set<String> saved=new HashSet<>(host.getSharedPreferences(PREFS,0)
                .getStringSet(KEY,new HashSet<>()));
            saved.remove(item.uri);
            host.getSharedPreferences(PREFS,0).edit().putStringSet(KEY,saved).apply();
            dialog.dismiss();
            if("LIBRARY".equals(host.tab))host.showTab("LIBRARY");
        });
        dialog.show();
    }

    private static final class FolderItem {
        final String uri,name;
        final boolean available;
        FolderItem(String uri,String name,boolean available){
            this.uri=uri;this.name=name;this.available=available;
        }
    }
}
