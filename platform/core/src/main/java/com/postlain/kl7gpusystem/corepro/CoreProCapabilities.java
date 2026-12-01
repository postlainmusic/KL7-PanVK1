package com.postlain.kl7gpusystem.corepro;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
/** JVM capability snapshots; Kotlin commonMain manages revisions and immutable snapshots. */
public final class CoreProCapabilities {
 public enum Key {
  HOME_ROLE,PACKAGE_INSTALL_REQUEST,NOTIFICATION_PERMISSION,USAGE_ACCESS,
  VULKAN_ADVERTISED,PICTURE_IN_PICTURE,DOCUMENT_TREE_PICKER,
  BACKGROUND_ACTIVITY_LAUNCH,PRIVILEGED_GPU_CONTROL
 }
 public enum Status { AVAILABLE,REQUIRES_CONSENT,RESTRICTED,UNKNOWN }
 public static final class Entry {
  public final Key key;public final Status status;public final String reason;
  public Entry(Key key,Status status,String reason){
   this.key=Objects.requireNonNull(key,"key");
   this.status=Objects.requireNonNull(status,"status");
   this.reason=reason==null?"":reason;
  }
 }
 private final com.postlain.foundation.PortableRevisionedSnapshot<Map<Key,Entry>> state=
     new com.postlain.foundation.PortableRevisionedSnapshot<>(unknown());
 public Map<Key,Entry> snapshot(){return state.snapshot();}
 public synchronized void replace(Map<Key,Entry> update){
  Objects.requireNonNull(update,"update");
  EnumMap<Key,Entry> result=new EnumMap<>(Key.class);
  for(Key key:Key.values()){
   Entry entry=update.get(key);
   if(entry!=null&&entry.key!=key)throw new IllegalArgumentException("Mismatched capability");
   result.put(key,entry==null?new Entry(key,Status.UNKNOWN,"Not probed"):entry);
  }
  state.replace(Collections.unmodifiableMap(result));
 }
 private static Map<Key,Entry> unknown(){
  EnumMap<Key,Entry> map=new EnumMap<>(Key.class);
  for(Key key:Key.values())map.put(key,new Entry(key,Status.UNKNOWN,"Not probed"));
  return Collections.unmodifiableMap(map);
 }
}
