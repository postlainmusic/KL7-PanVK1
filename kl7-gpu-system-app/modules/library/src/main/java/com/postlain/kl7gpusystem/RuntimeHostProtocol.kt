package com.postlain.kl7gpusystem

object RuntimeHostProtocol {
    const val VERSION=1
    const val PREPARE=1
    const val RESULT=2
    const val EXTRA_VERSION="protocol"
    const val EXTRA_FOLDER="folder"
    const val EXTRA_GAME_TYPE="gameType"
    const val EXTRA_TRACE="trace"
    const val EXTRA_STATUS="status"
    const val EXTRA_SUMMARY="summary"
    @JvmStatic fun acceptedGameType(kind:String?):Boolean =
        com.postlain.foundation.PortableGameRuntime.acceptedGameType(kind)
}
