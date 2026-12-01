package com.postlain.kl7gpusystem;

/** Private versioned Android IPC between the Launcher UI and runtime process. */
public final class RuntimeHostProtocol {
    public static final int VERSION=1;
    public static final int PREPARE=1;
    public static final int RESULT=2;
    public static final String EXTRA_VERSION="protocol";
    public static final String EXTRA_FOLDER="folder";
    public static final String EXTRA_GAME_TYPE="gameType";
    public static final String EXTRA_TRACE="trace";
    public static final String EXTRA_STATUS="status";
    public static final String EXTRA_SUMMARY="summary";
    private RuntimeHostProtocol(){}
    public static boolean acceptedGameType(String kind){
        return "GTA_V_NATIVE_DATA".equals(kind)||"GTA_V_WINDOWS_DATA".equals(kind);
    }
}
