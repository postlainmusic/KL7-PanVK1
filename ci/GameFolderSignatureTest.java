package com.postlain.kl7gpusystem;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
public final class GameFolderSignatureTest {
    private static Set<String> names(String... values){
        return new HashSet<>(Arrays.asList(values));
    }
    private static void assertGame(GameFolderSignature.Result r,String kind){
        if(r==null||!kind.equals(r.type))throw new AssertionError(kind);
    }
    public static void main(String[] args){
        assertGame(GameFolderSignature.detect(
            names("common.rpf","androida.rpf","other.rpf"),names("update"),
            names(),names(),names("update.rpf")),"GTA_V_NATIVE_DATA");
        assertGame(GameFolderSignature.detect(
            names(),names("game"),names("common.rpf","androida.rpf"),
            names("update"),names("update.rpf")),"GTA_V_NATIVE_DATA");
        assertGame(GameFolderSignature.detect(
            names("gta5.exe","x64a.rpf"),names(),names(),names(),
            names()),"GTA_V_WINDOWS_DATA");
        assertGame(GameFolderSignature.detect(
            names("common.rpf"),names(),names(),names(),names()),
            "GTA_V_INCOMPLETE");
        if(GameFolderSignature.detect(names(),names("gtav"),names(),names(),
            names())!=null)throw new AssertionError("Parent Games folder falsely recognized");
        if(GameFolderSignature.detect(names("random.txt"),names(),names(),
            names(),names())!=null)throw new AssertionError("Random folder falsely recognized");
        System.out.println("POSTLAIN GTA folder layouts, Windows and incomplete data: PASS");
    }
}
