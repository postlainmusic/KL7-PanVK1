package com.postlain.kl7gpusystem.lingua;

import java.text.MessageFormat;
import java.util.*;

/** Portable Unicode/BCP47 message lookup. UI must resolve stable IDs, never reverse-map user content. */
public final class LinguaRuntime {
    public static final String DEFAULT="en";
    private final com.postlain.foundation.PortableCatalogStore catalogs=new com.postlain.foundation.PortableCatalogStore();
    private final com.postlain.foundation.PortableLocaleSession state=
        new com.postlain.foundation.PortableLocaleSession(DEFAULT);
    private final java.util.Set<Listener> listeners=new java.util.concurrent.CopyOnWriteArraySet<>();
    public interface Listener { void onLocaleChanged(String localeTag,long revision); }
    public void addListener(Listener listener){if(listener!=null)listeners.add(listener);}
    public void removeListener(Listener listener){listeners.remove(listener);}
    private void changed(){
        state.notifyChanged();
        notifyListeners();
    }
    private void notifyListeners(){
        long next=state.revision();
        for(Listener listener:listeners)listener.onLocaleChanged(state.selected(),next);
    }

    public static String canonical(String tag){
        if(!com.postlain.foundation.PortableLanguagePolicy.validLocaleTag(tag))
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
        catalogs.register(canonical(tag),validatedEntries(entries),false);
        changed();
    }
    public synchronized void registerBundledMessages(String tag,Map<String,String> entries){
        catalogs.register(canonical(tag),validatedEntries(entries),true);
        changed();
    }
    private static Map<String,String> validatedEntries(Map<String,String> entries){
        if(entries==null)throw new IllegalArgumentException("Missing catalog");
        Map<String,String> copy=new LinkedHashMap<>();
        for(Map.Entry<String,String> e:entries.entrySet()){
            if(!com.postlain.foundation.PortableLanguagePolicy.validCatalogEntry(e.getKey(),e.getValue()))
                throw new IllegalArgumentException("Invalid catalog entry");
            copy.put(e.getKey(),e.getValue());
        }
        return Collections.unmodifiableMap(copy);
    }
    public synchronized java.util.List<String> catalogTags(){
        return java.util.Collections.unmodifiableList(new java.util.ArrayList<>(catalogs.catalogTags()));
    }
    public synchronized boolean hasCatalog(String tag){return catalogs.hasCatalog(canonical(tag));}
    public synchronized void select(String tag){
        String target=canonical(tag);
        if(state.select(target))notifyListeners();
    }
    public synchronized void notifyChanged(){changed();}
    public synchronized boolean hasMessage(String id){
        return catalogs.hasMessage(state.selected(),DEFAULT,id);
    }
    public synchronized String selected(){return state.selected();}
    public synchronized long revision(){return state.revision();}
    public synchronized Locale locale(){return Locale.forLanguageTag(state.selected());}
    public synchronized boolean isRtl(){
        String script=locale().getScript();
        return com.postlain.foundation.PortableLanguagePolicy.isRtl(script,locale().getLanguage());
    }

    public synchronized String text(String id){
        if(id==null)return "";
        Locale loc=locale();
        return catalogs.resolve(state.selected(),loc.getLanguage(),loc.getScript(),id,DEFAULT);
    }
    private String messageFor(String tag,String id){ return catalogs.messageFor(tag,id); }

    /** Deliberately no automatic English-string translation: it corrupts user/game content. */
    @Deprecated public String visible(String literal){return literal==null?"":literal;}

    /** JDK MessageFormat supports numbered placeholders; full ICU plural/select is a later adapter. */
    public synchronized String format(String id,Object... args){
        String pattern=text(id);
        try{return new MessageFormat(pattern,locale()).format(args);}
        catch(IllegalArgumentException broken){
            String fallback=messageFor(DEFAULT,id);
            if(fallback!=null && !fallback.equals(pattern)){
                try{return new MessageFormat(fallback,Locale.ENGLISH).format(args);}
                catch(IllegalArgumentException ignored){}
            }
            return pattern;
        }
    }
}
