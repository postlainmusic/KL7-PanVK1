package com.postlain.kl7gpusystem;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * POSTLAIN YouTube TV workspace. Native TV focus and search chrome, official
 * YouTube web discovery fallback and official IFrame playback. No stream
 * extraction, hidden credentials, scraping, or suppression of YouTube controls.
 */
final class CinemaYouTube {
 private static final WeakHashMap<ConsoleHost,Session> sessions=new WeakHashMap<>();
 private CinemaYouTube(){}
 static boolean playing(ConsoleHost host){return sessions.containsKey(host);}
 static boolean input(ConsoleHost host,int key){
  Session s=sessions.get(host);return s!=null&&s.input(key);
 }
 static void close(ConsoleHost host){
  Session s=sessions.remove(host);
  if(s!=null)s.close();
 }
 /** Open only the official IFrame player over the native Cinema workspace. */
 static void playVideo(ConsoleHost host,String id,String title,String channel){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return;
  close(host);
  Session session=new Session(host);
  session.playerOnly=true;
  sessions.put(host,session);
  host.stage.addView(session.page,new FrameLayout.LayoutParams(-1,-1));
  session.startPlayer(id,title==null?"YouTube":title,
    channel==null?"YouTube":channel,null);
 }
 static void open(ConsoleHost host){
  close(host);
  Session s=new Session(host);
  sessions.put(host,s);
  s.open();
 }
 public static final class PlayerBridge {
  private final Session session;
  PlayerBridge(Session session){this.session=session;}
  @JavascriptInterface public void ready(){session.host.runOnUiThread(()->{
   if(session.closed||!session.inPlayer)return;
   session.ready=true;
   session.status.setText("YOUTUBE · OFFICIAL PLAYER");
  });}
  @JavascriptInterface public void state(double position,double duration,int state){
   session.host.runOnUiThread(()->session.updatePosition(position,duration,state));
  }
  @JavascriptInterface public void error(int code){
   session.host.runOnUiThread(()->{
    if(session.closed||!session.inPlayer)return;
    session.status.setText("YouTube cannot play this video here (error "+code+").");
    session.showControls();
   });
  }
 }
 private static final class Session {
  final ConsoleHost host;
  final FrameLayout page;
  final Handler handler=new Handler(Looper.getMainLooper());
  final ArrayList<CinemaYouTubeService.Video> recent=new ArrayList<>();
  final LinearLayout browse;
  final LinearLayout library;
  final TextView message,heroTitle,heroMeta;
  final EditText search;
  final ScrollView nativeScroll;
  final FrameLayout contentArea;
  WebView browseWeb,web;
  FrameLayout playerLayer,controlsLayer,keyboardLayer;
  TextView status,clock,playPause;
  SeekBar timeline;
  boolean inPlayer,closed,ready,dragging,playerOnly;
  boolean showingControls;
  long position,duration;
  String category="Explore",currentId="",currentTitle="";
  Runnable hideControls;
  final Runnable ticker=new Runnable(){@Override public void run(){
   if(closed||!inPlayer||web==null)return;
   js("if(window.player&&player.getCurrentTime)AndroidPlayer.state(player.getCurrentTime(),player.getDuration(),player.getPlayerState())");
   handler.postDelayed(this,1000);
  }};
  Session(ConsoleHost host){
   this.host=host;
   page=new FrameLayout(host);
   page.setBackgroundColor(0xff080c14);
   browse=new LinearLayout(host);
   browse.setOrientation(LinearLayout.VERTICAL);
   browse.setPadding(host.ux(79),host.uy(117),host.ux(79),host.uy(84));
   page.addView(browse,new FrameLayout.LayoutParams(-1,-1));
   TextView eyebrow=label("CINEMA  /  YOUTUBE",19,true,0xff9cb3cb);
   eyebrow.setLetterSpacing(.19f);
   browse.addView(eyebrow,new LinearLayout.LayoutParams(-1,host.uy(30)));
   LinearLayout top=new LinearLayout(host);
   top.setGravity(Gravity.CENTER_VERTICAL);
   browse.addView(top,new LinearLayout.LayoutParams(-1,host.uy(76)));
   TextView heading=label("YOUTUBE TV",44,true,Color.WHITE);
   top.addView(heading,new LinearLayout.LayoutParams(0,-1,1f));
   TextView searchButton=action("⌕ SEARCH",false);
   top.addView(searchButton,new LinearLayout.LayoutParams(host.ux(252),host.uy(64)));
   searchButton.setOnClickListener(v->showKeyboard());
   search=new EditText(host);
   search.setSingleLine(true);search.setTextColor(Color.WHITE);
   search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,host.ux(27));
   search.setHintTextColor(0xff8998ad);search.setHint("Search videos, artists, channels…");
   search.setPadding(host.ux(22),0,host.ux(22),0);
   search.setBackground(host.v3Glass(0xff182338,0xff0b1526,0x7794b5d5,15));
   search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
   LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,host.uy(61));
   browse.addView(search,sp);
   search.setOnEditorActionListener((v,id,event)->{search();return true;});
   search.setOnClickListener(v->showKeyboard());
   HorizontalScrollView chipScroll=new HorizontalScrollView(host);
   chipScroll.setHorizontalScrollBarEnabled(false);
   LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,host.uy(70));
   cp.topMargin=host.uy(8);browse.addView(chipScroll,cp);
   LinearLayout chips=new LinearLayout(host);chips.setGravity(Gravity.CENTER_VERTICAL);
   chipScroll.addView(chips,new HorizontalScrollView.LayoutParams(-2,-1));
   String[] categories={"Explore","Trending","Music","Gaming","Live","Chill / Lo-fi","Shorts / Vertical","History"};
   for(String item:categories){
    TextView chip=action(item,false);
    LinearLayout.LayoutParams chipParams=new LinearLayout.LayoutParams(host.ux(item.length()>12?285:item.length()>8?221:170),host.uy(56));
    chipParams.rightMargin=host.ux(12);
    chips.addView(chip,chipParams);
    chip.setOnClickListener(v->selectCategory(item));
    chip.setOnFocusChangeListener((v,f)->{
     chip.setTextColor(f||item.equals(category)?Color.WHITE:0xffaab9ca);
     if(f)chipScroll.smoothScrollTo(Math.max(0,chip.getLeft()-host.ux(140)),0);
    });
   }
   contentArea=new FrameLayout(host);
   LinearLayout.LayoutParams ar=new LinearLayout.LayoutParams(-1,0,1f);
   ar.topMargin=host.uy(10);
   browse.addView(contentArea,ar);
   nativeScroll=new ScrollView(host);nativeScroll.setVerticalScrollBarEnabled(false);
   contentArea.addView(nativeScroll,new FrameLayout.LayoutParams(-1,-1));
   library=new LinearLayout(host);library.setOrientation(LinearLayout.VERTICAL);
   library.setPadding(0,0,0,host.uy(26));
   nativeScroll.addView(library,new ScrollView.LayoutParams(-1,-2));
   FrameLayout hero=new FrameLayout(host);
   hero.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff1d2940,0xff101825,0xff0a1019}));
   library.addView(hero,new LinearLayout.LayoutParams(-1,host.uy(132)));
   LinearLayout heroCopy=new LinearLayout(host);heroCopy.setOrientation(LinearLayout.VERTICAL);
   heroCopy.setPadding(host.ux(24),host.uy(16),host.ux(24),0);
   hero.addView(heroCopy,new FrameLayout.LayoutParams(-1,-1));
   heroTitle=label("Discover on YouTube",38,true,Color.WHITE);
   heroTitle.setSingleLine(true);heroTitle.setEllipsize(TextUtils.TruncateAt.END);
   heroCopy.addView(heroTitle,new LinearLayout.LayoutParams(-1,host.uy(57)));
   heroMeta=label("Browse official YouTube videos inside POSTLAIN",23,false,0xffbbcadf);
   heroMeta.setSingleLine(true);heroMeta.setEllipsize(TextUtils.TruncateAt.END);
   heroCopy.addView(heroMeta);
   message=label("Explore, search or choose a category.",24,false,0xffaabbcf);
   LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,host.uy(60));
   mp.topMargin=host.uy(9);library.addView(message,mp);
   restoreHistory();
  }
  TextView label(String text,int size,boolean bold,int color){
   TextView v=host.cinematicText(text,size,bold);
   v.setTextColor(color);
   return v;
  }
  TextView action(String text,boolean primary){
   TextView t=host.v3Action(text,primary);
   t.setFocusable(true);
   t.setContentDescription(text);
   return t;
  }
  void open(){
   host.stage.removeAllViews();
   host.stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
   host.cinemaShellContext("YOUTUBE");
   host.mainBackground.setVisibility(View.VISIBLE);
   showRecent();
   selectCategory("Explore");
  }
  void close(){
   closed=true;
   handler.removeCallbacksAndMessages(null);
   destroy(web);destroy(browseWeb);keyboardLayer=null;
   web=null;browseWeb=null;
   if(page.getParent() instanceof ViewGroup)((ViewGroup)page.getParent()).removeView(page);
   host.cinemaShellContext("CINEMA".equals(host.tab)?"CINEMA":"DEFAULT");
  }
  void destroy(WebView view){
   if(view==null)return;
   try{view.stopLoading();view.loadUrl("about:blank");view.destroy();}catch(Exception ignored){}
  }
  boolean input(int key){
   if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||key==KeyEvent.KEYCODE_BUTTON_B){
    if(keyboardLayer!=null){page.removeView(keyboardLayer);keyboardLayer=null;return true;}
    if(inPlayer){stopPlayer();return true;}
    if(browseWeb!=null&&browseWeb.canGoBack()){browseWeb.goBack();return true;}
    CinemaYouTube.close(host);host.showTab("CINEMA");return true;
   }
   if(inPlayer){
    if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){toggle();return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||
      key==KeyEvent.KEYCODE_DPAD_CENTER){
    View focused=host.getCurrentFocus();
    if(focused!=null&&focused!=web&&focused.isClickable()){focused.performClick();return true;}
    toggle();return true;
   }
    if(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_L2){seek(-10000);return true;}
    if(key==KeyEvent.KEYCODE_BUTTON_R1||key==KeyEvent.KEYCODE_BUTTON_R2){seek(10000);return true;}
    if(key==KeyEvent.KEYCODE_BUTTON_X){info("YouTube selects video quality automatically");return true;}
    if(key==KeyEvent.KEYCODE_BUTTON_Y){info("Captions and audio are available in the official player");return true;}
    if((key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)&&timeline!=null&&timeline.hasFocus()){
     seek(key==KeyEvent.KEYCODE_DPAD_LEFT?-10000:10000);return true;
    }
    if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){showControls();return false;}
   }else{
    if(key==KeyEvent.KEYCODE_BUTTON_A){
     View focused=host.getCurrentFocus();
     if(focused instanceof WebView){
      focused.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ENTER));
      focused.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ENTER));
      return true;
     }
     if(focused!=null&&focused.isClickable()){focused.performClick();return true;}
    }
    if(keyboardLayer!=null&&key==KeyEvent.KEYCODE_DPAD_CENTER){
     View focused=host.getCurrentFocus();if(focused!=null&&focused.isClickable())return focused.performClick();
    }
    if(key==KeyEvent.KEYCODE_BUTTON_X){showKeyboard();return true;}
    if(key==KeyEvent.KEYCODE_BUTTON_Y){selectCategory("Trending");return true;}
   }
   return false;
  }
  void selectCategory(String c){
   if(closed)return;
   category=c;
   if("History".equals(c)){hideWebBrowser();showRecent();return;}
   String query=c.equals("Explore")?"documentary 4K":c.equals("Trending")?"trending videos":c.equals("Music")?"official music video":c.equals("Gaming")?"gaming gameplay":c.equals("Live")?"live stream":c.equals("Chill / Lo-fi")?"lofi chill music":c.equals("Shorts / Vertical")?"youtube shorts":"videos";
   search.setText("");
   explore(query);
  }
  void search(){
   String query=search.getText().toString().trim();
   if(query.isEmpty()){showKeyboard();return;}
   android.content.SharedPreferences prefs=host.getSharedPreferences("postlain_cinema",0);
   java.util.LinkedHashSet<String> known=new java.util.LinkedHashSet<>();
   known.add(query);
   for(String old:prefs.getString("youtube_search_history","").split("\n")){
    if(!old.isEmpty()&&known.size()<12)known.add(old);
   }
   prefs.edit().putString("youtube_last_query",query)
      .putString("youtube_search_history",android.text.TextUtils.join("\n",known)).apply();
   explore(query);
  }
  void explore(String query){
   message.setText("Searching "+query+"…");
   heroTitle.setText(category.equals("Explore")?"Discover on YouTube":category);
   heroMeta.setText(query);
   if(CinemaYouTubeService.configured(host)){
    hideWebBrowser();
    library.setVisibility(View.VISIBLE);
    library.removeViews(2,Math.max(0,library.getChildCount()-2));
    new Thread(()->{
     try{
      List<CinemaYouTubeService.Video> videos=CinemaYouTubeService.search(host,query,category);
      host.runOnUiThread(()->{
       if(closed||inPlayer)return;
       if(videos.isEmpty()){message.setText("Nothing found. Opening YouTube discovery.");openWebSearch(query);}
       else{message.setText(videos.size()+" videos · YouTube");renderResults(videos);}
      });
     }catch(Exception e){host.runOnUiThread(()->{
      if(closed||inPlayer)return;
      message.setText("Connecting to YouTube…");openWebSearch(query);
     });}
    },"POSTLAIN-YouTube-Discovery").start();
   }else openWebSearch(query);
  }
  void hideWebBrowser(){
   if(browseWeb!=null)browseWeb.setVisibility(View.GONE);
   nativeScroll.setVisibility(View.VISIBLE);
  }
  void openWebSearch(String query){
   if(closed)return;
   nativeScroll.setVisibility(View.GONE);
   if(browseWeb==null){
    browseWeb=new WebView(host);
    configureWebView(browseWeb);
    browseWeb.setWebViewClient(new WebViewClient(){
     @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
      return navigate(request.getUrl());
     }
     @Override public boolean shouldOverrideUrlLoading(WebView view,String url){
      return navigate(Uri.parse(url));
     }
     @Override public void onReceivedError(WebView view,WebResourceRequest request,android.webkit.WebResourceError error){
      if(request.isForMainFrame())host.runOnUiThread(()->{
       if(!closed&&!inPlayer){nativeScroll.setVisibility(View.VISIBLE);browseWeb.setVisibility(View.GONE);
        message.setText("YouTube discovery is unavailable. Check the connection.");
        showRecent();}
      });
     }
    });
    contentArea.addView(browseWeb,new FrameLayout.LayoutParams(-1,-1));
   }
   browseWeb.setVisibility(View.VISIBLE);
   String url="https://m.youtube.com/results?search_query="+Uri.encode(query);
   browseWeb.loadUrl(url);
  }
  boolean navigate(Uri uri){
   if(uri==null)return false;
   String hostName=uri.getHost();
   if(hostName==null||!(hostName.equals("youtube.com")||hostName.endsWith(".youtube.com")||hostName.equals("youtu.be")))return false;
   String id=uri.getQueryParameter("v");
   if(id==null&&hostName.equals("youtu.be"))id=uri.getLastPathSegment();
   if(id==null&&uri.getPath()!=null&&uri.getPath().startsWith("/shorts/"))id=uri.getLastPathSegment();
   if(id!=null&&id.matches("[A-Za-z0-9_-]{11}")){
    startPlayer(id,"YouTube video","YouTube",null);return true;
   }
   return false;
  }
  void renderResults(List<CinemaYouTubeService.Video> videos){
   if(closed)return;
   library.removeViews(2,Math.max(0,library.getChildCount()-2));
   TextView title=label("DISCOVER  ·  "+category.toUpperCase(Locale.ROOT),27,true,Color.WHITE);
   library.addView(title,new LinearLayout.LayoutParams(-1,host.uy(52)));
   HorizontalScrollView scroll=new HorizontalScrollView(host);
   scroll.setHorizontalScrollBarEnabled(false);
   library.addView(scroll,new LinearLayout.LayoutParams(-1,host.uy(255)));
   LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
   scroll.addView(row,new HorizontalScrollView.LayoutParams(-2,-1));
   for(CinemaYouTubeService.Video video:videos){
    FrameLayout tile=new FrameLayout(host);
    tile.setFocusable(true);tile.setClickable(true);
    tile.setBackground(host.v3Glass(0xff283b56,0xff111b2b,0x6685a8c6,12));
    tile.setClipToOutline(true);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(host.ux(326),host.uy(209));
    lp.rightMargin=host.ux(19);row.addView(tile,lp);
    ImageView art=new ImageView(host);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
    tile.addView(art,new FrameLayout.LayoutParams(-1,-1));
    TextView name=label(video.title,22,true,Color.WHITE);
    name.setMaxLines(2);
    FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(-1,host.uy(68),Gravity.BOTTOM);
    np.leftMargin=host.ux(15);np.rightMargin=host.ux(12);
    name.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xef060b15,0xb3060b15}));
    tile.addView(name,np);
    if(!video.duration.isEmpty()){
     TextView dur=label(video.duration,17,true,Color.WHITE);
     FrameLayout.LayoutParams dp=new FrameLayout.LayoutParams(-2,host.uy(30),Gravity.RIGHT|Gravity.TOP);
     dp.rightMargin=host.ux(11);dp.topMargin=host.uy(9);tile.addView(dur,dp);
    }
    tile.setOnClickListener(v->startPlayer(video.id,video.title,video.channel,video.thumbnail));
    tile.setOnFocusChangeListener((v,f)->{
     if(f){
      heroTitle.setText(video.title);heroMeta.setText(video.channel+(video.views.isEmpty()?"":" · "+video.views));
      scroll.smoothScrollTo(Math.max(0,tile.getLeft()-host.ux(140)),0);host.cue(0);
     }
     tile.animate().scaleX(f?1.055f:1f).scaleY(f?1.055f:1f).setDuration(host.v3MotionEnabled()?170:0).start();
     tile.setBackground(host.v3Glass(f?0xff324d77:0xff283b56,0xff111b2b,f?0xffc0ddff:0x6685a8c6,12));
    });
    image(video.thumbnail,art);
   }
  }
  void image(String address,ImageView target){
   if(address==null||!address.startsWith("https://"))return;
   new Thread(()->{
    HttpURLConnection conn=null;
    try{
     conn=(HttpURLConnection)new URL(address).openConnection();
     conn.setConnectTimeout(3500);conn.setReadTimeout(4000);
     if(conn.getResponseCode()!=200)return;
     Bitmap bmp;
     try(java.io.InputStream in=conn.getInputStream()){
      BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=2;
      bmp=BitmapFactory.decodeStream(in,null,opts);
     }
     if(bmp!=null)host.runOnUiThread(()->{if(!closed&&target.isAttachedToWindow())target.setImageBitmap(bmp);else bmp.recycle();});
    }catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}
   },"POSTLAIN-YouTube-Poster").start();
  }
  void restoreHistory(){
   String data=host.getSharedPreferences("postlain_cinema",0).getString("youtube_recent","");
   if(data.isEmpty())return;
   for(String record:data.split("\n")){
    String[] cols=record.split("\\|",3);
    if(cols.length>=2&&cols[0].matches("[A-Za-z0-9_-]{11}"))
     recent.add(new CinemaYouTubeService.Video(cols[0],cols[1],cols.length==3?cols[2]:"YouTube","","https://i.ytimg.com/vi/"+cols[0]+"/hqdefault.jpg","",""));
   }
  }
  void saveRecent(String id,String title,String channel){
   recent.removeIf(video->video.id.equals(id));
   recent.add(0,new CinemaYouTubeService.Video(id,title,channel,"","https://i.ytimg.com/vi/"+id+"/hqdefault.jpg","",""));
   if(recent.size()>18)recent.remove(recent.size()-1);
   StringBuilder saved=new StringBuilder();
   for(CinemaYouTubeService.Video video:recent){
    if(saved.length()>0)saved.append('\n');
    saved.append(video.id).append('|').append(video.title.replace('|',' ').replace('\n',' '))
      .append('|').append(video.channel.replace('|',' ').replace('\n',' '));
   }
   host.getSharedPreferences("postlain_cinema",0).edit().putString("youtube_recent",saved.toString()).apply();
  }
  void showRecent(){
   hideWebBrowser();
   library.setVisibility(View.VISIBLE);
   library.removeViews(2,Math.max(0,library.getChildCount()-2));
   message.setText(recent.isEmpty()?"No watch history yet. Find a video to start.":"CONTINUE EXPLORING");
   heroTitle.setText("Your YouTube Cinema");
   heroMeta.setText("Recently opened videos · POSTLAIN history");
   if(!recent.isEmpty())renderResults(new ArrayList<>(recent));
  }
  void showKeyboard(){
   if(closed||inPlayer||keyboardLayer!=null)return;
   FrameLayout veil=new FrameLayout(host);veil.setBackgroundColor(0xf2080c15);
   page.addView(veil,new FrameLayout.LayoutParams(-1,-1));keyboardLayer=veil;
   LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);
   panel.setPadding(host.ux(28),host.uy(16),host.ux(28),host.uy(20));
   panel.setBackground(host.v3Glass(0xff1f2d42,0xff0b1424,0xffa2b7d0,16));
   FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(host.ux(1140),-2,Gravity.CENTER);
   veil.addView(panel,pp);
   TextView prompt=label("SEARCH YOUTUBE",30,true,Color.WHITE);
   panel.addView(prompt,new LinearLayout.LayoutParams(-1,host.uy(56)));
   TextView typed=label(search.getText().toString(),29,false,0xffc7dbf1);
   panel.addView(typed,new LinearLayout.LayoutParams(-1,host.uy(56)));
   LinearLayout suggestions=new LinearLayout(host);
   suggestions.setOrientation(LinearLayout.HORIZONTAL);
   panel.addView(suggestions,new LinearLayout.LayoutParams(-1,host.uy(64)));
   Runnable refreshSuggestions=()->{
    suggestions.removeAllViews();
    String prefix=search.getText().toString().trim().toLowerCase(Locale.ROOT);
    java.util.LinkedHashSet<String> candidates=new java.util.LinkedHashSet<>();
    for(String previous:host.getSharedPreferences("postlain_cinema",0)
        .getString("youtube_search_history","").split("\n"))if(!previous.isEmpty())candidates.add(previous);
    for(String sample:new String[]{"Music videos","Gaming","Live concert","Chill lo-fi","Shorts",
       "Documentary 4K","Ambient music","Music playlist"})candidates.add(sample);
    int count=0;
    for(String suggestion:candidates){
     if(!prefix.isEmpty()&&!suggestion.toLowerCase(Locale.ROOT).startsWith(prefix))continue;
     if(count++>=3)break;
     TextView chip=action(suggestion,false);
     LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,host.uy(51),1);
     lp.rightMargin=host.ux(9);suggestions.addView(chip,lp);
     chip.setOnClickListener(v->{search.setText(suggestion);typed.setText(suggestion);});
    }
   };
   refreshSuggestions.run();
   String[] rows={"QWERTYUIOP","ASDFGHJKL","ZXCVBNM"};
   final TextView[] first={null};
   for(String keys:rows){
    LinearLayout line=new LinearLayout(host);line.setGravity(Gravity.CENTER);
    panel.addView(line,new LinearLayout.LayoutParams(-1,host.uy(76)));
    for(char c:keys.toCharArray()){
     TextView key=action(String.valueOf(c),false);
     LinearLayout.LayoutParams kp=new LinearLayout.LayoutParams(0,host.uy(62),1);
     kp.rightMargin=host.ux(6);line.addView(key,kp);
     if(first[0]==null)first[0]=key;
     key.setOnClickListener(v->{search.append(String.valueOf(c));typed.setText(search.getText());refreshSuggestions.run();});
    }
   }
   LinearLayout special=new LinearLayout(host);special.setGravity(Gravity.CENTER);
   panel.addView(special,new LinearLayout.LayoutParams(-1,host.uy(88)));
   String[] commands={"SPACE","⌫ DELETE","CLEAR","SEARCH","◯ BACK"};
   for(String command:commands){
    TextView control=action(command,command.equals("SEARCH"));
    LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,host.uy(67),1);
    cp.rightMargin=host.ux(9);special.addView(control,cp);
    control.setOnClickListener(v->{
     if(command.equals("SPACE"))search.append(" ");
     else if(command.equals("⌫ DELETE")){int n=search.length();if(n>0)search.getText().delete(n-1,n);}
     else if(command.equals("CLEAR"))search.setText("");
     else if(command.equals("SEARCH")){page.removeView(veil);keyboardLayer=null;search();}
     else {page.removeView(veil);keyboardLayer=null;}
     typed.setText(search.getText());refreshSuggestions.run();
    });
   }
   String last=host.getSharedPreferences("postlain_cinema",0).getString("youtube_last_query","");
   if(!last.isEmpty()){
    TextView hint=action("RECENT SEARCH: "+last,false);
    panel.addView(hint,new LinearLayout.LayoutParams(-1,host.uy(58)));
    hint.setOnClickListener(v->{search.setText(last);typed.setText(last);refreshSuggestions.run();});
   }
   veil.setFocusableInTouchMode(true);
   veil.setOnKeyListener((v,key,event)->{
    if(event.getAction()==KeyEvent.ACTION_DOWN&&(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_BUTTON_B)){
     page.removeView(veil);keyboardLayer=null;return true;
    }
    return false;
   });
   if(first[0]!=null)first[0].requestFocus();
  }
  void configureWebView(WebView v){
   v.setBackgroundColor(0xff080c14);
   v.getSettings().setJavaScriptEnabled(true);
   v.getSettings().setDomStorageEnabled(true);
   v.getSettings().setMediaPlaybackRequiresUserGesture(false);
   v.setWebChromeClient(new WebChromeClient());
  }
  void startPlayer(String id,String title,String channel,String poster){
   if(!id.matches("[A-Za-z0-9_-]{11}"))return;
   if(inPlayer)stopPlayer();
   currentId=id;currentTitle=title;ready=false;position=0;duration=0;
   inPlayer=true;
   saveRecent(id,title,channel);
   host.cinemaShellContext("PLAYBACK");
   playerLayer=new FrameLayout(host);
   playerLayer.setBackgroundColor(Color.BLACK);
   page.addView(playerLayer,new FrameLayout.LayoutParams(-1,-1));
   web=new WebView(host);configureWebView(web);
   web.setOnTouchListener((v,event)->{
    if(event.getAction()==android.view.MotionEvent.ACTION_DOWN)showControls();
    return false;
   });
   web.addJavascriptInterface(new PlayerBridge(this),"AndroidPlayer");
   web.setWebViewClient(new WebViewClient());
   FrameLayout.LayoutParams playerParams=new FrameLayout.LayoutParams(-1,-1);
   playerParams.topMargin=host.uy(108);playerParams.bottomMargin=host.uy(178);
   playerLayer.addView(web,playerParams);
   // Keep YouTube's interactive player unobscured by POSTLAIN transport regions.
   String html="<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1'></head><body style='margin:0;background:#000'>"+
    "<div id='player'></div><script src='https://www.youtube.com/iframe_api'></script><script>"+
    "var player;function onYouTubeIframeAPIReady(){player=new YT.Player('player',{width:'100%',height:'100%',videoId:'"+id+
    "',playerVars:{autoplay:1,playsinline:1,controls:1,rel:0,origin:'https://postlain.com'},events:{onReady:function(){AndroidPlayer.ready()},onError:function(e){AndroidPlayer.error(e.data)}}});}"+
    "</script><style>html,body,#player,iframe{width:100%;height:100%;overflow:hidden}</style></body></html>";
   web.loadDataWithBaseURL("https://postlain.com/",html,"text/html","UTF-8",null);
   controlsLayer=new FrameLayout(host);playerLayer.addView(controlsLayer,new FrameLayout.LayoutParams(-1,-1));
   LinearLayout top=new LinearLayout(host);top.setGravity(Gravity.CENTER_VERTICAL);
   top.setPadding(host.ux(48),host.uy(10),host.ux(48),host.uy(10));
   top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff0b101d,0xff060a12}));
   controlsLayer.addView(top,new FrameLayout.LayoutParams(-1,host.uy(108),Gravity.TOP));
   TextView back=action("◯ BACK",false);
   top.addView(back,new LinearLayout.LayoutParams(host.ux(184),host.uy(70)));
   back.setOnClickListener(v->stopPlayer());
   LinearLayout description=new LinearLayout(host);description.setOrientation(LinearLayout.VERTICAL);
   LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(0,-2,1);
   dp.leftMargin=host.ux(25);top.addView(description,dp);
   TextView heading=label(title,36,true,Color.WHITE);
   heading.setSingleLine(true);heading.setEllipsize(TextUtils.TruncateAt.END);
   description.addView(heading);
   status=label("YOUTUBE · LOADING",19,false,0xff9eb8d3);
   description.addView(status);
   LinearLayout bar=new LinearLayout(host);bar.setOrientation(LinearLayout.VERTICAL);
   bar.setPadding(host.ux(64),host.uy(14),host.ux(64),host.uy(20));
   bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xff080e1c,0xff111a29}));
   controlsLayer.addView(bar,new FrameLayout.LayoutParams(-1,host.uy(178),Gravity.BOTTOM));
   LinearLayout progress=new LinearLayout(host);progress.setGravity(Gravity.CENTER_VERTICAL);
   bar.addView(progress,new LinearLayout.LayoutParams(-1,host.uy(63)));
   timeline=new SeekBar(host);
   timeline.setProgressTintList(ColorStateList.valueOf(0xffb1d6ff));
   timeline.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
   progress.addView(timeline,new LinearLayout.LayoutParams(0,host.uy(58),1));
   clock=label("0:00 / 0:00",22,false,Color.WHITE);
   clock.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
   progress.addView(clock,new LinearLayout.LayoutParams(host.ux(230),host.uy(62)));
   timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onStartTrackingTouch(SeekBar bar){dragging=true;showControls();}
    public void onProgressChanged(SeekBar bar,int value,boolean user){
     if(user)clock.setText(CinemaCatalog.time(value*1000L)+" / "+CinemaCatalog.time(duration));
    }
    public void onStopTrackingTouch(SeekBar bar){dragging=false;seekTo(bar.getProgress());showControls();}
   });
   LinearLayout buttons=new LinearLayout(host);buttons.setGravity(Gravity.CENTER);
   bar.addView(buttons,new LinearLayout.LayoutParams(-1,host.uy(86)));
   add(buttons,"−10s",154,()->seek(-10000));
   playPause=add(buttons,"▶ / Ⅱ",186,this::toggle);
   add(buttons,"+10s",154,()->seek(10000));
   add(buttons,"QUALITY AUTO",215,()->info("YouTube controls available quality; the app cannot force 4K"));
   add(buttons,"CC / AUDIO",212,()->info("Use the YouTube player captions and audio menus"));
   add(buttons,"SPEED",159,this::speed);
   hideControls=()->{if(!dragging&&inPlayer&&controlsLayer!=null){
    showingControls=false;
    controlsLayer.animate().alpha(0f).setDuration(260).withEndAction(()->{
     if(!showingControls&&inPlayer&&controlsLayer!=null){controlsLayer.setVisibility(View.GONE);resizeVideo(false);host.cinemaPlaybackChrome(false);}
    }).start();
   }};
   handler.post(ticker);
   showControls();
   playPause.requestFocus();
  }
  TextView add(LinearLayout row,String text,int width,Runnable run){
   TextView b=action(text,false);
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(host.ux(width),host.uy(66));
   p.rightMargin=host.ux(12);row.addView(b,p);
   b.setOnClickListener(v->{run.run();showControls();});
   return b;
  }
  void updatePosition(double seconds,double total,int state){
   if(closed||!inPlayer||!ready)return;
   position=(long)(Math.max(0,seconds)*1000);
   duration=(long)(Math.max(0,total)*1000);
   playPause.setText(state==1?"Ⅱ PAUSE":"▶ PLAY");
   clock.setText(CinemaCatalog.time(position)+" / "+CinemaCatalog.time(duration));
   if(!dragging){timeline.setMax((int)Math.max(1,Math.min(2147483647L,duration/1000)));timeline.setProgress((int)(position/1000));}
  }
  void showControls(){
   if(closed||!inPlayer||controlsLayer==null)return;
   if(!showingControls)resizeVideo(true);
   showingControls=true;
   controlsLayer.animate().cancel();controlsLayer.setVisibility(View.VISIBLE);controlsLayer.setAlpha(1f);
   host.cinemaPlaybackChrome(true);
   handler.removeCallbacks(hideControls);handler.postDelayed(hideControls,3500);
  }
  void resizeVideo(boolean dock){
   if(web==null||playerLayer==null)return;
   FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)web.getLayoutParams();
   p.topMargin=dock?host.uy(108):0;p.bottomMargin=dock?host.uy(178):0;
   web.setLayoutParams(p);
  }
  void js(String javascript){if(web!=null&&!closed&&inPlayer)web.evaluateJavascript(javascript,null);}
  void toggle(){if(ready)js("if(player){if(player.getPlayerState()==1)player.pauseVideo();else player.playVideo()}");showControls();}
  void seek(long delta){seekTo((int)Math.max(0,Math.min(Integer.MAX_VALUE,(position+delta)/1000)));}
  void seekTo(int seconds){if(ready)js("if(player)player.seekTo("+Math.max(0,seconds)+",true)");showControls();}
  void speed(){if(ready)js("if(player){var r=player.getPlaybackRate();player.setPlaybackRate(r>=2?1:r>=1.5?2:r>=1.25?1.5:1.25)}");info("Playback speed uses YouTube-supported rates");}
  void info(String text){if(status!=null)status.setText(text);showControls();}
  void stopPlayer(){
   if(!inPlayer)return;
   if(playerOnly){
    CinemaYouTube.close(host);
    CinemaWorkspace.resume(host);
    return;
   }
   inPlayer=false;ready=false;
   handler.removeCallbacks(ticker);
   handler.removeCallbacks(hideControls);
   destroy(web);web=null;
   showingControls=false;
   if(playerLayer!=null){page.removeView(playerLayer);playerLayer=null;}
   controlsLayer=null;timeline=null;status=null;playPause=null;clock=null;
   host.cinemaShellContext("YOUTUBE");
   // Keep the previous category, scroll position and native result cards intact.
   if(browseWeb!=null&&browseWeb.getUrl()!=null){
    nativeScroll.setVisibility(View.GONE);browseWeb.setVisibility(View.VISIBLE);
   }else nativeScroll.setVisibility(View.VISIBLE);
  }
 }
}
