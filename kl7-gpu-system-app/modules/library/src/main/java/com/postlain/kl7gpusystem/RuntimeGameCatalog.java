package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.content.Intent;
import android.content.UriPermission;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.documentfile.provider.DocumentFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class RuntimeGameCatalog {
    private static final int REQUEST_FOLDER=4928;
    private static final String PREFS="postlain_game_folders";
    private static final String KEY="tree_uris";
    private static final int MAX_DEPTH=4;
    private static final int MAX_DIRECTORIES=1200;
    private static final int MAX_GAMES=200;
    private static final int MAX_CHILDREN=2048;

    private RuntimeGameCatalog(){}

    static void choose(ConsoleHost host){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{host.startActivityForResult(intent,REQUEST_FOLDER);}
        catch(RuntimeException error){host.showInfo("GAME IMPORT",
            host.configText("Android cannot open the folder picker.",
                "Không mở được trình chọn thư mục."));}
    }

    static boolean onFolderResult(ConsoleHost host,int code,int result,Intent data){
        if(code!=REQUEST_FOLDER)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri uri=data.getData();
        int flags=data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if(flags==0){
            host.showInfo("GAME IMPORT","Folder read access was not granted.");
            return true;
        }
        try{host.getContentResolver().takePersistableUriPermission(uri,flags);}
        catch(SecurityException error){
            host.showInfo("GAME IMPORT","Android did not persist the folder permission.");
            return true;
        }
        new Thread(()->{
            String failure=null;
            try{
                DocumentFile folder=DocumentFile.fromTreeUri(host,uri);
                if(folder==null||!folder.isDirectory()||!folder.canRead())
                    throw new IllegalArgumentException("Selected folder is not accessible");
                Set<String> saved=new HashSet<>(
                    host.getSharedPreferences(PREFS,0).getStringSet(KEY,Collections.emptySet()));
                saved.add(uri.toString());
                host.getSharedPreferences(PREFS,0).edit().putStringSet(KEY,saved).apply();
            }catch(RuntimeException error){
                failure=error.getMessage()==null?"Import failed":error.getMessage();
            }
            final String problem=failure;
            host.runOnUiThread(()->{
                if(host.isFinishing()||host.isDestroyed())return;
                if(problem!=null)host.showInfo("GAME IMPORT",problem);
                else if("LIBRARY".equals(host.tab))host.showTab("LIBRARY");
            });
        },"Postlain-Game-Import").start();
        return true;
    }

    private static boolean canReadTree(ConsoleHost host,Uri uri){
        for(UriPermission permission:host.getContentResolver().getPersistedUriPermissions())
            if(permission.isReadPermission()&&uri.equals(permission.getUri()))return true;
        return false;
    }

    private static List<DocumentFile> roots(ConsoleHost host){
        ArrayList<DocumentFile> roots=new ArrayList<>();
        if(PostlainStorage.hasAllFilesAccess()){
            java.io.File games=new java.io.File(PostlainStorage.publicPath(),"Games");
            if(games.isDirectory())roots.add(DocumentFile.fromFile(games));
        }else{
            DocumentFile games=PostlainStorage.folder(host,"Games");
            if(games!=null&&games.isDirectory())roots.add(games);
        }
        Set<String> selected=host.getSharedPreferences(PREFS,0)
            .getStringSet(KEY,Collections.emptySet());
        for(String raw:selected){
            try{
                Uri uri=Uri.parse(raw);
                if(PostlainStorage.hasAllFilesAccess()&&
                    "com.android.externalstorage.documents".equals(uri.getAuthority())){
                    String folderId=DocumentsContract.getTreeDocumentId(uri)
                        .toLowerCase(Locale.ROOT);
                    if(folderId.equals("primary:postlain_launcher")||
                        folderId.equals("primary:postlain_launcher/games")||
                        folderId.startsWith("primary:postlain_launcher/games/"))continue;
                }
                if(!canReadTree(host,uri))continue;
                DocumentFile folder=DocumentFile.fromTreeUri(host,uri);
                if(folder!=null&&folder.isDirectory()&&folder.canRead())roots.add(folder);
            }catch(RuntimeException ignored){}
        }
        return roots;
    }

    private static final class Game {
        final String id,title,type,status;
        final Uri folder;
        Game(String id,String title,String type,String status,Uri folder){
            this.id=id;this.title=title;this.type=type;this.status=status;
            this.folder=folder;
        }
    }

    private static final class Pending {
        final DocumentFile folder;
        final int depth;
        Pending(DocumentFile folder,int depth){this.folder=folder;this.depth=depth;}
    }

    private static Set<String> names(DocumentFile directory,boolean filesOnly){
        Set<String> result=new HashSet<>();
        if(directory==null||!directory.isDirectory())return result;
        DocumentFile[] entries=directory.listFiles();
        if(entries.length>MAX_CHILDREN)return result;
        for(DocumentFile file:entries){
            if(filesOnly&&file.isFile())result.add(GameFolderSignature.lower(file.getName()));
            if(!filesOnly&&file.isDirectory())result.add(GameFolderSignature.lower(file.getName()));
        }
        return result;
    }

    private static Game recognize(DocumentFile folder,Map<String,DocumentFile> files,
                                  Map<String,DocumentFile> directories){
        DocumentFile nestedGame=directories.get("game");
        Set<String> directFiles=files.keySet();
        Set<String> directFolders=directories.keySet();
        Set<String> nestedFiles=names(nestedGame,true);
        Set<String> nestedFolders=names(nestedGame,false);
        DocumentFile update=directories.get("update");
        if(update==null&&nestedGame!=null){
            for(DocumentFile child:nestedGame.listFiles()){
                if(child.isDirectory()&&
                   "update".equals(GameFolderSignature.lower(child.getName()))){
                    update=child;
                    break;
                }
            }
        }
        GameFolderSignature.Result recognized=GameFolderSignature.detect(
            directFiles,directFolders,nestedFiles,nestedFolders,names(update,true));
        return recognized==null?null:new Game(folder.getUri().toString(),
            recognized.title,recognized.type,recognized.status,folder.getUri());
    }

    private static List<Game> discover(ConsoleHost host){
        ArrayList<Game> games=new ArrayList<>();
        Set<String> visited=new HashSet<>();
        ArrayList<Pending> queue=new ArrayList<>();
        for(DocumentFile root:roots(host))queue.add(new Pending(root,0));
        int position=0;
        int scanned=0;
        while(position<queue.size()&&scanned<MAX_DIRECTORIES&&games.size()<MAX_GAMES){
            Pending item=queue.get(position++);
            DocumentFile folder=item.folder;
            if(folder==null||!folder.isDirectory()||!folder.canRead())continue;
            String key=folder.getUri().toString();
            if(!visited.add(key))continue;
            scanned++;
            DocumentFile[] children;
            try{children=folder.listFiles();}
            catch(RuntimeException error){continue;}
            if(children.length>MAX_CHILDREN)continue;
            Map<String,DocumentFile> files=new HashMap<>();
            Map<String,DocumentFile> dirs=new HashMap<>();
            for(DocumentFile child:children){
                String name=GameFolderSignature.lower(child.getName());
                if(child.isDirectory())dirs.put(name,child);
                else if(child.isFile())files.put(name,child);
            }
            Game game=recognize(folder,files,dirs);
            if(game!=null){
                games.add(game);
                continue;
            }
            if(item.depth>=MAX_DEPTH)continue;
            for(DocumentFile child:dirs.values()){
                String name=GameFolderSignature.lower(child.getName());
                if(name.equals("cache")||name.equals("logs")||name.equals("saves")||
                    name.equals("mods")||name.equals("screenshots")||
                    name.equals("updates")||name.equals("drivers"))continue;
                queue.add(new Pending(child,item.depth+1));
            }
        }
        games.sort(Comparator.comparing(g->g.title.toLowerCase(Locale.ROOT)));
        return games;
    }

    static void mount(ConsoleHost host,GridLayout grid,int cellWidth,int cardHeight,int gap){
        new Thread(()->{
            List<Game> games=discover(host);
            host.runOnUiThread(()->{
                if(host.isDestroyed()||host.isFinishing()||!grid.isAttachedToWindow())return;
                for(Game game:games){
                    if(!game.title.toLowerCase(Locale.ROOT)
                        .contains(host.search.toLowerCase(Locale.ROOT)))continue;
                    LinearLayout cell=new LinearLayout(host);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setFocusable(true);
                    cell.setClickable(true);
                    GridLayout.LayoutParams gp=new GridLayout.LayoutParams();
                    gp.width=cellWidth;
                    gp.height=cardHeight+host.uy(35);
                    gp.setMargins(gap/2,host.uy(12),gap-gap/2,host.uy(13));
                    grid.addView(cell,gp);
                    FrameLayout card=new FrameLayout(host);
                    GradientDrawable background=new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        new int[]{0xff294968,0xff0a1327});
                    background.setCornerRadius(host.ux(22));
                    card.setBackground(background);
                    cell.addView(card,new LinearLayout.LayoutParams(-1,cardHeight));
                    TextView title=host.cinematicText(game.title,27,true);
                    title.setSingleLine(false);
                    title.setMaxLines(3);
                    title.setGravity(Gravity.CENTER);
                    title.setPadding(host.ux(14),0,host.ux(14),0);
                    card.addView(title,new FrameLayout.LayoutParams(-1,-1));
                    TextView type=host.cinematicText("Runtime · "+game.status,16,false);
                    type.setTextColor(0xffc4d4e8);
                    type.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    cell.addView(type,new LinearLayout.LayoutParams(-1,host.uy(35)));
                    cell.setOnClickListener(v->details(host,game));
                    cell.setOnFocusChangeListener((v,focus)->{
                        if(focus)host.cue(0);
                        cell.animate().scaleX(focus?1.055f:1f)
                            .scaleY(focus?1.055f:1f)
                            .setDuration(host.v3MotionEnabled()?220:0).start();
                    });
                }
            });
        },"Postlain-Game-Discovery").start();
    }

    private static void details(ConsoleHost host,Game game){
        List<GameRuntimeBridge.Engine> engines=GameRuntimeBridge.find(host,game.type,game.folder);
        boolean shareable=RuntimeEngineProtocol.shareableScheme(game.folder.getScheme());
        LinearLayout body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(host.ux(6),host.uy(8),host.ux(6),host.uy(4));

        TextView state=host.cinematicText(game.status,23,true);
        state.setTextColor(0xffdbeeff);
        state.setSingleLine(false);
        body.addView(state,new LinearLayout.LayoutParams(-1,-2));

        String engineState=engines.isEmpty()
            ? "ENGINE: NO COMPATIBLE RUNTIME DETECTED"
            : "ENGINE: "+engines.size()+" COMPATIBLE RUNTIME"+(engines.size()==1?"":"S");
        TextView readiness=host.cinematicText(engineState,21,true);
        readiness.setTextColor(engines.isEmpty()?0xffffbf8f:0xffa5e9ce);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);
        rp.topMargin=host.uy(15);
        body.addView(readiness,rp);

        String guidance=shareable
            ? "Imported folder: Android SAF read-only access."
            : "Folder is indexed from storage. Use IMPORT FOLDER to grant a safe "+
              "Android document-tree URI before launching an external runtime.";
        TextView access=host.cinematicText(guidance,20,false);
        access.setSingleLine(false);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);
        ap.topMargin=host.uy(12);
        body.addView(access,ap);

        TextView graphics=host.cinematicText(RuntimeGpuProbe.summary(host),19,false);
        graphics.setSingleLine(false);
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,-2);
        gp.topMargin=host.uy(14);
        body.addView(graphics,gp);

        if(engines.isEmpty()){
            TextView notice=host.cinematicText(
                "Game archives are not executable. Install a compatible, authorized "+
                "Android ARM64 engine that implements POSTLAIN Runtime V1. "+
                "Bundled PanVK cannot replace a missing game engine.",20,false);
            notice.setSingleLine(false);
            LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);
            np.topMargin=host.uy(17);
            body.addView(notice,np);
        }else{
            TextView notice=host.cinematicText(
                "Select an engine to grant read-only access to this game folder. "+
                "Launching the engine does not prove that gameplay or rendering works.",19,false);
            notice.setSingleLine(false);
            body.addView(notice,new LinearLayout.LayoutParams(-1,-2));
        }
        android.app.Dialog dialog=host.compactPanel(game.title,body);
        for(GameRuntimeBridge.Engine engine:engines){
            TextView action=host.v3Action("LAUNCH WITH "+engine.label.toUpperCase(Locale.ROOT),true);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,host.uy(62));
            bp.topMargin=host.uy(14);
            body.addView(action,bp);
            action.setOnClickListener(v->{
                dialog.dismiss();
                GameRuntimeBridge.launch(host,game.title,game.type,game.folder,engine);
            });
        }
        dialog.show();
    }
}
