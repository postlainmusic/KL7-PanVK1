package com.postlain.kl7gpusystem;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * CINEMA V3: a single, fully transparent TV workspace drawn over the existing
 * POSTLAIN Background Engine. Shell header/footer are owned by ConsoleHost.
 * Only full-screen video players receive opaque backing surfaces.
 */
final class CinemaWorkspace {
 private static final WeakHashMap<ConsoleHost,Screen> SCREENS=new WeakHashMap<>();
 private static final ExecutorService POSTERS=Executors.newFixedThreadPool(3);
 private static final android.util.LruCache<String,Bitmap> POSTER_CACHE=
   new android.util.LruCache<String,Bitmap>(10*1024) {
    @Override protected int sizeOf(String key,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
   };
 private static final String[] SECTIONS={
   "Account","Search","Home","Explore","Library","Local"
 };
 private static final String[] MAIN_ICONS={"◉","⌕","⌂","◇","▤","▣"};
 private static final String[] DISCOVERY_FILTERS={
   "Explore","Trending","Music","Gaming","Live","Chill","Shorts"
 };
 private CinemaWorkspace(){}
 static void open(ConsoleHost host){
  close(host);
  Screen screen=new Screen(host);
  SCREENS.put(host,screen);
  screen.mount();
 }
 static void close(ConsoleHost host){
  Screen old=SCREENS.remove(host);
  if(old!=null)old.closed=true;
 }
 static void focus(ConsoleHost host,String target){
  Screen screen=SCREENS.get(host);
  if(screen==null)return;
  String item=target!=null&&(target.equalsIgnoreCase("local")||
    target.equalsIgnoreCase("Local Cinema"))?"Local":"Home";
  screen.choose(item);
  View button=screen.navItems.get(item);
  if(button!=null)button.requestFocus();
 }
 static void refresh(ConsoleHost host){
  Screen screen=SCREENS.get(host);
  if(screen!=null&&"Local".equals(screen.section))screen.scanLocal();
 }
 static void resume(ConsoleHost host){
  Screen screen=SCREENS.get(host);
  if(screen==null||screen.closed)return;
  host.cinemaShellContext("Local".equals(screen.section)?"CINEMA":"YOUTUBE");
  if(screen.savedFocus!=null&&screen.savedFocus.isAttachedToWindow()){
   screen.savedFocus.requestFocus();
  }else{
   View nav=screen.navItems.get(screen.section);
   if(nav!=null)nav.requestFocus();
  }
 }
 static boolean input(ConsoleHost host,int key){
  Screen screen=SCREENS.get(host);
  return screen!=null&&!screen.closed&&screen.input(key);
 }

 static final class Screen {
  final ConsoleHost host;
  final FrameLayout root;
  final LinearLayout sidebar,content;
  boolean sidebarExpanded;
  final Map<String,TextView> navItems=new LinkedHashMap<>();
  final ArrayList<CinemaCatalog.Entry> localItems=new ArrayList<>();
  final ArrayList<CinemaYouTubeService.Video> recentItems=new ArrayList<>();
  String section="Home",query="",category="Explore",filter="Explore";
  boolean closed=false,localLoading=true;
  int serial=0;
  TextView heroTitle,heroMeta,heroDescription,heroAction,notice,activeFilterChip;
  View filterBar;
  ImageView heroPoster;
  LinearLayout lanes,resultsPanel;
  ScrollView laneScroll;
  EditText searchInput;
  View savedFocus;
  final ArrayList<CinemaYouTubeService.Video> currentQueue=new ArrayList<>();
  CinemaYouTubeService.Video selectedVideo;
  CinemaCatalog.Entry selectedLocal;

  Screen(ConsoleHost host){
   this.host=host;
   root=new FrameLayout(host);
   // The Cinema surface owns its backdrop: console waves must not run through
   // rows, captions or local-media placeholders.
   root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
      new int[]{0xff080f1c,0xff142138,0xff0a1221}));
   root.setClipChildren(true);
   LinearLayout shell=new LinearLayout(host);
   shell.setOrientation(LinearLayout.HORIZONTAL);
   // The shell keeps the global POSTLAIN navigation outside the workspace.
   // A compact rail gives the cinematic hero the space formerly lost to a 1:2 sidebar.
   shell.setPadding(host.ux(host.experienceConfig.cinemaPaddingLeft),host.uy(host.experienceConfig.cinemaPaddingTop),host.ux(host.experienceConfig.cinemaPaddingRight),host.uy(host.experienceConfig.cinemaPaddingBottom));
   shell.setClipChildren(false);
   root.addView(shell,new FrameLayout.LayoutParams(-1,-1));
   sidebar=new LinearLayout(host);
   sidebar.setOrientation(LinearLayout.VERTICAL);
   sidebar.setPadding(host.ux(4),0,host.ux(10),0);
   shell.addView(sidebar,new LinearLayout.LayoutParams(host.ux(host.experienceConfig.cinemaSidebarCollapsed),-1));
   content=new LinearLayout(host);
   content.setOrientation(LinearLayout.VERTICAL);
   content.setPadding(host.ux(host.experienceConfig.cinemaContentPaddingLeft),0,host.ux(host.experienceConfig.cinemaContentPaddingRight),0);
   content.setClipChildren(false);
   shell.addView(content,new LinearLayout.LayoutParams(0,-1,1f));
   loadRecent();
   makeSidebar();
  }
  TextView type(String text,int size,boolean strong,int color){
   TextView v=host.cinematicText(text,size,strong);
   v.setTextColor(color);return v;
  }
  TextView action(String label,boolean primary){
   TextView v=host.v3Action(label,primary);
   v.setFocusable(true);v.setClickable(true);
   v.setContentDescription(label);
   return v;
  }
  void mount(){
   host.stage.addView(root,new FrameLayout.LayoutParams(-1,-1));
   String previously=host.getSharedPreferences("postlain_cinema",0).getString("workspace_section","Home");
   if("History".equals(previously))previously="Library";
   else if(Arrays.asList(DISCOVERY_FILTERS).contains(previously)&&!"Explore".equals(previously))
    previously="Explore";
   if(!Arrays.asList(SECTIONS).contains(previously))previously="Home";
   choose(previously);
   root.post(()->{
    if(closed||!root.isAttachedToWindow())return;
    // Keep the rail collapsed until the user deliberately navigates into it.
    root.setFocusableInTouchMode(true);
    root.requestFocus();
   });
   scanLocal();
  }
  String sectionLabel(String key){
   if("Explore".equals(key))return host.L("cinema.section.explore");
   if("Library".equals(key))return host.L("cinema.section.library");
   return host.L("cinema.section."+key.toLowerCase(Locale.ROOT));
  }
  void makeSidebar(){
   ScrollView sidebarScroll=new ScrollView(host);
   sidebarScroll.setVerticalScrollBarEnabled(false);
   sidebarScroll.setFillViewport(false);
   sidebar.addView(sidebarScroll,new LinearLayout.LayoutParams(-1,0,1));
   LinearLayout menu=new LinearLayout(host);menu.setOrientation(LinearLayout.VERTICAL);
   sidebarScroll.addView(menu,new ScrollView.LayoutParams(-1,-2));
   for(int index=0;index<SECTIONS.length;index++){
    String sectionName=SECTIONS[index],glyph=MAIN_ICONS[index];
    String sectionLabel=sectionLabel(sectionName);
    TextView item=type(glyph,34,false,0xffb2c5dc);
    item.setGravity(Gravity.CENTER_VERTICAL);
    item.setPadding(host.ux(18),0,host.ux(4),0);
    item.setSingleLine(true);
    item.setFocusable(true);item.setClickable(true);
    item.setContentDescription(host.L("nav.cinema")+" "+sectionLabel);
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,host.uy(62));
    p.bottomMargin=host.uy(4);
    menu.addView(item,p);
    navItems.put(sectionName,item);
    item.setOnClickListener(v->choose(sectionName));
    item.setOnFocusChangeListener((v,focused)->{
     if(focused)host.cue(0);
     root.post(()->updateSidebarFocus(sidebar.hasFocus()));
     paintMenu();
     if(focused)sidebarScroll.smoothScrollTo(0,Math.max(0,item.getTop()-host.uy(240)));
    });
   }
   paintMenu();
  }
  void updateSidebarFocus(boolean expanded){
   if(closed||sidebarExpanded==expanded)return;
   sidebarExpanded=expanded;
   ViewGroup.LayoutParams params=sidebar.getLayoutParams();
   params.width=host.ux(expanded?host.experienceConfig.cinemaSidebarExpanded:host.experienceConfig.cinemaSidebarCollapsed);
   sidebar.setLayoutParams(params);
   for(Map.Entry<String,TextView> entry:navItems.entrySet()){
    String label=sectionLabel(entry.getKey());
    int index=Arrays.asList(SECTIONS).indexOf(entry.getKey());
    if(index<0)continue;
    String glyph=MAIN_ICONS[index];
    entry.getValue().setText(expanded?glyph+"   "+label:glyph);
   }
  }
  void paintMenu(){
   for(Map.Entry<String,TextView> entry:navItems.entrySet()){
    TextView item=entry.getValue();
    boolean selected=entry.getKey().equals(section);
    boolean focused=item.hasFocus();
    item.setTextColor(focused?Color.WHITE:selected?0xffe6f2ff:0xffa9bbd0);
    if(focused||selected)
     item.setBackground(host.v3Glass(focused?0x5c8ba9d0:0x34334c65,
       0x1223354a,focused?0xffd4e7ff:0x487f9ec5,12));
    else item.setBackgroundColor(Color.TRANSPARENT);
    item.animate().cancel();
    item.animate().translationX(focused?host.ux(4):0).setDuration(host.v3MotionEnabled()?145:0).start();
   }
  }
  void choose(String selection){
   if(closed)return;
   section=selection;
   serial++;
   savedFocus=null;
   host.getSharedPreferences("postlain_cinema",0).edit()
     .putString("workspace_section",section).apply();
   host.cinemaShellContext("Local".equals(section)?"CINEMA":"YOUTUBE");
   content.removeAllViews();
   heroTitle=null;heroMeta=null;heroDescription=null;heroAction=null;
   heroPoster=null;notice=null;lanes=null;resultsPanel=null;laneScroll=null;activeFilterChip=null;filterBar=null;
   searchInput=null;selectedVideo=null;selectedLocal=null;
   paintMenu();
   if("Account".equals(selection))account();
   else if("Search".equals(selection))search();
   else if("Library".equals(selection))history();
   else if("Local".equals(selection))local();
   else {
    if("Home".equals(selection))filter="Explore";
    category=categoryFor(filter);
    youtube(selection);
   }
  }
  String categoryFor(String name){
   if(name.equals("Music"))return "Music";
   if(name.equals("Gaming"))return "Gaming";
   if(name.equals("Trending"))return "Trending";
   if(name.equals("Live"))return "Live";
   if(name.equals("Chill"))return "Chill / Lo-fi";
   if(name.equals("Shorts"))return "Shorts / Vertical";
   return "Explore";
  }
  void heading(String breadcrumb,String title){
   TextView badge=type(breadcrumb.toUpperCase(Locale.ROOT),19,true,0xffb7cbe0);
   badge.setLetterSpacing(.15f);
   content.addView(badge,new LinearLayout.LayoutParams(-1,host.uy(28)));
   TextView header=type(title,33,true,Color.WHITE);
   header.setSingleLine(true);header.setEllipsize(TextUtils.TruncateAt.END);
   content.addView(header,new LinearLayout.LayoutParams(-1,host.uy(49)));
  }
  void createHero(String scope){
   FrameLayout hero=new FrameLayout(host);
   hero.setBackground(host.v3Glass(0x990b1421,0x51233043,0x273d4f69,17));
   hero.setClipChildren(true);
   hero.setClipToPadding(true);
   LinearLayout.LayoutParams heroParams=new LinearLayout.LayoutParams(-1,host.uy(305));
   heroParams.bottomMargin=host.uy(9);
   content.addView(hero,heroParams);

   // Artwork is a real video thumbnail. A gradient protects copy readability;
   // the artwork retains its aspect ratio rather than stretching to fill.
   heroPoster=new ImageView(host);
   heroPoster.setScaleType(ImageView.ScaleType.CENTER_CROP);
   heroPoster.setVisibility(View.INVISIBLE);
   FrameLayout.LayoutParams artwork=new FrameLayout.LayoutParams(host.ux(700),-1,Gravity.RIGHT);
   hero.addView(heroPoster,artwork);
   View shade=new View(host);
   shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
     new int[]{0xff09111d,0xf209111d,0xb509111d,0x3309111d}));
   hero.addView(shade,new FrameLayout.LayoutParams(-1,-1));

   LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);
   copy.setGravity(Gravity.CENTER_VERTICAL);
   copy.setPadding(host.ux(30),host.uy(14),host.ux(14),host.uy(13));
   FrameLayout.LayoutParams copyParams=new FrameLayout.LayoutParams(-1,-1,Gravity.LEFT);
   copyParams.rightMargin=host.ux(495);
   hero.addView(copy,copyParams);
   TextView label=type(scope.toUpperCase(Locale.ROOT),19,true,0xffb9cde7);
   label.setLetterSpacing(.11f);
   copy.addView(label,new LinearLayout.LayoutParams(-1,host.uy(31)));
   heroTitle=type(host.L("cinema.discover"),43,true,Color.WHITE);
   heroTitle.setMaxLines(2);heroTitle.setSingleLine(false);
   heroTitle.setEllipsize(TextUtils.TruncateAt.END);
   copy.addView(heroTitle,new LinearLayout.LayoutParams(-1,host.uy(93)));
   heroMeta=type("POSTLAIN CINEMA",21,false,0xffd1dcec);
   heroMeta.setSingleLine(true);heroMeta.setEllipsize(TextUtils.TruncateAt.END);
   copy.addView(heroMeta,new LinearLayout.LayoutParams(-1,host.uy(31)));
   heroDescription=type("",19,false,0xffafc2d7);
   heroDescription.setMaxLines(2);
   heroDescription.setEllipsize(TextUtils.TruncateAt.END);
   copy.addView(heroDescription,new LinearLayout.LayoutParams(-1,host.uy(49)));
   heroAction=action("▶ "+host.L("home.play"),true);
   LinearLayout.LayoutParams play=new LinearLayout.LayoutParams(host.ux(190),host.uy(47));
   play.topMargin=host.uy(3);copy.addView(heroAction,play);
   heroAction.setVisibility(View.INVISIBLE);
  }
  void createLanes(){
   laneScroll=new ScrollView(host);
   laneScroll.setVerticalScrollBarEnabled(false);
   laneScroll.setFillViewport(false);
   content.addView(laneScroll,new LinearLayout.LayoutParams(-1,0,1));
   lanes=new LinearLayout(host);lanes.setOrientation(LinearLayout.VERTICAL);
   laneScroll.addView(lanes,new ScrollView.LayoutParams(-1,-2));
  }
  void clearResults(){
   if(lanes==null)return;
   if("Explore".equals(section)&&filterBar!=null&&filterBar.getParent()==lanes){
    while(lanes.getChildCount()>1)lanes.removeViewAt(1);
   }else lanes.removeAllViews();
  }
  void status(String message,boolean retry,Runnable reload){
   if(lanes==null)return;
   clearResults();
   TextView note=type(message,26,false,0xffd2e1f0);
   note.setGravity(Gravity.CENTER_VERTICAL);
   note.setSingleLine(false);note.setMaxLines(3);
   lanes.addView(note,new LinearLayout.LayoutParams(-1,host.uy(110)));
   if(retry){
    TextView button=action("↻ "+host.L("cinema.retry"),false);
    lanes.addView(button,new LinearLayout.LayoutParams(host.ux(230),host.uy(63)));
    button.setOnClickListener(v->reload.run());
   }
  }
  void youtube(String tab){
   createHero(host.L("cinema.featured")+" / "+sectionLabel(tab));
   heroTitle.setText(host.L("cinema.curated"));
   heroMeta.setText(host.L("cinema.youtube_meta"));
   heroDescription.setText(host.L("cinema.youtube_guide"));
   createLanes();
   if("Explore".equals(tab)){
    String saved=host.getSharedPreferences("postlain_cinema",0).getString("explore_filter","Explore");
    if(Arrays.asList(DISCOVERY_FILTERS).contains(saved)&&"Explore".equals(filter))filter=saved;
    category=categoryFor(filter);
    addDiscoveryFilters();
   }
   fetchVideo(category,defaultQuery(filter),false);
  }
  void addDiscoveryFilters(){
   HorizontalScrollView scroll=new HorizontalScrollView(host);
   scroll.setHorizontalScrollBarEnabled(false);
   filterBar=scroll;
   lanes.addView(scroll,new LinearLayout.LayoutParams(-1,host.uy(66)));
   LinearLayout row=new LinearLayout(host);
   row.setGravity(Gravity.CENTER_VERTICAL);
   scroll.addView(row,new HorizontalScrollView.LayoutParams(-2,-1));
   for(String item:DISCOVERY_FILTERS){
    String label="Explore".equals(item)?host.L("cinema.filter.all"):
       host.L("cinema.section."+item.toLowerCase(Locale.ROOT));
    TextView chip=action(label,false);
    chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,host.ux(20));
    chip.setGravity(Gravity.CENTER);
    chip.setBackground(host.v3Glass(item.equals(filter)?0xb0c6d4e8:0x1c263b53,
        0x1223374c,item.equals(filter)?0xffdceaff:0x283c5673,11));
    LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(host.ux(165),host.uy(46));
    cp.rightMargin=host.ux(13);row.addView(chip,cp);
    if(item.equals(filter))activeFilterChip=chip;
    chip.setOnClickListener(v->{
     if(item.equals(filter))return;
     filter=item;category=categoryFor(item);
     host.getSharedPreferences("postlain_cinema",0).edit().putString("explore_filter",filter).apply();
     choose("Explore");
     root.post(()->{
      if(!closed&&activeFilterChip!=null&&activeFilterChip.isAttachedToWindow())
       activeFilterChip.requestFocus();
     });
    });
   }
  }
  String defaultQuery(String tab){
   if(tab.equals("Music"))return "official music video";
   if(tab.equals("Gaming"))return "gameplay";
   if(tab.equals("Live"))return "live music";
   if(tab.equals("Chill"))return "chill lofi playlist";
   if(tab.equals("Shorts"))return "youtube shorts";
   return "";
  }
  void fetchVideo(String selectedCategory,String q,boolean searchMode){
   final int request=++serial;
   if(searchMode)searchStatus(host.L("cinema.searching"));
   else status(host.L("cinema.loading"),false,()->{});
   new Thread(()->{
    try{
     List<CinemaYouTubeService.Video> data=CinemaYouTubeService.search(host,q,selectedCategory);
     host.runOnUiThread(()->{
      if(closed||request!=serial)return;
      if(searchMode)showSearchResults(data);
      else showVideoResults(data);
     });
    }catch(Exception ex){
     host.runOnUiThread(()->{
      if(closed||request!=serial)return;
      if(searchMode)searchStatus(host.L("cinema.search_error"));
      else status(host.L("cinema.youtube_error"),
        true,()->fetchVideo(selectedCategory,q,false));
     });
    }
   },"POSTLAIN-YouTube-API").start();
  }
  void showVideoResults(List<CinemaYouTubeService.Video> all){
   if(lanes==null)return;
   clearResults();
   currentQueue.clear();currentQueue.addAll(all);
   if(all.isEmpty()){status(host.L("cinema.no_category"),true,()->fetchVideo(category,defaultQuery(section),false));return;}
   if(all.size()<=9)videoRail(host.L("cinema.discover"),all);
   else {
    videoRail(section.equals("Home")?host.L("cinema.recommended"):host.L("cinema.featured"),all.subList(0,Math.min(12,all.size())));
    videoRail(host.L("cinema.more"),all.subList(Math.min(12,all.size()),all.size()));
   }
   selectVideo(all.get(0));
  }
  void videoRail(String title,List<CinemaYouTubeService.Video> videos){
   TextView heading=type(title,28,true,0xffedf5ff);
   heading.setLetterSpacing(.09f);
   LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,host.uy(45));
   hp.topMargin=host.uy(7);
   lanes.addView(heading,hp);
   HorizontalScrollView scroll=new HorizontalScrollView(host);
   scroll.setHorizontalScrollBarEnabled(false);
   scroll.setClipToPadding(false);scroll.setClipChildren(false);
   int thumbnailHeight=Math.round(host.ux(301)*9f/16f);
   int cardHeight=thumbnailHeight+host.uy(29+29)+host.ux(12)+host.uy(12);
   lanes.addView(scroll,new LinearLayout.LayoutParams(-1,cardHeight+host.uy(26)));
   LinearLayout rail=new LinearLayout(host);rail.setGravity(Gravity.TOP);
   rail.setClipChildren(false);
   rail.setPadding(host.ux(12),host.uy(7),host.ux(42),host.uy(12));
   scroll.addView(rail,new HorizontalScrollView.LayoutParams(-2,-1));
   int count=0;
   for(CinemaYouTubeService.Video video:videos){
    if(count++>=24)break;
    LinearLayout card=videoCard(video,scroll,videos);
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(host.ux(311),cardHeight);
    p.rightMargin=host.ux(18);rail.addView(card,p);
   }
  }
  LinearLayout videoCard(CinemaYouTubeService.Video video,HorizontalScrollView scroll,
    List<CinemaYouTubeService.Video> sourceQueue){
   LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);
   card.setFocusable(true);card.setClickable(true);
   card.setPadding(host.ux(5),host.uy(5),host.ux(5),host.uy(5));
   FrameLayout imageBox=new FrameLayout(host);
   card.addView(imageBox,new LinearLayout.LayoutParams(-1,Math.round(host.ux(301)*9f/16f)));
   ImageView poster=new ImageView(host);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
   imageBox.addView(poster,new FrameLayout.LayoutParams(-1,-1));
   TextView missing=type(host.L("cinema.poster"),20,false,0xffbbd4ec);
   missing.setGravity(Gravity.CENTER);
   imageBox.addView(missing,new FrameLayout.LayoutParams(-1,-1));
   loadPoster(video.thumbnail,poster,missing);
   if(video.duration!=null&&!video.duration.isEmpty()){
    TextView duration=type(video.duration,19,true,Color.WHITE);
    duration.setGravity(Gravity.CENTER);
    duration.setPadding(host.ux(7),0,host.ux(7),0);
    duration.setBackground(host.v3Glass(0xd30b1222,0xd30b1222,0,5));
    FrameLayout.LayoutParams dp=new FrameLayout.LayoutParams(-2,host.uy(27),Gravity.RIGHT|Gravity.BOTTOM);
    dp.bottomMargin=host.uy(8);dp.rightMargin=host.ux(8);imageBox.addView(duration,dp);
   }
   TextView title=type(video.title,22,true,0xffedf5ff);
   title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);
   card.addView(title,new LinearLayout.LayoutParams(-1,host.uy(29)));
   TextView channel=type(video.channel+(video.views.isEmpty()?"":" · "+video.views),18,false,0xffb2c6dc);
   channel.setSingleLine(true);channel.setEllipsize(TextUtils.TruncateAt.END);
   card.addView(channel,new LinearLayout.LayoutParams(-1,host.uy(29)));
   Runnable play=()->{savedFocus=card;CinemaYouTube.playVideo(host,video.id,video.title,video.channel,sourceQueue);};
   card.setOnClickListener(v->play.run());
   card.setOnFocusChangeListener((v,f)->{
    paintCard(card,f);
    if(f){
     savedFocus=card;
     selectVideo(video);
     scroll.smoothScrollTo(Math.max(0,card.getLeft()-host.ux(24)),0);
     host.cue(0);
    }
   });
   paintCard(card,false);
   return card;
  }
  void paintCard(View card,boolean focused){
   card.setBackground(focused?host.v3Glass(0x4c708bb4,0x1b1a2f42,0xffd9ebff,12)
     :host.v3Glass(0x10243855,0x08243855,0,12));
   card.animate().cancel();
   card.animate().scaleX(focused?1.035f:1f).scaleY(focused?1.035f:1f)
     .setDuration(host.v3MotionEnabled()?160:0).start();
  }
  void selectVideo(CinemaYouTubeService.Video video){
   selectedVideo=video;
   if(heroTitle==null)return;
   heroTitle.setText(video.title);
   heroMeta.setText(video.channel+(video.views.isEmpty()?"":" · "+video.views)+
     (video.duration.isEmpty()?"":" · "+video.duration));
   heroDescription.setText(video.description==null?"":video.description);
   heroTitle.setContentDescription(video.title);
   heroAction.setVisibility(View.VISIBLE);
   heroAction.setOnClickListener(v->CinemaYouTube.playVideo(host,video.id,video.title,video.channel,currentQueue));
   heroPoster.setVisibility(View.VISIBLE);
   loadPoster(video.thumbnail,heroPoster,null);
  }
  void loadPoster(String url,ImageView target,View placeholder){
   if(url==null||!url.startsWith("https://"))return;
   target.setTag(url);
   target.setImageDrawable(null);
   Bitmap cached;
   synchronized(POSTER_CACHE){cached=POSTER_CACHE.get(url);}
   if(cached!=null){target.setImageBitmap(cached);if(placeholder!=null)placeholder.setVisibility(View.GONE);return;}
   POSTERS.execute(()->{
    HttpURLConnection connection=null;
    try{
     connection=(HttpURLConnection)new URL(url).openConnection();
     connection.setConnectTimeout(4000);connection.setReadTimeout(5000);
     if(connection.getResponseCode()!=200)return;
     Bitmap value;
     try(java.io.InputStream input=connection.getInputStream()){
      BitmapFactory.Options options=new BitmapFactory.Options();
      options.inSampleSize=2;options.inPreferredConfig=Bitmap.Config.RGB_565;
      value=BitmapFactory.decodeStream(input,null,options);
     }
     if(value==null)return;
     synchronized(POSTER_CACHE){POSTER_CACHE.put(url,value);}
     host.runOnUiThread(()->{
      if(closed||!url.equals(target.getTag()))return;
      target.setImageBitmap(value);
      if(placeholder!=null)placeholder.setVisibility(View.GONE);
     });
    }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
   });
  }
  void history(){
   heading("CINEMA / YOUTUBE",host.L("cinema.watch_history"));
   createHero(host.L("cinema.recently"));
   createLanes();
   if(recentItems.isEmpty()){status(host.L("cinema.no_history"),false,()->{});return;}
   currentQueue.clear();currentQueue.addAll(recentItems);
   videoRail(host.L("cinema.continue_explore"),recentItems);
   selectVideo(recentItems.get(0));
  }
  void loadRecent(){
   String raw=host.getSharedPreferences("postlain_cinema",0).getString("youtube_recent","");
   if(raw.isEmpty())return;
   for(String line:raw.split("\n")){
    String[] fields=line.split("\\|",3);
    if(fields.length>=2&&fields[0].matches("[A-Za-z0-9_-]{11}"))
     recentItems.add(new CinemaYouTubeService.Video(fields[0],fields[1],
       fields.length==3?fields[2]:"YouTube","",
       "https://i.ytimg.com/vi/"+fields[0]+"/hqdefault.jpg","",""));
   }
  }
  void account(){
   heading("CINEMA / ACCOUNT",host.L("cinema.youtube_account"));
   FrameLayout panel=new FrameLayout(host);
   panel.setBackground(host.v3Glass(0x9a14233c,0x6d14213a,0x345b7698,18));
   LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,host.uy(405));
   pp.topMargin=host.uy(23);
   content.addView(panel,pp);
   LinearLayout details=new LinearLayout(host);details.setOrientation(LinearLayout.VERTICAL);
   details.setGravity(Gravity.CENTER_VERTICAL);
   details.setPadding(host.ux(44),host.uy(25),host.ux(44),host.uy(25));
   panel.addView(details,new FrameLayout.LayoutParams(-1,-1));
   TextView symbol=type("◉",48,false,0xffa7c4e4);
   details.addView(symbol,new LinearLayout.LayoutParams(-1,host.uy(58)));
   TextView line=type(host.L("cinema.guest"),39,true,Color.WHITE);
   details.addView(line,new LinearLayout.LayoutParams(-1,host.uy(68)));
   TextView info=type(host.L("cinema.guest_description"),25,false,0xffc6d7eb);
   info.setSingleLine(false);info.setMaxLines(3);
   LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,host.uy(100));
   ip.bottomMargin=host.uy(18);
   details.addView(info,ip);
   TextView home=action(host.L("cinema.explore"),true);
   details.addView(home,new LinearLayout.LayoutParams(host.ux(330),host.uy(64)));
   home.setOnClickListener(v->choose("Home"));
  }
  void scanLocal(){
   if(closed)return;
   localLoading=true;
   Set<String> sources=host.getMediaSources();
   host.cinemaWorker.execute(()->{
    List<Uri> files=new ArrayList<>();
    for(String folder:sources){
     try{host.collectVideos(Uri.parse(folder),files,0);}catch(Exception ignored){}
    }
    List<CinemaCatalog.Entry> found=CinemaCatalog.read(host,files);
    host.runOnUiThread(()->{
     if(closed)return;
     localLoading=false;
     localItems.clear();localItems.addAll(found);
     CinemaScreen.rememberCatalog(host,found);
     if("Local".equals(section))local();
    });
   });
  }
  void local(){
   content.removeAllViews();
   heading("CINEMA / DEVICE",host.L("cinema.local"));
   createHero(host.L("cinema.your_media"));
   heroTitle.setText(host.L("cinema.video_library"));
   heroMeta.setText(host.L("cinema.browse"));
   heroDescription.setText("Media3 · LibVLC decoder fallback");
   heroAction.setText("＋ "+host.L("cinema.folders"));
   heroAction.setVisibility(View.VISIBLE);
   heroAction.setOnClickListener(v->host.showMediaSources());
   createLanes();
   if(localLoading){status(host.L("cinema.scanning"),false,()->{});return;}
   if(localItems.isEmpty()){
    status(host.L("cinema.empty_local"),false,()->{});
    TextView add=action(host.L("cinema.add_folder"),true);
    lanes.addView(add,new LinearLayout.LayoutParams(host.ux(360),host.uy(72)));
    add.setOnClickListener(v->host.showMediaSources());
    return;
   }
   ArrayList<CinemaCatalog.Entry> resume=new ArrayList<>(),watchlist=new ArrayList<>();
   for(CinemaCatalog.Entry e:localItems){
    if(CinemaCatalog.resume(host,e.uri)>10000)resume.add(e);
    if(CinemaCatalog.pinned(host,e.uri))watchlist.add(e);
   }
   if(!resume.isEmpty())localRail(host.L("cinema.continue_watching"),resume);
   if(!watchlist.isEmpty())localRail(host.L("cinema.watchlist"),watchlist);
   localRail(host.L("cinema.local_library"),localItems);
   selectLocal(localItems.get(0));
  }
  void localRail(String title,List<CinemaCatalog.Entry> items){
   TextView label=type(title,28,true,0xffedf5ff);
   label.setLetterSpacing(.09f);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.uy(46));
   lp.topMargin=host.uy(6);lanes.addView(label,lp);
   HorizontalScrollView scroll=new HorizontalScrollView(host);
   scroll.setHorizontalScrollBarEnabled(false);
   scroll.setClipToPadding(false);scroll.setClipChildren(false);
   int thumbnailHeight=Math.round(host.ux(294)*9f/16f);
   int cardHeight=thumbnailHeight+host.uy(33+28)+host.ux(12)+host.uy(12);
   lanes.addView(scroll,new LinearLayout.LayoutParams(-1,cardHeight+host.uy(28)));
   LinearLayout rail=new LinearLayout(host);
   rail.setPadding(host.ux(12),host.uy(8),host.ux(40),host.uy(12));
   scroll.addView(rail,new HorizontalScrollView.LayoutParams(-2,-1));
   for(CinemaCatalog.Entry entry:items){
    LinearLayout card=new LinearLayout(host);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(host.ux(5),host.uy(5),host.ux(5),host.uy(5));
    card.setFocusable(true);card.setClickable(true);
    LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(host.ux(304),cardHeight);
    cp.rightMargin=host.ux(18);rail.addView(card,cp);
    FrameLayout art=new FrameLayout(host);
    card.addView(art,new LinearLayout.LayoutParams(-1,Math.round(host.ux(294)*9f/16f)));
    if(entry.thumbnail!=null){
     ImageView thumbnail=new ImageView(host);
     thumbnail.setImageBitmap(entry.thumbnail);
     thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
     art.addView(thumbnail,new FrameLayout.LayoutParams(-1,-1));
    }else{
     // Honest, intentionally designed placeholder when Android cannot decode
     // an MKV/HEVC frame. Never pretend it is a thumbnail.
     art.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        new int[]{0xff22344d,0xff101b2d,0xff19273e}));
     LinearLayout fallback=new LinearLayout(host);
     fallback.setOrientation(LinearLayout.VERTICAL);
     fallback.setGravity(Gravity.CENTER);
     fallback.setPadding(host.ux(12),host.uy(10),host.ux(12),host.uy(10));
     TextView icon=type("▣",48,false,0xffaecae4);
     icon.setGravity(Gravity.CENTER);
     fallback.addView(icon,new LinearLayout.LayoutParams(-1,host.uy(72)));
     TextView format=type(entry.format+" · "+entry.aspect(),18,true,0xffbbd4ec);
     format.setGravity(Gravity.CENTER);
     format.setSingleLine(true);
     format.setEllipsize(TextUtils.TruncateAt.END);
     fallback.addView(format,new LinearLayout.LayoutParams(-1,host.uy(34)));
     art.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
    }
    TextView badge=type(entry.length()+"  ·  "+entry.format,18,true,0xffe7f3ff);
    badge.setPadding(host.ux(6),0,host.ux(6),0);
    badge.setBackground(host.v3Glass(0xbd102438,0xbd102438,0,5));
    FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,host.uy(29),Gravity.RIGHT|Gravity.BOTTOM);
    bp.rightMargin=host.ux(8);bp.bottomMargin=host.uy(8);art.addView(badge,bp);
    long progress=CinemaCatalog.resume(host,entry.uri);
    if(progress>0&&entry.duration>0){
     View line=new View(host);line.setBackgroundColor(0xffabcfff);
     FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(
       Math.max(host.ux(3),(int)(host.ux(287)*Math.min(1d,(double)progress/entry.duration))),
       host.uy(4),Gravity.LEFT|Gravity.BOTTOM);
     art.addView(line,pp);
    }
    TextView name=type(entry.displayTitle(),23,true,0xffedf5ff);
    name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);
    card.addView(name,new LinearLayout.LayoutParams(-1,host.uy(33)));
    TextView meta=type(entry.quality()+" · "+entry.aspect(),18,false,0xffa9bdd2);
    meta.setSingleLine(true);meta.setEllipsize(TextUtils.TruncateAt.END);
    card.addView(meta,new LinearLayout.LayoutParams(-1,host.uy(28)));
    card.setOnClickListener(v->{
     savedFocus=card;
     CinemaPlayer.start(host,entry,new ArrayList<>(localItems));
    });
    card.setOnFocusChangeListener((v,focused)->{
     paintCard(card,focused);
     if(focused){
      savedFocus=card;selectLocal(entry);
      scroll.smoothScrollTo(Math.max(0,card.getLeft()-host.ux(25)),0);
      host.cue(0);
     }
    });
    paintCard(card,false);
   }
  }
  void selectLocal(CinemaCatalog.Entry entry){
   selectedLocal=entry;
   if(heroTitle==null)return;
   heroTitle.setText(entry.displayTitle());
   long progress=CinemaCatalog.resume(host,entry.uri);
   heroMeta.setText(entry.length()+" · "+entry.format+" · "+entry.quality());
   heroDescription.setText(entry.aspect()+(progress>10000?" · "+host.L("cinema.resume")+" "+CinemaCatalog.time(progress):""));
   heroAction.setText("▶ "+host.L(progress>10000?"cinema.resume":"home.play"));
   heroAction.setVisibility(View.VISIBLE);
   heroAction.setOnClickListener(v->CinemaPlayer.start(host,entry,new ArrayList<>(localItems)));
   if(heroPoster!=null){
    heroPoster.setImageBitmap(entry.thumbnail);
    heroPoster.setVisibility(entry.thumbnail==null?View.INVISIBLE:View.VISIBLE);
   }
  }
  void search(){
   heading("CINEMA / SEARCH",host.L("cinema.search_youtube"));
   LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.HORIZONTAL);
   content.addView(body,new LinearLayout.LayoutParams(-1,0,1));
   LinearLayout keys=new LinearLayout(host);keys.setOrientation(LinearLayout.VERTICAL);
   keys.setPadding(0,host.uy(10),host.ux(15),0);
   body.addView(keys,new LinearLayout.LayoutParams(0,-1,1.2f));
   LinearLayout resultSide=new LinearLayout(host);
   resultSide.setOrientation(LinearLayout.VERTICAL);
   resultSide.setPadding(host.ux(14),host.uy(10),0,0);
   body.addView(resultSide,new LinearLayout.LayoutParams(0,-1,1f));
   searchInput=new EditText(host);
   searchInput.setSingleLine(true);
   searchInput.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,host.ux(26));
   searchInput.setTextColor(Color.WHITE);searchInput.setHintTextColor(0xffb7cadb);
   searchInput.setHint(host.L("cinema.search_hint"));
   searchInput.setPadding(host.ux(13),0,host.ux(13),0);
   searchInput.setShowSoftInputOnFocus(false);
   searchInput.setBackground(host.v3Glass(0x342d4b68,0x20243855,0x8bc1d8f0,11));
   searchInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
   keys.addView(searchInput,new LinearLayout.LayoutParams(-1,host.uy(60)));
   searchInput.setOnEditorActionListener((v,id,e)->{submitSearch();return true;});
   TextView mini=type(host.L("cinema.keyboard"),18,true,0xffb7cde3);
   LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(-1,host.uy(48));
   ml.topMargin=host.uy(12);keys.addView(mini,ml);
   String[] rows={"QWERTYUIOP","ASDFGHJKL","ZXCVBNM","1234567890"};
   TextView first=null;
   for(String letters:rows){
    LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,host.uy(69));
    rp.bottomMargin=host.uy(5);keys.addView(row,rp);
    for(char letter:letters.toCharArray()){
     TextView key=action(String.valueOf(letter),false);
     key.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,host.ux(21));
     LinearLayout.LayoutParams kp=new LinearLayout.LayoutParams(0,host.uy(58),1);
     kp.rightMargin=host.ux(4);row.addView(key,kp);
     if(first==null)first=key;
     key.setOnClickListener(v->appendSearch(String.valueOf(letter)));
    }
   }
   LinearLayout actions=new LinearLayout(host);actions.setGravity(Gravity.CENTER_VERTICAL);
   keys.addView(actions,new LinearLayout.LayoutParams(-1,host.uy(74)));
   for(String command:new String[]{"SPACE","⌫ DELETE","CLEAR","SEARCH"}){
    TextView button=action(host.L("cinema.command."+command.replace("⌫ ","").toLowerCase(Locale.ROOT)),command.equals("SEARCH"));
    LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,host.uy(62),1);
    ap.rightMargin=host.ux(6);actions.addView(button,ap);
    button.setOnClickListener(v->{
     if(command.equals("SPACE"))appendSearch(" ");
     else if(command.equals("⌫ DELETE")){
      int len=searchInput.length();if(len>0)searchInput.getText().delete(len-1,len);
     }else if(command.equals("CLEAR"))searchInput.setText("");
     else submitSearch();
    });
   }
   TextView hardware=action(host.L("cinema.device_keyboard"),false);
   LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,host.uy(61));
   hp.topMargin=host.uy(14);keys.addView(hardware,hp);
   hardware.setOnClickListener(v->{
    searchInput.requestFocus();
    android.view.inputmethod.InputMethodManager manager=
      (android.view.inputmethod.InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE);
    if(manager!=null)manager.showSoftInput(searchInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
   });
   TextView resultTitle=type(host.L("cinema.results"),24,true,0xffe0efff);
   resultSide.addView(resultTitle,new LinearLayout.LayoutParams(-1,host.uy(53)));
   ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
   resultSide.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
   resultsPanel=new LinearLayout(host);resultsPanel.setOrientation(LinearLayout.VERTICAL);
   scroll.addView(resultsPanel,new ScrollView.LayoutParams(-1,-2));
   searchInput.addTextChangedListener(new TextWatcher(){
    @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
    @Override public void onTextChanged(CharSequence s,int start,int before,int count){
     query=s.toString();renderSuggestions();
    }
    @Override public void afterTextChanged(Editable e){}
   });
   renderSuggestions();
   if(first!=null)first.requestFocus();
  }
  void appendSearch(String letters){
   if(searchInput==null)return;
   searchInput.append(letters);
  }
  void renderSuggestions(){
   if(resultsPanel==null)return;
   resultsPanel.removeAllViews();
   String text=query.trim().toLowerCase(Locale.ROOT);
   java.util.LinkedHashSet<String> options=new java.util.LinkedHashSet<>();
   String history=host.getSharedPreferences("postlain_cinema",0).getString("youtube_search_history","");
   for(String q:history.split("\n"))if(!q.trim().isEmpty())options.add(q.trim());
   options.addAll(Arrays.asList("Official music videos","Gaming","Live music","Lo-fi chill",
     "Documentaries 4K","Gaming soundtrack","Shorts","Ambient music"));
   int added=0;
   for(String suggestion:options){
    if(!text.isEmpty()&&!suggestion.toLowerCase(Locale.ROOT).contains(text))continue;
    if(added++>=7)break;
    TextView option=action("⌕  "+suggestion,false);
    option.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,host.uy(62));
    p.bottomMargin=host.uy(11);resultsPanel.addView(option,p);
    option.setOnClickListener(v->{
     searchInput.setText(suggestion);submitSearch();
    });
   }
   if(added==0){
    TextView hint=type(host.L("cinema.search_prompt"),24,false,0xffc4d5ea);
    resultsPanel.addView(hint);
   }
  }
  void submitSearch(){
   if(searchInput==null)return;
   String term=searchInput.getText().toString().trim();
   if(term.isEmpty())return;
   query=term;
   java.util.LinkedHashSet<String> known=new java.util.LinkedHashSet<>();
   known.add(term);
   for(String s:host.getSharedPreferences("postlain_cinema",0)
      .getString("youtube_search_history","").split("\n"))
    if(!s.isEmpty()&&known.size()<12)known.add(s);
   host.getSharedPreferences("postlain_cinema",0).edit()
     .putString("youtube_search_history",TextUtils.join("\n",known))
     .putString("youtube_last_query",term).apply();
   fetchVideo("Explore",term,true);
  }
  void searchStatus(String text){
   if(resultsPanel==null)return;
   resultsPanel.removeAllViews();
   TextView hint=type(text,24,false,0xffc4d7e8);
   hint.setSingleLine(false);hint.setMaxLines(4);
   resultsPanel.addView(hint,new LinearLayout.LayoutParams(-1,host.uy(130)));
  }
  void showSearchResults(List<CinemaYouTubeService.Video> videos){
   if(resultsPanel==null)return;
   resultsPanel.removeAllViews();
   if(videos.isEmpty()){searchStatus(host.L("cinema.search_no_results"));return;}
   currentQueue.clear();currentQueue.addAll(videos);
   int count=0;
   for(CinemaYouTubeService.Video video:videos){
    if(count++>=15)break;
    LinearLayout item=new LinearLayout(host);item.setGravity(Gravity.CENTER_VERTICAL);
    item.setFocusable(true);item.setClickable(true);
    item.setPadding(host.ux(5),host.uy(3),host.ux(5),host.uy(3));
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,host.uy(97));
    p.bottomMargin=host.uy(7);resultsPanel.addView(item,p);
    FrameLayout preview=new FrameLayout(host);
    item.addView(preview,new LinearLayout.LayoutParams(host.ux(145),host.uy(82)));
    ImageView image=new ImageView(host);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
    preview.addView(image,new FrameLayout.LayoutParams(-1,-1));
    loadPoster(video.thumbnail,image,null);
    LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);
    copy.setPadding(host.ux(12),0,0,0);
    item.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
    TextView title=type(video.title,21,true,Color.WHITE);
    title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
    copy.addView(title);
    TextView channel=type(video.channel,18,false,0xffb2c7db);
    channel.setSingleLine(true);channel.setEllipsize(TextUtils.TruncateAt.END);
    copy.addView(channel);
    item.setOnClickListener(v->{savedFocus=item;CinemaYouTube.playVideo(host,video.id,video.title,video.channel,videos);});
    item.setOnFocusChangeListener((v,focused)->{
     paintCard(item,focused);
     if(focused){savedFocus=item;host.cue(0);}
    });
   }
  }
  boolean input(int key){
   if(key==KeyEvent.KEYCODE_BUTTON_X&&!"Search".equals(section)){
    choose("Search");
    View nav=navItems.get("Search");if(nav!=null)nav.requestFocus();
    return true;
   }
   if(key==KeyEvent.KEYCODE_BUTTON_A){
    View f=host.getCurrentFocus();
    if(f!=null&&f.isClickable()){f.performClick();return true;}
   }
   if(key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||key==KeyEvent.KEYCODE_BUTTON_B){
    View focus=host.getCurrentFocus();
    View nav=navItems.get(section);
    if(focus!=null&&focus!=nav){
     if(nav!=null)nav.requestFocus();
     return true;
    }
   }
   return false;
  }
 }
}
