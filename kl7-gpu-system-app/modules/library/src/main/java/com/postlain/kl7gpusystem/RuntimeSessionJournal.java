package com.postlain.kl7gpusystem;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.UUID;

/** Tracks lifecycle of POSTLAIN requests; a handoff alone is never marked RUNNING. */
final class RuntimeSessionJournal {
    private static final String FILE="postlain_runtime_session_v1";
    private RuntimeSessionJournal(){}

    static String create(Context context, String kind, String engine) {
        String id=UUID.randomUUID().toString();
        SharedPreferences p=context.getSharedPreferences(FILE,Context.MODE_PRIVATE);
        p.edit().putString("id",id)
            .putString("gameType",kind)
            .putString("engine",engine)
            .putString("stage",RuntimeSessionState.Stage.CREATED.name())
            .putLong("updated",System.currentTimeMillis()).apply();
        PostlainLogger.info("runtime","SESSION_CREATED","trace="+id+" kind="+kind);
        return id;
    }

    static void transition(Context context, String sessionId, RuntimeSessionState.Stage next) {
        SharedPreferences p=context.getSharedPreferences(FILE,Context.MODE_PRIVATE);
        if (!sessionId.equals(p.getString("id",""))) {
            PostlainLogger.warn("runtime","SESSION_MISMATCH","Stale session update ignored");
            return;
        }
        RuntimeSessionState.Stage from;
        try { from=RuntimeSessionState.Stage.valueOf(p.getString("stage","CREATED")); }
        catch(IllegalArgumentException invalid) { from=RuntimeSessionState.Stage.CREATED; }
        RuntimeSessionState.Stage state=RuntimeSessionState.advance(from,next);
        p.edit().putString("stage",state.name())
            .putLong("updated",System.currentTimeMillis()).apply();
        PostlainLogger.info("runtime","SESSION_"+state.name(),"trace="+sessionId+" previous="+from);
    }

    static void failCurrent(Context context) {
        SharedPreferences p=context.getSharedPreferences(FILE,Context.MODE_PRIVATE);
        String id=p.getString("id","");
        if(id.isEmpty())return;
        try { transition(context,id,RuntimeSessionState.Stage.FAILED); }
        catch(IllegalArgumentException ignored) { }
    }

    static String summary(Context context) {
        SharedPreferences p=context.getSharedPreferences(FILE,Context.MODE_PRIVATE);
        String id=p.getString("id","");
        if (id.isEmpty()) return "No runtime handoff recorded";
        String stage=p.getString("stage","UNKNOWN");
        if ("DISPATCHED".equals(stage))
            return "Previous runtime handoff sent · execution not confirmed";
        if ("FAILED".equals(stage)) return "Previous runtime handoff failed; inspect Logs/Runtime";
        return "Last runtime state: "+stage+" (not device-verified)";
    }
}
