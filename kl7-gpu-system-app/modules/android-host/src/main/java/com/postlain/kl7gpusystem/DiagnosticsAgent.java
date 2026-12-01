package com.postlain.kl7gpusystem;

import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.app.ActivityManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-app, owner-approved diagnostics. No Android-wide automation or arbitrary code.
 * Device credentials are install-scoped and never enter repository files or logcat.
 */
public final class DiagnosticsAgent {
    private static final String ENDPOINT="https://postlain-diagnostics.postlain-music.workers.dev";
    private static final String PREF="postlain_diag";
    private final ConsoleHost host;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final AtomicBoolean busy=new AtomicBoolean(false);
    private final ArrayDeque<JSONObject> events=new ArrayDeque<>();
    private final Runnable poller=this::poll;
    private volatile String status="NOT CHECKED";
    private volatile String lastFailure="";
    private volatile String gatewayStatus="";
    private volatile String lastSuccessfulCheck="NEVER";
    private volatile int pairingIssue=0;
    private volatile boolean running=false;
    private String deviceId, deviceSecret;
    private ViewTreeObserver.OnGlobalFocusChangeListener focusListener;
    private Thread.UncaughtExceptionHandler previousCrashHandler;

    DiagnosticsAgent(ConsoleHost activity){host=activity;}

    public boolean enabled(){return prefs().getBoolean("enabled",false);}
    private SharedPreferences prefs(){return host.getSharedPreferences(PREF,0);}
    public String status(){
        if(!enabled())return "Off";
        if("NOT CHECKED".equals(status)||"DISABLED".equals(status))return "Connecting…";
        if("APPROVED".equals(status))return "Connected";
        if("PENDING".equals(status))return "Awaiting approval";
        return status;
    }
    public String detailStatus(){
        if(!enabled())return "Remote diagnostics off; local logs stay active. "+PostlainLogger.location();
        return "Logs: "+PostlainLogger.location()+"\n"+
                (pairingIssue>0?"GitHub pairing #"+pairingIssue+"\n":"")+
                "Last successful check: "+lastSuccessfulCheck+
                ("PENDING".equals(status)?"\nThe project owner must approve pairing.":"")+
                (lastFailure.isEmpty()?"":"\n"+lastFailure)+
                (gatewayStatus.isEmpty()?"":"\n"+gatewayStatus);
    }
    public String deviceId(){return deviceId==null?"Not initialized":deviceId;}

    void install(){
        pairingIssue=prefs().getInt("pairing_issue",0);
        lastFailure=prefs().getString("last_failure","");
        lastSuccessfulCheck=prefs().getString("last_success","NEVER");
        deviceId=prefs().getString("device_id","");
        deviceSecret=prefs().getString("device_secret","");
        if(deviceId.isEmpty()||deviceSecret.length()!=64){
            deviceId=UUID.randomUUID().toString();
            byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
            StringBuilder sb=new StringBuilder();
            for(byte b:bytes)sb.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            deviceSecret=sb.toString();
            prefs().edit().putString("device_id",deviceId).putString("device_secret",deviceSecret).apply();
        }
        final Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        previousCrashHandler=previous;
        Thread.setDefaultUncaughtExceptionHandler((thread,exception)->{
            if(enabled())try{
                JSONObject crash=new JSONObject();
                crash.put("kind","crash");
                crash.put("summary",exception.getClass().getSimpleName());
                JSONArray stack=new JSONArray();
                StackTraceElement[] frames=exception.getStackTrace();
                for(int i=0;i<Math.min(12,frames.length);i++)
                    stack.put(frames[i].getClassName()+"."+frames[i].getMethodName()+":"+frames[i].getLineNumber());
                JSONObject detail=new JSONObject();detail.put("stack",stack);
                crash.put("detail",detail);
                prefs().edit().putString("pending_crash",crash.toString()).commit();
            }catch(Exception ignored){}
            if(previous!=null)previous.uncaughtException(thread,exception);
            else android.os.Process.killProcess(android.os.Process.myPid());
        });
    }

    void resume(){
        if(!enabled())return;
        running=true;
        if(focusListener==null){
            focusListener=(oldView,newView)->event("focus",className(newView));
            try{host.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(focusListener);}catch(Exception ignored){}
        }
        ui.removeCallbacks(poller);ui.postDelayed(poller,3500);
    }

