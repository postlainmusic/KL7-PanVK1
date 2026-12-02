package com.postlain.kl7gpusystem.corepro
import android.content.Context

/** Session persistence is host-only; navigation state is owned by KMP. */
internal class AndroidSessionJournal(context: Context) {
    private val preferences=context.getSharedPreferences("postlain_core_proplus_session",Context.MODE_PRIVATE)
    fun load(): CoreProSessionState =
        try {
            CoreProSessionState.restore(preferences.getInt("schema",0),
                preferences.getString("view","HOME"),preferences.getString("consoleTab","HOME"))
        } catch (_: ClassCastException) { CoreProSessionState() }
    fun save(state: CoreProSessionState) {
        preferences.edit().putInt("schema",CoreProSessionState.SCHEMA)
            .putString("view",state.view().name)
            .putString("consoleTab",state.consoleTab().name).apply()
    }
}
