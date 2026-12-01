package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;
import androidx.documentfile.provider.DocumentFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PostlainStorage {
    public static final int REQUEST=4923;
    public static final String NAME="POSTLAIN_LAUNCHER";
    private static final String TAG="PostlainStorage";
    private static final String[] CHILDREN={
        "Analyzer","Artwork","Backups","Cache","Cinema","Config","Drivers",
        "Languages","Logs","Manifests","Media","Mods","Modules","Music",
        "Profiles","Runtimes","Saves","Screenshots","Themes","Updates"
    };
    private static final String SCHEMA_MARKER=".postlain-storage-v2";
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"Postlain-Storage");
        t.setDaemon(true);
        return t;
    });

    private PostlainStorage(){}

    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("postlain_storage",Context.MODE_PRIVATE);
    }

    public static File publicPath(){
        return new File(Environment.getExternalStorageDirectory(),NAME);
    }

    public static boolean hasAllFilesAccess(){
        return Build.VERSION.SDK_INT>=Build.VERSION_CODES.R &&
            Environment.isExternalStorageManager();
    }

    public static File publicDataPath(){
        return new File(publicPath(),"launcherdata");
    }

    private static boolean inside(File file,File parent)throws IOException{
        String base=parent.getCanonicalPath()+File.separator;
        return file.getCanonicalPath().startsWith(base);
    }

    private static void removeOld(File entry,File root,File games)throws IOException{
        if(!inside(entry,root))throw new IOException("Storage deletion escaped POSTLAIN root");
        String gamePath=games.getCanonicalPath();
        String current=entry.getCanonicalPath();
        if(current.equals(gamePath)||current.startsWith(gamePath+File.separator))
            throw new IOException("Protected Games path encountered");
        if(Files.isSymbolicLink(entry.toPath()))throw new IOException("Symbolic link cannot be migrated");
        if(entry.isDirectory()){
            File[] files=entry.listFiles();
            if(files==null)throw new IOException("Directory cannot be listed: "+entry.getName());
            for(File child:files)removeOld(child,root,games);
        }
        if(!entry.delete())throw new IOException("Cannot delete legacy entry: "+entry.getName());
    }

    private static boolean migrateSharedStorage(File root){
        File data=new File(root,"launcherdata");
        File marker=new File(data,SCHEMA_MARKER);
        if(marker.isFile())return true;
        try{
            File games=new File(root,"Games");
            if(Files.isSymbolicLink(root.toPath())||Files.isSymbolicLink(games.toPath())||
               Files.isSymbolicLink(data.toPath()))
                throw new IOException("Unsafe storage link");
            if(!root.getCanonicalPath().equals(publicPath().getCanonicalPath()))
                throw new IOException("Unexpected POSTLAIN root");
            if(!games.exists()&&!games.mkdirs())throw new IOException("Cannot create protected Games");
            if(!games.isDirectory())throw new IOException("Games is not a directory");
            File[] entries=root.listFiles();
            if(entries==null)throw new IOException("Cannot enumerate POSTLAIN root");
            for(File entry:entries){
                if("Games".equals(entry.getName())||"launcherdata".equals(entry.getName()))continue;
                removeOld(entry,root,games);
            }
            if(data.exists()&&!data.isDirectory())throw new IOException("launcherdata is not a directory");
            if(!data.exists()&&!data.mkdirs())throw new IOException("Cannot create launcherdata");
            File[] old=data.listFiles();
            if(old==null)throw new IOException("Cannot inspect launcherdata");
            for(File entry:old)removeOld(entry,root,games);
            try(FileOutputStream out=new FileOutputStream(marker)){
                out.write("storage=2\nprotected=Games\n".getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            Log.i(TAG,"Storage schema v2 migrated; Games preserved");
            return true;
        }catch(IOException|SecurityException failure){
            Log.e(TAG,"Storage migration stopped without touching Games",failure);
            return false;
        }
    }

    private static boolean ensurePublicFolders(){
        if(!hasAllFilesAccess())return false;
        if(!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())){
            Log.w(TAG,"Shared storage is not mounted for writing");
            return false;
        }
        File directory=publicPath();
        if(!(directory.isDirectory()||directory.mkdirs())||!directory.canWrite()){
            Log.w(TAG,"Unable to create writable root "+directory.getAbsolutePath());
            return false;
        }
        if(!migrateSharedStorage(directory))return false;
        File data=publicDataPath();
        if(!(data.isDirectory()||data.mkdirs())||!data.canWrite())return false;
        boolean complete=true;
        for(String child:CHILDREN){
            File folder=new File(data,child);
            if(!(folder.isDirectory()||folder.mkdirs())||!folder.canWrite()){
                Log.w(TAG,"Unable to create writable directory "+folder.getAbsolutePath());
                complete=false;
            }
        }
        return complete;
    }

    private static DocumentFile legacyRoot(Context c){
        String stored=prefs(c).getString("uri","");
        if(stored.isEmpty())return null;
        try{
            Uri uri=Uri.parse(stored);
            boolean allowed=false;
            for(UriPermission grant:c.getContentResolver().getPersistedUriPermissions()){
                if(uri.equals(grant.getUri())&&grant.isReadPermission()&&grant.isWritePermission()){
                    allowed=true;
                    break;
                }
            }
            if(!allowed)return null;
            DocumentFile root=DocumentFile.fromTreeUri(c,uri);
            return root!=null&&root.isDirectory()&&root.canWrite()?root:null;
        }catch(RuntimeException error){
            Log.w(TAG,"Previously selected storage folder is inaccessible",error);
            return null;
        }
    }

    public static DocumentFile root(Context c){
        if(hasAllFilesAccess()){
            File directory=publicPath();
            return directory.isDirectory()&&directory.canWrite()?
                DocumentFile.fromFile(directory):null;
        }
        return legacyRoot(c);
    }

    public static boolean ready(Context c){return root(c)!=null;}

    public static String status(Context c){
        if(hasAllFilesAccess()){
            return ready(c)?publicPath().getAbsolutePath()+" · connected":
                publicPath().getAbsolutePath()+" · setup required";
        }
        return legacyRoot(c)!=null?
            "POSTLAIN_LAUNCHER · folder access connected":
            "POSTLAIN_LAUNCHER · storage access required";
    }

    private static void ensureLegacyFolders(Context c){
        DocumentFile directory=legacyRoot(c);
        if(directory==null)return;
        DocumentFile games=directory.findFile("Games");
        if(games==null)directory.createDirectory("Games");
        else if(!games.isDirectory())return;
        DocumentFile data=directory.findFile("launcherdata");
        if(data==null)data=directory.createDirectory("launcherdata");
        if(data==null||!data.isDirectory())return;
        for(String child:CHILDREN){
            DocumentFile existing=data.findFile(child);
            if(existing==null){
                if(data.createDirectory(child)==null)Log.w(TAG,"Failed to create "+child);
            }else if(!existing.isDirectory()){
                Log.w(TAG,"Cannot use "+child+" because a file already exists");
            }
        }
    }

    public static void ensure(Context c){
        if(hasAllFilesAccess()){
            ensurePublicFolders();
        }else{
            ensureLegacyFolders(c);
        }
    }

    private static void ensureAsync(Context c,boolean showFeedback){
        Context app=c.getApplicationContext();
        WORKER.execute(()->{
            boolean success=hasAllFilesAccess()?ensurePublicFolders():false;
            if(!hasAllFilesAccess()){
                ensureLegacyFolders(app);
                success=legacyRoot(app)!=null;
            }
            final boolean ready=success;
            if(showFeedback&&c instanceof Activity){
                Activity a=(Activity)c;
                a.runOnUiThread(()->{
                    if(a.isFinishing()||a.isDestroyed())return;
                    Toast.makeText(a,ready?"POSTLAIN storage ready":
                        "POSTLAIN storage setup incomplete",Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    public static DocumentFile folder(Context c,String name){
        boolean games="Games".equals(name),known=games;
        for(String child:CHILDREN)if(child.equals(name)){known=true;break;}
        if(!known)return null;
        if(hasAllFilesAccess()){
            if(!ensurePublicFolders())return null;
            File file=games?new File(publicPath(),"Games"):new File(publicDataPath(),name);
            return file.isDirectory()?DocumentFile.fromFile(file):null;
        }
        DocumentFile directory=legacyRoot(c);
        if(directory==null)return null;
        if(!games){
            directory=directory.findFile("launcherdata");
            if(directory==null||!directory.isDirectory())return null;
        }
        DocumentFile existing=directory.findFile(name);
        if(existing!=null)return existing.isDirectory()?existing:null;
        return directory.createDirectory(name);
    }

    private static void requestTree(Activity a){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION|
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{
            a.startActivityForResult(intent,REQUEST);
        }catch(ActivityNotFoundException|SecurityException error){
            Toast.makeText(a,"Android storage picker is unavailable",Toast.LENGTH_LONG).show();
        }
    }

    public static void request(Activity a){
        prefs(a).edit().putBoolean("all_files_prompted_v1",true).apply();
        if(hasAllFilesAccess()){
            ensureAsync(a,true);
            return;
        }
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R){
            Intent applicationSettings=new Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:"+a.getPackageName()));
            try{
                a.startActivity(applicationSettings);
                prefs(a).edit().putBoolean("all_files_request_pending",true).apply();
                return;
            }catch(ActivityNotFoundException|SecurityException error){
                Log.w(TAG,"App-specific all-files settings unavailable",error);
            }
            try{
                a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                prefs(a).edit().putBoolean("all_files_request_pending",true).apply();
                return;
            }catch(ActivityNotFoundException|SecurityException error){
                Log.w(TAG,"System all-files settings unavailable",error);
            }
        }
        requestTree(a);
    }

    public static void firstRun(Activity a){
        if(hasAllFilesAccess()){
            ensureAsync(a,false);
            return;
        }
        if(legacyRoot(a)!=null)ensureAsync(a,false);
        if(prefs(a).getBoolean("all_files_prompted_v1",false))return;
        new AlertDialog.Builder(a)
            .setTitle("POSTLAIN STORAGE")
            .setMessage("POSTLAIN needs Android's All files access permission to automatically create /storage/emulated/0/POSTLAIN_LAUNCHER/ and its folders. Grant it once in Android Settings. You can skip this and use the folder picker instead.")
            .setPositiveButton("Open settings",(dialog,which)->request(a))
            .setNeutralButton("Choose folder",(dialog,which)->{
                prefs(a).edit().putBoolean("all_files_prompted_v1",true).apply();
                requestTree(a);
            })
            .setNegativeButton("Later",(dialog,which)->
                prefs(a).edit().putBoolean("all_files_prompted_v1",true).apply())
            .show();
    }

    public static void onResume(Context c){
        PostlainLogger.syncPublic();
        if(hasAllFilesAccess()){
            boolean feedback=prefs(c).getBoolean("all_files_request_pending",false);
            if(feedback)prefs(c).edit().putBoolean("all_files_request_pending",false).apply();
            ensureAsync(c,feedback);
        }else if(legacyRoot(c)!=null){
            ensureAsync(c,false);
        }else if(prefs(c).getBoolean("all_files_request_pending",false)){
            prefs(c).edit().putBoolean("all_files_request_pending",false).apply();
        }
    }

    public static boolean result(Activity a,int code,int result,Intent data){
        if(code!=REQUEST)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri uri=data.getData();
        int flags=data.getFlags()&
            (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if((flags&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0||
            (flags&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0){
            Toast.makeText(a,"Folder needs read and write access",Toast.LENGTH_LONG).show();
            return true;
        }
        try{
            a.getContentResolver().takePersistableUriPermission(uri,flags);
            DocumentFile folder=DocumentFile.fromTreeUri(a,uri);
            if(folder==null||!NAME.equals(folder.getName())||!folder.canWrite()){
                a.getContentResolver().releasePersistableUriPermission(uri,flags);
                Toast.makeText(a,"Select an existing POSTLAIN_LAUNCHER folder",Toast.LENGTH_LONG).show();
                return true;
            }
            prefs(a).edit().putString("uri",uri.toString()).apply();
            ensureAsync(a,true);
        }catch(RuntimeException error){
            Log.w(TAG,"Folder permission could not be stored",error);
            Toast.makeText(a,"Storage access failed",Toast.LENGTH_LONG).show();
        }
        return true;
    }
}
