package com.postlain.kl7gpusystem;

import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.graphics.drawable.Drawable;
import android.graphics.Bitmap;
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
  scene.setClipChildren(true);scene.setClipToPadding(true);
  host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));

  FrameLayout hero=new FrameLayout(host);
  FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-1,host.uy(540),Gravity.TOP);
  scene.addView(hero,hp);
  ImageView backdrop=new ImageView(host);
  backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);backdrop.setAlpha(.38f);
  hero.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
  View vignette=new View(host);
  vignette.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
      new int[]{0xf6070e20,0xd8091428,0x240b1426}));
  hero.addView(vignette,new FrameLayout.LayoutParams(-1,-1));
  TextView badge=text(host,"POSTLAIN CINEMA · LOCAL MEDIA",21,false,0xffa6c5ec);
  badge.setLetterSpacing(.16f);place(hero,badge,host.ux(96),host.uy(133),host.ux(1150),host.uy(44));
  TextView title=text(host,"YOUR CINEMA",70,true,0xfff5f9ff);
  title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
  place(hero,title,host.ux(96),host.uy(181),host.ux(1190),host.uy(104));
  TextView details=text(host,"Browse your movies and videos",26,false,0xffc8d4e7);
  place(hero,details,host.ux(98),host.uy(288),host.ux(1170),host.uy(55));
  TextView play=host.v3Action("▶  PLAY",true);
  place(hero,play,host.ux(96),host.uy(356),host.ux(239),host.uy(71));
  play.setEnabled(false);play.setAlpha(.5f);
  TextView pin=host.v3Action("+ WATCHLIST",false);
  place(hero,pin,host.ux(353),host.uy(356),host.ux(265),host.uy(71));
  pin.setEnabled(false);
  TextView folders=host.v3Action("FOLDERS",false);
  place(hero,folders,host.ux(636),host.uy(356),host.ux(223),host.uy(71));
  folders.setOnClickListener(v->host.showMediaSources());

  LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);
  FrameLayout.LayoutParams bodyPos=new FrameLayout.LayoutParams(-1,-1);
  bodyPos.topMargin=host.uy(442);bodyPos.bottomMargin=host.uy(72);
  scene.addView(body,bodyPos);

  LinearLayout appsHeading=new LinearLayout(host);appsHeading.setGravity(Gravity.CENTER_VERTICAL);
  appsHeading.setPadding(host.ux(92),0,host.ux(92),0);
  body.addView(appsHeading,new LinearLayout.LayoutParams(-1,host.uy(56)));
  TextView appsTitle=text(host,"MEDIA APPS",26,true,0xffe6efff);
  appsHeading.addView(appsTitle,new LinearLayout.LayoutParams(0,-1,1f));
  TextView manage=text(host,"SELECT TO LAUNCH OR INSTALL",20,false,0xff9eafc6);
  manage.setGravity(Gravity.CENTER_VERTICAL);appsHeading.addView(manage);

  HorizontalScrollView appViewport=new HorizontalScrollView(host);
  appViewport.setHorizontalScrollBarEnabled(false);
  appViewport.setClipChildren(true);appViewport.setClipToPadding(false);
  body.addView(appViewport,new LinearLayout.LayoutParams(-1,host.uy(177)));
  LinearLayout appRail=new LinearLayout(host);appRail.setGravity(Gravity.TOP);
  appRail.setPadding(host.ux(90),host.uy(8),host.ux(90),host.uy(7));
  appRail.setClipChildren(false);
  appViewport.addView(appRail,new HorizontalScrollView.LayoutParams(-2,-1));
  mediaApps(host,appRail,appViewport);

  LinearLayout filters=new LinearLayout(host);filters.setGravity(Gravity.CENTER_VERTICAL);
  filters.setPadding(host.ux(89),0,host.ux(89),0);
  body.addView(filters,new LinearLayout.LayoutParams(-1,host.uy(73)));
  String[] labels={"ALL","CONTINUE","LOCAL","WATCHLIST","SEARCH","FOLDERS"};
  ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
  body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
  LinearLayout lanes=new LinearLayout(host);lanes.setOrientation(LinearLayout.VERTICAL);
  lanes.setPadding(host.ux(89),0,host.ux(89),host.uy(30));
  scroll.addView(lanes,new ScrollView.LayoutParams(-1,-2));
  TextView loading=text(host,"Scanning media folders and generating thumbnails…",30,false,0xffcad9ed);
  lanes.addView(loading,new LinearLayout.LayoutParams(-1,host.uy(140)));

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
   backdrop.setAlpha(e.thumbnail!=null?.45f:0f);
   play.setEnabled(true);play.setAlpha(1f);
   play.setText(position>10000?"▶  RESUME":"▶  PLAY");
   play.setOnClickListener(v->CinemaPlayer.start(host,e,entries[0]));
   pin.setEnabled(true);pin.setText(CinemaCatalog.pinned(host,e.uri)?"✓ WATCHLIST":"+ WATCHLIST");
   pin.setOnClickListener(v->{boolean next=!CinemaCatalog.pinned(host,e.uri);CinemaCatalog.pin(host,e.uri,next);pin.setText(next?"✓ WATCHLIST":"+ WATCHLIST");if(renderRows[0]!=null&&"WATCHLIST".equals(mode[0]))renderRows[0].run();});
  };

  renderRows[0]=()->{
   lanes.removeAllViews();
   List<CinemaCatalog.Entry> all=entries[0];
   List<CinemaCatalog.Entry> filtered=new ArrayList<>();
   for(CinemaCatalog.Entry e:all){
    long progress=CinemaCatalog.resume(host,e.uri);
    if("CONTINUE".equals(mode[0])&&progress<10000)continue;
    if("WATCHLIST".equals(mode[0])&&!CinemaCatalog.pinned(host,e.uri))continue;
    if(!query[0].isEmpty()&&!e.name.toLowerCase(Locale.ROOT).contains(query[0].toLowerCase(Locale.ROOT)))continue;
    filtered.add(e);
   }
   if(filtered.isEmpty()){
    TextView empty=text(host,all.isEmpty()?"No videos yet. Add a folder to start your Cinema library.":"No videos in this category.",30,false,0xffc1d2e9);
    lanes.addView(empty,new LinearLayout.LayoutParams(-1,host.uy(180)));
    TextView add=host.v3Action("+ ADD MEDIA FOLDER",true);
    lanes.addView(add,new LinearLayout.LayoutParams(host.ux(300),host.uy(77)));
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
   }else lane(host,lanes,mode[0]+" VIDEOS",filtered,select,entries[0]);
   // Preserve controller focus when the media rows refresh.
  };

  final TextView[] tabViews=new TextView[labels.length];
  final Runnable[] refreshTabs={null};
  refreshTabs[0]=()->{
   for(int i=0;i<tabViews.length;i++){
    boolean active=labels[i].equals(mode[0]);
    TextView tabView=tabViews[i];
    if(tabView!=null){
     tabView.setTextColor(active?Color.WHITE:0xff9fb3c9);
     View indicator=(View)tabView.getTag();
     if(indicator!=null)indicator.setBackgroundColor(active?0xffd5e9ff:Color.TRANSPARENT);
    }
   }
  };
  for(int i=0;i<labels.length;i++){
   final String name=labels[i];
   LinearLayout tabShell=new LinearLayout(host);tabShell.setOrientation(LinearLayout.VERTICAL);
   tabShell.setGravity(Gravity.CENTER);
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(host.ux(name.equals("CONTINUE")?218:name.equals("WATCHLIST")?220:155),host.uy(66));
   p.rightMargin=host.ux(10);filters.addView(tabShell,p);
   TextView control=host.consoleTab(name,i==0);tabViews[i]=control;
   tabShell.addView(control,new LinearLayout.LayoutParams(-1,0,1f));
   View underline=new View(host);control.setTag(underline);
   underline.setBackgroundColor(i==0?0xffd5e9ff:Color.TRANSPARENT);
   LinearLayout.LayoutParams up=new LinearLayout.LayoutParams(host.ux(46),host.uy(3));
   up.bottomMargin=host.uy(5);tabShell.addView(underline,up);
   control.setOnClickListener(v->{
    if(name.equals("FOLDERS")){host.showMediaSources();return;}
    if(name.equals("SEARCH")){openSearch(host,scene,q->{query[0]=q;mode[0]="LOCAL";refreshTabs[0].run();renderRows[0].run();});return;}
    mode[0]=name;query[0]="";refreshTabs[0].run();renderRows[0].run();
   });
  }
  appRail.post(()->{if(scene.isAttachedToWindow()&&appRail.getChildCount()>0){
   View item=appRail.getChildAt(0);if(item!=null)item.requestFocus();
  }});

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
 /** Native console media shelf: installed streaming apps launch; missing apps open official Play listings. */
 private static final String[][] MEDIA_APPS={
  {"YouTube","com.google.android.youtube","▶","0xffd92c34"},
  {"Netflix","com.netflix.mediaclient","N","0xff161616"},
  {"Prime Video","com.amazon.avod.thirdpartyclient","prime","0xff13749c"},
  {"Disney+","com.disney.disneyplus","Disney+","0xff163579"},
  {"FPT Play","com.fptplay.app","FPT","0xffb71924"},
  {"VieON","com.vieon.on","VieON","0xff205a76"},
  {"Plex","com.plexapp.android","PLEX","0xff282b33"},
  {"Local Cinema","","▣","0xff30465e"}
 };
 private static boolean installed(ConsoleHost h,String pkg){
  if(pkg.isEmpty())return true;
  if(h.getPackageManager().getLaunchIntentForPackage(pkg)!=null)return true;
  for(ResolveInfo app:h.apps)if(app.activityInfo!=null&&pkg.equals(app.activityInfo.packageName))return true;
  return false;
 }
 private static void mediaApps(ConsoleHost h,LinearLayout rail,HorizontalScrollView viewport){
  for(int i=0;i<MEDIA_APPS.length;i++){
   String[] app=MEDIA_APPS[i];
   String name=app[0],pkg=app[1],mark=app[2];
   boolean ready=installed(h,pkg);
   LinearLayout column=new LinearLayout(h);column.setOrientation(LinearLayout.VERTICAL);
   column.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
   column.setFocusable(true);column.setClickable(true);
   column.setContentDescription(name+(ready?", installed":", install from Google Play"));
   LinearLayout.LayoutParams col=new LinearLayout.LayoutParams(h.ux(154),-1);
   col.rightMargin=h.ux(18);rail.addView(column,col);
   FrameLayout square=new FrameLayout(h);
   square.setBackground(h.v3Glass(Integer.decode(app[3]),0xff111b2b,0x55687c92,9));
   square.setClipToOutline(true);
   column.addView(square,new LinearLayout.LayoutParams(h.ux(125),h.uy(118)));
   Drawable icon=null;
   try{if(!pkg.isEmpty())icon=h.getPackageManager().getApplicationIcon(pkg);}catch(Exception ignored){}
   if(icon!=null){
    ImageView image=new ImageView(h);image.setImageDrawable(icon);
    image.setPadding(h.ux(16),h.uy(14),h.ux(16),h.uy(14));
    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
    square.addView(image,new FrameLayout.LayoutParams(-1,-1));
   }else{
    TextView symbol=text(h,mark,mark.length()>4?28:46,true,Color.WHITE);
    symbol.setGravity(Gravity.CENTER);square.addView(symbol,new FrameLayout.LayoutParams(-1,-1));
   }
   TextView appName=text(h,name,21,true,0xffe9f1fc);
   appName.setGravity(Gravity.CENTER);appName.setSingleLine(true);
   column.addView(appName,new LinearLayout.LayoutParams(-1,h.uy(31)));
   TextView state=text(h,pkg.isEmpty()?"OPEN":ready?"OPEN":"INSTALL",18,false,
        ready?0xffa4c4db:0xffa9b5c7);
   state.setGravity(Gravity.CENTER);column.addView(state,new LinearLayout.LayoutParams(-1,h.uy(22)));
   column.setOnClickListener(v->{
    if(pkg.isEmpty()){h.showMediaSources();return;}
    if(name.equals("YouTube")&&!ready){CinemaYouTube.open(h);return;}
    if(installed(h,pkg)){
     Intent launch=h.getPackageManager().getLaunchIntentForPackage(pkg);
     if(launch==null){h.showInfo("APP UNAVAILABLE",name+" is installed but cannot be opened on this device.");return;}
     try{launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);h.startActivity(launch);}
     catch(Exception ex){h.showInfo("CANNOT OPEN "+name,"The installed app is not compatible with this device.");}
    }else{
     Intent store=new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id="+pkg));
     store.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
     try{h.startActivity(store);}catch(ActivityNotFoundException ex){
      try{h.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+pkg)));}
      catch(Exception failure){h.showInfo("INSTALL "+name,"Google Play is not available on this device.");}
     }
    }
   });
   column.setOnFocusChangeListener((v,focus)->{
    if(focus){
     h.cue(0);
     int center=column.getLeft()+column.getWidth()/2;
     int x=Math.max(0,center-viewport.getWidth()/2);
     viewport.smoothScrollTo(x,0);
    }
    square.setBackground(h.v3Glass(focus?0xff3e607d:Integer.decode(app[3]),0xff111b2b,
         focus?0xfff0f7ff:0x55687c92,9));
    column.animate().cancel();
    column.animate().scaleX(focus?1.07f:1f).scaleY(focus?1.07f:1f)
        .setDuration(h.v3MotionEnabled()?190:0).start();
   });
  }
  for(int i=0;i<rail.getChildCount();i++){
   View col=rail.getChildAt(i);col.setId(View.generateViewId());
  }
  for(int i=0;i<rail.getChildCount();i++){
   View col=rail.getChildAt(i);
   col.setNextFocusLeftId(rail.getChildAt(Math.max(0,i-1)).getId());
   col.setNextFocusRightId(rail.getChildAt(Math.min(rail.getChildCount()-1,i+1)).getId());
  }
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
