package com.postlain.kl7gpusystem.corepro;

import android.content.Context;
import android.content.SharedPreferences;

final class AndroidSessionJournal {
    private static final String PREF = "postlain_core_proplus_session";
    private final SharedPreferences preferences;

    AndroidSessionJournal(Context context) {
        preferences = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    CoreProSessionState load() {
        try {
            return CoreProSessionState.restore(preferences.getInt("schema", 0),
                    preferences.getString("view", "HOME"), preferences.getString("consoleTab", "HOME"));
        } catch (ClassCastException invalid) {
            return new CoreProSessionState();
        }
    }

    void save(CoreProSessionState state) {
        preferences.edit().putInt("schema", CoreProSessionState.SCHEMA)
                .putString("view", state.view().name()).putString("consoleTab", state.consoleTab().name()).apply();
    }
}