    void pause(){running=false;ui.removeCallbacks(poller);}
    void shutdown(){
        pause();
        if(focusListener!=null){
            try{host.getWindow().getDecorView().getViewTreeObserver().removeOnGlobalFocusChangeListener(focusListener);}catch(Exception ignored){}
        }
        if(Thread.getDefaultUncaughtExceptionHandler()!=previousCrashHandler)
            Thread.setDefaultUncaughtExceptionHandler(previousCrashHandler);
        io.shutdownNow();
    }
    public void setEnabled(boolean value){
        prefs().edit().putBoolean("enabled",value).apply();
        if(value){resume();checkNow();}else{pause();status="DISABLED";}
    }
    private void event(String kind,String value){
        if(!enabled())return;
        try{
            JSONObject e=new JSONObject().put("t",SystemClock.uptimeMillis()).put("type",kind).put("value",value);
            synchronized(events){if(events.size()>=60)events.removeFirst();events.addLast(e);}
        }catch(Exception ignored){}
    }
    void tab(String tab){event("tab",tab);}
    void key(KeyEvent e){
        if(e.getAction()!=KeyEvent.ACTION_DOWN||e.getRepeatCount()!=0)return;
        // Keycode only: never record typed characters, IME data or input field contents.
        event("key",String.valueOf(e.getKeyCode()));
    }
    void touch(MotionEvent e){
        if(e.getActionMasked()!=MotionEvent.ACTION_UP)return;
        int w=Math.max(1,host.getResources().getDisplayMetrics().widthPixels);
        int h=Math.max(1,host.getResources().getDisplayMetrics().heightPixels);
        int x=(int)(100*e.getX()/w),y=(int)(100*e.getY()/h);
        event("touch",Math.max(0,Math.min(100,x))+","+Math.max(0,Math.min(100,y)));
    }
    private String className(View v){
        if(v==null)return "none";
        String name=v.getClass().getSimpleName();
        return name.length()>55?name.substring(0,55):name;
    }

