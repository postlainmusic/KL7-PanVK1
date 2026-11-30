#!/usr/bin/env python3
"""Checks wiring, not visual RTL or completed translations."""
from pathlib import Path
root=Path("kl7-gpu-system-app")
host=(root/"modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
system=(root/"modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.java").read_text()
bridge=(root/"modules/core/src/main/java/com/postlain/kl7gpusystem/lingua/AndroidLinguaController.java").read_text()
assert 'lingua=new com.postlain.kl7gpusystem.lingua.AndroidLinguaController(this)' in host
assert 'String key="nav."+n.toLowerCase(java.util.Locale.ROOT)' in host
assert "TextView name=cinematicText(L(key)" in host
assert "entry.setContentDescription(L(key))" in host
assert '"Language & Region".equals(category)' in system
assert 'host.L(groupKeys[index])' in system
assert 'host.chooseInterfaceLanguage("vi")' in system
assert 'host.chooseInterfaceLanguage("system")' in system
assert '"interface_language"' in bridge
assert 'putString(KEY, value.language())' in bridge
assert 'ExperiencePreferences.STORAGE_KEY' in bridge
assert 'BundledCatalogs.register(runtime, tag, in)' in bridge
assert 'context.getAssets().open("lingua/"+tag+".json")' in bridge
assert 'Locale.setDefault(' not in bridge
assert 'chooseRegion(String selection)' in host
assert 'lingua.runtime().addListener(' in host
assert 'regional_locale' in bridge
assert 'media_audio_language' in bridge
assert 'media_subtitle_language' in bridge
assert 'new AndroidLinguaPackUpdater(' in bridge
assert 'updater.loadCached()' in bridge
assert 'lingua.startRemoteUpdate()' in host
assert 'lingua.shutdown()' in host
assert 'host::showLanguagePicker' in system
assert 'host::selectRegion' in system
assert 'host.chooseMediaAudio(' in system
assert 'host.chooseMediaSubtitle(' in system
print("LINGUA UI WIRING + REGION/MEDIA PREFERENCES + PERSISTENCE SOURCE GUARDS: PASS")
