package com.postlain.kl7gpusystem.corepro;
import android.content.Context;
import android.content.SharedPreferences;
/** Stores navigation only, no passwords, watched media URLs or user content. */
final class AndroidSessionJournal {
 private static final String PREF="postlain_core_proplus_session";
 private final SharedPreferences prefs;
 private CoreProSessionState state;
 AndroidSessionJournal(Context context){
  prefs=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);
  state=CoreProSessionState.restore(prefs.getInt("schema",0),
          prefs.getString("view","HOME"),prefs.getString("consoleTab","HOME"));
 }
 synchronized String lastConsoleTab(){return state.consoleTab().name();}
 synchronized void enter(String value){
  CoreProSessionState next=state.enter(CoreProSessionState.safeView(value));
  if(next==state)return;state=next;
  prefs.edit().putInt("schema",CoreProSessionState.SCHEMA)
    .putString("view",state.view().name()).putString("consoleTab",state.consoleTab().name()).apply();
 }
}
