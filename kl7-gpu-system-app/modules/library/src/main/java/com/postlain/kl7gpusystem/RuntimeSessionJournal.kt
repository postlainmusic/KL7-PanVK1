package com.postlain.kl7gpusystem

import android.content.Context
import java.util.UUID

/** A runtime handoff never implies a running game without observed evidence. */
internal object RuntimeSessionJournal {
    private const val FILE = "postlain_runtime_session_v1"
    @JvmStatic fun create(context: Context, kind: String, engine: String): String {
        val id = UUID.randomUUID().toString()
        context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit()
            .putString("id",id).putString("gameType",kind).putString("engine",engine)
            .putString("stage",RuntimeSessionState.Stage.CREATED.name)
            .putLong("updated",System.currentTimeMillis()).apply()
        PostlainLogger.info("runtime","SESSION_CREATED","trace=$id kind=$kind")
        return id
    }
    @JvmStatic fun transition(context: Context, sessionId: String,
                              next: RuntimeSessionState.Stage) {
        val prefs = context.getSharedPreferences(FILE,Context.MODE_PRIVATE)
        if (sessionId != prefs.getString("id","")) {
            PostlainLogger.warn("runtime","SESSION_MISMATCH","Stale session update ignored")
            return
        }
        val from = try { RuntimeSessionState.Stage.valueOf(prefs.getString("stage","CREATED")!!) }
                   catch (_: IllegalArgumentException) { RuntimeSessionState.Stage.CREATED }
        val state = RuntimeSessionState.advance(from,next)
        prefs.edit().putString("stage",state.name).putLong("updated",System.currentTimeMillis()).apply()
        PostlainLogger.info("runtime","SESSION_${state.name}","trace=$sessionId previous=$from")
    }
    @JvmStatic fun failCurrent(context: Context) {
        val id=context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString("id","").orEmpty()
        if (id.isEmpty()) return
        try { transition(context,id,RuntimeSessionState.Stage.FAILED) }
        catch (_: IllegalArgumentException) {}
    }
    @JvmStatic fun summary(context: Context): String {
        val prefs=context.getSharedPreferences(FILE,Context.MODE_PRIVATE)
        if (prefs.getString("id","").isNullOrEmpty()) return "No runtime handoff recorded"
        return when(val stage=prefs.getString("stage","UNKNOWN")) {
            "DISPATCHED" -> "Previous runtime handoff sent · execution not confirmed"
            "FAILED" -> "Previous runtime handoff failed; inspect Logs/Runtime"
            else -> "Last runtime state: $stage (not device-verified)"
        }
    }
}
