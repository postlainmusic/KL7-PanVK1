package com.postlain.kl7gpusystem.corepro;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
/** Bounded in-memory metadata cache. No external content downloaded or decoded. */
public final class CoreProContentIndex {
 public enum Type { GAME,VIDEO,AUDIO }
 public static final class Entry {
  public final String id,title,source;public final Type type;
  public Entry(String id,String title,String source,Type type){
   if(id==null||!id.matches("[a-zA-Z0-9._:-]{1,128}"))throw new IllegalArgumentException("id");
   if(title==null||title.length()>256||source==null||source.length()>128||type==null)
    throw new IllegalArgumentException("metadata");
   this.id=id;this.title=title;this.source=source;this.type=type;
  }
 }
 private final int limit;
 private final LinkedHashMap<String,Entry> cache=new LinkedHashMap<>(16,0.75f,true);
 public CoreProContentIndex(int limit){
  if(limit<1||limit>2048)throw new IllegalArgumentException("cache limit");
  this.limit=limit;
 }
 public synchronized void put(Entry entry){
  if(entry==null)throw new IllegalArgumentException("entry");
  cache.put(entry.id,entry);
  while(cache.size()>limit)cache.remove(cache.keySet().iterator().next());
 }
 public synchronized Entry get(String id){return cache.get(id);}
 public synchronized int size(){return cache.size();}
 public synchronized List<Entry> snapshot(){return new ArrayList<>(cache.values());}
 public synchronized void clear(){cache.clear();}
}
