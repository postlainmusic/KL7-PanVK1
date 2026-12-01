package com.postlain.kl7gpusystem;

public final class RuntimeEngineProtocolTest {
    private static void require(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
    public static void main(String[] args){
        require("application/vnd.postlain.game.gta-v-native-data".equals(
            RuntimeEngineProtocol.mime("GTA_V_NATIVE_DATA")),"Native format MIME");
        require("application/vnd.postlain.game.gta-v-windows-data".equals(
            RuntimeEngineProtocol.mime("GTA_V_WINDOWS_DATA")),"Windows format MIME");
        require(RuntimeEngineProtocol.mime("GTA_V_INCOMPLETE")==null,"Incomplete data cannot launch");
        require(RuntimeEngineProtocol.supports("foo,GTA_V_NATIVE_DATA","GTA_V_NATIVE_DATA"),
            "Explicit format support");
        require(!RuntimeEngineProtocol.supports("GTA_V_WINDOWS_DATA","GTA_V_NATIVE_DATA"),
            "Windows engine must not claim native data");
        require(!RuntimeEngineProtocol.supports(null,"GTA_V_NATIVE_DATA"),
            "Undeclared engine rejected");
        require(RuntimeEngineProtocol.shareableScheme("content"),"SAF content allowed");
        require(!RuntimeEngineProtocol.shareableScheme("file"),"Raw file URI rejected");
        require(!RuntimeEngineProtocol.shareableScheme("https"),"Remote URI rejected");
        System.out.println("POSTLAIN RUNTIME V1 contract: PASS");
    }
}
