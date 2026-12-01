package com.postlain.kl7gpusystem;

import java.util.Locale;

/** Public non-root runtime handoff contract. No private engine code is loaded. */
final class RuntimeEngineProtocol {
    static final String ACTION="com.postlain.runtime.action.RUN_GAME_V1";
    static final String META_VERSION="com.postlain.runtime.PROTOCOL_VERSION";
    static final String META_TYPES="com.postlain.runtime.SUPPORTED_GAME_TYPES";
    static final String EXTRA_VERSION="com.postlain.runtime.extra.PROTOCOL_VERSION";
    static final String EXTRA_TYPE="com.postlain.runtime.extra.GAME_TYPE";
    static final String EXTRA_TITLE="com.postlain.runtime.extra.GAME_TITLE";
    static final String EXTRA_DRIVER="com.postlain.runtime.extra.PREFERRED_VULKAN_DRIVER";
    static final String EXTRA_SESSION_ID="com.postlain.runtime.extra.SESSION_ID";
    static final String EXTRA_PROFILE_MODE="com.postlain.runtime.extra.PROFILE_MODE";
    static final String EXTRA_PROFILE_REVISION="com.postlain.runtime.extra.PROFILE_REVISION";
    static final String EXTRA_RENDER_WIDTH="com.postlain.runtime.extra.RENDER_WIDTH";
    static final String EXTRA_RENDER_HEIGHT="com.postlain.runtime.extra.RENDER_HEIGHT";
    static final String EXTRA_RENDER_SCALE="com.postlain.runtime.extra.RENDER_SCALE";
    static final String EXTRA_TARGET_FPS="com.postlain.runtime.extra.TARGET_FPS";
    static final String EXTRA_QUALITY="com.postlain.runtime.extra.QUALITY";
    static final int VERSION=1;

    private RuntimeEngineProtocol(){}

    static String mime(String type){
        if("GTA_V_NATIVE_DATA".equals(type))
            return "application/vnd.postlain.game.gta-v-native-data";
        if("GTA_V_WINDOWS_DATA".equals(type))
            return "application/vnd.postlain.game.gta-v-windows-data";
        return null;
    }

    static boolean supports(String declaredTypes,String gameType){
        if(mime(gameType)==null||declaredTypes==null)return false;
        for(String token:declaredTypes.split(",")){
            if(gameType.equals(token.trim().toUpperCase(Locale.ROOT)))return true;
        }
        return false;
    }

    static boolean shareableScheme(String scheme){
        return "content".equalsIgnoreCase(scheme);
    }
}
