package com.postlain.kl7gpusystem.lingua;

import java.text.MessageFormat;
import java.util.*;

/** Portable Unicode/BCP47 message lookup. UI must resolve stable IDs, never reverse-map user content. */
public final class LinguaRuntime {
    public static final String DEFAULT="en";
    private final Map<String,Map<String,String>> catalogs=new LinkedHashMap<>();
    private String selected=DEFAULT;
    private long revision;
    private final java.util.Set<Listener> listeners=new java.util.concurrent.CopyOnWriteArraySet<>();
    public interface Listener { void onLocaleChanged(String localeTag,long revision); }
    public void addListener(Listener listener){if(listener!=null)listeners.add(listener);}
    public void removeListener(Listener listener){listeners.remove(listener);}
    private void changed(){
        long next=++revision;
        for(Listener listener:listeners)listener.onLocaleChanged(selected,next);
    }

    public static String canonical(String tag){
        if(tag==null || tag.length()>128 || !tag.matches("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*"))
            throw new IllegalArgumentException("Invalid BCP47 tag");
        try {
            Locale locale=new Locale.Builder().setLanguageTag(tag).build();
            if(locale.getLanguage().length()<2 || "und".equals(locale.getLanguage()))
                throw new IllegalArgumentException("Missing language");
            return locale.toLanguageTag();
        } catch(IllformedLocaleException invalid) {
            throw new IllegalArgumentException("Ill-formed BCP47 tag",invalid);
        }
    }

    public synchronized void register(String tag,Map<String,String> entries){
        tag=canonical(tag);
        if(entries==null)throw new IllegalArgumentException("Missing catalog");
        Map<String,String> copy=new LinkedHashMap<>();
        for(Map.Entry<String,String> e:entries.entrySet()){
            if(e.getKey()==null || !e.getKey().matches("[a-z][a-z0-9]*(?:[._][a-z0-9]+)*") ||
                e.getValue()==null || e.getValue().trim().isEmpty() ||
                e.getValue().length()>8192 || e.getValue().matches("(?s).*[\\u202a-\\u202e\\u2066-\\u2069].*"))
                throw new IllegalArgumentException("Invalid catalog entry");
            copy.put(e.getKey(),e.getValue());
        }
        catalogs.put(tag,Collections.unmodifiableMap(copy));
        changed();
    }
    public synchronized java.util.List<String> catalogTags(){
        java.util.ArrayList<String> tags=new java.util.ArrayList<>(catalogs.keySet());
        java.util.Collections.sort(tags);
        return java.util.Collections.unmodifiableList(tags);
    }
    public synchronized boolean hasCatalog(String tag){return catalogs.containsKey(canonical(tag));}
    public synchronized void select(String tag){
        String target=canonical(tag);
        if(!selected.equals(target)){selected=target;changed();}
    }
    public synchronized void notifyChanged(){changed();}
    public synchronized boolean hasMessage(String id){
        Map<String,String> exact=catalogs.get(selected);
        if(exact!=null&&exact.containsKey(id))return true;
        return catalogs.get(DEFAULT)!=null&&catalogs.get(DEFAULT).containsKey(id);
    }
    public synchronized String selected(){return selected;}
    public synchronized long revision(){return revision;}
    public synchronized Locale locale(){return Locale.forLanguageTag(selected);}
    public synchronized boolean isRtl(){
        String script=locale().getScript();
        if(!script.isEmpty())return java.util.Set.of("Arab","Hebr","Thaa","Nkoo","Adlm","Syrc","Rohg").contains(script);
        return java.util.Set.of("ar","he","fa","ur","ps","dv","yi","sd").contains(locale().getLanguage());
    }

    public synchronized String text(String id){
        if(id==null)return "";
        Map<String,String> exact=catalogs.get(selected);
        if(exact!=null && exact.containsKey(id))return exact.get(id);
        Locale loc=locale();
        String script=loc.getScript();
        if(!script.isEmpty()){
            String key=loc.getLanguage()+"-"+script;
            Map<String,String> byScript=catalogs.get(key);
            if(byScript!=null && byScript.containsKey(id))return byScript.get(id);
        }
        Map<String,String> byLanguage=catalogs.get(loc.getLanguage());
        if(byLanguage!=null && byLanguage.containsKey(id))return byLanguage.get(id);
        Map<String,String> english=catalogs.get(DEFAULT);
        return english==null?id:english.getOrDefault(id,id);
    }

    /** Deliberately no automatic English-string translation: it corrupts user/game content. */
    @Deprecated public String visible(String literal){return literal==null?"":literal;}

    /** JDK MessageFormat supports numbered placeholders; full ICU plural/select is a later adapter. */
    public synchronized String format(String id,Object... args){
        String pattern=text(id);
        try{return new MessageFormat(pattern,locale()).format(args);}
        catch(IllegalArgumentException broken){
            Map<String,String> english=catalogs.get(DEFAULT);
            String fallback=english==null?null:english.get(id);
            if(fallback!=null && !fallback.equals(pattern)){
                try{return new MessageFormat(fallback,Locale.ENGLISH).format(args);}
                catch(IllegalArgumentException ignored){}
            }
            return pattern;
        }
    }
}
