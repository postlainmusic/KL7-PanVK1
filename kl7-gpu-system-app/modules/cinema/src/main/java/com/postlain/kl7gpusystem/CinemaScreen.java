package com.postlain.kl7gpusystem;

import android.content.Intent;
import android.net.Uri;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * CINEMA module entry point. The only browser UI is CinemaWorkspace.
 * No provider chooser, external OTT launcher, opaque scene or mobile website.
 * Local SAF collection and the two independent playback engines are retained.
 */
final class CinemaScreen {
 private static final WeakHashMap<ConsoleHost,List<CinemaCatalog.Entry>> CATALOG=new WeakHashMap<>();
 private CinemaScreen(){}

 static void render(ConsoleHost host){CinemaWorkspace.open(host);}
 static void focusPackage(ConsoleHost host,String name){CinemaWorkspace.focus(host,name);}
 static void refreshAppStates(ConsoleHost host){CinemaWorkspace.refresh(host);}
 static void rememberCatalog(ConsoleHost host,List<CinemaCatalog.Entry> entries){
  CATALOG.put(host,new ArrayList<>(entries));
 }
 static String mediaName(ConsoleHost host,Uri uri){return CinemaCatalog.title(host,uri);}
 static String videoTime(ConsoleHost host,int milliseconds){return CinemaCatalog.time(milliseconds);}
 static void cinemaTogglePlayback(ConsoleHost host){CinemaPlayer.toggle(host);}
 static void cinemaSeek(ConsoleHost host,int offsetMs){CinemaPlayer.seek(host,offsetMs);}
 static void playMedia(ConsoleHost host,Uri uri){
  List<CinemaCatalog.Entry> entries=CATALOG.get(host);
  if(entries!=null){
   for(CinemaCatalog.Entry entry:entries){
    if(entry.uri.equals(uri)){CinemaPlayer.start(host,entry,entries);return;}
   }
  }
  CinemaCatalog.Entry entry=new CinemaCatalog.Entry(uri,mediaName(host,uri),"VIDEO",0,0,0,null);
  CinemaPlayer.start(host,entry,Collections.singletonList(entry));
 }
 static Set<String> getMediaSources(ConsoleHost host){
  return new LinkedHashSet<>(host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE)
    .getStringSet("media_tree_uris",Collections.emptySet()));
 }
 static void collectVideos(ConsoleHost host,Uri folder,List<Uri> result,int depth){
  if(depth>6||result.size()>=400)return;
  androidx.documentfile.provider.DocumentFile tree=
    androidx.documentfile.provider.DocumentFile.fromTreeUri(host,folder);
  if(tree!=null)collectVideosRecursive(host,tree,result,depth);
 }
 static void collectVideosRecursive(ConsoleHost host,
  androidx.documentfile.provider.DocumentFile folder,List<Uri> result,int depth){
  if(depth>6||result.size()>=400)return;
  for(androidx.documentfile.provider.DocumentFile file:folder.listFiles()){
   if(result.size()>=400||Thread.currentThread().isInterrupted())break;
   if(file.isDirectory())collectVideosRecursive(host,file,result,depth+1);
   else if(file.isFile()){
    String mime=file.getType(),name=file.getName();
    if((mime!=null&&mime.startsWith("video/"))||
      (name!=null&&name.toLowerCase(Locale.ROOT)
        .matches(".*[.](mp4|mkv|webm|avi|mov|m4v|ts|m3u8)"))){
     result.add(file.getUri());
    }
   }
  }
 }
 static void openMediaFolderPicker(ConsoleHost host){
  Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
  intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|
    Intent.FLAG_GRANT_WRITE_URI_PERMISSION|
    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  try{host.startActivityForResult(intent,host.REQUEST_MEDIA_TREE);}
  catch(Exception ignored){
   android.widget.Toast.makeText(host,"Media folder picker unavailable",
    android.widget.Toast.LENGTH_SHORT).show();
  }
 }
}
