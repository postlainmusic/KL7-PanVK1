package com.postlain.kl7gpusystem

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException

/** Isolated runtime data preflight; never executes GTA V binaries. */
class PostlainRuntimeService : Service() {
    companion object {
        private val GPU_PROBE_AVAILABLE: Boolean = try {
            System.loadLibrary("kl7probe")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
        @JvmStatic private external fun nativeGpuReport(): String
    }

    private var thread: HandlerThread? = null
    private var messenger: Messenger? = null

    override fun onCreate() {
        super.onCreate()
        PostlainLogger.initialize(this)
        val worker = HandlerThread("POSTLAIN-Runtime-Process")
        worker.start()
        thread = worker
        messenger = Messenger(Handler(worker.looper) { dispatch(it) })
        PostlainLogger.info("runtime", "HOST_BOOT", "process pid=" + Process.myPid())
    }

    override fun onBind(intent: Intent?): IBinder? = messenger?.binder

    private fun dispatch(request: Message): Boolean {
        if (request.what != RuntimeHostProtocol.PREPARE) return true
        val data = request.data
        val result = Bundle()
        result.putInt(RuntimeHostProtocol.EXTRA_VERSION, RuntimeHostProtocol.VERSION)
        var status = "INVALID_REQUEST"
        var summary = "Missing or unsupported runtime request."
        val trace = data?.getString(RuntimeHostProtocol.EXTRA_TRACE, "") ?: ""
        val type = data?.getString(RuntimeHostProtocol.EXTRA_GAME_TYPE, "") ?: ""
        val folder = data?.getString(RuntimeHostProtocol.EXTRA_FOLDER, "") ?: ""
        try {
            val uri = Uri.parse(folder)
            if (data != null &&
                data.getInt(RuntimeHostProtocol.EXTRA_VERSION, -1) == RuntimeHostProtocol.VERSION &&
                RuntimeHostProtocol.acceptedGameType(type) &&
                RuntimeHostFolderAccess.allowed(uri) &&
                trace.matches(Regex("[a-fA-F0-9-]{36}"))) {
                val check = GameDataPreflight.examine(this, uri, type)
                val personalReady = RuntimePersonalImporter.imported(this)
                status = if (!check.complete) "GAME_DATA_INCOMPLETE"
                    else if (personalReady) "PERSONAL_NATIVE_BOOTSTRAP_READY"
                    else "DATA_READY_EXECUTABLE_MISSING"
                var gpuStatus = "Stock Vulkan in isolated runtime: UNVERIFIED"
                if (GPU_PROBE_AVAILABLE) {
                    try {
                        val report = nativeGpuReport()
                        PostlainLogger.captureReport("gpu", "RUNTIME_HOST_GPU", report)
                        val instance = report.contains("vkCreateInstance: 0")
                        val gpu = report.contains("GPU: ")
                        gpuStatus = "Stock Vulkan instance: " + if (instance) "PASS" else "NOT VERIFIED"
                        gpuStatus += " · GPU enumerated: " + if (gpu) "YES" else "NO"
                    } catch (failure: Throwable) {
                        gpuStatus = "Stock Vulkan runtime probe failed: " + failure.javaClass.simpleName
                        PostlainLogger.error("gpu", "RUNTIME_GPU_PROBE_FAILED", failure)
                    }
                } else PostlainLogger.warn("gpu", "RUNTIME_GPU_LIBRARY", "JNI probe unavailable")
                summary = "POSTLAIN isolated runtime host is responsive.\n" +
                    "Process: ${Process.myPid()}\n" + check.summary + "\n" +
                    (if (personalReady) "GTA V native backend: PERSONAL IMPORT READY (UNVERIFIED)\n"
                        else "GTA V native backend: NOT IMPORTED\n") +
                    gpuStatus + "\nDriver gameplay qualification: NOT VERIFIED"
            }
        } catch (failure: RuntimeException) {
            status = "PREFLIGHT_FAILED"
            summary = "Runtime host preflight: " + failure.javaClass.simpleName
            PostlainLogger.error("runtime", "HOST_PREFLIGHT_FAILED", failure)
        }
        result.putString(RuntimeHostProtocol.EXTRA_STATUS, status)
        result.putString(RuntimeHostProtocol.EXTRA_SUMMARY, summary)
        PostlainLogger.info("runtime", "HOST_REPLY", "trace=$trace status=$status")
        request.replyTo?.let { receiver ->
            val answer = Message.obtain(null, RuntimeHostProtocol.RESULT)
            answer.data = result
            try {
                receiver.send(answer)
            } catch (failure: RemoteException) {
                PostlainLogger.error("runtime", "HOST_REPLY_FAILED", failure)
            }
        }
        return true
    }

    override fun onDestroy() {
        PostlainLogger.info("runtime", "HOST_STOP", "Runtime host process stopping")
        thread?.quitSafely()
        super.onDestroy()
    }
}
