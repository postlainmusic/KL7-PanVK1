package com.postlain.kl7gpusystem;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.os.Handler;
import android.os.Looper;
import android.widget.SeekBar;
import android.content.res.ColorStateList;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.WeakHashMap;

/** Official YouTube Data API search and embedded YouTube player.
 *  No stream extraction, ad circumvention, credential harvesting or private API.
 */
final class CinemaYouTube {
 private static final WeakHashMap<ConsoleHost,Session> sessions=new WeakHashMap<>();
 private CinemaYouTube(){}
 static boolean playing(ConsoleHost host){return sessions.containsKey(host);}
 static boolean input(ConsoleHost host,int key){
  Session s=sessions.get(host);if(s==null)return false;
  if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||key==KeyEvent.KEYCODE_BUTTON_B){
   close(host);host.showTab("CINEMA");return true;
  }
  if(s.web!=null){
   if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){s.toggle();return true;}
   if(key==KeyEvent.KEYCODE_DPAD_LEFT){s.seek(-10000);return true;}
   if(key==KeyEvent.KEYCODE_DPAD_RIGHT){s.seek(10000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_L1){s.seek(-10000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_R1){s.seek(10000);return true;}
  }
  return false;
 }
 static void close(ConsoleHost host){
  Session s=sessions.remove(host);if(s==null)return;
  s.closed=true;s.handler.removeCallbacksAndMessages(null);
  if(s.web!=null){s.web.stopLoading();s.web.loadUrl("about:blank");s.web.destroy();}
  if(s.page.getParent() instanceof ViewGroup)((ViewGroup)s.page.getParent()).removeView(s.page);
  host.header.setVisibility(View.VISIBLE);host.homeFooter.setVisibility(View.VISIBLE);
  host.mainBackground.setVisibility(View.VISIBLE);
 }
 static void open(ConsoleHost h){
  close(h);Session s=new Session(h);sessions.put(h,s);s.open();
 }
 public static final class PlayerBridge {
  private final Session session;
  PlayerBridge(Session session){this.session=session;}
  @JavascriptInterface public void ready(){session.host.runOnUiThread(()->{
   if(session.closed||session.web==null)return;
   session.ready=true;
   if(session.status!=null)session.status.setText("YOUTUBE · READY");
  });}
  @JavascriptInterface public void state(double seconds,double total,int state){session.host.runOnUiThread(()->{
   if(session.closed||session.web==null)return;
   session.position=(long)(Math.max(0,seconds)*1000);
   session.duration=(long)(Math.max(0,total)*1000);
   session.paused=state!=1;
   if(session.playPause!=null)session.playPause.setText(session.paused?"▶ PLAY":"Ⅱ PAUSE");
   if(session.clock!=null)session.clock.setText(Session.time(session.position)+" / "+Session.time(session.duration));
   if(session.timeline!=null&&!session.dragging){
    session.timeline.setMax((int)Math.min(Integer.MAX_VALUE,Math.max(1,session.duration/1000)));
    session.timeline.setProgress((int)(session.position/1000));
   }
  });}
 }
 private static final class Session {
  final ConsoleHost host;final FrameLayout page;final LinearLayout results;
  final EditText search,keyField;
  final TextView message;
  WebView web;
  final Handler handler=new Handler(Looper.getMainLooper());
  boolean closed=false,ready=false,paused=false,dragging=false;
  long duration=0,position=0;
  SeekBar timeline; TextView clock,playPause,status;
  final Runnable ticker=new Runnable(){@Override public void run(){
   if(closed||web==null)return;
   js("if(window.player && player.getCurrentTime){AndroidPlayer.state(player.getCurrentTime(),player.getDuration(),player.getPlayerState())}");
   handler.postDelayed(this,1000);
  }};
  Session(ConsoleHost h){
   host=h;
   page=new FrameLayout(h);page.setBackgroundColor(0xff080d17);
   LinearLayout layout=new LinearLayout(h);
   layout.setPadding(h.ux(96),h.uy(88),h.ux(96),h.uy(54));
   layout.setOrientation(LinearLayout.VERTICAL);
   page.addView(layout,new FrameLayout.LayoutParams(-1,-1));
   TextView heading=h.cinematicText("YOUTUBE  /  DISCOVER",57,true);
   layout.addView(heading,new LinearLayout.LayoutParams(-1,h.uy(75)));
   message=h.cinematicText("Search and watch without leaving POSTLAIN",25,false);
   message.setTextColor(0xffb7c7d9);
   layout.addView(message,new LinearLayout.LayoutParams(-1,h.uy(57)));
   LinearLayout searchRow=new LinearLayout(h);searchRow.setGravity(Gravity.CENTER_VERTICAL);
   layout.addView(searchRow,new LinearLayout.LayoutParams(-1,h.uy(96)));
   search=new EditText(h);search.setSingleLine(true);search.setTextColor(Color.WHITE);
   search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,h.ux(32));
   search.setPadding(h.ux(24),0,h.ux(24),0);
   search.setHint("Search YouTube");search.setHintTextColor(0xffa9bbcb);
   search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
   search.setBackground(h.v3Glass(0xff17273b,0xff0b1727,0xff6683a1,16));
   LinearLayout.LayoutParams inputParams=new LinearLayout.LayoutParams(0,h.uy(88),1f);
   searchRow.addView(search,inputParams);
   TextView go=h.v3Action("SEARCH",true);
   LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(h.ux(220),h.uy(72));
   gp.leftMargin=h.ux(24);searchRow.addView(go,gp);
   go.setOnClickListener(v->query());
   search.setOnEditorActionListener((v,id,event)->{query();return true;});
   LinearLayout actions=new LinearLayout(h);actions.setGravity(Gravity.CENTER_VERTICAL);
   LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,h.uy(96));
   layout.addView(actions,ap);
   TextView back=h.v3Action("◯  BACK",false);
   actions.addView(back,new LinearLayout.LayoutParams(h.ux(230),h.uy(67)));
   back.setOnClickListener(v->{CinemaYouTube.close(h);h.showTab("CINEMA");});
   TextView config=h.v3Action("API SETTINGS",false);
   LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(h.ux(280),h.uy(67));
   cp.leftMargin=h.ux(20);actions.addView(config,cp);
   keyField=new EditText(h);keyField.setSingleLine(true);
   keyField.setTextColor(Color.WHITE);keyField.setHintTextColor(0xffa1b3c7);
   keyField.setHint("YouTube Data API v3 key");
   keyField.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
   keyField.setText(h.getSharedPreferences("postlain_cinema",0).getString("youtube_api_key",""));
   LinearLayout settings=new LinearLayout(h);settings.setOrientation(LinearLayout.HORIZONTAL);
   settings.setGravity(Gravity.CENTER_VERTICAL);settings.setVisibility(View.GONE);
   LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,h.uy(88));
   layout.addView(settings,sp);
   keyField.setBackground(h.v3Glass(0xff17273b,0xff0b1727,0xff6683a1,14));
   keyField.setPadding(h.ux(22),0,h.ux(22),0);
   settings.addView(keyField,new LinearLayout.LayoutParams(0,h.uy(77),1f));
   TextView save=h.v3Action("SAVE KEY",false);
   LinearLayout.LayoutParams sv=new LinearLayout.LayoutParams(h.ux(210),h.uy(67));
   sv.leftMargin=h.ux(20);settings.addView(save,sv);
   save.setOnClickListener(v->{
    h.getSharedPreferences("postlain_cinema",0).edit().putString("youtube_api_key",keyField.getText().toString().trim()).apply();
    message.setText("YouTube API key saved on this device");
    settings.setVisibility(View.GONE);
   });
   config.setOnClickListener(v->settings.setVisibility(settings.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
   ScrollView scroll=new ScrollView(h);scroll.setFillViewport(false);
   layout.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
   results=new LinearLayout(h);results.setOrientation(LinearLayout.VERTICAL);
   results.setPadding(0,h.uy(20),0,h.uy(22));scroll.addView(results);
   TextView empty=h.cinematicText("Search YouTube to explore videos. API access can be configured in API Settings.",27,false);
   empty.setTextColor(0xff91a8bd);results.addView(empty);
  }
  void open(){
   host.stage.removeAllViews();host.stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
   host.header.setVisibility(View.GONE);host.homeFooter.setVisibility(View.GONE);
   host.mainBackground.setVisibility(View.GONE);search.requestFocus();
  }
  void query(){
   String key=host.getSharedPreferences("postlain_cinema",0).getString("youtube_api_key","").trim(),text=search.getText().toString().trim();
   if(key.isEmpty()){message.setText("Set up your YouTube API key in API SETTINGS to enable search.");return;}
   if(text.isEmpty()){message.setText("Enter a search term");return;}
   message.setText("Searching YouTube…");results.removeAllViews();
   new Thread(()->{
    try{
     String endpoint="https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=20&safeSearch=moderate&q="+
       URLEncoder.encode(text,"UTF-8")+"&key="+URLEncoder.encode(key,"UTF-8");
     HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();
     c.setConnectTimeout(10000);c.setReadTimeout(12000);
     if(c.getResponseCode()!=200)throw new java.io.IOException("YouTube API HTTP "+c.getResponseCode());
     StringBuilder response=new StringBuilder();
     try(InputStream in=c.getInputStream()){
      byte[] data=new byte[8192];int n;
      while((n=in.read(data))!=-1&&response.length()<800000)response.append(new String(data,0,n,java.nio.charset.StandardCharsets.UTF_8));
     }finally{c.disconnect();}
     JSONArray items=new JSONObject(response.toString()).getJSONArray("items");
     host.runOnUiThread(()->{
      if(!sessions.containsKey(host))return;
      message.setText(items.length()+" YouTube results");
      for(int i=0;i<items.length();i++){
       JSONObject item=items.optJSONObject(i);if(item==null)continue;
       String id=item.optJSONObject("id")==null?"":item.optJSONObject("id").optString("videoId","");
       JSONObject sn=item.optJSONObject("snippet");if(sn==null||!id.matches("[a-zA-Z0-9_-]{11}"))continue;
       String title=android.text.Html.fromHtml(sn.optString("title"),android.text.Html.FROM_HTML_MODE_LEGACY).toString();
       String channel=sn.optString("channelTitle");
       JSONObject thumbnails=sn.optJSONObject("thumbnails");
       String imageUrl=thumbnails==null?"":thumbnails.optJSONObject("medium")==null?"":thumbnails.optJSONObject("medium").optString("url");
       row(id,title,channel,imageUrl);
      }
     });
    }catch(Exception e){host.runOnUiThread(()->{if(sessions.containsKey(host))message.setText("Search failed: "+e.getMessage());});}
   },"POSTLAIN-YouTube-Search").start();
  }
  void row(String id,String title,String channel,String imageUrl){
   LinearLayout line=new LinearLayout(host);line.setGravity(Gravity.CENTER_VERTICAL);
   line.setPadding(host.ux(15),host.uy(8),host.ux(15),host.uy(8));
   line.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff182a41,0xff0a1425}));
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,host.uy(144));params.bottomMargin=host.uy(12);results.addView(line,params);
   ImageView poster=new ImageView(host);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
   line.addView(poster,new LinearLayout.LayoutParams(host.ux(228),-1));
   LinearLayout labels=new LinearLayout(host);labels.setPadding(host.ux(25),0,0,0);labels.setOrientation(LinearLayout.VERTICAL);
   line.addView(labels,new LinearLayout.LayoutParams(0,-2,1f));
   TextView name=host.cinematicText(title,29,true);name.setMaxLines(2);labels.addView(name);
   TextView meta=host.cinematicText(channel+" · YouTube",22,false);meta.setTextColor(0xffb2c8e2);labels.addView(meta);
   line.setFocusable(true);line.setClickable(true);line.setOnClickListener(v->play(id,title));
   line.setOnFocusChangeListener((v,f)->{line.setAlpha(f?1f:.88f);line.setScaleX(f?1.015f:1f);});
   if(imageUrl.startsWith("https://")){
    new Thread(()->{
     try(InputStream in=new URL(imageUrl).openStream()){
      Bitmap b=BitmapFactory.decodeStream(in);
      host.runOnUiThread(()->{if(line.isAttachedToWindow()&&b!=null)poster.setImageBitmap(b);});
     }catch(Exception ignored){}
    },"POSTLAIN-YouTube-Artwork").start();
   }
  }
  void play(String id,String title){
   if(web!=null){handler.removeCallbacks(ticker);web.destroy();web=null;}
   ready=false;duration=0;position=0;
   page.removeAllViews();
   page.setBackgroundColor(0xff06090e);
   FrameLayout playerSurface=new FrameLayout(host);
   page.addView(playerSurface,new FrameLayout.LayoutParams(-1,-1));
   web=new WebView(host);
   web.setBackgroundColor(Color.BLACK);
   web.getSettings().setJavaScriptEnabled(true);
   web.getSettings().setDomStorageEnabled(true);
   web.getSettings().setMediaPlaybackRequiresUserGesture(false);
   web.setWebChromeClient(new WebChromeClient());
   web.setWebViewClient(new WebViewClient());
   web.addJavascriptInterface(new PlayerBridge(this),"AndroidPlayer");

   // Official IFrame API, not an extracted stream. Player retains its own
   // YouTube overlays, branding, advertisements and required touch surfaces.
   String safeId=id.matches("[A-Za-z0-9_-]{11}")?id:"";
   String html="<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=1'></head>"+
     "<body style='margin:0;background:#000;overflow:hidden'><div id='player'></div>"+
     "<script src='https://www.youtube.com/iframe_api'></script><script>"+
     "var player;function onYouTubeIframeAPIReady(){player=new YT.Player('player',{width:'100%',height:'100%',videoId:'"+safeId+
     "',playerVars:{playsinline:1,autoplay:1,controls:1,rel:0},events:{onReady:function(){AndroidPlayer.ready()},onStateChange:function(e){}}});}"+
     "</script><style>html,body,#player,iframe{width:100%;height:100%;}</style></body></html>";
   web.loadDataWithBaseURL("https://www.youtube.com",html,"text/html","UTF-8",null);
   playerSurface.addView(web,new FrameLayout.LayoutParams(-1,-1));
   LinearLayout top=new LinearLayout(host);top.setGravity(Gravity.CENTER_VERTICAL);
   top.setPadding(host.ux(48),host.uy(8),host.ux(48),host.uy(8));
   top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xe3060912,0x99060912,0x00060912}));
   FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,host.uy(118),Gravity.TOP);
   page.addView(top,tp);
   TextView back=host.v3Action("◯ BACK",false);top.addView(back,new LinearLayout.LayoutParams(host.ux(175),host.uy(65)));
   back.setOnClickListener(v->{CinemaYouTube.close(host);host.showTab("CINEMA");});
   LinearLayout labels=new LinearLayout(host);labels.setOrientation(LinearLayout.VERTICAL);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.leftMargin=host.ux(25);top.addView(labels,lp);
   TextView heading=host.cinematicText(title,34,true);heading.setSingleLine(true);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
   labels.addView(heading);
   status=host.cinematicText("YOUTUBE · OFFICIAL EMBED",19,false);status.setTextColor(0xffbccadd);labels.addView(status);
   LinearLayout osd=new LinearLayout(host);osd.setOrientation(LinearLayout.VERTICAL);
   osd.setPadding(host.ux(62),host.uy(9),host.ux(62),host.uy(14));
   osd.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xed060a15,0xce060a15,0x00060a15}));
   FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,host.uy(174),Gravity.BOTTOM);
   page.addView(osd,bp);
   LinearLayout timelineRow=new LinearLayout(host);timelineRow.setGravity(Gravity.CENTER_VERTICAL);
   osd.addView(timelineRow,new LinearLayout.LayoutParams(-1,host.uy(65)));
   timeline=new SeekBar(host);
   timeline.setProgressTintList(ColorStateList.valueOf(0xffb4caff));
   timeline.setThumbTintList(ColorStateList.valueOf(0xffe4edff));
   timeline.setProgressBackgroundTintList(ColorStateList.valueOf(0xff52657d));
   timelineRow.addView(timeline,new LinearLayout.LayoutParams(0,host.uy(62),1f));
   clock=host.cinematicText("0:00 / 0:00",23,false);clock.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
   timelineRow.addView(clock,new LinearLayout.LayoutParams(host.ux(252),host.uy(61)));
   timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    @Override public void onStartTrackingTouch(SeekBar bar){dragging=true;}
    @Override public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){if(fromUser)clock.setText(time(progress*1000L)+" / "+time(duration));}
    @Override public void onStopTrackingTouch(SeekBar bar){dragging=false;seekTo(bar.getProgress());}
   });
   LinearLayout controls=new LinearLayout(host);controls.setGravity(Gravity.CENTER);
   osd.addView(controls,new LinearLayout.LayoutParams(-1,host.uy(84)));
   addControl(controls,"−10s",145,()->seek(-10000));
   playPause=addControl(controls,"Ⅱ PAUSE",210,this::toggle);
   addControl(controls,"+10s",145,()->seek(10000));
   addControl(controls,"◯ BACK",180,()->{CinemaYouTube.close(host);host.showTab("CINEMA");});
   handler.postDelayed(ticker,900);
   playPause.requestFocus();
  }
  TextView addControl(LinearLayout bar,String title,int width,Runnable action){
   TextView v=host.v3Action(title,false);
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(host.ux(width),host.uy(65));
   p.rightMargin=host.ux(15);bar.addView(v,p);v.setOnClickListener(w->action.run());return v;
  }
  static String time(long ms){long seconds=Math.max(0,ms)/1000;return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
  void js(String code){if(web!=null&&!closed)web.evaluateJavascript(code,null);}
  void toggle(){if(ready)js("if(player){if(player.getPlayerState()==1)player.pauseVideo();else player.playVideo();}");}
  void seek(long offset){if(ready)seekTo((int)Math.max(0,Math.min(Integer.MAX_VALUE,(position+offset)/1000)));}
  void seekTo(int seconds){if(ready)js("if(player)player.seekTo("+Math.max(0,seconds)+",true);");}
 }
}
