package com.postlain.windows;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.io.IOException;

final class WindowsGameDiscovery {
    private WindowsGameDiscovery() {}
    static String identity(WindowsDesktopCatalog.Entry e) {
        return e.source()==WindowsDesktopCatalog.Source.STEAM || e.source()==WindowsDesktopCatalog.Source.EPIC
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
                    String name=value(json,"DisplayName"), id=value(json,"AppName"), install=value(json,"InstallLocation"), executable=value(json,"LaunchExecutable");
                    if(name.isBlank()||name.length()>512||!id.matches("[A-Za-z0-9_-]{1,200}")||install.isBlank()||executable.isBlank())continue;
                    if(Pattern.compile("\"bIsIncompleteInstall\"\\s*:\\s*true",Pattern.CASE_INSENSITIVE).matcher(json).find())continue;
                    Path dir=Path.of(install).toAbsolutePath().normalize(), exe=dir.resolve(executable).normalize();
                    if(!exe.startsWith(dir)||!Files.isRegularFile(exe)||!exe.toString().toLowerCase(Locale.ROOT).endsWith(".exe"))continue;
                    result.add(new WindowsDesktopCatalog.Entry(name,file.toAbsolutePath().normalize(),id,WindowsDesktopCatalog.Source.EPIC));
                }catch(IOException|RuntimeException ignored){}
            }
        }catch(IOException|SecurityException ignored){}
        return result;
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
