package com.postlain.kl7gpusystem;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * GOAL 02: Immersive YouTube player with the OFFICIAL YouTube transport UI.
 *
 * The native POSTLAIN transport and console chrome must never overlay the
 * embedded player. Android WebView is the supported host; no TV user-agent
 * spoofing, CSS injection into the player, stream extraction or ad filtering.
 *
 * The IFrame API is used ONLY for controller media shortcuts, lifecycle and
 * diagnostics. D-pad/Enter are left to the embedded official player itself.
 */
final class CinemaYouTube {
 private static final WeakHashMap<ConsoleHost,Session> SESSIONS=new WeakHashMap<>();
 private CinemaYouTube(){}

 static boolean playing(ConsoleHost host){return SESSIONS.containsKey(host);}
 static boolean input(ConsoleHost host,int key){
  Session session=SESSIONS.get(host);
  return session!=null&&session.input(key);
 }
 static void close(ConsoleHost host){
  Session session=SESSIONS.remove(host);
  if(session!=null){
   session.release();
   host.postlainPlaybackState(CinemaPlayer.active(host));
  }
 }
 static void pause(ConsoleHost host){
  Session session=SESSIONS.get(host);
  if(session!=null)session.javascript("if(window.player)player.pauseVideo()");
 }
 static void playVideo(ConsoleHost host,String id,String title,String channel){
  playVideo(host,id,title,channel,null);
 }
 static void playVideo(ConsoleHost host,String id,String title,String channel,
   List<CinemaYouTubeService.Video> queue){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return;
  close(host);
  Session session=new Session(host,id,title==null?"YouTube":title,
    channel==null?"YouTube":channel,queue);
  SESSIONS.put(host,session);
  host.postlainPlaybackState(true);
  session.open();
 }

 private static final class Session {
  private final ConsoleHost host;
  private final Handler handler=new Handler(Looper.getMainLooper());
  private final FrameLayout page;
  private final WebView web;
  private String videoId;
  private String videoTitle;
  private String channel;
  private final ArrayList<CinemaYouTubeService.Video> queue=new ArrayList<>();
  private int queueIndex=-1;
  private long durationMs,positionMs,lastSavedMs;
  private final long openedAt=android.os.SystemClock.elapsedRealtime();
  private View youtubeFullscreenView;
  private WebChromeClient.CustomViewCallback fullscreenCallback;
  private boolean closed,firstPlayingRecorded;
  private final Runnable tick=new Runnable(){
   @Override public void run(){
    if(closed)return;
    web.evaluateJavascript(
      "(function(){try{return JSON.stringify({ready:!!window.playerReady,"+
      "state:window.player?player.getPlayerState():-1,"+
      "p:window.player?player.getCurrentTime():0,"+
      "d:window.player?player.getDuration():0,"+
      "error:window.playerError||0})}"+
      "catch(e){return JSON.stringify({ready:false})}})()",
      Session.this::onPlayerState);
    handler.postDelayed(this,1200);
   }
  };
  Session(ConsoleHost host,String videoId,String title,String channel,
      List<CinemaYouTubeService.Video> items){
   this.host=host;
   this.videoId=videoId;
   this.videoTitle=title;
   this.channel=channel;
   if(items!=null)queue.addAll(items);
   for(int i=0;i<queue.size();i++)
    if(videoId.equals(queue.get(i).id)){queueIndex=i;break;}
   page=new FrameLayout(host);
   page.setBackgroundColor(Color.BLACK);
   page.setFocusableInTouchMode(true);
   web=new WebView(host);
   web.setBackgroundColor(Color.BLACK);
   web.setFocusable(true);
   web.setFocusableInTouchMode(true);
   web.getSettings().setJavaScriptEnabled(true);
   web.getSettings().setDomStorageEnabled(true);
   web.getSettings().setMediaPlaybackRequiresUserGesture(false);
   web.setWebViewClient(new WebViewClient());
   web.setWebChromeClient(new WebChromeClient(){
    @Override public void onShowCustomView(View view,CustomViewCallback callback){
     if(closed||youtubeFullscreenView!=null){
      callback.onCustomViewHidden();
      return;
     }
     youtubeFullscreenView=view;
     fullscreenCallback=callback;
     page.addView(view,new FrameLayout.LayoutParams(-1,-1));
     view.bringToFront();
    }
    @Override public void onHideCustomView(){hideYouTubeFullscreen();}
   });
   page.addView(web,new FrameLayout.LayoutParams(-1,-1));
  }

  void open(){
   // Shell header/footer are always hidden while the YouTube player is open.
   // Its own controls, captions, menus, ads and branding remain unobstructed.
   host.cinemaShellContext("PLAYBACK");
   host.cinemaPlaybackChrome(false);
   host.stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
   String html="<!doctype html><html><head>"+
     "<meta name='viewport' content='width=device-width,initial-scale=1'>"+
     "</head><body style='margin:0;background:#000'>"+
     "<div id='player'></div>"+
     "<script src='https://www.youtube.com/iframe_api'></script><script>"+
     "var player=null;window.playerReady=false;window.playerError=0;"+
     "function onYouTubeIframeAPIReady(){player=new YT.Player('player',{"+
     "width:'100%',height:'100%',videoId:'"+videoId+"',"+
     "playerVars:{autoplay:1,controls:1,playsinline:1,fs:1,rel:0,start:"+resumeSeconds()+"," +
     "color:'white',enablejsapi:1,origin:'https://postlain.com'},"+
     "events:{onReady:function(){window.playerReady=true;},"+
     "onError:function(e){window.playerError=e.data;}}});}"+
     "</script><style>html,body,#player{width:100%;height:100%;overflow:hidden}"+
     "</style></body></html>";
   web.loadDataWithBaseURL("https://postlain.com/",html,"text/html","UTF-8",null);
   saveRecent();
   handler.post(tick);
   web.requestFocus();
  }

