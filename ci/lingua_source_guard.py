#!/usr/bin/env python3
"""Kotlin-era Lingua source guards for navigation, persistence and locale."""
from pathlib import Path

root = Path('kl7-gpu-system-app')
host = (root / 'modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.kt').read_text()
system = (root / 'modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.kt').read_text()
bridge = (root / 'modules/android-host/src/main/java/com/postlain/kl7gpusystem/lingua/AndroidLinguaController.kt').read_text()

for token in (
    'AndroidLinguaController(this)',
    'val key = "nav." + section.lowercase(Locale.ROOT)',
    'entry.contentDescription = L(key)',
    'arrayListOf("system")',
    'lingua.runtime().catalogTags()',
    'chooseInterfaceLanguage(codes[index])',
    'lingua.startRemoteUpdate()', 'lingua.shutdown()',
    'fun chooseRegion(selection: String)',
):
    assert token in host, f'Missing Kotlin host Lingua contract: {token}'

for token in (
    'LANGUAGE("language.title")', 'host.L(section.label)',
    'host::showLanguagePicker', 'region.getDisplayCountry(ui)',
    'host.showSystemChoices(',
):
    assert token in system, f'Missing Kotlin SYSTEM Lingua contract: {token}'
for hidden in ('host::selectRegion', 'host::chooseMediaAudio', 'host::chooseMediaSubtitle'):
    assert hidden not in system, 'Suspended media or region selector enabled'

for token in (
    '"interface_language"', 'ExperiencePreferences.STORAGE_KEY',
    '.putString(KEY, value.language()).apply()',
    'context.assets.open("lingua/$tag.json")',
    'BundledCatalogs.registerSystemMessages(runtime, tag, it)',
    '"regional_locale"', '"media_audio_language"', '"media_subtitle_language"',
    'AndroidLinguaPackUpdater(app, this, preferences)',
    'updater.loadCached()', 'fun startRemoteUpdate()', 'fun shutdown()',
    'fun syncPlatformLocale(initial: Boolean)', 'it.systemLocales',
):
    assert token in bridge, f'Missing Kotlin Lingua adapter contract: {token}'
assert 'Locale.setDefault(' not in bridge, 'Global locale mutation prohibited'
print('LINGUA KOTLIN UI, SYSTEM LOCALE, PERSISTENCE, MEDIA POLICY: PASS')
