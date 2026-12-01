package com.postlain.windows;

import com.postlain.platform.ExperiencePreferences;
import com.postlain.kl7gpusystem.corepro.CoreProRuntime;
import com.postlain.kl7gpusystem.corepro.CoreProSessionState;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.prefs.Preferences;

final class WindowsAuraHost {
    private final WindowsExperienceStore store;
    private ExperiencePreferences prefs;
    private final LinguaRuntime lingua;
    private final CoreProRuntime runtime;
    private final WindowsDesktopCatalog catalog = new WindowsDesktopCatalog();
    private final WindowsCollection collection;
    private final Preferences local = Preferences.userRoot().node("POSTLAIN/aura");
    private final ExecutorService jobs=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"aura-jobs");t.setDaemon(true);return t;});
    private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"aura-status");t.setDaemon(true);return t;});
    private PrintWriter out;
    private boolean scanning;
    private record TrackedGame(String name,Path executable) {}
    private volatile TrackedGame trackedGame;
    private List<List<String>> lastSnapshot=List.of();
    private volatile boolean ready, restart, foreground=true; private boolean exitRequested;
    private List<WindowsCinema.Video> videos=List.of();
    private List<Path> files=List.of();
    WindowsAuraHost(WindowsExperienceStore s, ExperiencePreferences p, LinguaRuntime l,CoreProRuntime r){runtime=r;store=s;prefs=p;lingua=l;collection=new WindowsCollection(s.collectionPath());}
    static boolean run(WindowsExperienceStore s, ExperiencePreferences p,LinguaRuntime l,CoreProRuntime r){
        WindowsAuraHost host=new WindowsAuraHost(s,p,l,r);
        Process child=null;
        try{
            Path exe=WindowsPlayer.executable();
            child=new ProcessBuilder(exe.toString(),"--shell").redirectError(ProcessBuilder.Redirect.DISCARD).start();
            host.out=new PrintWriter(new OutputStreamWriter(child.getOutputStream(),StandardCharsets.UTF_8),true);
            host.collection.load();
            final Process proc=child;
            host.timer.schedule(()->{if(!host.ready)proc.destroyForcibly();},25,TimeUnit.SECONDS);
            host.timer.scheduleWithFixedDelay(()->{if(host.ready)host.status();},0,2,TimeUnit.SECONDS);
            host.timer.scheduleWithFixedDelay(()->{if(host.ready&&host.foreground)host.jobs.execute(host::scan);},5,5,TimeUnit.MINUTES);
            try(BufferedReader in=new BufferedReader(new InputStreamReader(child.getInputStream(),StandardCharsets.UTF_8))){
                String line;while((line=in.readLine())!=null){
                    if(line.length()>8192)continue;
                    String[] fields=line.split("\\t",-1);
                    if(fields[0].equals("READY")){host.ready=true;host.runtime.foreground();host.runtime.enterView(CoreProSessionState.View.HOME);WindowsExperience.cue("startup");host.jobs.execute(()->{host.snapshot();host.status();host.scan();});continue;}
                    if(fields[0].equals("RESTART")){host.exitRequested=true;host.restart=WindowsUpdater.available();if(host.restart)break;continue;}
                    if(fields[0].equals("CRASH")&&fields.length==3){try{WindowsDiagnostics.rendererCrash(decode(fields[1]),decode(fields[2]));}catch(RuntimeException ignored){}continue;}
                    if(fields[0].equals("EXIT")){host.exitRequested=true;break;}
                    host.jobs.execute(()->host.command(fields));
                }
            }
            if(!child.waitFor(5,TimeUnit.SECONDS))child.destroyForcibly();
            if(host.restart)WindowsUpdater.onExit();
            WindowsDiagnostics.rendererEvent(host.exitRequested?"renderer_closed":host.ready?"renderer_recovery":"renderer_start_failed");
            return host.ready&&host.exitRequested;
        }catch(Exception e){WindowsDiagnostics.rendererEvent("renderer_failed");return host.ready&&host.exitRequested;}
        finally{host.timer.shutdownNow();host.jobs.shutdownNow();if(child!=null&&child.isAlive())child.destroyForcibly();}
    }
    static void verifyBridge() throws Exception {
        Process child=new ProcessBuilder(WindowsPlayer.executable().toString(),"--shell-probe").redirectError(ProcessBuilder.Redirect.DISCARD).start();
        ExecutorService io=Executors.newSingleThreadExecutor();
        try { var verdict=io.submit(()->{try(var reader=new BufferedReader(new InputStreamReader(child.getInputStream(),StandardCharsets.UTF_8));var writer=new PrintWriter(new OutputStreamWriter(child.getOutputStream(),StandardCharsets.UTF_8),true)){
            String line;while((line=reader.readLine())!=null){if(line.equals("READY")){writer.println("BEGIN\t"+encode("en")+"\t"+encode("")+"\t"+encode(true)+"\t"+encode(false)+"\t"+encode(com.postlain.platform.CinemaAvailability.ENABLED));writer.println("GAME\t"+encode("test")+"\t"+encode("Fixture game")+"\t"+encode("STEAM")+"\t"+encode("")+"\t"+encode(true)+"\t"+encode(0));writer.println("END");writer.println("PROBE");}if(line.equals("PROBE_OK"))return true;}return false;}});
           if(!verdict.get(25,TimeUnit.SECONDS)||!child.waitFor(5,TimeUnit.SECONDS)||child.exitValue()!=0)throw new IOException("AURA bridge fixture failed");
        }finally{if(child.isAlive())child.destroyForcibly();io.shutdownNow();}
    }
    private static String encode(Object v){return Base64.getEncoder().encodeToString(String.valueOf(v==null?"":v).getBytes(StandardCharsets.UTF_8));}
    private static String decode(String v){return new String(Base64.getDecoder().decode(v),StandardCharsets.UTF_8);}
    private synchronized void send(String kind,Object... args){out.print(kind);for(Object arg:args){out.print('\t');out.print(encode(arg));}out.println();out.flush();}
    private void status(){var n=WindowsUpdater.notice();send("STATUS",WindowsBuildInfo.label(),n.phase().name(),n.progress(),WindowsUpdater.status(),WindowsUpdater.available(),WindowsDiagnostics.status(),WindowsDiagnostics.enabled());TrackedGame game=trackedGame;if(game!=null){boolean running=ProcessHandle.allProcesses().anyMatch(proc->proc.info().command().map(cmd->cmd.equalsIgnoreCase(game.executable().toString())).orElse(false));send("RUNNING",game.name(),running);}}
    private static String string(Object value){return value==null?"":String.valueOf(value);}
    private void snapshot(){
        List<String> begin=List.of(prefs.language(),local.get("folder",""),string(local.getBoolean("reduced",!WindowsExperience.motion())),string(WindowsExperience.audio()),string(com.postlain.platform.CinemaAvailability.ENABLED));
        var rows=new ArrayList<List<String>>();rows.add(begin);
        for(int i=0;i<collection.entries.size();i++){var e=collection.entries.get(i);rows.add(List.of(WindowsGameDiscovery.identity(e),e.name(),string(e.source()),string(collection.artwork(e)),string(collection.favorite(e)),string(collection.played(e)),string(catalog.confirmedExecutable(e))));}
        if(lastSnapshot.equals(rows))return;
        send("BEGIN",begin.toArray());
        for(int i=1;i<rows.size();i++)send("GAME",rows.get(i).toArray());
        send("SECTIONS",(Object[])com.postlain.platform.DesignContract.sections());send("LAYOUT",com.postlain.experience.ExperienceTokens.REFERENCE_WIDTH,com.postlain.experience.ExperienceTokens.REFERENCE_HEIGHT,com.postlain.experience.ExperienceTokens.NAV_PADDING,com.postlain.experience.ExperienceTokens.NAV_GAP,com.postlain.experience.ExperienceTokens.NAV_TEXT_SIZE,com.postlain.experience.ExperienceTokens.GALLERY_MIN_WIDTH,com.postlain.experience.ExperienceTokens.GALLERY_GAP,com.postlain.experience.ExperienceTokens.GALLERY_MAX_COLUMNS,com.postlain.experience.ExperienceTokens.GALLERY_ASPECT,com.postlain.experience.ExperienceTokens.HOME_CARD_WIDTH,com.postlain.experience.ExperienceTokens.HOME_CARD_HEIGHT);send("END");lastSnapshot=List.copyOf(rows);
    }
    private WindowsDesktopCatalog.Entry entry(String id){for(int i=0;i<collection.entries.size();i++){var e=collection.entries.get(i);if(WindowsGameDiscovery.identity(e).equals(id))return e;}throw new IllegalArgumentException("Unknown game");}
    private void scan(){if(scanning)return;scanning=true;send("SCAN_STATUS","scanning");try{collection.mergeDiscovered(catalog.confirmedGames(),catalog);snapshot();send("SCAN_STATUS","done");}catch(Exception e){send("SCAN_STATUS","failed");}finally{scanning=false;}}
    private void localMetadata(Path x){if(!files.contains(x))return;var info=WindowsLocalMedia.get(x,()->{});if(info==null)return;try{Path root=Path.of(System.getenv().getOrDefault("LOCALAPPDATA",System.getProperty("user.home")),"POSTLAIN","CinemaIndex");String key=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest((x.toAbsolutePath().normalize()+"|"+Files.size(x)+"|"+Files.getLastModifiedTime(x).toMillis()).getBytes(StandardCharsets.UTF_8)));Path image=root.resolve(key+".png");send("LOCAL_META",x.toString(),Files.isRegularFile(image)?image:"",info.label());}catch(Exception ignored){}}
    private void command(String[] f){
      try{
        String v=f.length>1?decode(f[1]):"";
        if(!com.postlain.platform.CinemaAvailability.ENABLED && Set.of("SEARCH","FOLDER","LOCAL_LOAD").contains(f[0]))return;
        switch(f[0]){
         case "SCAN" -> scan();
         case "ADD" -> {collection.add(catalog.userSelected(Path.of(v)));snapshot();}
         case "PLAY" -> {var e=entry(v);catalog.launch(e);collection.markPlayed(e);Path executable=catalog.confirmedExecutable(e);trackedGame=executable==null?null:new TrackedGame(e.name(),executable);if(trackedGame==null)send("RUNNING",e.name(),false);snapshot();send("NOTICE","Game launch requested");}
         case "FAVORITE" -> {collection.toggleFavorite(entry(v));snapshot();}
         case "REMOVE" -> {collection.remove(entry(v));snapshot();}
         case "ART" -> {Path p=Path.of(decode(f[2]));if(!Files.isRegularFile(p)||Files.size(p)>25_000_000)throw new IOException("Invalid artwork");collection.setArtwork(entry(v),p);snapshot();}
         case "SECTION" -> {if(Set.of("HOME","CINEMA","LIBRARY","SYSTEM").contains(v)){runtime.enterView(CoreProSessionState.View.valueOf(v));WindowsDiagnostics.section(v);WindowsExperience.cue("move");}}
         case "BACKGROUND" -> {foreground=false;runtime.background();}
         case "FOREGROUND" -> {foreground=true;runtime.foreground();}
         case "AUDIO" -> WindowsExperience.setAudio(v.equals("true"));
         case "CUE" -> {if(Set.of("move","select","back").contains(v))WindowsExperience.cue(v);}
         case "CORE" -> send("CORE",runtime.diagnosticReport());
         case "LANGUAGE" -> {if(!Set.of("system","en","vi").contains(v))break;prefs=prefs.withLanguage(v);store.save(prefs);prefs.applyLanguage(lingua,Locale.getDefault().toLanguageTag());snapshot();}
         case "CHECK" -> WindowsUpdater.checkNow(()->{});
         case "DIAG" -> WindowsDiagnostics.sendConsented();
         case "DIAG_OFF" -> WindowsDiagnostics.disable();
         case "SEARCH" -> {if(v.length()>90)throw new IOException("Maximum 90 characters");String cat=f.length>2?decode(f[2]):"Explore";String region=Locale.getDefault().getCountry();if(!region.matches("[A-Z]{2}"))region="VN";videos=WindowsCinema.search(v,cat,region);send("VIDEO_BEGIN");for(var x:videos)send("VIDEO",x.id(),x.title(),x.channel(),x.duration(),"https://i.ytimg.com/vi/"+x.id()+"/mqdefault.jpg");send("VIDEO_END");}
         case "FOLDER" -> {files=catalog.videoFiles(Path.of(v));local.put("folder",v);send("LOCAL_BEGIN");for(Path x:files){var info=WindowsLocalMedia.get(x,()->jobs.execute(()->localMetadata(x)));send("LOCAL",x.toString(),x.getFileName().toString(),"",info==null?"":info.label());if(info!=null)jobs.execute(()->localMetadata(x));}send("LOCAL_END");}
         case "MOTION" -> local.putBoolean("reduced",v.equals("true"));
         case "LOCAL_LOAD" -> {String folder=local.get("folder","");if(!folder.isBlank()) command(new String[]{"FOLDER",encode(folder)});}
         default -> {}
        }
      }catch(Exception e){send("NOTICE","Operation failed: "+e.getClass().getSimpleName());}
    }
}
