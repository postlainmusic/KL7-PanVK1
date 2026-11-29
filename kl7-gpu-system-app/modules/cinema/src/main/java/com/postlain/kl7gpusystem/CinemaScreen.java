package com.postlain.kl7gpusystem;

import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.graphics.drawable.Drawable;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.content.pm.ResolveInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/** POSTLAIN Cinema library: hero, native controller focus, three visual swimlanes. */
final class CinemaScreen {
 private CinemaScreen(){}
 private static final WeakHashMap<ConsoleHost,List<CinemaCatalog.Entry>> CATALOG=new WeakHashMap<>();

 static void render(ConsoleHost host){
  FrameLayout scene=new FrameLayout(host);
  scene.setClipChildren(false);scene.setClipToPadding(false);
  host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));

  // Apps are the first-class Cinema destinations. No local-only filters
  // remain in the shared top-level navigation.
  HorizontalScrollView appViewport=new HorizontalScrollView(host);
  appViewport.setHorizontalScrollBarEnabled(false);
  appViewport.setClipToPadding(false);
  appViewport.setClipChildren(true);
  FrameLayout.LayoutParams appPos=new FrameLayout.LayoutParams(-1,host.uy(265),Gravity.TOP);
  appPos.topMargin=host.uy(112);scene.addView(appViewport,appPos);
  LinearLayout appRail=new LinearLayout(host);
  appRail.setOrientation(LinearLayout.HORIZONTAL);
  appRail.setGravity(Gravity.CENTER_VERTICAL);
  appRail.setClipChildren(false);appRail.setClipToPadding(false);
  appRail.setPadding(host.ux(90),host.uy(19),host.ux(90),host.uy(18));
  appViewport.addView(appRail,new HorizontalScrollView.LayoutParams(-2,-1));

  FrameLayout detail=new FrameLayout(host);
  FrameLayout.LayoutParams detailPos=new FrameLayout.LayoutParams(-1,-1);
  detailPos.topMargin=host.uy(390);detailPos.bottomMargin=host.uy(77);
  scene.addView(detail,detailPos);

  FrameLayout appHero=new FrameLayout(host);
  detail.addView(appHero,new FrameLayout.LayoutParams(-1,-1));
  TextView appBadge=text(host,"",23,false,0xffb7a5d9);
  appBadge.setLetterSpacing(.17f);
  place(appHero,appBadge,host.ux(103),host.uy(45),host.ux(1120),host.uy(45));
  TextView appTitle=text(host,"YOUTUBE",76,true,0xfff7f5ff);
  appTitle.setSingleLine(true);
  place(appHero,appTitle,host.ux(102),host.uy(101),host.ux(1460),host.uy(112));
  TextView appDescription=text(host,"",29,false,0xffbac4dc);
  place(appHero,appDescription,host.ux(105),host.uy(217),host.ux(1500),host.uy(56));
  TextView appAction=host.v3Action("OPEN",true);
  place(appHero,appAction,host.ux(103),host.uy(303),host.ux(270),host.uy(82));

  ScrollView localView=new ScrollView(host);
  localView.setFillViewport(false);
  localView.setVerticalScrollBarEnabled(false);
  localView.setVisibility(View.GONE);
  detail.addView(localView,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout localContent=new LinearLayout(host);
  localContent.setOrientation(LinearLayout.VERTICAL);
  localContent.setPadding(host.ux(92),0,host.ux(92),host.uy(70));
  localView.addView(localContent,new ScrollView.LayoutParams(-1,-2));

  FrameLayout localHero=new FrameLayout(host);
  localContent.addView(localHero,new LinearLayout.LayoutParams(-1,host.uy(311)));
  ImageView backdrop=new ImageView(host);
  backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);backdrop.setAlpha(0f);
  localHero.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
  View vignette=new View(host);
  vignette.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
      new int[]{0xf2070d20,0xc90b1427,0x420b1427,0x000b1427}));
  localHero.addView(vignette,new FrameLayout.LayoutParams(-1,-1));
  TextView badge=text(host,"LOCAL CINEMA · YOUR MEDIA",21,false,0xffb6a3df);
  badge.setLetterSpacing(.15f);
  place(localHero,badge,host.ux(10),host.uy(24),host.ux(1160),host.uy(41));
  TextView title=text(host,"YOUR CINEMA",67,true,0xfff5f9ff);
  title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
  place(localHero,title,host.ux(8),host.uy(72),host.ux(1560),host.uy(94));
  TextView details=text(host,"Your saved movies and videos",25,false,0xffcbd0e4);
  place(localHero,details,host.ux(10),host.uy(171),host.ux(1260),host.uy(48));
  TextView play=host.v3Action("▶  PLAY",true);
  place(localHero,play,host.ux(9),host.uy(235),host.ux(241),host.uy(68));
  play.setEnabled(false);play.setAlpha(.53f);
  TextView pin=host.v3Action("+ WATCHLIST",false);
  place(localHero,pin,host.ux(268),host.uy(235),host.ux(267),host.uy(68));
  pin.setEnabled(false);pin.setAlpha(.53f);
  TextView folders=host.v3Action("FOLDERS",false);
  place(localHero,folders,host.ux(555),host.uy(235),host.ux(220),host.uy(68));
  folders.setOnClickListener(v->host.showMediaSources());

  HorizontalScrollView filterViewport=new HorizontalScrollView(host);
  filterViewport.setHorizontalScrollBarEnabled(false);
  LinearLayout.LayoutParams fvp=new LinearLayout.LayoutParams(-1,host.uy(80));
  fvp.topMargin=host.uy(10);localContent.addView(filterViewport,fvp);
  LinearLayout filters=new LinearLayout(host);filters.setGravity(Gravity.CENTER_VERTICAL);
  filterViewport.addView(filters,new HorizontalScrollView.LayoutParams(-2,-1));
  String[] labels={"ALL","CONTINUE","LOCAL","WATCHLIST","SEARCH","FOLDERS"};

  LinearLayout lanes=new LinearLayout(host);lanes.setOrientation(LinearLayout.VERTICAL);
  localContent.addView(lanes,new LinearLayout.LayoutParams(-1,-2));
  TextView loading=text(host,"Scanning media folders and generating thumbnails…",28,false,0xffcad9ed);
  lanes.addView(loading,new LinearLayout.LayoutParams(-1,host.uy(110)));

  final CinemaCatalog.Entry[] selected={null};
  final List<CinemaCatalog.Entry>[] entries=new List[]{Collections.emptyList()};
  final Runnable[] renderRows={null};
  final String[] mode={"ALL"},query={""};

  java.util.function.Consumer<CinemaCatalog.Entry> select=e->{
   selected[0]=e;
   title.setText(e.displayTitle());
   badge.setText(e.badge());
   long position=CinemaCatalog.resume(host,e.uri);
   details.setText(e.length()+(position>10000?" · Resume from "+CinemaCatalog.time(position):" · Ready to play"));
   backdrop.animate().cancel();backdrop.setImageBitmap(e.thumbnail);
   backdrop.setAlpha(e.thumbnail!=null?.22f:0f);
   play.setEnabled(true);play.setAlpha(1f);
   play.setText(position>10000?"▶  RESUME":"▶  PLAY");
   play.setOnClickListener(v->CinemaPlayer.start(host,e,entries[0]));
   pin.setEnabled(true);pin.setAlpha(1f);
   pin.setText(CinemaCatalog.pinned(host,e.uri)?"✓ WATCHLIST":"+ WATCHLIST");
   pin.setOnClickListener(v->{
    boolean next=!CinemaCatalog.pinned(host,e.uri);
    CinemaCatalog.pin(host,e.uri,next);
    pin.setText(next?"✓ WATCHLIST":"+ WATCHLIST");
    if(renderRows[0]!=null&&"WATCHLIST".equals(mode[0]))renderRows[0].run();
   });
  };

  renderRows[0]=()->{
   lanes.removeAllViews();
   List<CinemaCatalog.Entry> all=entries[0];
   List<CinemaCatalog.Entry> filtered=new ArrayList<>();
   for(CinemaCatalog.Entry e:all){
    long progress=CinemaCatalog.resume(host,e.uri);
    if("CONTINUE".equals(mode[0])&&progress<10000)continue;
    if("WATCHLIST".equals(mode[0])&&!CinemaCatalog.pinned(host,e.uri))continue;
    if(!query[0].isEmpty()&&!e.displayTitle().toLowerCase(Locale.ROOT).contains(query[0].toLowerCase(Locale.ROOT)))continue;
    filtered.add(e);
   }
   if(filtered.isEmpty()){
    TextView empty=text(host,all.isEmpty()?"No videos yet. Add a folder to start your Cinema library.":"No videos in this category.",28,false,0xffc1d2e9);
    lanes.addView(empty,new LinearLayout.LayoutParams(-1,host.uy(96)));
    TextView add=host.v3Action("+ ADD MEDIA FOLDER",true);
    lanes.addView(add,new LinearLayout.LayoutParams(host.ux(315),host.uy(66)));
    add.setOnClickListener(v->host.openMediaFolderPicker());
    return;
   }
   if("ALL".equals(mode[0])){
    List<CinemaCatalog.Entry> watching=new ArrayList<>();
    List<CinemaCatalog.Entry> pinned=new ArrayList<>();
    for(CinemaCatalog.Entry e:filtered){
     if(CinemaCatalog.resume(host,e.uri)>10000)watching.add(e);
     if(CinemaCatalog.pinned(host,e.uri))pinned.add(e);
    }
    if(!watching.isEmpty())lane(host,lanes,"CONTINUE WATCHING",watching,select,entries[0]);
    if(!pinned.isEmpty())lane(host,lanes,"YOUR WATCHLIST",pinned,select,entries[0]);
    lane(host,lanes,"LOCAL MEDIA LIBRARY",filtered,select,entries[0]);
   }else lane(host,lanes,query[0].isEmpty()?mode[0]+" VIDEOS":"RESULTS · "+filtered.size(),filtered,select,entries[0]);
  };

  final TextView[] tabViews=new TextView[labels.length];
  final Runnable[] refreshTabs={null};
  refreshTabs[0]=()->{
   for(int i=0;i<tabViews.length;i++){
    boolean active=labels[i].equals(mode[0]);
    TextView view=tabViews[i];
    view.setTextColor(active?Color.WHITE:0xff9fb3c9);
    View line=(View)view.getTag();
    if(line!=null)line.setBackgroundColor(active?0xffc8b5ff:Color.TRANSPARENT);
   }
  };
  for(int i=0;i<labels.length;i++){
   final String name=labels[i];
   LinearLayout tabShell=new LinearLayout(host);
   tabShell.setOrientation(LinearLayout.VERTICAL);tabShell.setGravity(Gravity.CENTER);
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(host.ux(name.equals("CONTINUE")?215:name.equals("WATCHLIST")?224:166),host.uy(65));
   p.rightMargin=host.ux(14);filters.addView(tabShell,p);
   TextView control=host.consoleTab(name,i==0);tabViews[i]=control;
   tabShell.addView(control,new LinearLayout.LayoutParams(-1,0,1f));
   View underline=new View(host);control.setTag(underline);
   underline.setBackgroundColor(i==0?0xffc8b5ff:Color.TRANSPARENT);
   LinearLayout.LayoutParams up=new LinearLayout.LayoutParams(host.ux(55),host.uy(3));
   up.bottomMargin=host.uy(4);tabShell.addView(underline,up);
   control.setOnClickListener(v->{
    if(name.equals("FOLDERS")){host.showMediaSources();return;}
    if(name.equals("SEARCH")){
     openSearch(host,scene,q->{query[0]=q;mode[0]="LOCAL";refreshTabs[0].run();renderRows[0].run();});
     return;
    }
    mode[0]=name;query[0]="";
    refreshTabs[0].run();renderRows[0].run();
   });
  }

  // Focus changes the real content panel; activation still launches/installs apps.
  mediaApps(host,appRail,appViewport,appHero,appBadge,appTitle,appDescription,
      appAction,localView,play,lanes);

  List<Uri> found=new ArrayList<>();
  Set<String> sources=host.getMediaSources();
  host.cinemaWorker.execute(()->{
   for(String folder:sources){
    try{host.collectVideos(Uri.parse(folder),found,0);}catch(Exception ignored){}
   }
   List<CinemaCatalog.Entry> list=CinemaCatalog.read(host,found);
   host.runOnUiThread(()->{
    if(host.isDestroyed()||host.isFinishing()||!scene.isAttachedToWindow())return;
    CATALOG.put(host,list);entries[0]=list;renderRows[0].run();
    if(!list.isEmpty())select.accept(list.get(0));
   });
  });
 }

 private static final String[][] MEDIA_APPS={
  {"YouTube","com.google.android.youtube","youtube","youtube.com","0xffc7192c","Official YouTube app"},
  {"Netflix","com.netflix.mediaclient","netflix","netflix.com","0xff18191e","Watch films and series on Netflix"},
  {"Prime Video","com.amazon.avod.thirdpartyclient","primevideo","primevideo.com","0xff0a4475","Movies, originals and live entertainment"},
  {"Disney+","com.disney.disneyplus","disney","disneyplus.com","0xff14254b","Discover Disney+ movies and series"},
  {"FPT Play","com.fplay.activity","fptplay","fptplay.vn","0xff8a2635","Vietnamese television and entertainment"},
  {"VieON","vieon.phim.tv","vieon","vieon.vn","0xff12525c","Vietnamese shows, films and live TV"},
  {"Local Cinema","","local","postlain.com","0xff283a57","Your personal movies, videos and folders"}
 };
 private static final WeakHashMap<ConsoleHost,Runnable> APP_REFRESH=new WeakHashMap<>();
 private static final WeakHashMap<ConsoleHost,java.util.Map<String,View>> APP_FOCUS=new WeakHashMap<>();
 static void focusPackage(ConsoleHost host,String pkg){
  if(pkg==null||pkg.isEmpty()||host.stage==null||!"CINEMA".equals(host.tab))return;
  java.util.Map<String,View> targets=APP_FOCUS.get(host);
  View tile=targets==null?null:targets.get(pkg);
  if(tile!=null&&tile.isAttachedToWindow())tile.requestFocus();
 }
 static void refreshAppStates(ConsoleHost host){
  Runnable refresh=APP_REFRESH.get(host);
  if(refresh!=null)refresh.run();
 }
 private static String[] variants(String pkg){
  if("com.fplay.activity".equals(pkg))return new String[]{pkg,"net.fptplay.ottbox"};
  if("vieon.phim.tv".equals(pkg))return new String[]{pkg,"com.vieon.tv"};
  return new String[]{pkg};
 }
 private static Intent launchIntent(ConsoleHost h,String pkg){
  if(pkg.isEmpty())return null;
  for(String candidate:variants(pkg)){
   Intent launch=h.getPackageManager().getLaunchIntentForPackage(candidate);
   if(launch!=null)return launch;
   for(ResolveInfo app:h.apps){
    if(app.activityInfo!=null&&candidate.equals(app.activityInfo.packageName)){
     Intent i=new Intent(Intent.ACTION_MAIN);
     i.addCategory(Intent.CATEGORY_LAUNCHER);
     i.setClassName(app.activityInfo.packageName,app.activityInfo.name);
     return i;
    }
   }
  }
  return null;
 }
 private static boolean installed(ConsoleHost h,String pkg){
  return pkg.isEmpty()||launchIntent(h,pkg)!=null;
 }
 private static void action(ConsoleHost h,String name,String pkg){
  if(pkg.isEmpty())return;
  Intent launch=launchIntent(h,pkg);
  if(launch!=null){
   try{launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);h.startActivity(launch);}
   catch(Exception ex){h.showInfo("CANNOT OPEN "+name,"This app cannot be opened on your device.");}
  }else{
   // The Android / Play installer owns the download. Launcher tracks the package
   // and returns focus to this tile on completion or cancellation.
   h.startStoreInstall(pkg);
  }
 }
 private static android.graphics.drawable.Drawable appIcon(ConsoleHost h,String pkg){
  for(String candidate:variants(pkg)){
   try{return h.getPackageManager().getApplicationIcon(candidate);}catch(Exception ignored){}
  }
  return null;
 }
 private static void loadBrandLogo(ConsoleHost h,ImageView view,String brand,String domain,String pkg){
  Drawable installedIcon=appIcon(h,pkg);
  if(installedIcon!=null){view.setImageDrawable(installedIcon);return;}
  String resource="cinema_logo_"+brand;
  int res=h.getResources().getIdentifier(resource,"drawable",h.getPackageName());
  if(res!=0){view.setImageResource(res);return;}
  // Never replace a missing brand with a fake letter logo. Load its real site
  // icon from a bounded network request; retain the neutral media glyph offline.
  view.setImageResource(android.R.drawable.ic_media_play);
  String url="https://www.google.com/s2/favicons?domain="+domain+"&sz=128";
  new Thread(()->{
   HttpURLConnection connection=null;
   try{
    connection=(HttpURLConnection)new URL(url).openConnection();
    connection.setConnectTimeout(3500);connection.setReadTimeout(4000);
    if(connection.getResponseCode()!=200)return;
    Bitmap art;
    try(InputStream in=connection.getInputStream()){art=BitmapFactory.decodeStream(in);}
    if(art==null)return;
    h.runOnUiThread(()->{
     if(view.isAttachedToWindow())view.setImageBitmap(art);
     else art.recycle();
    });
   }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
  },"POSTLAIN-Cinema-Brand").start();
 }
 private static void mediaApps(ConsoleHost h,LinearLayout rail,HorizontalScrollView viewport,
    FrameLayout external,TextView eyebrow,TextView title,TextView description,TextView primary,
    ScrollView local,TextView localPlay,LinearLayout lanes){
  final List<TextView> states=new ArrayList<>();
  final List<String> packages=new ArrayList<>();
  final List<ImageView> icons=new ArrayList<>();
  final java.util.Map<String,View> focusTargets=new java.util.LinkedHashMap<>();
  APP_FOCUS.put(h,focusTargets);
  final String[] chosen={"YouTube"};
  final Runnable[] selectedAction={null};
  final Runnable[] refresh={null};
  refresh[0]=()->{
   for(int i=0;i<states.size();i++){
    String pkg=packages.get(i);
    states.get(i).setText(pkg.isEmpty()?"LOCAL":installed(h,pkg)?"OPEN":"INSTALL");
    if(!pkg.isEmpty()){
     Drawable updated=appIcon(h,pkg);
     if(updated!=null)icons.get(i).setImageDrawable(updated);
    }
   }
   if(!"Local Cinema".equals(chosen[0])){
    for(String[] app:MEDIA_APPS)if(app[0].equals(chosen[0])){
     primary.setText(installed(h,app[1])?"▶  OPEN":"↓  INSTALL");
    }
   }
  };
  APP_REFRESH.put(h,refresh[0]);
  // Recheck installed app states when returning from Play, without rebuilding
  // the Cinema tab or polling in the background. Unregister on detach.
  final android.view.ViewTreeObserver.OnWindowFocusChangeListener windowListener=
      hasFocus->{if(hasFocus&&rail.isAttachedToWindow())refresh[0].run();};
  rail.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   @Override public void onViewAttachedToWindow(View v){
    v.getViewTreeObserver().addOnWindowFocusChangeListener(windowListener);
   }
   @Override public void onViewDetachedFromWindow(View v){
    android.view.ViewTreeObserver observer=v.getViewTreeObserver();
    if(observer.isAlive())observer.removeOnWindowFocusChangeListener(windowListener);
    APP_REFRESH.remove(h);
    APP_FOCUS.remove(h);
   }
  });

  for(int i=0;i<MEDIA_APPS.length;i++){
   final String[] app=MEDIA_APPS[i];
   final String name=app[0],pkg=app[1],brand=app[2];
   final boolean isLocal=pkg.isEmpty();
   LinearLayout column=new LinearLayout(h);
   column.setOrientation(LinearLayout.VERTICAL);column.setGravity(Gravity.CENTER_HORIZONTAL);
   column.setFocusable(true);column.setFocusableInTouchMode(true);column.setClickable(true);
   column.setDefaultFocusHighlightEnabled(false);
   column.setBackground(null);column.setForeground(null);
   column.setElevation(0f);
   column.setContentDescription(name);
   LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(h.ux(220),-1);
   cp.rightMargin=h.ux(13);rail.addView(column,cp);

   FrameLayout tile=new FrameLayout(h);
   tile.setBackground(h.v3Glass((int)Long.decode(app[4]).longValue(),
       0xff10192c,0x53748da4,15));
   tile.setClipToOutline(true);
   LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(h.ux(166),h.uy(166));
   column.addView(tile,tp);
   tile.setDefaultFocusHighlightEnabled(false);
   ImageView icon=new ImageView(h);
   icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
   int pad=isLocal?h.ux(40):h.ux(27);
   icon.setPadding(pad,pad,pad,pad);
   tile.addView(icon,new FrameLayout.LayoutParams(-1,-1));
   if(isLocal){
    icon.setImageResource(android.R.drawable.ic_media_play);
   }else loadBrandLogo(h,icon,brand,app[3],pkg);

   TextView label=text(h,name,24,true,0xffeaf1ff);
   label.setGravity(Gravity.CENTER);
   label.setSingleLine(true);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
   column.addView(label,new LinearLayout.LayoutParams(-1,h.uy(34)));
   TextView state=text(h,isLocal?"LOCAL":installed(h,pkg)?"OPEN":"INSTALL",18,false,0xff8fa5c1);
   state.setGravity(Gravity.CENTER);
   column.addView(state,new LinearLayout.LayoutParams(-1,h.uy(23)));
   states.add(state);packages.add(pkg);icons.add(icon);
   focusTargets.put(pkg,column);
   for(String alias:variants(pkg))focusTargets.put(alias,column);
   state.setVisibility(View.GONE);

   Runnable perform=()->{
    if(isLocal){
     View first=localPlay.isEnabled()?localPlay:h.firstFocusable(lanes);
     if(first!=null)first.requestFocus();
    }else action(h,name,pkg);
   };
   column.setOnClickListener(v->{if(!column.hasFocus()){column.requestFocus();return;}perform.run();});
   column.setOnFocusChangeListener((v,focused)->{
    if(focused){
     h.cue(0);chosen[0]=name;
     h.getSharedPreferences(h.PREFS,h.MODE_PRIVATE).edit()
        .putString("cinemaLastSelectedPackage",pkg).apply();
     local.setVisibility(isLocal?View.VISIBLE:View.GONE);
     external.setVisibility(isLocal?View.GONE:View.VISIBLE);
     if(!isLocal){
      eyebrow.setText("");
      title.setText(name.toUpperCase(Locale.ROOT));
      description.setText(app[5]);
      primary.setText(installed(h,pkg)?"▶  OPEN":"↓  INSTALL");
      primary.setOnClickListener(button->action(h,name,pkg));
     }
     int x=Math.max(0,column.getLeft()+column.getWidth()/2-viewport.getWidth()/2);
     if(h.v3MotionEnabled())viewport.smoothScrollTo(x,0);else viewport.scrollTo(x,0);
    }
    tile.setBackground(h.v3Glass((int)Long.decode(app[4]).longValue(),
        0xff10192c,focused?0xffdfd3ff:0x53748da4,15));
    // Never elevate the whole label+tile column: Android renders a gray focus box.
    column.setElevation(0f);
    column.animate().cancel();
    column.animate().scaleX(focused?1.28f:1f).scaleY(focused?1.16f:1f)
        .setDuration(h.v3MotionEnabled()?220:0).start();
   });
  }
  for(int i=0;i<rail.getChildCount();i++)rail.getChildAt(i).setId(View.generateViewId());
  for(int i=0;i<rail.getChildCount();i++){
   View view=rail.getChildAt(i);
   view.setNextFocusLeftId(rail.getChildAt(Math.max(0,i-1)).getId());
   view.setNextFocusRightId(rail.getChildAt(Math.min(rail.getChildCount()-1,i+1)).getId());
  }
  rail.post(()->{
   if(!rail.isAttachedToWindow()||rail.getChildCount()==0)return;
   String remembered=h.getSharedPreferences(h.PREFS,h.MODE_PRIVATE)
       .getString("cinemaLastSelectedPackage",MEDIA_APPS[0][1]);
   View target=focusTargets.get(remembered);
   if(target==null)target=rail.getChildAt(0);
   target.requestFocus();
   refresh[0].run();
  });
 }

 private static void lane(ConsoleHost h,LinearLayout parent,String header,List<CinemaCatalog.Entry> items,
          java.util.function.Consumer<CinemaCatalog.Entry> onFocus,List<CinemaCatalog.Entry> playlist){
  TextView label=text(h,header,29,true,0xffe2eeff);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,h.uy(60));lp.topMargin=h.uy(14);parent.addView(label,lp);
  HorizontalScrollView viewport=new HorizontalScrollView(h);
  viewport.setHorizontalScrollBarEnabled(false);viewport.setClipChildren(true);viewport.setClipToPadding(true);
  parent.addView(viewport,new LinearLayout.LayoutParams(-1,h.uy(253)));
  LinearLayout row=new LinearLayout(h);row.setGravity(Gravity.CENTER_VERTICAL);row.setClipChildren(false);
  row.setPadding(h.ux(7),h.uy(17),h.ux(56),h.uy(17));
  viewport.addView(row,new HorizontalScrollView.LayoutParams(-2,-1));
  final int step=h.ux(346);
  final int[] active={0},offset={0};
  final View[] cards=new View[items.size()];
  for(int i=0;i<items.size();i++){
   final int index=i;CinemaCatalog.Entry e=items.get(i);
   FrameLayout tile=new FrameLayout(h);tile.setFocusable(true);tile.setClickable(true);
   tile.setContentDescription(e.name);
   GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff1c3654,0xff0a1529});
   bg.setCornerRadius(h.ux(10));tile.setBackground(bg);tile.setClipToOutline(true);
   LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(h.ux(318),h.uy(195));cp.rightMargin=h.ux(28);row.addView(tile,cp);cards[i]=tile;
   if(e.thumbnail!=null){
    ImageView image=new ImageView(h);image.setImageBitmap(e.thumbnail);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
    tile.addView(image,new FrameLayout.LayoutParams(-1,-1));
   }
   View fade=new View(h);fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xcc071020,0x00071020}));
   tile.addView(fade,new FrameLayout.LayoutParams(-1,-1));
   TextView name=text(h,e.displayTitle(),25,true,0xfff3f8ff);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
   FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(-1,h.uy(49),Gravity.BOTTOM);
   np.leftMargin=h.ux(16);np.rightMargin=h.ux(12);np.bottomMargin=h.uy(13);tile.addView(name,np);
   TextView time=text(h,e.length(),20,true,0xffe0eafa);
   FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-2,h.uy(40),Gravity.TOP|Gravity.RIGHT);
   tp.rightMargin=h.ux(13);tp.topMargin=h.uy(9);tile.addView(time,tp);
   long played=CinemaCatalog.resume(h,e.uri);
   if(played>0&&e.duration>0){
    View progress=new View(h);progress.setBackgroundColor(0xff85baff);
    FrameLayout.LayoutParams progressParams=new FrameLayout.LayoutParams(Math.max(h.ux(3),(int)(h.ux(318)*Math.min(1d,(double)played/e.duration))),h.uy(5),Gravity.BOTTOM|Gravity.LEFT);
    tile.addView(progress,progressParams);
   }
   tile.setOnClickListener(v->CinemaPlayer.start(h,e,playlist));
   tile.setOnFocusChangeListener((v,f)->{
    if(f){
     active[0]=index;onFocus.accept(e);
     int visible=Math.max(1,(viewport.getWidth()-h.ux(38))/step);
     int next=offset[0];
     if(index>=next+visible)next=index-visible+1;
     else if(index<next)next=index;
     if(next!=offset[0]){offset[0]=next;viewport.smoothScrollTo(next*step,0);}
     h.cue(0);
    }
    tile.setBackground(h.v3Glass(f?0xff2b4f77:0xff142c49,0xff101f37,f?0xffd3eaff:0x446f92b7,16));
    tile.animate().cancel();tile.animate().scaleX(f?1.07f:1f).scaleY(f?1.07f:1f).setDuration(h.v3MotionEnabled()?260:0).start();
   });
  }
  for(int i=0;i<cards.length;i++){
   cards[i].setId(View.generateViewId());
  }
  for(int i=0;i<cards.length;i++){
   cards[i].setNextFocusLeftId(cards[Math.max(0,i-1)].getId());
   cards[i].setNextFocusRightId(cards[Math.min(cards.length-1,i+1)].getId());
  }
 }
 private static void openSearch(ConsoleHost host,FrameLayout scene,java.util.function.Consumer<String> callback){
  FrameLayout overlay=new FrameLayout(host);overlay.setBackgroundColor(0xf2070c17);
  scene.addView(overlay,new FrameLayout.LayoutParams(-1,-1));overlay.setFocusableInTouchMode(true);
  LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);
  panel.setPadding(host.ux(44),host.uy(32),host.ux(44),host.uy(38));
  panel.setBackground(host.v3Glass(0xff172538,0xff0b1423,0xff526881,18));
  FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);
  pp.leftMargin=host.ux(180);pp.rightMargin=host.ux(180);
  overlay.addView(panel,pp);
  TextView heading=text(host,"FIND IN YOUR CINEMA",38,true,Color.WHITE);
  panel.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(68)));
  EditText input=new EditText(host);input.setSingleLine(true);input.setTextColor(Color.WHITE);
  input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,host.ux(31));
  input.setPadding(host.ux(24),0,host.ux(24),0);
  input.setHintTextColor(0xffa6b6c9);input.setHint("Search local videos");
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  input.setBackground(host.v3Glass(0xff182a40,0xff0d1828,0xff607e9d,14));
  panel.addView(input,new LinearLayout.LayoutParams(-1,host.uy(95)));
  LinearLayout actions=new LinearLayout(host);actions.setGravity(Gravity.CENTER_VERTICAL);
  LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,host.uy(90));ap.topMargin=host.uy(20);panel.addView(actions,ap);
  TextView submit=host.v3Action("SEARCH",true);
  LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(host.ux(245),host.uy(73));actions.addView(submit,sp);
  TextView cancel=host.v3Action("◯  BACK",false);
  LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(host.ux(245),host.uy(73));cp.leftMargin=host.ux(22);actions.addView(cancel,cp);
  Runnable search=()->{String term=input.getText().toString().trim();scene.removeView(overlay);callback.accept(term);};
  submit.setOnClickListener(v->search.run());
  input.setOnEditorActionListener((v,id,event)->{search.run();return true;});
  cancel.setOnClickListener(v->scene.removeView(overlay));
  overlay.setOnKeyListener((v,key,event)->{
   if(event.getAction()==KeyEvent.ACTION_DOWN&&(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_BUTTON_B)){
    scene.removeView(overlay);return true;
   }
   return false;
  });
  input.requestFocus();
 }
 private static TextView text(ConsoleHost host,String value,int size,boolean bold,int color){
  TextView t=host.cinematicText(value,size,bold);t.setTextColor(color);return t;
 }
 private static void place(FrameLayout parent,View child,int x,int y,int w,int height){
  FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,height,Gravity.TOP|Gravity.LEFT);
  p.leftMargin=x;p.topMargin=y;parent.addView(child,p);
 }
 static void collectVideos(ConsoleHost host,Uri folder,List<Uri> result,int depth){
  if(depth>6||result.size()>=400)return;
  androidx.documentfile.provider.DocumentFile tree=androidx.documentfile.provider.DocumentFile.fromTreeUri(host,folder);
  if(tree!=null)collectVideosRecursive(host,tree,result,0);
 }
 static void collectVideosRecursive(ConsoleHost host,androidx.documentfile.provider.DocumentFile folder,List<Uri> result,int depth){
  if(depth>6||result.size()>=400)return;
  for(androidx.documentfile.provider.DocumentFile file:folder.listFiles()){
   if(result.size()>=400)break;
   if(file.isDirectory())collectVideosRecursive(host,file,result,depth+1);
   else if(file.isFile()){
    String mime=file.getType(),name=file.getName();
    if((mime!=null&&mime.startsWith("video/"))||(name!=null&&name.toLowerCase(Locale.ROOT).matches(".*[.](mp4|mkv|webm|avi|mov|m4v|ts|m3u8)")))
     result.add(file.getUri());
   }
  }
 }
 static String mediaName(ConsoleHost host,Uri uri){return CinemaCatalog.title(host,uri);}
 static void cinemaTogglePlayback(ConsoleHost host){CinemaPlayer.toggle(host);}
 static void cinemaSeek(ConsoleHost host,int amount){CinemaPlayer.seek(host,amount);}
 static String videoTime(ConsoleHost host,int ms){return CinemaCatalog.time(ms);}
 static void playMedia(ConsoleHost host,Uri uri){
  List<CinemaCatalog.Entry> all=CATALOG.get(host);
  if(all!=null)for(CinemaCatalog.Entry e:all)if(e.uri.equals(uri)){CinemaPlayer.start(host,e,all);return;}
  CinemaCatalog.Entry fallback=new CinemaCatalog.Entry(uri,mediaName(host,uri),"VIDEO",0,0,0,null);
  CinemaPlayer.start(host,fallback,Collections.singletonList(fallback));
 }
 static Set<String> getMediaSources(ConsoleHost host){
  return new LinkedHashSet<>(host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getStringSet("media_tree_uris",Collections.emptySet()));
 }
 static void openMediaFolderPicker(ConsoleHost host){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
  i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  try{host.startActivityForResult(i,host.REQUEST_MEDIA_TREE);}catch(Exception e){android.widget.Toast.makeText(host,"Folder picker unavailable",android.widget.Toast.LENGTH_SHORT).show();}
 }
}
