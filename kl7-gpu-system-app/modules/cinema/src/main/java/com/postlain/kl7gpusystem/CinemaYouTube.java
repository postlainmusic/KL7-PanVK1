package com.postlain.kl7gpusystem;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * Fullscreen official YouTube IFrame Player only.
 * All discovery is native in CinemaWorkspace. No mobile YouTube website,
 * stream extraction, touch shield or custom replacement of required YouTube UI.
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
  if(session!=null){session.release();host.postlainPlaybackState(CinemaPlayer.active(host));}
 }
 static void pause(ConsoleHost host){
  Session session=SESSIONS.get(host);
  if(session!=null)session.evaluate("if(window.player)player.pauseVideo()");
 }
 static void playVideo(ConsoleHost host,String id,String title,String channel){
  playVideo(host,id,title,channel,null);
 }
 static void playVideo(ConsoleHost host,String id,String title,String channel,
   List<CinemaYouTubeService.Video> queue){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return;
  close(host);
  Session session=new Session(host,id,title==null?"YouTube video":title,
     channel==null?"YouTube":channel,queue);
  SESSIONS.put(host,session);
  host.postlainPlaybackState(true);
  session.open();
 }

 private static final class Session {
  final ConsoleHost host;
  final Handler handler=new Handler(Looper.getMainLooper());
  final FrameLayout page,chrome;
  final WebView web;
  final SeekBar timeline;
  final TextView title,subtitle,clock,play,preview,volumeLabel,speedLabel;
  final SeekBar volume;
  final android.media.AudioManager audioManager;
  final ArrayList<CinemaYouTubeService.Video> queue=new ArrayList<>();
  String videoId,currentChannel;
  boolean closed,ready,dragging,visible=true,muted=false,hasPlaybackError=false;
  int reportedVolume=80;
  double reportedSpeed=1.0;
  long lastRealPositionMs,lastRealPositionAt;
  long playbackStartedAt=android.os.SystemClock.elapsedRealtime();
  boolean startupRecorded;
  String lastError="";
  long positionMs,durationMs;
  int playingState=-1,queueIndex=-1;
  final Runnable hide=()->hideControls();
  final Runnable tick=new Runnable(){
   @Override public void run(){
    if(closed)return;
    web.evaluateJavascript(
      "(function(){try{if(!window.player)return JSON.stringify({ready:false});"+
      "return JSON.stringify({ready:window.playerReady===true,"+
      "p:player.getCurrentTime(),d:player.getDuration(),s:player.getPlayerState(),"+
      "v:player.getVolume(),m:player.isMuted(),r:player.getPlaybackRate(),"+
      "error:window.playerError||0,blocked:!!window.autoplayBlocked});"+
      "}catch(e){return JSON.stringify({ready:false})}})()",
      result->update(result));
    handler.postDelayed(this,playingState==1?600:1100);
   }
  };
  Session(ConsoleHost h,String id,String name,String channel,
      List<CinemaYouTubeService.Video> items){
   host=h;videoId=id;currentChannel=channel;
   reportedVolume=h.getSharedPreferences("postlain_cinema",0)
     .getInt("youtube_volume",80);
   audioManager=(android.media.AudioManager)h.getSystemService(android.content.Context.AUDIO_SERVICE);
   if(items!=null)queue.addAll(items);
   for(int i=0;i<queue.size();i++)if(queue.get(i).id.equals(id)){queueIndex=i;break;}
   page=new FrameLayout(h);
   page.setBackgroundColor(Color.BLACK);
   page.setFocusableInTouchMode(true);
   web=new WebView(h);
   web.setBackgroundColor(Color.BLACK);
   web.getSettings().setJavaScriptEnabled(true);
   web.getSettings().setDomStorageEnabled(true);
   web.getSettings().setMediaPlaybackRequiresUserGesture(false);
   web.setWebChromeClient(new WebChromeClient());
   web.setWebViewClient(new WebViewClient());
   page.addView(web,new FrameLayout.LayoutParams(-1,-1));
   web.setOnTouchListener((v,event)->{
    if(event.getAction()==MotionEvent.ACTION_DOWN)showControls();
    return false;
   });
   chrome=new FrameLayout(h);
   chrome.setFocusable(false);
   page.addView(chrome,new FrameLayout.LayoutParams(-1,-1));
   LinearLayout banner=new LinearLayout(h);
   banner.setGravity(Gravity.CENTER_VERTICAL);
   banner.setPadding(h.ux(35),0,h.ux(50),0);
   banner.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
     new int[]{0x9a07101c,0x4207101c,0x0007101c}));
   FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,h.uy(93),Gravity.TOP);
   bp.topMargin=h.uy(105);
   chrome.addView(banner,bp);
   TextView back=button("◯ BACK",false);
   banner.addView(back,new LinearLayout.LayoutParams(h.ux(170),h.uy(65)));
   back.setOnClickListener(v->exit());
   LinearLayout headline=new LinearLayout(h);headline.setOrientation(LinearLayout.VERTICAL);
   LinearLayout.LayoutParams headlinePos=new LinearLayout.LayoutParams(0,-2,1f);
   headlinePos.leftMargin=h.ux(20);
   banner.addView(headline,headlinePos);
   title=label(name,34,true,Color.WHITE);
   title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);
   headline.addView(title);
   subtitle=label(channel+" · YouTube official player",20,false,0xffc2d5e9);
   headline.addView(subtitle);
   LinearLayout bar=new LinearLayout(h);bar.setOrientation(LinearLayout.VERTICAL);
   bar.setPadding(h.ux(58),h.uy(11),h.ux(58),h.uy(10));
   bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
      new int[]{0xe5070d18,0xb30c1524,0x6c0c1524}));
   FrameLayout.LayoutParams barPos=new FrameLayout.LayoutParams(-1,h.uy(190),Gravity.BOTTOM);
   barPos.bottomMargin=h.uy(74);
   chrome.addView(bar,barPos);
   LinearLayout seekRow=new LinearLayout(h);seekRow.setGravity(Gravity.CENTER_VERTICAL);
   bar.addView(seekRow,new LinearLayout.LayoutParams(-1,h.uy(62)));
   timeline=new SeekBar(h);
   timeline.setFocusable(true);
   timeline.setMax(1);
   timeline.setProgressTintList(ColorStateList.valueOf(0xffb6d7ff));
   timeline.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
   seekRow.addView(timeline,new LinearLayout.LayoutParams(0,h.uy(60),1f));
   clock=label("0:00 / 0:00",22,false,Color.WHITE);
   clock.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
   seekRow.addView(clock,new LinearLayout.LayoutParams(h.ux(210),h.uy(62)));
   preview=label("",19,false,0xffb9d4f0);
   preview.setGravity(Gravity.RIGHT);
   bar.addView(preview,new LinearLayout.LayoutParams(-1,h.uy(30)));
   timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    @Override public void onStartTrackingTouch(SeekBar bar){dragging=true;showControls();}
    @Override public void onProgressChanged(SeekBar bar,int progress,boolean user){
     if(user){preview.setText("SEEK  "+CinemaCatalog.time(progress*1000L));showControls();}
    }
    @Override public void onStopTrackingTouch(SeekBar bar){
     dragging=false;seekTo(bar.getProgress());preview.setText("");showControls();
    }
   });
   LinearLayout actions=new LinearLayout(h);actions.setGravity(Gravity.CENTER);
   bar.addView(actions,new LinearLayout.LayoutParams(-1,h.uy(80)));
   add(actions,"⏮",120,()->skip(-1));
   add(actions,"−10s",140,()->seek(-10000));
   play=add(actions,"Ⅱ PAUSE",175,this::toggle);
   add(actions,"+10s",140,()->seek(10000));
   add(actions,"⏭",120,()->skip(1));
   speedLabel=add(actions,"1.0×",140,this::speed);
   volumeLabel=add(actions,"VOL",122,this::mute);
   volume=new SeekBar(h);
   volume.setMax(100);volume.setProgress(reportedVolume);
   volume.setProgressTintList(ColorStateList.valueOf(0xffb6d7ff));
   volume.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
   LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(h.ux(140),h.uy(56));
   actions.addView(volume,vp);
   volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    @Override public void onStartTrackingTouch(SeekBar bar){showControls();}
    @Override public void onProgressChanged(SeekBar bar,int value,boolean user){
     if(user){reportedVolume=value;muted=value==0;
      if(ready)evaluate("if(window.player){player.setVolume("+value+");"+
        (value>0?"player.unMute();":"player.mute();")+"}");
      volumeLabel.setText(value==0?"MUTED":"VOL "+value);
      host.getSharedPreferences("postlain_cinema",0).edit()
        .putInt("youtube_volume",value).apply();
      showControls();
     }
    }
    @Override public void onStopTrackingTouch(SeekBar bar){}
   });
  }
  TextView label(String text,int size,boolean weight,int color){
   TextView value=host.cinematicText(text,size,weight);
   value.setTextColor(color);
   return value;
  }
  TextView button(String label,boolean primary){
   // Minimal console controls: no row of permanent heavy bordered Android buttons.
   TextView view=host.cinematicText(label,24,true);
   view.setTextColor(0xffe3edf9);
   view.setGravity(Gravity.CENTER);
   view.setFocusable(true);view.setClickable(true);
   view.setSingleLine(true);
   view.setBackgroundColor(Color.TRANSPARENT);
   view.setOnFocusChangeListener((v,focused)->{
    view.setTextColor(focused?0xff101923:0xffe3edf9);
    view.setBackground(focused?
      host.v3Glass(0xffedf5ff,0xffd2e3f4,0xfff9fdff,14):null);
    view.animate().cancel();
    view.animate().scaleX(focused?1.05f:1f).scaleY(focused?1.05f:1f)
      .setDuration(host.v3MotionEnabled()?140:0).start();
    if(focused)host.cue(0);
   });
   return view;
  }
  TextView add(LinearLayout row,String label,int width,Runnable action){
   TextView view=button(label,false);
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(host.ux(width),host.uy(65));
   p.rightMargin=host.ux(9);
   row.addView(view,p);
   view.setOnClickListener(v->{action.run();showControls();});
   return view;
  }
  void open(){
   host.cinemaShellContext("PLAYBACK");
   host.stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
   String html="<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1'>"+
    "</head><body style='margin:0;background:black'><div id='player'></div>"+
    "<script src='https://www.youtube.com/iframe_api'></script><script>"+
    "var player=null;window.playerReady=false;window.playerError=0;window.autoplayBlocked=false;"+
    "function onYouTubeIframeAPIReady(){player=new YT.Player('player',{"+
    "width:'100%',height:'100%',videoId:'"+videoId+"',"+
    "playerVars:{playsinline:1,autoplay:1,controls:0,rel:0,origin:'https://postlain.com'},"+
    "events:{onReady:function(){window.playerReady=true;player.setVolume("+reportedVolume+");player.playVideo();},"+
    "onStateChange:function(e){window.playerState=e.data;},"+
    "onAutoplayBlocked:function(){window.autoplayBlocked=true;},"+
    "onPlaybackRateChange:function(e){window.playerRate=e.data;},"+
    "onError:function(e){window.playerError=e.data;}}});}"+
    "</script><style>html,body,#player,iframe{width:100%;height:100%;overflow:hidden}</style>"+
    "</body></html>";
   web.loadDataWithBaseURL("https://postlain.com/",html,"text/html","UTF-8",null);
   saveRecent(videoId,title.getText().toString(),currentChannel);
   handler.post(tick);
   showControls();
   play.requestFocus();
  }
  void saveRecent(String id,String name,String channel){
   android.content.SharedPreferences prefs=host.getSharedPreferences("postlain_cinema",0);
   java.util.LinkedHashMap<String,String> all=new java.util.LinkedHashMap<>();
   all.put(id,name.replace('|',' ').replace('\n',' ')+"|"+
     channel.replace('|',' ').replace('\n',' '));
   for(String line:prefs.getString("youtube_recent","").split("\n")){
    String[] values=line.split("\\|",2);
    if(values.length==2&&values[0].matches("[A-Za-z0-9_-]{11}")&&!all.containsKey(values[0]))
     all.put(values[0],values[1]);
    if(all.size()>=18)break;
   }
   StringBuilder output=new StringBuilder();
   for(java.util.Map.Entry<String,String> e:all.entrySet()){
    if(output.length()>0)output.append('\n');
    output.append(e.getKey()).append('|').append(e.getValue());
   }
   prefs.edit().putString("youtube_recent",output.toString()).apply();
  }
  void update(String value){
   if(closed||value==null)return;
   try{
    Object decoded=new JSONTokener(value).nextValue();
    if(!(decoded instanceof String))return;
    JSONObject state=new JSONObject((String)decoded);
    ready=state.optBoolean("ready",false);
    if(state.optBoolean("blocked",false)&&playingState!=1&&!hasPlaybackError){
     hasPlaybackError=true;
     message("Autoplay blocked. Press Play to begin the video.");
    }
    int error=state.optInt("error",0);
    if(error!=0){
     if(!hasPlaybackError||!lastError.equals(String.valueOf(error))){
      hasPlaybackError=true;lastError=String.valueOf(error);
      message("This video cannot be embedded (YouTube error "+error+"). Select another.");
     }
     return;
    }
    if(!ready)return;
    playingState=state.optInt("s",-1);
    if(playingState==1){
     hasPlaybackError=false;lastError="";
     if(!startupRecorded){
      startupRecorded=true;
      long startup=android.os.SystemClock.elapsedRealtime()-playbackStartedAt;
      host.getSharedPreferences("postlain_cinema",0).edit()
        .putLong("youtube_last_startup_ms",startup).apply();
      android.util.Log.i("POSTLAIN_CINEMA","YouTube IFrame first playing after "+startup+"ms");
     }
    }
    reportedVolume=Math.max(0,Math.min(100,state.optInt("v",reportedVolume)));
    muted=state.optBoolean("m",muted);
    reportedSpeed=state.optDouble("r",reportedSpeed);
    volumeLabel.setText(muted?"MUTED":"VOL "+reportedVolume);
    if(!volume.isPressed())volume.setProgress(reportedVolume);
    speedLabel.setText(String.format(java.util.Locale.US,"%.2g×",reportedSpeed));
    positionMs=(long)(Math.max(0,state.optDouble("p",0))*1000);
    lastRealPositionMs=positionMs;
    lastRealPositionAt=android.os.SystemClock.elapsedRealtime();
    durationMs=(long)(Math.max(0,state.optDouble("d",0))*1000);
    play.setText(playingState==1?"Ⅱ PAUSE":"▶ PLAY");
    clock.setText(CinemaCatalog.time(positionMs)+" / "+CinemaCatalog.time(durationMs));
    if(!dragging){
     timeline.setMax((int)Math.max(1,Math.min(Integer.MAX_VALUE,durationMs/1000)));
     timeline.setProgress((int)Math.min(Integer.MAX_VALUE,positionMs/1000));
    }
   }catch(Exception ignored){}
  }
  void evaluate(String script){
   if(!closed)web.evaluateJavascript(script,null);
  }
  void toggle(){
   if(ready)evaluate("if(window.player){if(player.getPlayerState()==1)player.pauseVideo();else player.playVideo()}");
   showControls();
  }
  void seek(long difference){seekTo((int)Math.max(0,Math.min(Integer.MAX_VALUE,(positionMs+difference)/1000)));}
  void seekTo(int seconds){
   if(ready)evaluate("if(window.player)player.seekTo("+Math.max(0,seconds)+",true)");
   positionMs=Math.max(0,seconds)*1000L;
   timeline.setProgress(seconds);
   showControls();
  }
  void skip(int delta){
   int next=queueIndex+delta;
   if(queueIndex<0||next<0||next>=queue.size()){
    message("No more videos in this row");return;
   }
   CinemaYouTubeService.Video video=queue.get(next);
   loadNextVideo(video,next);
  }
  /** Reuse the existing embedded player, preserving its decoder/JS runtime. */
  void loadNextVideo(CinemaYouTubeService.Video next,int index){
   if(closed)return;
   if(!next.id.matches("[A-Za-z0-9_-]{11}"))return;
   if(!ready){message("Player is loading. Try again in a moment.");return;}
   videoId=next.id;currentChannel=next.channel;
   queueIndex=index;positionMs=0;durationMs=0;
   playingState=-1;hasPlaybackError=false;lastError="";
   startupRecorded=false;playbackStartedAt=android.os.SystemClock.elapsedRealtime();
   title.setText(next.title);
   subtitle.setText(next.channel+" · YouTube official player");
   timeline.setProgress(0);clock.setText("0:00 / 0:00");
   saveRecent(videoId,next.title,currentChannel);
   evaluate("if(window.player)player.loadVideoById('"+next.id+"');");
   showControls();
  }
  void speed(){
   if(ready)evaluate("if(window.player){var rates=player.getAvailablePlaybackRates();"+
    "var at=rates.indexOf(player.getPlaybackRate());"+
    "if(rates.length)player.setPlaybackRate(rates[(at+1)%rates.length]);}");
   showControls();
  }
  void mute(){
   if(ready)evaluate("if(window.player){if(player.isMuted())player.unMute();else player.mute();}");
   showControls();
  }
  void message(String text){subtitle.setText(text);showControls();}
  void adjustVideo(boolean docked){
   // Video surface stays fixed at fullscreen; chrome fades over it instead of resizing.
  }
  void showControls(){
   if(closed)return;
   visible=true;
   chrome.animate().cancel();
   chrome.setVisibility(View.VISIBLE);chrome.setAlpha(1f);
   host.cinemaPlaybackChrome(true);
   handler.removeCallbacks(hide);
   handler.postDelayed(hide,4000);
  }
  void hideControls(){
   if(closed||dragging)return;
   visible=false;
   chrome.animate().alpha(0f).setDuration(250).withEndAction(()->{
    if(!closed&&!visible){
     chrome.setVisibility(View.GONE);
     host.cinemaPlaybackChrome(false);
    }
   }).start();
  }
  boolean input(int key){
   if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||
      key==KeyEvent.KEYCODE_BUTTON_B){exit();return true;}
   if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||key==KeyEvent.KEYCODE_SPACE){toggle();return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_L1){skip(-1);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_R1){skip(1);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_L2){seek(-10000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_R2){seek(10000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_X){mute();return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_Y){speed();return true;}
   if(key==KeyEvent.KEYCODE_VOLUME_UP||key==KeyEvent.KEYCODE_VOLUME_DOWN){
    if(audioManager!=null)audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
      key==KeyEvent.KEYCODE_VOLUME_UP?android.media.AudioManager.ADJUST_RAISE:android.media.AudioManager.ADJUST_LOWER,0);
    showControls();return true;
   }
   if(key==KeyEvent.KEYCODE_DPAD_LEFT&&timeline.hasFocus()){seek(-10000);return true;}
   if(key==KeyEvent.KEYCODE_DPAD_RIGHT&&timeline.hasFocus()){seek(10000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||
      key==KeyEvent.KEYCODE_DPAD_CENTER){
    View current=host.getCurrentFocus();
    if(current!=null&&current!=web&&current.isClickable()){current.performClick();return true;}
    toggle();return true;
   }
   if(!visible&&(key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_DPAD_UP||
      key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)){
    showControls();play.requestFocus();return true;
   }
   return false;
  }
  void exit(){
   CinemaYouTube.close(host);
   CinemaWorkspace.resume(host);
  }
  void release(){
   if(closed)return;
   closed=true;
   handler.removeCallbacks(hide);
   handler.removeCallbacks(tick);
   web.stopLoading();
   web.loadUrl("about:blank");
   if(page.getParent() instanceof ViewGroup)((ViewGroup)page.getParent()).removeView(page);
   web.destroy();
   host.cinemaShellContext("CINEMA".equals(host.tab)?"YOUTUBE":"DEFAULT");
  }
 }
}