    public void checkNow(){
        if(!enabled()||!running)return;
        ui.removeCallbacks(poller);
        ui.post(poller);
    }
    private void recordSuccess(){
        lastFailure="";gatewayStatus="Gateway reachable";
        lastSuccessfulCheck=java.text.DateFormat.getDateTimeInstance().format(new java.util.Date());
        prefs().edit().putInt("pairing_issue",pairingIssue).putString("last_success",lastSuccessfulCheck).remove("last_failure").apply();
    }
    private void poll(){
        if(!running||!enabled())return;
        if(!busy.compareAndSet(false,true)){ui.postDelayed(poller,30000);return;}
        io.execute(()->{
            try{
                if(!enabled()||!running)return;
                if(!prefs().getBoolean("enrolled",false)){
                    JSONObject request=new JSONObject().put("id",deviceId).put("secret",deviceSecret)
                        .put("build",host.features().updaterVersion()+" / "+host.features().updaterCode()).put("platform","android");
                    JSONObject reply=call("POST","/v1/enroll",request,false);
                    pairingIssue=reply.optInt("issue",0);
                    prefs().edit().putBoolean("enrolled",true).apply();
                    status=reply.optString("status","PENDING").toUpperCase(java.util.Locale.ROOT);
                    recordSuccess();
                }else{
                    JSONObject answer=call("GET","/v1/commands",null,true);
                    status=answer.optString("status","UNKNOWN").toUpperCase(java.util.Locale.ROOT);
                    pairingIssue=answer.optInt("issue",pairingIssue);
                    recordSuccess();
                    if(!"APPROVED".equals(status)||!enabled()||!running)return;
                    uploadQueuedLogs();
                    String waiting=prefs().getString("pending_result","");
                    int completedIssue=0;
                    if(!waiting.isEmpty()){
                        JSONObject result=new JSONObject(waiting);
                        completedIssue=result.optInt("issue");
                        call("POST","/v1/result",result,true);
                        prefs().edit().remove("pending_result").apply();
                    }
                    String crash=prefs().getString("pending_crash","");
                    if(!crash.isEmpty()){
                        call("POST","/v1/report",new JSONObject(crash),true);
                        prefs().edit().remove("pending_crash").apply();
                    }
                    JSONArray commands=answer.optJSONArray("commands");
                    if(commands!=null&&commands.length()>0){
                        JSONObject cmd=commands.getJSONObject(0);
                        int issue=cmd.optInt("issue");
                        if(issue>0 && issue!=completedIssue && issue!=prefs().getInt("executing_issue",0)){
                            prefs().edit().putInt("executing_issue",issue).apply();
                            ui.post(()->{if(enabled()&&running)execute(cmd);else prefs().edit().remove("executing_issue").apply();});
                        }
                    }
                }
            }catch(Exception ex){
                String reason=String.valueOf(ex.getMessage());
                if(reason.startsWith("HTTP_401_")){prefs().edit().putBoolean("enrolled",false).apply();status="Pairing required";}
                else if(reason.startsWith("HTTP_503_github_http_"))status="GitHub API rejected request";
                else if(reason.startsWith("HTTP_503_github_credentials_missing"))status="GitHub credentials missing";
                else if(reason.startsWith("HTTP_409_"))status="Device slot occupied";
                else if(reason.startsWith("HTTP_403_"))status="Approval required";
                else if(ex instanceof java.net.UnknownHostException)status="DNS lookup failed";
                else if(ex instanceof javax.net.ssl.SSLException)status="Secure connection failed";
                else if(ex instanceof java.net.SocketTimeoutException)status="Connection timed out";
                else if(reason.startsWith("HTTP_"))status="Gateway rejected request";
                else status="Connection failed";
                lastFailure=reason.matches("HTTP_[0-9]{3}_[a-zA-Z0-9_-]{1,64}")?reason.replace('_',' '):ex.getClass().getSimpleName();
                prefs().edit().putString("last_failure",lastFailure).apply();
                gatewayStatus="";
                try{
                    JSONObject health=call("GET","/health",null,false);
                    gatewayStatus=health.optBoolean("githubConfigured")&&health.optBoolean("storageConfigured")
                        ?"Gateway reachable · pairing/API failed":"Gateway configuration incomplete";
                }catch(Exception ignored){gatewayStatus="Gateway health check failed";}
                android.util.Log.w("POSTLAIN_DIAG","Network diagnostics failed: "+(reason.startsWith("HTTP_")?reason:ex.getClass().getSimpleName()));
                if(!reason.startsWith("HTTP_403_pending_approval"))
                    PostlainLogger.warn("diagnostics","GATEWAY_CHECK_FAILED",
                        reason.startsWith("HTTP_")?reason:ex.getClass().getSimpleName());
            }finally{
                busy.set(false);
                if(running){ui.removeCallbacks(poller);ui.postDelayed(poller,30000);}
            }
        });
    }

    /** Relay only sanitized, private, acknowledged error batches to GitHub. */
    private void uploadQueuedLogs(){
        JSONArray batch=PostlainLogger.pendingBatch(16);
        if(batch.length()==0)return;
        try{
            JSONObject detail=new JSONObject()
                .put("source","POSTLAIN local persistent journal")
                .put("app_version",host.features().updaterVersion())
                .put("app_build",host.features().updaterCode())
                .put("events",batch);
            JSONObject report=new JSONObject().put("kind","warning")
                .put("summary","Automatic POSTLAIN runtime/launcher error batch: "+
                    batch.length()+" event(s)")
                .put("detail",detail);
            JSONObject response=call("POST","/v1/report",report,true);
            if("stored".equals(response.optString("status")))
                PostlainLogger.acknowledge(batch);
            // "throttled" is NOT an acknowledgement. Keep the on-disk queue.
        }catch(Exception failure){
            android.util.Log.w("POSTLAIN_DIAG","Diagnostic batch retry: "+
                failure.getClass().getSimpleName());
        }
    }