  void onPlayerState(String json){
   if(closed||json==null)return;
   try{
    Object decoded=new JSONTokener(json).nextValue();
    if(!(decoded instanceof String))return;
    JSONObject state=new JSONObject((String)decoded);
    positionMs=(long)(Math.max(0,state.optDouble("p",0))*1000);
    durationMs=(long)(Math.max(0,state.optDouble("d",0))*1000);
    if(state.optInt("state",-1)==1&&positionMs-lastSavedMs>=10000){
     lastSavedMs=positionMs;
     storePosition();
    }
    if(state.optInt("state",-1)==1&&!firstPlayingRecorded){
     firstPlayingRecorded=true;
     long elapsed=android.os.SystemClock.elapsedRealtime()-openedAt;
     host.getSharedPreferences("postlain_cinema",0).edit()
       .putLong("youtube_last_startup_ms",elapsed).apply();
     android.util.Log.i("POSTLAIN_CINEMA","YouTube official UI first playing after "+elapsed+"ms");
    }
    int error=state.optInt("error",0);
    if(error!=0){
     android.util.Log.w("POSTLAIN_CINEMA","Official YouTube player error "+error+
       "; embedding may be restricted");
    }
   }catch(Exception ignored){}
  }

  boolean input(int key){
   // Keep all native D-pad, Enter, settings, subtitle and timeline controls
   // inside the real YouTube UI. Only intercept unambiguous OS/media shortcuts.
   if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||
       key==KeyEvent.KEYCODE_BUTTON_B){
    if(youtubeFullscreenView!=null)hideYouTubeFullscreen();else exit();
    return true;
   }
   if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){
    javascript("if(window.player){if(player.getPlayerState()==1)player.pauseVideo();else player.playVideo()}");
    return true;
   }
   if(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1){
    skip(key==KeyEvent.KEYCODE_BUTTON_R1?1:-1);
    return true;
   }
   if(key==KeyEvent.KEYCODE_BUTTON_L2||key==KeyEvent.KEYCODE_BUTTON_R2){
    int seconds=key==KeyEvent.KEYCODE_BUTTON_R2?10:-10;
    javascript("if(window.player){player.seekTo(Math.max(0,player.getCurrentTime()"+
      (seconds>=0?"+":"")+seconds+"),true)}");
    return true;
   }
   return false;
  }
  void skip(int delta){
   int next=queueIndex+delta;
   if(queueIndex<0||next<0||next>=queue.size())return;
   CinemaYouTubeService.Video item=queue.get(next);
   if(!item.id.matches("[A-Za-z0-9_-]{11}"))return;
   storePosition();
   queueIndex=next;
   videoId=item.id;videoTitle=item.title;channel=item.channel;
   positionMs=0;durationMs=0;lastSavedMs=0;
   firstPlayingRecorded=false;
   javascript("if(window.player)player.loadVideoById('"+videoId+"',"+
       resumeSeconds()+")");
   saveRecent();
  }
  int resumeSeconds(){
   long saved=host.getSharedPreferences("postlain_cinema",0)
     .getLong("youtube_position_"+videoId,0);
   return (int)Math.max(0,Math.min(86400,saved/1000));
  }
  void storePosition(){
   if(positionMs<1000)return;
   long position=durationMs>0&&positionMs>=durationMs-10000?0:positionMs;
   host.getSharedPreferences("postlain_cinema",0).edit()
     .putLong("youtube_position_"+videoId,position).apply();
  }
  void javascript(String script){
   if(!closed)web.evaluateJavascript(script,null);
  }
  private void hideYouTubeFullscreen(){
   if(youtubeFullscreenView==null)return;
   View view=youtubeFullscreenView;
   youtubeFullscreenView=null;
   if(view.getParent() instanceof ViewGroup)
    ((ViewGroup)view.getParent()).removeView(view);
   WebChromeClient.CustomViewCallback callback=fullscreenCallback;
   fullscreenCallback=null;
   if(callback!=null)callback.onCustomViewHidden();
  }
  void exit(){
   CinemaYouTube.close(host);
   CinemaWorkspace.resume(host);
  }
  void release(){
   if(closed)return;
   storePosition();
   closed=true;
   handler.removeCallbacks(tick);
   hideYouTubeFullscreen();
   web.stopLoading();
   web.loadUrl("about:blank");
   if(page.getParent() instanceof ViewGroup)
    ((ViewGroup)page.getParent()).removeView(page);
   web.destroy();
   host.cinemaShellContext("CINEMA".equals(host.tab)?"YOUTUBE":"DEFAULT");
  }
  private void saveRecent(){
   android.content.SharedPreferences prefs=host.getSharedPreferences("postlain_cinema",0);
   LinkedHashMap<String,String> all=new LinkedHashMap<>();
   all.put(videoId,videoTitle.replace('|',' ').replace('\n',' ')+"|"+
      channel.replace('|',' ').replace('\n',' '));
   for(String line:prefs.getString("youtube_recent","").split("\\n")){
    String[] fields=line.split("\\|",2);
    if(fields.length==2&&fields[0].matches("[A-Za-z0-9_-]{11}")&&!all.containsKey(fields[0]))
     all.put(fields[0],fields[1]);
    if(all.size()>=18)break;
   }
   StringBuilder out=new StringBuilder();
   for(Map.Entry<String,String> item:all.entrySet()){
    if(out.length()>0)out.append('\n');
    out.append(item.getKey()).append('|').append(item.getValue());
   }
   prefs.edit().putString("youtube_recent",out.toString()).apply();
  }
 }
}
