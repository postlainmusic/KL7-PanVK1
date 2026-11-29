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
  if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||key==KeyEvent.KEYCODE_BUTTON_B||key==KeyEvent.KEYCODE_DEL){
   close(host);host.showTab("CINEMA");return true;
  }
  return key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1;
 }
 static void close(ConsoleHost host){
  Session s=sessions.remove(host);if(s==null)return;
  if(s.web!=null){s.web.stopLoading();s.web.loadUrl("about:blank");s.web.destroy();}
  if(s.page.getParent() instanceof ViewGroup)((ViewGroup)s.page.getParent()).removeView(s.page);
  host.header.setVisibility(View.VISIBLE);host.homeFooter.setVisibility(View.VISIBLE);
  host.mainBackground.setVisibility(View.VISIBLE);
 }
 static void open(ConsoleHost h){
  close(h);Session s=new Session(h);sessions.put(h,s);s.open();
 }
 private static final class Session {
  final ConsoleHost host;final FrameLayout page;final LinearLayout results;
  final EditText search,keyField;
  final TextView message;
  WebView web;
  Session(ConsoleHost h){
   host=h;
   page=new FrameLayout(h);page.setBackgroundColor(0xff080d17);
   LinearLayout layout=new LinearLayout(h);
   layout.setPadding(h.ux(96),h.uy(88),h.ux(96),h.uy(54));
   layout.setOrientation(LinearLayout.VERTICAL);
   page.addView(layout,new FrameLayout.LayoutParams(-1,-1));
   TextView heading=h.cinematicText("YOUTUBE",57,true);
   layout.addView(heading,new LinearLayout.LayoutParams(-1,h.uy(75)));
   message=h.cinematicText("Find videos and channels",25,false);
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
   page.removeAllViews();
   web=new WebView(host);
   web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
   web.getSettings().setMediaPlaybackRequiresUserGesture(false);
   web.setWebChromeClient(new WebChromeClient());web.setWebViewClient(new WebViewClient());
   page.addView(web,new FrameLayout.LayoutParams(-1,-1));
   web.loadUrl("https://www.youtube-nocookie.com/embed/"+id+"?autoplay=1&playsinline=1&rel=0");
   TextView back=host.v3Action("◯  BACK",false);
   FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(host.ux(190),host.uy(70),Gravity.TOP|Gravity.LEFT);
   p.leftMargin=host.ux(35);p.topMargin=host.uy(30);page.addView(back,p);
   back.setOnClickListener(v->{CinemaYouTube.close(host);host.showTab("CINEMA");});
  }
 }
}
