package com.postlain.kl7gpusystem.corepro;
import java.util.List;
/** Android/JVM metadata facade; bounded LRU cache is Kotlin commonMain. */
public final class CoreProContentIndex {
 public enum Type { GAME,VIDEO,AUDIO }
 public static final class Entry {
  public final String id,title,source;public final Type type;
  public Entry(String id,String title,String source,Type type){
   if(!com.postlain.foundation.PortableDomainValidation.validContentId(id))throw new IllegalArgumentException("id");
   if(!com.postlain.foundation.PortableDomainValidation.validContentMetadata(title,source,type==null?null:type.name()))
    throw new IllegalArgumentException("metadata");
   this.id=id;this.title=title;this.source=source;this.type=type;
  }
 }
 private final com.postlain.foundation.PortableContentCache<Entry> cache;
 public CoreProContentIndex(int limit){cache=new com.postlain.foundation.PortableContentCache<>(limit);}
 public synchronized void put(Entry entry){
  if(entry==null)throw new IllegalArgumentException("entry");
  cache.put(entry.id,entry);
 }
 public synchronized Entry get(String id){return cache.get(id);}
 public synchronized int size(){return cache.size();}
 public synchronized List<Entry> snapshot(){return cache.snapshot();}
 public synchronized void clear(){cache.clear();}
}
