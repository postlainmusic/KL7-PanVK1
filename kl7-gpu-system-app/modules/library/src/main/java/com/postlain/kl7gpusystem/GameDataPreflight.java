package com.postlain.kl7gpusystem;

import android.content.Context;
import android.net.Uri;
import androidx.documentfile.provider.DocumentFile;
import java.io.InputStream;
import java.util.Locale;

/** Small, bounded game-data checks. Never executes or modifies game data. */
final class GameDataPreflight {
    static final class Report {
        final boolean complete;
        final String summary;
        Report(boolean complete,String summary) { this.complete=complete;this.summary=summary; }
    }
    private GameDataPreflight(){}

    private static DocumentFile folder(DocumentFile base,String name) {
        if(base==null||!base.isDirectory())return null;
        for(DocumentFile child:base.listFiles()){
            if(child.isDirectory()&&name.equalsIgnoreCase(child.getName()))return child;
        }
        return null;
    }
    private static DocumentFile file(DocumentFile base,String name) {
        if(base==null||!base.isDirectory())return null;
        for(DocumentFile child:base.listFiles()){
            if(child.isFile()&&name.equalsIgnoreCase(child.getName()))return child;
        }
        return null;
    }
    private static boolean inspect(Context context,DocumentFile root,
                                   String label,StringBuilder log) {
        DocumentFile f=file(root,label);
        if(f==null){log.append(label).append(": MISSING\n");return false;}
        if(!f.canRead()){log.append(label).append(": ACCESS DENIED\n");return false;}
        try(InputStream in=context.getContentResolver().openInputStream(f.getUri())){
            if(in==null){log.append(label).append(": UNAVAILABLE\n");return false;}
            byte[] header=new byte[4];
            int n=0;
            while(n<header.length) {
                int count=in.read(header,n,header.length-n);
                if(count<0)break;
                if(count==0)continue;
                n+=count;
            }
            if(n<4){log.append(label).append(": EMPTY OR SHORT FILE\n");return false;}
            if(label.toLowerCase(Locale.ROOT).endsWith(".rpf")){
                boolean recognized=header[0]=='R'&&header[1]=='P'&&header[2]=='F';
                log.append(label).append(recognized?": READABLE RPF\n":": READABLE, UNKNOWN HEADER\n");
            }else if(label.toLowerCase(Locale.ROOT).endsWith(".exe")){
                boolean mz=header[0]=='M'&&header[1]=='Z';
                log.append(label).append(mz?": READABLE PE HEADER\n":": UNKNOWN EXECUTABLE HEADER\n");
            }else log.append(label).append(": READABLE\n");
            return true;
        }catch(Exception error){
            log.append(label).append(": READ ERROR (").append(error.getClass().getSimpleName())
                .append(")\n");
            return false;
        }
    }
    static Report examine(Context context,Uri uri,String gameType) {
        if(uri==null)return new Report(false,"Game folder is missing.");
        StringBuilder log=new StringBuilder("POSTLAIN GTA V DATA PREFLIGHT\n");
        log.append("Checks only game data. This is not GTA execution or GPU qualification.\n");
        try {
            DocumentFile root="file".equalsIgnoreCase(uri.getScheme()) ?
                DocumentFile.fromFile(new java.io.File(uri.getPath())):
                DocumentFile.fromTreeUri(context,uri);
            if(root==null||!root.isDirectory()||!root.canRead())
                return new Report(false,"Game folder unavailable. Re-grant SAF folder permission.");
            DocumentFile game=folder(root,"game");
            DocumentFile nested=game!=null?game:root;
            DocumentFile data=file(root,"common.rpf")!=null?root:nested;
            boolean ok;
            if("GTA_V_NATIVE_DATA".equals(gameType)){
                boolean common=inspect(context,data,"common.rpf",log);
                boolean android=inspect(context,data,"androida.rpf",log);
                DocumentFile updates=folder(root,"update");
                if(updates==null)updates=folder(nested,"update");
                boolean update=inspect(context,updates,"update.rpf",log);
                ok=common&&android&&update;
            }else if("GTA_V_WINDOWS_DATA".equals(gameType)){
                String executable=file(root,"gta5.exe")!=null?"gta5.exe":"playgtav.exe";
                boolean exe=inspect(context,root,executable,log);
                boolean packages=inspect(context,root,"x64a.rpf",log);
                if(!packages)packages=folder(root,"x64")!=null;
                ok=exe&&packages;
            }else{
                log.append("Signature is incomplete or unsupported.\n");
                ok=false;
            }
            log.append("Game data: ").append(ok?"REQUIRED FILES READABLE":"INCOMPLETE OR INACCESSIBLE");
            log.append("\nExecutable runtime: NOT VERIFIED");
            log.append("\nKL7 GPU/graphics: NOT TESTED BY THIS CHECK");
            PostlainLogger.info("gtav","DATA_PREFLIGHT",gameType+" "+(ok?"FILES_READABLE":"FAILED"));
            return new Report(ok,log.toString());
        }catch(RuntimeException failure){
            PostlainLogger.error("gtav","DATA_PREFLIGHT_ERROR",failure);
            return new Report(false,"Game data could not be checked: "+
                failure.getClass().getSimpleName()+". See POSTLAIN Logs.");
        }
    }
}
