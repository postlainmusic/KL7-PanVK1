package com.postlain.kl7gpusystem

internal object RuntimeEngineProtocol {
    const val ACTION="com.postlain.runtime.action.RUN_GAME_V1"
    const val META_VERSION="com.postlain.runtime.PROTOCOL_VERSION"
    const val META_TYPES="com.postlain.runtime.SUPPORTED_GAME_TYPES"
    const val EXTRA_VERSION="com.postlain.runtime.extra.PROTOCOL_VERSION"
    const val EXTRA_TYPE="com.postlain.runtime.extra.GAME_TYPE"
    const val EXTRA_TITLE="com.postlain.runtime.extra.GAME_TITLE"
    const val EXTRA_DRIVER="com.postlain.runtime.extra.PREFERRED_VULKAN_DRIVER"
    const val EXTRA_SESSION_ID="com.postlain.runtime.extra.SESSION_ID"
    const val EXTRA_PROFILE_MODE="com.postlain.runtime.extra.PROFILE_MODE"
    const val EXTRA_PROFILE_REVISION="com.postlain.runtime.extra.PROFILE_REVISION"
    const val EXTRA_RENDER_WIDTH="com.postlain.runtime.extra.RENDER_WIDTH"
    const val EXTRA_RENDER_HEIGHT="com.postlain.runtime.extra.RENDER_HEIGHT"
    const val EXTRA_RENDER_SCALE="com.postlain.runtime.extra.RENDER_SCALE"
    const val EXTRA_TARGET_FPS="com.postlain.runtime.extra.TARGET_FPS"
    const val EXTRA_QUALITY="com.postlain.runtime.extra.QUALITY"
    const val VERSION=1
    @JvmStatic fun mime(type:String?):String?=com.postlain.foundation.PortableGameRuntime.gameMime(type)
    @JvmStatic fun supports(declaredTypes:String?,gameType:String?):Boolean=
        com.postlain.foundation.PortableGameRuntime.supportsTypes(declaredTypes,gameType)
    @JvmStatic fun shareableScheme(scheme:String?):Boolean=
        com.postlain.foundation.PortableGameRuntime.shareableScheme(scheme)
}
