package com.postlain.windows;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.io.IOException;

final class WindowsGameDiscovery {
    private WindowsGameDiscovery() {}
    static String identity(WindowsDesktopCatalog.Entry e) {
        return e.source()==WindowsDesktopCatalog.Source.STEAM || e.source()==WindowsDesktopCatalog.Source.EPIC || e.source()==WindowsDesktopCatalog.Source.GOG
            ? e.source().name()+":"+e.steamAppId().toLowerCase(Locale.ROOT)
            : "path:"+e.path().toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT);
    }
    static List<WindowsDesktopCatalog.Entry> epicGames() {
        String data=System.getenv("PROGRAMDATA");
        return data==null ? List.of() : epicGames(Path.of(data,"Epic","EpicGamesLauncher","Data","Manifests"));
    }
    static List<WindowsDesktopCatalog.Entry> epicGames(Path root) {
        List<WindowsDesktopCatalog.Entry> result=new ArrayList<>();
        if(!Files.isDirectory(root))return result;
        try(var files=Files.newDirectoryStream(root,"*.item")) {
            for(Path file:files) {
                if(result.size()>=250)break;
                try {
                    if(Files.size(file)>1_000_000)continue;
                    String json=Files.readString(file);
                    String name=value(json,"DisplayName"), id=value(json,"AppName");
                    if(name.isBlank()||name.length()>512||!id.matches("[A-Za-z0-9_-]{1,200}")||epicExecutable(file,id)==null)continue;
                    result.add(new WindowsDesktopCatalog.Entry(name,file.toAbsolutePath().normalize(),id,WindowsDesktopCatalog.Source.EPIC));
                }catch(IOException|RuntimeException ignored){}
            }
        }catch(IOException|SecurityException ignored){}
        return result;
    }

    static Path epicExecutable(Path manifest,String appId) {
        try {
            if(!Files.isRegularFile(manifest)||Files.size(manifest)>1_000_000)return null;
            String json=Files.readString(manifest);
            if(!Objects.equals(appId,value(json,"AppName"))||Pattern.compile("\"bIsIncompleteInstall\"\\s*:\\s*true",Pattern.CASE_INSENSITIVE).matcher(json).find())return null;
            String install=value(json,"InstallLocation"), executable=value(json,"LaunchExecutable");
            if(install.isBlank()||executable.isBlank())return null;
            Path dir=Path.of(install).toAbsolutePath().normalize(), exe=dir.resolve(executable).normalize();
            return exe.startsWith(dir)&&Files.isRegularFile(exe)&&exe.toString().toLowerCase(Locale.ROOT).endsWith(".exe")?exe:null;
        }catch(IOException|RuntimeException ignored){return null;}
    }

    static Path steamRegistryRoot() {
        Process process=null;
        try {
            process=new ProcessBuilder("reg.exe","query","HKCU\\Software\\Valve\\Steam","/v","SteamPath").redirectErrorStream(true).start();
            final Process child=process;
            var output=java.util.concurrent.CompletableFuture.supplyAsync(()->{
                try(var input=child.getInputStream()){return input.readNBytes(8193);}catch(IOException e){return new byte[0];}
            });
            if(!process.waitFor(3,java.util.concurrent.TimeUnit.SECONDS))return null;
            byte[] bytes=output.get(1,java.util.concurrent.TimeUnit.SECONDS);
            if(process.exitValue()!=0||bytes.length>8192)return null;
            return parseSteamRegistry(new String(bytes,java.nio.charset.Charset.defaultCharset()));
        } catch(Exception ignored){return null;}finally{if(process!=null&&process.isAlive())process.destroyForcibly();}
    }
    static Path parseSteamRegistry(String output){
        for(String line:output.split("\\R")){
            Matcher matcher=Pattern.compile("(?i)^\\s*SteamPath\\s+REG_SZ\\s+(.+)$").matcher(line);
            if(matcher.find())try{Path root=Path.of(matcher.group(1).strip()).toAbsolutePath().normalize();if(Files.isRegularFile(root.resolve("steam.exe"))&&Files.isDirectory(root.resolve("steamapps")))return root;}catch(RuntimeException ignored){}
        }
        return null;
    }
    static List<WindowsDesktopCatalog.Entry> gogGames() {
        List<WindowsDesktopCatalog.Entry> result=new ArrayList<>();
        for(String key:List.of("HKLM\\SOFTWARE\\WOW6432Node\\GOG.com\\Games","HKLM\\SOFTWARE\\GOG.com\\Games","HKCU\\SOFTWARE\\GOG.com\\Games")){
            Process process=null;
            try{
                process=new ProcessBuilder("reg.exe","query",key,"/s").redirectErrorStream(true).start();
                final Process child=process;
                var output=java.util.concurrent.CompletableFuture.supplyAsync(()->{
                    try(var input=child.getInputStream()){return input.readNBytes(1_000_001);}catch(IOException e){return new byte[0];}
                });
                if(!process.waitFor(4,java.util.concurrent.TimeUnit.SECONDS)){process.destroyForcibly();continue;}
                byte[] bytes=output.get(1,java.util.concurrent.TimeUnit.SECONDS);
                if(process.exitValue()==0&&bytes.length<=1_000_000)result.addAll(parseGog(new String(bytes,java.nio.charset.Charset.defaultCharset())));
            }catch(Exception ignored){}finally{if(process!=null&&process.isAlive())process.destroyForcibly();}
        }
        return result;
    }
    static List<WindowsDesktopCatalog.Entry> parseGog(String output){
        List<WindowsDesktopCatalog.Entry> games=new ArrayList<>();
        Map<String,String> fields=new HashMap<>();
        String id="";
        for(String line:(output+"\nHKEY_END").split("\\R")){
            String trimmed=line.strip();
            if(trimmed.startsWith("HKEY_")){
                addGog(games,id,fields);fields.clear();
                int slash=trimmed.lastIndexOf('\\');id=slash<0?"":trimmed.substring(slash+1);
            }else{
                Matcher m=Pattern.compile("(?i)^\\s*(gameName|path|exe|gameID)\\s+REG_(?:SZ|EXPAND_SZ)\\s+(.+)$").matcher(line);
                if(m.find())fields.put(m.group(1).toLowerCase(Locale.ROOT),m.group(2).strip());
            }
        }
        return games;
    }
    private static void addGog(List<WindowsDesktopCatalog.Entry> games,String id,Map<String,String> fields){
        try{
            id=fields.getOrDefault("gameid",id);
            String name=fields.getOrDefault("gamename","");
            if(!id.matches("[0-9]{1,20}")||name.isBlank()||name.length()>512||!fields.containsKey("path")||!fields.containsKey("exe"))return;
            Path root=Path.of(fields.get("path")).toAbsolutePath().normalize();
            Path exe=root.resolve(fields.get("exe")).normalize();
            if(exe.startsWith(root)&&Files.isRegularFile(exe)&&exe.toString().toLowerCase(Locale.ROOT).endsWith(".exe"))
              games.add(new WindowsDesktopCatalog.Entry(name,exe,id,WindowsDesktopCatalog.Source.GOG));
        }catch(RuntimeException ignored){}
    }
    private static String value(String json,String key) {
        Matcher m=Pattern.compile("\""+Pattern.quote(key)+"\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").matcher(json);
        if(!m.find())return "";
        String raw=m.group(1); StringBuilder out=new StringBuilder();
        for(int i=0;i<raw.length();i++){
            char c=raw.charAt(i);if(c!='\\'){out.append(c);continue;}
            if(++i>=raw.length())return "";
            char next=raw.charAt(i);
            if(next=='u'&&i+4<raw.length()){try{out.append((char)Integer.parseInt(raw.substring(i+1,i+5),16));i+=4;}catch(NumberFormatException e){return "";}}
            else if(next=='\\'||next=='"'||next=='/')out.append(next);
            else return "";
        }
        return out.toString();
    }
}
