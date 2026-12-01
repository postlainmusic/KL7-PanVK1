package com.postlain.kl7gpusystem;

import java.util.Locale;
import java.util.Set;

final class GameFolderSignature {
    private GameFolderSignature(){}

    static final class Result {
        final String title;
        final String type;
        final String status;
        Result(String title,String type,String status){
            this.title=title;
            this.type=type;
            this.status=status;
        }
    }

    static Result detect(Set<String> directFiles,Set<String> directFolders,
                         Set<String> gameFiles,Set<String> gameFolders,
                         Set<String> updateFiles){
        boolean directCommon=directFiles.contains("common.rpf");
        boolean directAndroid=directFiles.contains("androida.rpf");
        boolean nestedCommon=gameFiles.contains("common.rpf");
        boolean nestedAndroid=gameFiles.contains("androida.rpf");
        boolean directNative=directCommon&&directAndroid;
        boolean nestedNative=nestedCommon&&nestedAndroid;
        if(directNative||nestedNative){
            return new Result("Grand Theft Auto V","GTA_V_NATIVE_DATA",
                updateFiles.contains("update.rpf")?
                    "DATA DETECTED · ENGINE REQUIRED":
                    "DATA DETECTED · UPDATE NOT FOUND");
        }
        boolean windowsExecutable=directFiles.contains("gta5.exe")||
            directFiles.contains("playgtav.exe");
        boolean windowsPackages=directFiles.contains("x64a.rpf")||
            directFolders.contains("x64");
        if(windowsExecutable&&windowsPackages){
            return new Result("Grand Theft Auto V","GTA_V_WINDOWS_DATA",
                "WINDOWS RUNTIME REQUIRED");
        }
        boolean nativeFragment=directCommon||directAndroid||
            nestedCommon||nestedAndroid;
        if(nativeFragment){
            return new Result("Grand Theft Auto V · incomplete","GTA_V_INCOMPLETE",
                "GAME FILES MISSING");
        }
        return null;
    }

    static String lower(String name){
        return name==null?"":name.toLowerCase(Locale.ROOT);
    }
}
