package com.postlain.kl7gpusystem;

import android.content.Context;
import android.os.Environment;
import android.os.Build;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

/** POSTLAIN-owned, non-root diagnostic journal; never reads other applications' logs. */
public final class PostlainLogger {
    private static final long MAX_LOG=1024L*1024L, MAX_QUEUE=2L*1024L*1024L;
    private static final Object LOCK=new Object();
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"POSTLAIN-LogWriter");t.setDaemon(true);return t;
    });
    private static volatile Context app;
    private static volatile boolean initialized;
    private static volatile String storageFailure="";
    private PostlainLogger(){}

    public static void initialize(Context context){
        if(initialized)return;
        synchronized(LOCK){if(initialized)return;app=context.getApplicationContext();initialized=true;}
        info("launcher","BOOT","POSTLAIN application initialized");
        syncPublic();
    }
    private static String sanitize(String value,int max){
        if(value==null)return "";
        String text=value.replace('\n',' ').replace('\r',' ');
        text=text.replaceAll("(?i)Bearer\\s+[A-Za-z0-9._-]+","Bearer [REDACTED]");
        text=text.replaceAll("(?i)(authorization|password|token|secret|api[_-]?key)\\s*[:=]\\s*[^\\s,]+","$1=[REDACTED]");
        text=text.replaceAll("(?i)(/storage/emulated/0|/data/user/0|/data/data)/[^\\s,]+","[LOCAL_PATH]");
        text=text.replaceAll("[\\p{Cntrl}]"," ");
        return text.length()<=max?text:text.substring(0,max);
    }
    private static String component(String name){
        String result=name==null?"launcher":name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]","");
        return result.isEmpty()?"launcher":result.substring(0,Math.min(result.length(),24));
    }
    private static String stack(Throwable failure){
        if(failure==null)return "unknown";
        StringBuilder result=new StringBuilder(failure.getClass().getName());
        StackTraceElement[] trace=failure.getStackTrace();
        for(int i=0;i<Math.min(5,trace.length);i++){
            StackTraceElement f=trace[i];
            result.append(" | ").append(f.getClassName()).append('.')
                .append(f.getMethodName()).append(':').append(f.getLineNumber());
        }
        return sanitize(result.toString(),350);
    }
    private static JSONObject make(String level,String part,String code,String message){
        JSONObject item=new JSONObject();
        try{
            item.put("id",UUID.randomUUID().toString());
            item.put("ts",System.currentTimeMillis());
            item.put("level",level);
            item.put("component",component(part));
            item.put("code",sanitize(code,64));
            item.put("message",sanitize(message,360));
            item.put("pid",android.os.Process.myPid());
            item.put("sdk",Build.VERSION.SDK_INT);
            item.put("thread",sanitize(Thread.currentThread().getName(),60));
        }catch(Exception ignored){}
        return item;
    }
    public static void info(String part,String code,String message){record("INFO",part,code,message,false);}
    public static void warn(String part,String code,String message){record("WARN",part,code,message,true);}
    public static void error(String part,String code,String message){record("ERROR",part,code,message,true);}
    public static void error(String part,String code,Throwable failure){record("ERROR",part,code,stack(failure),true);}
    public static void fatal(String part,String code,Throwable failure){
        synchronized(LOCK){store(make("FATAL",part,code,stack(failure)),true);}
    }
    public static void captureReport(String part,String code,String report){
        if(report==null){warn(part,code+"_EMPTY","Native report not available");return;}
        String[] lines=report.split("\\r?\\n");
        int n=0;
        for(String line:lines){
            if(line.isBlank())continue;
            if(line.matches("(?i).*\\b(FAIL|FAILED|ERROR|VK_ERROR|CRASH)\\b.*"))
                warn(part,code+"_FAIL",line);
            else if(n<40)info(part,code,line);
            if(++n>=120)break;
        }
        info(part,code+"_DONE","Native report lines="+n);
    }
    private static void record(String level,String part,String code,String message,boolean pending){
        if(!initialized)return;
        JSONObject entry=make(level,part,code,message);
        IO.execute(()->{synchronized(LOCK){store(entry,pending);}});
    }
    private static File privateDir(){
        if(app==null)return null;
        File folder=new File(app.getFilesDir(),"postlain-diagnostics");
        return folder.isDirectory()||folder.mkdirs()?folder:null;
    }
    private static File publicDir(){
        if(!(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R && Environment.isExternalStorageManager())||
            !Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState()))return null;
        File folder=new File(new File(Environment.getExternalStorageDirectory(),"POSTLAIN_LAUNCHER/launcherdata"),"Logs");
        return (folder.isDirectory()||folder.mkdirs())&&folder.canWrite()?folder:null;
    }
    private static String name(JSONObject entry){
        String date=new SimpleDateFormat("yyyyMMdd",Locale.ROOT)
            .format(new Date(entry.optLong("ts",System.currentTimeMillis())));
        return component(entry.optString("component"))+"-"+date+".jsonl";
    }
    private static void rotate(File file){
        for(int i=3;i>=1;i--){
            File old=new File(file.getPath()+"."+i);
            if(i==3)old.delete();
            else if(old.exists())old.renameTo(new File(file.getPath()+"."+(i+1)));
        }
        if(file.exists())file.renameTo(new File(file.getPath()+".1"));
    }
    private static void append(File file,String value,long limit)throws IOException{
        if(file.length()>limit)rotate(file);
        try(FileOutputStream output=new FileOutputStream(file,true)){
            output.write(value.getBytes(StandardCharsets.UTF_8));
            output.write('\n');
            output.getFD().sync();
        }
    }
    private static void copy(File input,File output)throws IOException{
        try(FileInputStream src=new FileInputStream(input);
            FileOutputStream dst=new FileOutputStream(output)){
            byte[] chunk=new byte[8192];int n;
            while((n=src.read(chunk))!=-1)dst.write(chunk,0,n);
        }
    }
    private static void prune(File dir){
        if(dir==null)return;
        File[] files=dir.listFiles();if(files==null)return;
        long cutoff=System.currentTimeMillis()-10L*86400000L;
        for(File f:files)if(f.isFile()&&f.lastModified()<cutoff&&
            f.getName().matches("[a-z0-9_-]+-[0-9]{8}[.]jsonl([.][1-3])?"))f.delete();
    }
    private static void store(JSONObject entry,boolean pending){
        String line=entry.toString();
        File privateFolder=privateDir();
        if(privateFolder!=null)try{
            append(new File(privateFolder,name(entry)),line,MAX_LOG);
            if(pending)append(new File(privateFolder,"pending.jsonl"),line,MAX_QUEUE);
        }catch(IOException failure){
            storageFailure=failure.getClass().getSimpleName();
            Log.e("POSTLAIN_LOGS","Private journal write failed",failure);
        }
        File shared=publicDir();
        if(shared!=null)try{
            File dest=new File(shared,name(entry));
            if(!dest.exists()&&privateFolder!=null){
                File origin=new File(privateFolder,name(entry));
                if(origin.isFile())copy(origin,dest);
            }else append(dest,line,MAX_LOG);
            prune(shared);
        }catch(IOException|SecurityException failure){
            storageFailure=failure.getClass().getSimpleName();
            Log.w("POSTLAIN_LOGS","Shared Logs mirror unavailable; private journal remains");
        }
    }
    public static void syncPublic(){
        if(!initialized)return;
        IO.execute(()->{
            synchronized(LOCK){
                File src=privateDir(),dst=publicDir();
                if(src==null||dst==null)return;
                File[] files=src.listFiles((d,n)->
                    n.matches("[a-z0-9_-]+-[0-9]{8}[.]jsonl([.][1-3])?"));
                if(files==null)return;
                for(File file:files)if(!new File(dst,file.getName()).exists()){
                    try{copy(file,new File(dst,file.getName()));}
                    catch(IOException failure){storageFailure=failure.getClass().getSimpleName();}
                }
                prune(src);prune(dst);
            }
        });
    }
    /** Upload only after owner-approved Diagnostics consent and pairing. */
    public static JSONArray pendingBatch(int count){
        JSONArray out=new JSONArray();
        if(!initialized)return out;
        try{IO.submit(()->{}).get(3,TimeUnit.SECONDS);}catch(Exception ignored){}
        synchronized(LOCK){
            File dir=privateDir();if(dir==null)return out;
            for(int n=3;n>=0;n--){
                File file=new File(dir,n==0?"pending.jsonl":"pending.jsonl."+n);
                if(!file.isFile())continue;
                try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                    new FileInputStream(file),StandardCharsets.UTF_8))){
                    String line;int chars=0;
                    while((line=reader.readLine())!=null&&out.length()<Math.min(24,count)){
                        if(chars+line.length()>7400)break;
                        out.put(new JSONObject(line));chars+=line.length();
                    }
                }catch(Exception ignored){}
                if(out.length()>0)break;
            }
            return out;
        }
    }
    public static void acknowledge(JSONArray sent){
        if(!initialized||sent==null||sent.length()==0)return;
        Set<String> ids=new HashSet<>();
        for(int i=0;i<sent.length();i++){
            JSONObject item=sent.optJSONObject(i);if(item!=null)ids.add(item.optString("id"));
        }
        IO.execute(()->{
            synchronized(LOCK){
                File dir=privateDir();if(dir==null)return;
                for(int n=3;n>=0;n--){
                    File from=new File(dir,n==0?"pending.jsonl":"pending.jsonl."+n);
                    if(!from.isFile())continue;
                    File temp=new File(dir,"pending-ack-"+n);
                    try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                            new FileInputStream(from),StandardCharsets.UTF_8));
                        BufferedWriter writer=new BufferedWriter(new OutputStreamWriter(
                            new FileOutputStream(temp),StandardCharsets.UTF_8))){
                        String line;
                        while((line=reader.readLine())!=null){
                            JSONObject item=new JSONObject(line);
                            if(!ids.contains(item.optString("id"))){writer.write(line);writer.newLine();}
                        }
                    }catch(Exception fail){temp.delete();continue;}
                    if(!temp.renameTo(from))temp.delete();
                }
            }
        });
    }
    public static String location(){
        return "POSTLAIN_LAUNCHER/launcherdata/Logs (when storage access is granted); "+
            "private journal enabled"+(storageFailure.isEmpty()?"":"; last I/O="+storageFailure);
    }
}