    private JSONObject call(String method,String path,JSONObject body,boolean authorized)throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(ENDPOINT+path).openConnection();
        try{
        c.setRequestMethod(method);c.setConnectTimeout(10000);c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent","POSTLAIN-Android/Diagnostics-v1");
        c.setRequestProperty("Accept","application/json");
        if(authorized){
            c.setRequestProperty("X-Postlain-Device",deviceId);
            c.setRequestProperty("Authorization","Bearer "+deviceSecret);
        }
        if(body!=null){
            c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(data.length);
            try(OutputStream out=c.getOutputStream()){out.write(data);}
        }
        int status=c.getResponseCode();
        try(InputStream input=status>=400?c.getErrorStream():c.getInputStream()){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            if(input!=null){byte[] buf=new byte[4096];int n;while((n=input.read(buf))!=-1){if(bytes.size()+n>65536)throw new IllegalStateException("response_too_big");bytes.write(buf,0,n);}}
            String payload=bytes.toString(StandardCharsets.UTF_8.name());
            if(status<200||status>=300){
                String code="unavailable";
                try{String candidate=new JSONObject(payload).optString("error","unavailable");if(candidate.matches("[a-zA-Z0-9_-]{1,64}"))code=candidate;}catch(org.json.JSONException ignored){}
                throw new IllegalStateException("HTTP_"+status+"_"+code);
            }
            return new JSONObject(payload);
        }
        }finally{c.disconnect();}
    }

    private JSONArray timeline(){
        JSONArray a=new JSONArray();
        synchronized(events){for(JSONObject item:events)a.put(item);}
        return a;
    }
    private JSONObject performance()throws Exception{
        int n=Math.min(host.frameCount,host.frames.length);
        long[] values=Arrays.copyOf(host.frames,n);
        Arrays.sort(values);
        Runtime rt=Runtime.getRuntime();
        JSONObject out=new JSONObject();
        out.put("frames",n);
        out.put("p95_ms",n>0?Math.round(values[Math.max(0,(int)Math.ceil(n*.95)-1)]/100000d)/10d:-1);
        out.put("late_frames",host.lateFrames);
        out.put("java_heap_mb",Math.round((rt.totalMemory()-rt.freeMemory())/1048576d));
        out.put("uptime_ms",SystemClock.uptimeMillis());
        return out;
    }
    private JSONObject snapshot()throws Exception{
        JSONObject result=new JSONObject();
        result.put("tab",host.tab);
        result.put("ota",host.features().updaterState());
        result.put("firmware_generation",host.firmware.generation());
        result.put("firmware_status",host.firmware.state());
        result.put("focus",className(host.getCurrentFocus()));
        JSONArray elements=new JSONArray();int[] total={0},offscreen={0},zero={0};
        View root=host.stage;
        if(root!=null){
            int[] origin=new int[2];root.getLocationOnScreen(origin);
            visit(root,elements,total,offscreen,zero,0,root.getWidth(),root.getHeight(),origin);
        }
        result.put("nodes",total[0]);result.put("offscreen",offscreen[0]);result.put("zero_size",zero[0]);result.put("elements",elements);
        result.put("performance",performance());result.put("events",timeline());
        return result;
    }
    private void visit(View view,JSONArray out,int[] total,int[] offscreen,int[] zero,int depth,int width,int height,int[] origin)throws Exception{
        if(depth>10||total[0]>=350||view.getVisibility()!=View.VISIBLE)return;
        total[0]++;
        int[] xy=new int[2];view.getLocationOnScreen(xy);
        int x=xy[0]-origin[0],y=xy[1]-origin[1],w=view.getWidth(),h=view.getHeight();
        if(w<=0||h<=0)zero[0]++;
        if(x+w<0||y+h<0||x>width||y>height)offscreen[0]++;
        if(out.length()<110){
            JSONObject entry=new JSONObject().put("class",className(view)).put("x",x).put("y",y).put("w",w).put("h",h).put("focused",view.isFocused());
            if(view.getId()!=View.NO_ID){
                try{entry.put("id",host.getResources().getResourceEntryName(view.getId()));}catch(Exception ignored){}
            }
            out.put(entry);
        }
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)visit(group.getChildAt(i),out,total,offscreen,zero,depth+1,width,height,origin);
        }
    }
    private void execute(JSONObject cmd){
        final int issue=cmd.optInt("issue");
        final String action=cmd.optString("action","");
        final JSONObject args=cmd.optJSONObject("args")==null?new JSONObject():cmd.optJSONObject("args");
        try{
            event("remote",action);
            String summary="Executed "+action;
            switch(action){
                case "PING":break;
                case "SNAPSHOT":break;
                case "PERFORMANCE":break;
                case "FOCUS":{
                    View view=host.getCurrentFocus();
                    if(view==null)throw new IllegalStateException("no_focus");
                    summary="Focused view: "+className(view);break;
                }
                case "NAVIGATE":{
                    String tab=args.optString("tab","");
                    if(!validTab(tab))throw new IllegalArgumentException("tab_not_allowed");
                    if(host.stage==null)throw new IllegalStateException("stage_not_ready");
                    host.showTab(tab);summary="Navigated to "+tab;break;
                }
                case "KEY":{
                    String key=args.optString("key","");
                    int code=keyCode(key);
                    if(code<0)throw new IllegalArgumentException("key_not_allowed");
                    host.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
                    host.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
                    summary="Dispatched "+key;break;
                }
                case "SCENARIO":{
                    String name=args.optString("name","");
                    String tab=scenarioTab(name);
                    if(tab==null)throw new IllegalArgumentException("scenario_not_allowed");
                    if(host.stage==null)throw new IllegalStateException("stage_not_ready");
                    host.showTab(tab);summary="Scenario "+name+" opened "+tab;break;
                }
                default:throw new IllegalArgumentException("action_not_allowed");
            }
            final String text=summary;
            ui.postDelayed(()->finish(issue,action,"passed",text,null),action.equals("NAVIGATE")||action.equals("SCENARIO")?450:40);
        }catch(Exception failure){
            finish(issue,action,"failed",failure.getClass().getSimpleName()+": "+failure.getMessage(),null);
        }
    }
    private static boolean validTab(String tab){
        return "HOME".equals(tab)||"CINEMA".equals(tab)||"LIBRARY".equals(tab)||"SYSTEM".equals(tab);
    }
    private static String scenarioTab(String name){
        if("HOME_NAV".equals(name))return "HOME";
        if("CINEMA_OVERVIEW".equals(name))return "CINEMA";
        if("LIBRARY_GRID".equals(name))return "LIBRARY";
        if("SYSTEM_OVERVIEW".equals(name))return "SYSTEM";
        return null;
    }
    private static int keyCode(String key){
        switch(key){
            case "UP":return KeyEvent.KEYCODE_DPAD_UP;
            case "DOWN":return KeyEvent.KEYCODE_DPAD_DOWN;
            case "LEFT":return KeyEvent.KEYCODE_DPAD_LEFT;
            case "RIGHT":return KeyEvent.KEYCODE_DPAD_RIGHT;
            case "SELECT":return KeyEvent.KEYCODE_DPAD_CENTER;
            default:return -1;
        }
    }
    private void finish(int issue,String action,String state,String summary,JSONObject extra){
        try{
            JSONObject detail=snapshot();
            if(extra!=null)detail.put("extra",extra);
            JSONObject result=new JSONObject().put("issue",issue).put("action",action).put("status",state)
                .put("summary",summary).put("detail",detail);
            prefs().edit().putString("pending_result",result.toString()).putInt("executing_issue",0).apply();
            if(running){ui.removeCallbacks(poller);ui.post(poller);}
        }catch(Exception ex){
            prefs().edit().putInt("executing_issue",0).apply();
        }
    }
    enum ReportResult { SENT, PAIRING_REQUIRED, THROTTLED, FAILED }

    void manualReport(java.util.function.Consumer<ReportResult> completed){
        if(!enabled()||!prefs().getBoolean("enrolled",false)){
            completed.accept(ReportResult.PAIRING_REQUIRED);
            return;
        }
        try{
            JSONObject detail=snapshot();
            detail.put("recent_errors",PostlainLogger.pendingBatch(12));
            JSONObject report=new JSONObject().put("kind","manual")
                .put("summary","Manual POSTLAIN diagnostics snapshot and journal")
                .put("detail",detail);
            io.execute(()->{
                ReportResult outcome;
                try{
                    if(!enabled()){ui.post(()->completed.accept(ReportResult.PAIRING_REQUIRED));return;}
                    String response=call("POST","/v1/report",report,true).optString("status");
                    if("stored".equals(response))outcome=ReportResult.SENT;
                    else if("throttled".equals(response))outcome=ReportResult.THROTTLED;
                    else outcome=ReportResult.FAILED;
                }catch(Exception failure){
                    outcome="HTTP_403_pending_approval".equals(failure.getMessage())
                        ?ReportResult.PAIRING_REQUIRED:ReportResult.FAILED;
                }
                ReportResult result=outcome;
                ui.post(()->completed.accept(result));
            });
        }catch(Exception failure){completed.accept(ReportResult.FAILED);}
    }
}
