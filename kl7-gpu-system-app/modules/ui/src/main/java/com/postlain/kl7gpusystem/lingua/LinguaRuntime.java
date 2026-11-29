package com.postlain.kl7gpusystem.lingua;
import java.text.MessageFormat;
import java.util.*;
/** Immutable catalog snapshots. Stable IDs, BCP47 fallback, no Android dependency or global Locale mutation. */
public final class LinguaRuntime {
 public static final String DEFAULT="en";
 private final Map<String,Map<String,String>> catalogs=new LinkedHashMap<>();
 private String selected=DEFAULT; private long revision;
 public static String canonical(String input){
  if(input==null||input.length()>128||!input.matches("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*"))throw new IllegalArgumentException("BCP47");
  Locale l=Locale.forLanguageTag(input);
  if(l.getLanguage().length()<2)throw new IllegalArgumentException("language");
  return l.toLanguageTag();
 }
 public synchronized void register(String tag,Map<String,String> entries){
  tag=canonical(tag);if(entries==null)throw new IllegalArgumentException("catalog");
  Map<String,String> copy=new LinkedHashMap<>();
  for(Map.Entry<String,String> e:entries.entrySet()){
   if(e.getKey()==null||!e.getKey().matches("[a-z][a-z0-9]*(?:[._][a-z0-9]+)*")||e.getValue()==null||e.getValue().isEmpty())
    throw new IllegalArgumentException("entry");
   copy.put(e.getKey(),e.getValue());
  }
  catalogs.put(tag,Collections.unmodifiableMap(copy));revision++;
 }
 public synchronized boolean hasCatalog(String tag){return catalogs.containsKey(canonical(tag));}
 public synchronized void select(String tag){selected=canonical(tag);revision++;}
 public synchronized String selected(){return selected;}
 public synchronized long revision(){return revision;}
 public synchronized Locale locale(){return Locale.forLanguageTag(selected);}
 public synchronized String text(String id){
  if(id==null)return "";
  Map<String,String> exact=catalogs.get(selected);
  if(exact!=null&&exact.containsKey(id))return exact.get(id);
  Locale l=locale();
  if(!l.getScript().isEmpty()){
   Map<String,String> script=catalogs.get(l.getLanguage()+"-"+l.getScript());
   if(script!=null&&script.containsKey(id))return script.get(id);
  }
  Map<String,String> language=catalogs.get(l.getLanguage());
  if(language!=null&&language.containsKey(id))return language.get(id);
  Map<String,String> english=catalogs.get(DEFAULT);
  return english==null?id:english.getOrDefault(id,id);
 }
 /** Migration bridge; translating user/game data or using translations as identifiers is forbidden. */
 public synchronized String visible(String literal){
  if(literal==null)return "";
  Map<String,String> english=catalogs.get(DEFAULT);
  if(english!=null)for(Map.Entry<String,String> e:english.entrySet())
   if(e.getValue().equals(literal))return text(e.getKey());
  return literal;
 }
 public synchronized String format(String id,Object... args){return new MessageFormat(text(id),locale()).format(args);}
}
