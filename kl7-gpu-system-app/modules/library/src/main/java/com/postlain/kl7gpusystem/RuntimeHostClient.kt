package com.postlain.kl7gpusystem

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import java.util.UUID
import java.util.function.Consumer

/** Bounded IPC: a native-process preflight is not evidence of playable GTA V. */
internal object RuntimeHostClient {
    @JvmStatic
    fun prepare(host: FeatureHost, folder: Uri, type: String, callback: Consumer<String>) {
        Session(host, folder, type, callback).start()
    }

    private class Session(
        private val host: FeatureHost,
        private val folder: Uri,
        private val type: String,
        private val callback: Consumer<String>
    ) : ServiceConnection {
        private val handler = Handler(Looper.getMainLooper())
        private var bound = false
        private var finished = false
        private val timeout = Runnable { finish("POSTLAIN runtime host timed out. See Logs/Runtime.") }

        fun start() {
            if (!RuntimeHostFolderAccess.allowed(folder)) {
                finish("Select a permitted GTA V folder using SAF or POSTLAIN/Games.")
                return
            }
            val intent = Intent().setClassName(host.packageName, "com.postlain.kl7gpusystem.PostlainRuntimeService")
            try {
                bound = host.bindService(intent, this, Context.BIND_AUTO_CREATE)
                if (!bound) {
                    finish("Android could not bind the POSTLAIN runtime process.")
                    return
                }
                handler.postDelayed(timeout, 12000L)
            } catch (failure: RuntimeException) {
                PostlainLogger.error("runtime", "IPC_BIND_FAILED", failure)
                finish("Runtime IPC bind failed: " + failure.javaClass.simpleName)
            }
        }

        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (finished || service == null) return
            try {
                val receiver = Messenger(service)
                val reply = Messenger(Handler(Looper.getMainLooper()) { message ->
                    if (message.what == RuntimeHostProtocol.RESULT) {
                        val data = message.data
                        val status = data.getString(RuntimeHostProtocol.EXTRA_STATUS, "INVALID_REPLY")
                        val summary = data.getString(RuntimeHostProtocol.EXTRA_SUMMARY, "No runtime details.")
                        PostlainLogger.info("runtime", "HOST_RECEIPT", "status=$status")
                        finish(summary)
                    }
                    true
                })
                val request = Message.obtain(null, RuntimeHostProtocol.PREPARE)
                request.data = Bundle().apply {
                    putInt(RuntimeHostProtocol.EXTRA_VERSION, RuntimeHostProtocol.VERSION)
                    putString(RuntimeHostProtocol.EXTRA_GAME_TYPE, type)
                    putString(RuntimeHostProtocol.EXTRA_FOLDER, folder.toString())
                    putString(RuntimeHostProtocol.EXTRA_TRACE, UUID.randomUUID().toString())
                }
                request.replyTo = reply
                receiver.send(request)
            } catch (failure: Exception) {
                if (failure !is RemoteException && failure !is RuntimeException) throw failure
                PostlainLogger.error("runtime", "HOST_REQUEST_FAILED", failure)
                finish("POSTLAIN runtime process could not reply: " + failure.javaClass.simpleName)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            finish("POSTLAIN runtime host disconnected; see Logs/Runtime.")
        }

        private fun finish(message: String) {
            if (finished) return
            finished = true
            handler.removeCallbacks(timeout)
            if (bound) try {
                host.unbindService(this)
            } catch (_: RuntimeException) { }
            if (!host.isFinishing && !host.isDestroyed) callback.accept(message)
        }
    }
}
