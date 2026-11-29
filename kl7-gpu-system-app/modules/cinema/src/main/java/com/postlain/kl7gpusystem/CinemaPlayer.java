package com.postlain.kl7gpusystem;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.app.PictureInPictureParams;
import android.util.Rational;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/** Native Media3 player, independent from the Cinema catalog/browser. */
@androidx.media3.common.util.UnstableApi
final class CinemaPlayer {
 private static final WeakHashMap<ConsoleHost,Session> SESSIONS=new WeakHashMap<>();
 private CinemaPlayer(){}
 static boolean active(ConsoleHost host){return SESSIONS.containsKey(host);}
 static void start(ConsoleHost host,CinemaCatalog.Entry entry,List<CinemaCatalog.Entry> items){
  release(host);
  Session s=new Session(host,entry,items);
  SESSIONS.put(host,s);
  host.postlainPlaybackState(true);
  s.open();
 }
 static void release(ConsoleHost host){
  Session s=SESSIONS.remove(host);
  if(s!=null){s.close();host.postlainPlaybackState(CinemaYouTube.playing(host));}
 }
 static void pause(ConsoleHost host){
  Session s=SESSIONS.get(host);if(s!=null&&!s.pip){s.persist();if(s.vlc!=null)s.vlc.pause();else s.player.pause();}
 }
 static void pipChanged(ConsoleHost host,boolean enabled){
  Session s=SESSIONS.get(host);if(s!=null){s.pip=enabled;if(enabled)s.hideControls();else s.showControls();}
 }
 static void toggle(ConsoleHost host){Session s=SESSIONS.get(host);if(s!=null)s.toggle();}
 static void seek(ConsoleHost host,int delta){Session s=SESSIONS.get(host);if(s!=null)s.seek(delta);}
 static boolean handle(ConsoleHost host,int key){
  Session s=SESSIONS.get(host);return s!=null&&s.key(key);
 }
 private static final class Session {
  final ConsoleHost host;
  final ExoPlayer player;
  final FrameLayout page,osd;
  FrameLayout settingsOverlay,audioOverlay;
  final PlayerView output;
  final ImageView ambient,seekPoster;
  final TextView heading,info,clock,playButton,aspectButton,speedButton,repeatButton,subtitleButton,previewTime;
  final SeekBar timeline;
  final ArrayList<CinemaCatalog.Entry> playlist;
  CinemaCatalog.Entry current;
  CinemaVlcFallback vlc;
  int itemIndex,aspectIndex,speedIndex=2,repeatIndex;
  boolean controls=true,dragging,closed,subtitleEnabled=true,pip;
  final float[] speeds={.5f,1f,1.25f,1.5f,2f};
  int sleepIndex;long sleepAt,lastSavedAt;
  final int[] sleepMinutes={0,15,30,60};
  final Runnable hide=()->hideControls();
  final Runnable refreshAmbient=new Runnable(){public void run(){
   if(closed||!current.vertical())return;
   View surface=output.getVideoSurfaceView();
   if(surface instanceof SurfaceView && ((SurfaceView)surface).getHolder().getSurface().isValid()){
    Bitmap bitmap=Bitmap.createBitmap(270,480,Bitmap.Config.ARGB_8888);
    try{PixelCopy.request((SurfaceView)surface,bitmap,result->{
     if(!closed&&result==PixelCopy.SUCCESS){ambient.setImageBitmap(bitmap);ambient.setVisibility(View.VISIBLE);}
     else bitmap.recycle();
    },host.handler);}catch(Exception ignored){bitmap.recycle();}
   }
   host.handler.postDelayed(this,2400);
  }};
  final Runnable tick=new Runnable(){public void run(){
   if(closed)return;
   long duration=Math.max(0,vlc!=null?vlc.duration():player.getDuration());
   long position=Math.max(0,vlc!=null?vlc.position():player.getCurrentPosition());
   if(!dragging){timeline.setMax((int)Math.min(Integer.MAX_VALUE,duration));timeline.setProgress((int)Math.min(Integer.MAX_VALUE,position));}
   timeline.setSecondaryProgress((int)Math.min(Integer.MAX_VALUE,Math.max(0,vlc!=null?duration:player.getBufferedPosition())));
   clock.setText(CinemaCatalog.time(position)+" / "+CinemaCatalog.time(duration));
   long now=android.os.SystemClock.elapsedRealtime();
   if(position>0&&now-lastSavedAt>=5000){CinemaCatalog.save(host,current.uri,position,duration);lastSavedAt=now;}
   if(sleepAt>0&&android.os.SystemClock.elapsedRealtime()>=sleepAt){
    if(vlc!=null)vlc.pause();else player.pause();sleepAt=0;
    info.setText("Sleep timer paused the movie");showControls();
   }
   host.handler.postDelayed(this,1000);
  }};
  Session(ConsoleHost h,CinemaCatalog.Entry e,List<CinemaCatalog.Entry> list){
   host=h;current=e;playlist=new ArrayList<>(list);
   itemIndex=Math.max(0,playlist.indexOf(e));
   player=new ExoPlayer.Builder(host).build();
    String audioLocale=host.linguaAudioPreference(), subtitleLocale=host.linguaSubtitlePreference();
    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
      .setPreferredAudioLanguage("auto".equals(audioLocale)?null:audioLocale)
      .setPreferredTextLanguage("auto".equals(subtitleLocale)?null:subtitleLocale).build());
   page=new FrameLayout(host);page.setBackgroundColor(Color.BLACK);page.setFocusableInTouchMode(true);
   ambient=new ImageView(host);ambient.setScaleType(ImageView.ScaleType.CENTER_CROP);
   page.addView(ambient,new FrameLayout.LayoutParams(-1,-1));
   if(Build.VERSION.SDK_INT>=31)ambient.setRenderEffect(RenderEffect.createBlurEffect(42f,42f,Shader.TileMode.CLAMP));
   View ambientDim=new View(host);ambientDim.setBackgroundColor(0x69000000);
   page.addView(ambientDim,new FrameLayout.LayoutParams(-1,-1));
   output=new PlayerView(host);output.setUseController(false);
   output.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
   output.setShutterBackgroundColor(Color.TRANSPARENT);
   output.setBackgroundColor(Color.TRANSPARENT);
   output.setPlayer(player);
   page.addView(output,new FrameLayout.LayoutParams(-1,-1));
   osd=new FrameLayout(host);osd.setFocusable(false);
   page.addView(osd,new FrameLayout.LayoutParams(-1,-1));
   LinearLayout top=new LinearLayout(host);top.setGravity(Gravity.CENTER_VERTICAL);
   top.setPadding(host.ux(50),host.uy(10),host.ux(52),host.uy(10));
   top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xc9000717,0x00000717}));
   FrameLayout.LayoutParams topParams=new FrameLayout.LayoutParams(-1,host.uy(133),Gravity.TOP);
   topParams.topMargin=host.uy(105);osd.addView(top,topParams);
   TextView back=button("◯  BACK",false);top.addView(back,new LinearLayout.LayoutParams(host.ux(195),host.uy(74)));
   back.setOnClickListener(v->exit());
   LinearLayout infoCol=new LinearLayout(host);infoCol.setOrientation(LinearLayout.VERTICAL);
   LinearLayout.LayoutParams icp=new LinearLayout.LayoutParams(0,-1,1f);icp.leftMargin=host.ux(28);top.addView(infoCol,icp);
   heading=host.cinematicText(current.displayTitle(),39,true);heading.setSingleLine(true);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
   infoCol.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(65)));
   info=host.cinematicText(current.badge(),23,false);info.setTextColor(0xffb4c8e0);infoCol.addView(info);
   LinearLayout bottom=new LinearLayout(host);bottom.setOrientation(LinearLayout.VERTICAL);
   bottom.setPadding(host.ux(74),host.uy(10),host.ux(74),host.uy(12));
   bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xdd050a17,0x88091528,0x00091528}));
   FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,host.uy(244),Gravity.BOTTOM);
   bp.bottomMargin=host.uy(75);osd.addView(bottom,bp);
   LinearLayout timelineRow=new LinearLayout(host);timelineRow.setGravity(Gravity.CENTER_VERTICAL);
   bottom.addView(timelineRow,new LinearLayout.LayoutParams(-1,host.uy(82)));
   timeline=new SeekBar(host);timeline.setFocusable(true);
   timeline.setProgressTintList(ColorStateList.valueOf(0xff91c8ff));
   timeline.setThumbTintList(ColorStateList.valueOf(0xffe0efff));
   timeline.setProgressBackgroundTintList(ColorStateList.valueOf(0xff52657d));
   LinearLayout.LayoutParams tsp=new LinearLayout.LayoutParams(0,host.uy(64),1f);timelineRow.addView(timeline,tsp);
   clock=host.cinematicText("0:00 / 0:00",25,false);clock.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
   timelineRow.addView(clock,new LinearLayout.LayoutParams(host.ux(238),host.uy(60)));
   previewTime=host.cinematicText("",26,true);previewTime.setGravity(Gravity.RIGHT);
   bottom.addView(previewTime,new LinearLayout.LayoutParams(-1,host.uy(32)));
   LinearLayout dock=new LinearLayout(host);dock.setGravity(Gravity.CENTER_VERTICAL);
   bottom.addView(dock,new LinearLayout.LayoutParams(-1,host.uy(104)));
   LinearLayout controlsRow=dock;controlsRow.setGravity(Gravity.CENTER);
   add(controlsRow,"⏮",115,()->advance(-1));
   add(controlsRow,"−10s",145,()->seek(-10000));
   playButton=add(controlsRow,"Ⅱ  PAUSE",210,this::toggle);
   add(controlsRow,"+10s",145,()->seek(10000));
   add(controlsRow,"⏭",115,()->advance(1));
   TextView options=add(controlsRow,"⚙  OPTIONS",225,this::openSettings);
   options.setContentDescription("Playback settings: picture, audio, subtitles, speed, repeat, sleep, PiP and information");
   aspectButton=button("FIT",false);
   speedButton=button("1.0x",false);
   subtitleButton=button("CC ON",false);
   repeatButton=button("LOOP OFF",false);
   seekPoster=new ImageView(host);seekPoster.setScaleType(ImageView.ScaleType.CENTER_CROP);
   FrameLayout.LayoutParams preview=new FrameLayout.LayoutParams(host.ux(270),host.uy(152),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
   preview.bottomMargin=host.uy(334);page.addView(seekPoster,preview);seekPoster.setVisibility(View.GONE);
   timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onStartTrackingTouch(SeekBar bar){dragging=true;showControls();seekPoster.setImageBitmap(current.thumbnail);seekPoster.setVisibility(current.thumbnail!=null?View.VISIBLE:View.GONE);}
    public void onProgressChanged(SeekBar bar,int value,boolean user){if(user){previewTime.setText("SEEK  "+CinemaCatalog.time(value));showControls();}}
    public void onStopTrackingTouch(SeekBar bar){if(vlc!=null)vlc.seek(bar.getProgress());else player.seekTo(bar.getProgress());dragging=false;seekPoster.setVisibility(View.GONE);previewTime.setText("");showControls();}
   });
   page.setOnClickListener(v->showControls());
  }
  private TextView button(String text,boolean primary){
   TextView t=host.v3Action(text,primary);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(12,host.ux(24)));
   t.setGravity(Gravity.CENTER);t.setFocusable(true);
   return t;
  }
  private TextView add(LinearLayout row,String name,int width,Runnable action){
   TextView t=button(name,false);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(host.ux(width),host.uy(68));
   lp.rightMargin=host.ux(12);row.addView(t,lp);
   t.setOnClickListener(v->{action.run();showControls();});
   return t;
  }
  void open(){
   host.header.animate().cancel();host.homeFooter.animate().cancel();
   host.cinemaShellContext("PLAYBACK");
   host.mainBackground.setVisibility(View.GONE);host.overlayHost.setVisibility(View.GONE);
   // Overlay the player, preserving the entire native Cinema workspace underneath.
   host.stage.animate().cancel();host.stage.setAlpha(1f);
   host.stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
   player.addListener(new Player.Listener(){
    @Override public void onVideoSizeChanged(VideoSize s){ambient.setVisibility(s.height>s.width||aspectIndex==2?View.VISIBLE:View.GONE);}
    @Override public void onPlaybackStateChanged(int state){
     if(state==Player.STATE_READY){androidx.media3.common.Format fmt=player.getVideoFormat();
      info.setText(current.badge()+(fmt==null?"":" · "+fmt.width+"×"+fmt.height));
      host.handler.removeCallbacks(refreshAmbient);
      if(current.vertical())host.handler.postDelayed(refreshAmbient,1100);
      // Some MKVs decode audio but never produce a video track. Recover via LibVLC.
      final Uri source=current.uri;
      if(fmt==null&&current.width>0&&current.height>0)
       host.handler.postDelayed(()->{
        if(!closed&&vlc==null&&current.uri.equals(source)&&player.getVideoFormat()==null)
         activateFallback("VIDEO_TRACK_UNAVAILABLE");
       },2200);
     }else if(state==Player.STATE_ENDED&&repeatIndex!=1){
      if(repeatIndex==2&&itemIndex+1>=playlist.size())itemIndex=-1;
      if(itemIndex+1<playlist.size())advance(1);
     }
    }
    @Override public void onIsPlayingChanged(boolean playing){if(vlc==null)playButton.setText(playing?"Ⅱ PAUSE":"▶ PLAY");}
    @Override public void onPlayerError(PlaybackException error){activateFallback(error.getErrorCodeName());}
   });
   prepare(current);
   host.handler.post(tick);
   showControls();playButton.requestFocus();
  }
  private void prepare(CinemaCatalog.Entry e){
   persist();
   if(vlc!=null){page.removeView(vlc.surface);vlc.close();vlc=null;output.setVisibility(View.VISIBLE);}
   current=e;
   heading.setText(e.displayTitle());info.setText(e.badge());
   ambient.setImageBitmap(e.thumbnail);
   ambient.setVisibility(e.vertical()&&e.thumbnail!=null?View.VISIBLE:View.GONE);
   host.handler.removeCallbacks(refreshAmbient);
   player.setMediaItem(MediaItem.fromUri(e.uri));
   player.prepare();
   long resume=CinemaCatalog.resume(host,e.uri);
   if(resume>10000&&(e.duration<=0||resume<e.duration-10000))player.seekTo(resume);
   player.play();
  }
  void persist(){
   if(current==null)return;
   if(vlc!=null)CinemaCatalog.save(host,current.uri,vlc.position(),vlc.duration());
   else if(player.getPlaybackState()!=Player.STATE_IDLE)
    CinemaCatalog.save(host,current.uri,player.getCurrentPosition(),player.getDuration());
  }
  void activateFallback(String error){
   if(vlc!=null||closed)return;
   host.handler.removeCallbacks(refreshAmbient);
   player.stop();
   try{
    vlc=new CinemaVlcFallback(host,current.uri,()->{
     info.setText("Media3 and LibVLC could not decode: "+current.format);
     playButton.setText("⚠ UNSUPPORTED");showControls();
    });
    page.addView(vlc.surface,page.indexOfChild(output)+1,new FrameLayout.LayoutParams(-1,-1));
    output.setVisibility(View.INVISIBLE);
    long resume=CinemaCatalog.resume(host,current.uri);
    vlc.play();if(resume>10000)vlc.seek(resume);
    info.setText("LIBVLC FALLBACK · "+current.badge());
    playButton.setText("Ⅱ PAUSE");showControls();
   }catch(Throwable failure){
    if(vlc!=null){vlc.close();vlc=null;}
    info.setText("No compatible decoder for "+current.format+" ("+error+")");
    playButton.setText("⚠ UNSUPPORTED");showControls();
   }
  }
  void close(){
   if(closed)return;closed=true;
   persist();host.handler.removeCallbacks(hide);host.handler.removeCallbacks(tick);
   host.handler.removeCallbacks(refreshAmbient);
   if(vlc!=null){page.removeView(vlc.surface);vlc.close();vlc=null;}
   if(settingsOverlay!=null){page.removeView(settingsOverlay);settingsOverlay=null;}
   if(audioOverlay!=null){page.removeView(audioOverlay);audioOverlay=null;}
   output.setPlayer(null);player.release();
   if(page.getParent() instanceof ViewGroup)((ViewGroup)page.getParent()).removeView(page);
   host.mainBackground.setVisibility(View.VISIBLE);
   host.cinemaShellContext("CINEMA".equals(host.tab)?"CINEMA":"DEFAULT");
  }
  void exit(){CinemaPlayer.release(host);CinemaWorkspace.resume(host);}
  void toggle(){
   if(vlc!=null){vlc.toggle();playButton.setText(vlc.isPlaying()?"Ⅱ PAUSE":"▶ PLAY");}
   else{if(player.isPlaying())player.pause();else player.play();}
   showControls();
  }
  void seek(long diff){
   long duration=vlc!=null?vlc.duration():player.getDuration();
   long target=Math.max(0,(vlc!=null?vlc.position():player.getCurrentPosition())+diff);
   if(duration>0)target=Math.min(duration,target);
   if(vlc!=null)vlc.seek(target);else player.seekTo(target);
   showControls();
  }
  void advance(int dir){
   int idx=itemIndex+dir;if(idx<0||idx>=playlist.size())return;
   itemIndex=idx;prepare(playlist.get(itemIndex));showControls();
  }
  void cycleAspect(){
   aspectIndex=(aspectIndex+1)%4;
   // Ambient retains the centered FIT video and blurs the actual playback behind it.
   int[] modes={AspectRatioFrameLayout.RESIZE_MODE_FIT,AspectRatioFrameLayout.RESIZE_MODE_ZOOM,AspectRatioFrameLayout.RESIZE_MODE_FIT,AspectRatioFrameLayout.RESIZE_MODE_FILL};
   String[] names={"FIT","ZOOM","AMBIENT","FILL"};
   output.setResizeMode(modes[aspectIndex]);aspectButton.setText(names[aspectIndex]);
   ambient.setVisibility(aspectIndex==2||current.vertical()?View.VISIBLE:View.GONE);
  }
  void cycleSpeed(){speedIndex=(speedIndex+1)%speeds.length;
   if(vlc!=null)vlc.rate(speeds[speedIndex]);else player.setPlaybackSpeed(speeds[speedIndex]);
   speedButton.setText(String.format(Locale.ROOT,"%.2fx",speeds[speedIndex]));}
  void toggleCaptions(){
   if(vlc!=null){info.setText("LibVLC fallback: embedded subtitles follow source defaults");return;}
   subtitleEnabled=!subtitleEnabled;
   player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT,!subtitleEnabled).build());
   subtitleButton.setText(subtitleEnabled?"CC ON":"CC OFF");
  }
  void cycleRepeat(){
   repeatIndex=(repeatIndex+1)%3;
   player.setRepeatMode(repeatIndex==1?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);
   repeatButton.setText(repeatIndex==1?"LOOP 1":repeatIndex==2?"LOOP ALL":"LOOP OFF");
  }
  void openSettings(){
   if(settingsOverlay!=null){page.removeView(settingsOverlay);settingsOverlay=null;showControls();return;}
   FrameLayout veil=new FrameLayout(host);veil.setBackgroundColor(0xc909101b);
   page.addView(veil,new FrameLayout.LayoutParams(-1,-1));settingsOverlay=veil;
   LinearLayout sheet=new LinearLayout(host);sheet.setOrientation(LinearLayout.VERTICAL);
   sheet.setPadding(host.ux(36),host.uy(28),host.ux(36),host.uy(30));
   sheet.setBackground(host.v3Glass(0xff1a2a3e,0xff0b1524,0xff63788f,16));
   FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(host.ux(650),-2,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
   params.rightMargin=host.ux(80);veil.addView(sheet,params);
   TextView title=host.cinematicText("PLAYBACK SETTINGS",32,true);
   sheet.addView(title,new LinearLayout.LayoutParams(-1,host.uy(65)));
   setting(sheet,"PICTURE",aspectButton.getText().toString(),this::cycleAspect);
   setting(sheet,"SPEED",speedButton.getText().toString(),this::cycleSpeed);
   setting(sheet,"SUBTITLES",subtitleButton.getText().toString(),this::toggleCaptions);
   setting(sheet,"REPEAT",repeatButton.getText().toString(),this::cycleRepeat);
   setting(sheet,"AUDIO TRACK", "SELECT",()->{dismissSettings();chooseAudioTrack();});
   setting(sheet,"SLEEP TIMER","SET",this::cycleSleep);
   setting(sheet,"PICTURE IN PICTURE","OPEN",this::enterPip);
   setting(sheet,"MEDIA INFORMATION","DETAILS",this::showStats);
   TextView dismiss=button("◯  CLOSE",false);
   LinearLayout.LayoutParams closeParams=new LinearLayout.LayoutParams(-1,host.uy(65));
   closeParams.topMargin=host.uy(14);sheet.addView(dismiss,closeParams);
   dismiss.setOnClickListener(v->dismissSettings());
   veil.setOnClickListener(v->dismissSettings());
   dismiss.requestFocus();
   host.handler.removeCallbacks(hide);
  }
  void setting(LinearLayout sheet,String label,String value,Runnable action){
   TextView item=button(label+"      "+value,false);
   item.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
   item.setPadding(host.ux(22),0,host.ux(14),0);
   item.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,host.ux(24));
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.uy(66));
   lp.bottomMargin=host.uy(5);sheet.addView(item,lp);
   item.setOnClickListener(v->{action.run();if(settingsOverlay!=null)item.setText(label+"      "+settingValue(label));});
  }
  String settingValue(String label){
   if(label.equals("PICTURE"))return aspectButton.getText().toString();
   if(label.equals("SPEED"))return speedButton.getText().toString();
   if(label.equals("SUBTITLES"))return subtitleButton.getText().toString();
   if(label.equals("REPEAT"))return repeatButton.getText().toString();
   if(label.equals("SLEEP TIMER"))return sleepAt==0?"OFF":sleepMinutes[sleepIndex]+" MIN";
   return "SELECT";
  }
  void dismissSettings(){
   if(settingsOverlay!=null){page.removeView(settingsOverlay);settingsOverlay=null;}
   showControls();
  }
  void chooseAudioTrack(){
   if(vlc!=null){info.setText("Audio track selection is unavailable in fallback mode");return;}
   androidx.media3.common.Tracks tracks=player.getCurrentTracks();
   ArrayList<androidx.media3.common.TrackSelectionOverride> available=new ArrayList<>();
   ArrayList<String> names=new ArrayList<>();
   ArrayList<Boolean> selectedFlags=new ArrayList<>();
   for(androidx.media3.common.Tracks.Group group:tracks.getGroups()){
    if(group.getType()!=androidx.media3.common.C.TRACK_TYPE_AUDIO)continue;
    for(int i=0;i<group.length;i++){
     if(!group.isTrackSupported(i))continue;
     androidx.media3.common.Format format=group.getTrackFormat(i);
     String language=(format.language==null||format.language.isEmpty()||format.language.equals("und"))?
      "Original audio":new Locale(format.language).getDisplayLanguage(Locale.ENGLISH);
     String codec=format.sampleMimeType==null?"Audio":format.sampleMimeType.replace("audio/","").toUpperCase(Locale.ROOT);
     String channels=format.channelCount==2?"Stereo":format.channelCount==1?"Mono":
      format.channelCount>2?format.channelCount+" channels":"";
     names.add(language+"  ·  "+codec+(channels.isEmpty()?"":"  ·  "+channels));
     available.add(new androidx.media3.common.TrackSelectionOverride(group.getMediaTrackGroup(),i));
     selectedFlags.add(group.isTrackSelected(i));
    }
   }
   if(available.isEmpty()){info.setText("No selectable audio tracks");return;}
   FrameLayout veil=new FrameLayout(host);veil.setBackgroundColor(0xc509101a);
   page.addView(veil,new FrameLayout.LayoutParams(-1,-1));audioOverlay=veil;
   LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);
   panel.setPadding(host.ux(32),host.uy(24),host.ux(32),host.uy(28));
   panel.setBackground(host.v3Glass(0xff192a3f,0xff0c1727,0xff687e95,18));
   FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(host.ux(720),-2,Gravity.CENTER);
   veil.addView(panel,pp);
   TextView title=host.cinematicText("AUDIO LANGUAGE & TRACK",33,true);
   panel.addView(title,new LinearLayout.LayoutParams(-1,host.uy(65)));
   for(int i=0;i<available.size();i++){
    final androidx.media3.common.TrackSelectionOverride selection=available.get(i);
    TextView item=button((selectedFlags.get(i)?"✓   ":"     ")+names.get(i),selectedFlags.get(i));
    item.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,host.ux(23));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.uy(70));
    lp.bottomMargin=host.uy(7);panel.addView(item,lp);
    item.setOnClickListener(v->{
     player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().addOverride(selection).build());
     page.removeView(veil);audioOverlay=null;showControls();
    });
   }
   TextView cancel=button("◯  CLOSE",false);
   LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,host.uy(65));
   cp.topMargin=host.uy(8);panel.addView(cancel,cp);
   cancel.setOnClickListener(v->{page.removeView(veil);showControls();});
   veil.setOnClickListener(v->{page.removeView(veil);showControls();});
   cancel.requestFocus();host.handler.removeCallbacks(hide);
  }
  void enterPip(){
   if(Build.VERSION.SDK_INT<26){info.setText("Picture-in-Picture unavailable");return;}
   // The settings sheet is above the video and must never be captured in PiP.
   if(settingsOverlay!=null){page.removeView(settingsOverlay);settingsOverlay=null;}
   if(audioOverlay!=null){page.removeView(audioOverlay);audioOverlay=null;}
   try{
    pip=true;hideControls();
    boolean entered=host.enterPictureInPictureMode(new PictureInPictureParams.Builder()
     .setAspectRatio(new Rational(current.width>0?current.width:16,current.height>0?current.height:9)).build());
    if(!entered){pip=false;info.setText("PiP declined by Android");showControls();}
   }catch(Exception failure){pip=false;info.setText("PiP unavailable on this device");showControls();}
  }
  void cycleSleep(){
   sleepIndex=(sleepIndex+1)%sleepMinutes.length;
   sleepAt=sleepMinutes[sleepIndex]==0?0:android.os.SystemClock.elapsedRealtime()+sleepMinutes[sleepIndex]*60000L;
   info.setText(sleepAt==0?"Sleep timer off":"Sleep timer: "+sleepMinutes[sleepIndex]+" minutes");
  }
  void showStats(){
   if(vlc!=null){info.setText("LIBVLC SOFTWARE-CODEC FALLBACK · "+current.badge());return;}
   androidx.media3.common.Format f=player.getVideoFormat();
   info.setText(f==null?"Waiting for decoder":String.format(Locale.ROOT,"%s · %d×%d · %.1f fps · %d kbps",
    f.sampleMimeType,f.width,f.height,f.frameRate,Math.max(0,f.bitrate)/1000));
  }
  void showControls(){
   if(closed)return;controls=true;osd.animate().cancel();
   osd.setVisibility(View.VISIBLE);osd.animate().alpha(1f).setDuration(180).start();
   host.cinemaPlaybackChrome(true);
   host.handler.removeCallbacks(hide);if(settingsOverlay==null&&audioOverlay==null)host.handler.postDelayed(hide,3500);
  }
  void hideControls(){
   if(closed||dragging||settingsOverlay!=null||audioOverlay!=null)return;
   controls=false;
   osd.animate().alpha(0f).setDuration(240).withEndAction(()->{
    if(!controls&&!closed){osd.setVisibility(View.GONE);host.cinemaPlaybackChrome(false);}
   }).start();
  }
  boolean key(int key){
   if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||key==KeyEvent.KEYCODE_BUTTON_B||key==KeyEvent.KEYCODE_DEL){
    if(settingsOverlay!=null){dismissSettings();return true;}if(audioOverlay!=null){page.removeView(audioOverlay);audioOverlay=null;showControls();return true;}exit();return true;
   }
   if(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1)return true;
   if(key==KeyEvent.KEYCODE_BUTTON_L2){seek(-30000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_R2){seek(30000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_X){cycleAspect();showControls();return true;}
   if(!controls&&(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)){
    showControls();return true;
   }
   if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){toggle();return true;}
   if(key==KeyEvent.KEYCODE_DPAD_LEFT&&timeline.hasFocus()){seek(-10000);return true;}
   if(key==KeyEvent.KEYCODE_DPAD_RIGHT&&timeline.hasFocus()){seek(10000);return true;}
   if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_SPACE||key==KeyEvent.KEYCODE_DPAD_CENTER){
    View f=host.getCurrentFocus();
    if(f!=null&&f!=page&&f.isClickable()){f.performClick();return true;}
    toggle();return true;
   }
   if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
    showControls();return false;
   }
   return false;
  }
 }
}
