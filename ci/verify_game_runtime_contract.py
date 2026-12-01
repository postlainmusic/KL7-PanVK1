#!/usr/bin/env python3
from pathlib import Path
import subprocess
import tempfile

base=Path("kl7-gpu-system-app")
prefix=base/"modules/library/src/main/java/com/postlain/kl7gpusystem"
catalog=(prefix/"RuntimeGameCatalog.java").read_text()
hub=(prefix/"RuntimeGameHub.java").read_text()
signature=(prefix/"GameFolderSignature.java").read_text()
library=(prefix/"LibraryScreen.java").read_text()
activity=(base/"app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
gradle=(base/"modules/library/build.gradle.kts").read_text()
assert "ACTION_OPEN_DOCUMENT_TREE" in catalog
assert "takePersistableUriPermission" in catalog
assert "getPersistedUriPermissions" in catalog
assert "PostlainStorage.publicPath()" in catalog
assert 'new java.io.File(PostlainStorage.publicPath(),"Games")' in catalog
assert "MAX_DEPTH=4" in catalog and "MAX_DIRECTORIES=1200" in catalog
assert "GameFolderSignature.detect(" in catalog
assert "DocumentFile.fromTreeUri" in catalog and "DocumentFile.fromFile" in catalog
assert 'new Thread(' in catalog and "runOnUiThread" in catalog
assert "WINDOWS RUNTIME REQUIRED" in signature
assert "ENGINE REQUIRED" in signature
assert "DexClassLoader" not in catalog and "System.load(" not in catalog
protocolBridge=(prefix/"GameRuntimeBridge.java").read_text()
manifest=(base/"app/src/main/AndroidManifest.xml").read_text()
assert 'com.thegwchr.fuzzy' not in protocolBridge
assert 'android:name="com.thegwchr.fuzzy.GTAVNativeActivity"' in manifest
assert 'GTA_NATIVE_COMPANION' not in protocolBridge
assert 'GameRuntimeBridge.openCompanion(host)' not in catalog
assert "GameRuntimeBridge.find(host,game.type,game.folder)" in catalog
assert 'GameRuntimeBridge.launch(host,title,type,folder,engines.get(0))' in hub
assert 'RuntimePersonalImporter.launch(host,folder,type)' in hub
assert 'OPEN SYSTEM DIAGNOSTICS' in hub
assert "RuntimeGameHub.open(host,game.title,game.type,game.folder,game.status,engines)" in catalog
assert "System.load(" not in protocolBridge and "DexClassLoader" not in protocolBridge
assert "FLAG_GRANT_READ_URI_PERMISSION" in protocolBridge
assert "RuntimeGameCatalog.choose(host)" in library
assert "RuntimeGameCatalog.mount(host,grid,cellW,cardH,geometry.gap)" in library
assert "RuntimeGameCatalog.mount(host,page)" not in library
assert "RuntimeGameCatalog.onFolderResult(this,requestCode,resultCode,data)" in activity
assert 'androidx.documentfile:documentfile:1.1.0' in gradle
with tempfile.TemporaryDirectory(prefix="postlain-game-signatures-") as temp:
    subprocess.run(["javac","-d",temp,str(prefix/"GameFolderSignature.java"),
                    "ci/GameFolderSignatureTest.java"],check=True)
    subprocess.run(["java","-cp",temp,
                    "com.postlain.kl7gpusystem.GameFolderSignatureTest"],check=True)

protocol=(prefix/"RuntimeEngineProtocol.java").read_text()
bridge=(prefix/"GameRuntimeBridge.java").read_text()
gpu=(prefix/"RuntimeGpuProbe.java").read_text()
manifest=(base/"app/src/main/AndroidManifest.xml").read_text()
assert 'static String mime(String type)' in protocol
assert 'GTA_V_NATIVE_DATA' in protocol and 'GTA_V_WINDOWS_DATA' in protocol
assert 'RUN_GAME_V1' in protocol and 'SUPPORTED_GAME_TYPES' in protocol
assert 'queryIntentActivities' in bridge and 'GET_META_DATA' in bridge
assert 'META_VERSION' in bridge and 'RuntimeEngineProtocol.supports(' in bridge
assert 'MATCH_DEFAULT_ONLY' in bridge and 'activity.exported' in bridge
assert 'FLAG_GRANT_READ_URI_PERMISSION' in bridge and 'ClipData.newUri' in bridge
assert 'RuntimeDriverQualification.select(' in bridge
assert 'System.load(' not in bridge and 'DexClassLoader' not in bridge
assert 'FEATURE_VULKAN_HARDWARE_VERSION' in gpu
assert 'Actual render, driver compatibility and FPS: NOT TESTED.' in gpu
assert 'host.compactPanel(' not in catalog
assert 'GameRuntimeBridge.find(host,game.type,game.folder)' in catalog
assert 'GameRuntimeBridge.launch(host,title,type,folder,engines.get(0))' in hub
assert 'com.postlain.runtime.action.RUN_GAME_V1' in manifest
with tempfile.TemporaryDirectory(prefix="postlain-runtime-v1-") as temp:
    subprocess.run(["javac","-d",temp,str(prefix/"RuntimeEngineProtocol.java"),
                    "ci/RuntimeEngineProtocolTest.java"],check=True)
    subprocess.run(["java","-cp",temp,
                    "com.postlain.kl7gpusystem.RuntimeEngineProtocolTest"],check=True)

print("POSTLAIN smart folder discovery and unified Library contract: PASS")

# BIG UPDATE: fail-closed driver selection, KL7 performance hints and cloud catalog.
profiles=prefix/"GtaRuntimeProfile.java"
qualification=prefix/"RuntimeDriverQualification.java"
assert 'TECNO_KL7' in profiles.read_text()
assert 'PANVK_UNQUALIFIED_NO_DEVICE_EVIDENCE' in qualification.read_text()
assert 'EXTRA_SESSION_ID' in protocol
assert 'EXTRA_PROFILE_MODE' in protocol and 'EXTRA_RENDER_SCALE' in protocol
assert 'RuntimeSettingsStore.current(host,type,folder)' in bridge
assert 'RuntimeDriverQualification.select(' in bridge
assert 'postlain-runtime-catalog-v1' in Path("services/runtime-catalog-worker/src/index.mjs").read_text()
with tempfile.TemporaryDirectory(prefix="postlain-bigupdate-runtime-") as temp:
    subprocess.run(["javac","-d",temp,str(profiles),str(qualification),
                    "ci/BigUpdateRuntimeTest.java"],check=True)
    subprocess.run(["java","-cp",temp,
                    "com.postlain.kl7gpusystem.BigUpdateRuntimeTest"],check=True)
subprocess.run(["node","ci/test_runtime_catalog_worker.mjs"],check=True)

# BIG UPDATE: persistent editable profiles and read-only Cloudflare advisory integration.
settings=(prefix/"RuntimeSettingsStore.java").read_text()
cloud=(prefix/"RuntimeCloudCatalog.java").read_text()
catalog=(prefix/"RuntimeGameCatalog.java").read_text()
bridge=(prefix/"GameRuntimeBridge.java").read_text()
assert "postlain_runtime_hints_v1" in settings
assert 'RuntimeSettingsStore.current(host,type,folder)' in bridge
assert 'RuntimeSettingsStore.nextMode(host,type,folder)' in hub
assert 'RuntimeSettingsStore.nextScale(host,type,folder)' in hub
assert 'RuntimeCloudCatalog' in cloud
assert 'postlain-runtime-catalog.postlain-music.workers.dev' in cloud
assert '"gameplayVerified"' in cloud and '"executableUpdatesAllowed"' in cloud
assert "System.load(" not in cloud and "DexClassLoader" not in cloud

# BIG UPDATE: bounded internal game data preflight and evidence-first session lifecycle.
preflight=(prefix/"GameDataPreflight.java").read_text()
journal=(prefix/"RuntimeSessionJournal.java").read_text()
lifecycle=(prefix/"RuntimeSessionState.java").read_text()
catalog=(prefix/"RuntimeGameCatalog.java").read_text()
bridge=(prefix/"GameRuntimeBridge.java").read_text()
assert 'openInputStream(f.getUri())' in preflight and 'new byte[4]' in preflight
assert 'NOT VERIFIED' in preflight and 'NOT TESTED BY THIS CHECK' in preflight
assert 'GameDataPreflight.examine(host,folder,type)' in hub
assert 'RuntimeSessionJournal.create(host,type,engine.packageName)' in bridge
assert 'RuntimeSessionJournal.transition(host,session,RuntimeSessionState.Stage.DISPATCHED)' in bridge
assert 'RuntimeSessionJournal.failCurrent(host)' in bridge
assert 'RUNNING' in lifecycle and 'DISPATCHED' in lifecycle
with tempfile.TemporaryDirectory(prefix="postlain-runtime-lifecycle-") as temp:
    subprocess.run(["javac","-d",temp,str(prefix/"RuntimeSessionState.java"),
                    "ci/RuntimeSessionStateTest.java"],check=True)
    subprocess.run(["java","-cp",temp,
                    "com.postlain.kl7gpusystem.RuntimeSessionStateTest"],check=True)

# BIG UPDATE GPU driver inventory and Vulkan compressed texture capability reporting.
inventory=(prefix/"RuntimeDriverInventory.java").read_text()
native=Path("kl7-gpu-system-app/app/src/main/cpp/native-lib.cpp").read_text()
catalog=(prefix/"RuntimeGameCatalog.java").read_text()
assert 'libvulkan_panfrost.so' in inventory and 'SHA-256' in inventory
assert 'ZipFile' in inventory and '256L * 1024L * 1024L' in inventory
assert 'static String inspect(Context context)' in inventory
assert 'Java_com_postlain_kl7gpusystem_ConsoleHost_nativeSystemReport' in native
assert 'VkPhysicalDeviceFeatures features{}' in native
assert 'vkGetPhysicalDeviceFormatProperties' in native
for fmt in ('VK_FORMAT_BC1_RGBA_UNORM_BLOCK','VK_FORMAT_BC3_UNORM_BLOCK',
            'VK_FORMAT_BC5_UNORM_BLOCK','VK_FORMAT_BC7_UNORM_BLOCK',
            'VK_FORMAT_ETC2_R8G8B8A8_UNORM_BLOCK','VK_FORMAT_ASTC_4x4_UNORM_BLOCK'):
    assert fmt in native

# BIG UPDATE: internal process IPC protocol and zero-false-positive execution status.
hostProtocol=(prefix/"RuntimeHostProtocol.java").read_text()
hostClient=(prefix/"RuntimeHostClient.java").read_text()
hostService=Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/PostlainRuntimeService.java").read_text()
manifest=Path("kl7-gpu-system-app/app/src/main/AndroidManifest.xml").read_text()
assert "android:process=\":postlain_runtime\"" in manifest
assert 'android:exported="false"' in manifest
assert "new HandlerThread(" in hostService and "RuntimeHostProtocol.PREPARE" in hostService
assert 'DATA_READY_EXECUTABLE_MISSING' in hostService
assert 'PERSONAL IMPORT READY (UNVERIFIED)' in hostService
assert "Context.BIND_AUTO_CREATE" in hostClient and "postDelayed(timeout,12000)" in hostClient
assert 'RuntimeHostClient' in hostClient

# BIG UPDATE: private runtime process may access app-owned public Games with all-files grant.
internalFolder=(prefix/"RuntimeHostFolderAccess.java").read_text()
assert 'PostlainStorage.hasAllFilesAccess()' in internalFolder
assert 'getCanonicalFile()' in internalFolder
assert 'games.getPath()+File.separator' in internalFolder
assert "RuntimeHostFolderAccess.allowed(folder)" in hostClient
assert "RuntimeHostFolderAccess.allowed(uri)" in hostService
assert 'RuntimeEngineProtocol.shareableScheme' in bridge

# BIG UPDATE: per-folder, path-private and backward-compatible GTA profile identities.
identity=(prefix/"RuntimeSettingsIdentity.java").read_text()
settings=(prefix/"RuntimeSettingsStore.java").read_text()
assert "MessageDigest.getInstance(\"SHA-256\")" in identity
assert 'RuntimeSettingsIdentity.key(type,folder.toString())' in settings
assert 'RuntimeSettingsIdentity.legacyPrefix(type)' in settings
assert 'RuntimeSettingsStore.current(host,type,folder)' in hub
assert 'RuntimeSettingsStore.current(host,type,folder)' in bridge
with tempfile.TemporaryDirectory(prefix="postlain-game-preference-") as temp:
    subprocess.run(["javac","-d",temp,str(prefix/"RuntimeSettingsIdentity.java"),
                    "ci/RuntimeSettingsIdentityTest.java"],check=True)
    subprocess.run(["java","-cp",temp,
                    "com.postlain.kl7gpusystem.RuntimeSettingsIdentityTest"],check=True)

# BIG UPDATE: the private runtime process probes real stock Vulkan through app-owned JNI.
hostService=Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/PostlainRuntimeService.java").read_text()
native=Path("kl7-gpu-system-app/app/src/main/cpp/native-lib.cpp").read_text()
assert 'System.loadLibrary("kl7probe")' in hostService
assert 'nativeGpuReport()' in hostService
assert 'PostlainLogger.captureReport("gpu","RUNTIME_HOST_GPU",nativeReport)' in hostService
assert 'Stock Vulkan instance: ' in hostService and 'GPU enumerated: ' in hostService
assert 'Java_com_postlain_kl7gpusystem_PostlainRuntimeService_nativeGpuReport' in native

# BIG UPDATE: full-canvas, controller-first GTA V hub, no developer-debug popup.
hub=(prefix/'RuntimeGameHub.java').read_text()
assert 'host.featureOverlayHost().addView(canvas' in hub
assert 'host.compactPanel(' not in hub
assert 'TextView play=host.v3Action("▶  PLAY",canPlay)' in hub and 'GameRuntimeBridge.launch' in hub
assert 'OPEN SYSTEM DIAGNOSTICS' in hub
assert 'host.v3Action(' in hub
assert 'RuntimeGameHub.open(' in catalog

# KL7 model aliases must be derived consistently for local settings and catalog.
assert 'forDeviceIdentifiers(' in profiles.read_text()
assert 'forAndroid(requestedMode)' in settings
assert 'RuntimeSettingsStore.forAndroid(GtaRuntimeProfile.Mode.ADAPTIVE)' in cloud

# Personal APK import is local-only, archive-validated and never downloads/executables.
importer=(prefix/"RuntimePersonalImporter.java").read_text()
activity=(base/"app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
assert "ACTION_OPEN_DOCUMENT" in importer
assert "ZipFile" in importer and "MAX_APK" in importer and "MAX_ENTRY" in importer
assert 'new File(host.getNoBackupFilesDir(),"runtime-import")' in importer
assert '"executableReady",false' in importer and '"nativeActivityBootstrap",true' in importer
assert 'System.load(' not in importer and 'DexClassLoader' not in importer
assert 'RuntimePersonalImporter.onResult(this,requestCode,resultCode,data)' in activity
assert 'RuntimePersonalImporter.pick(host)' in hub

# Controller input must be consumed by the Game Hub instead of global tabs.
hostCode=Path("kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
assert 'overlayHost.getTag() instanceof Runnable' in hostCode
assert 'KEYCODE_BUTTON_L1' in hostCode and 'KEYCODE_BUTTON_R1' in hostCode
assert 'host.featureOverlayHost().setTag((Runnable)this::close)' in hub
assert 'host.featureOverlayHost().setTag(null)' in hub

# GTA Hub is inset between persistent console header/footer.
assert 'contentArea.topMargin=py(80)' in hub
assert 'contentArea.bottomMargin=py(68)' in hub

# Personal imported engine must match the exact audited APK and 64-bit ARM ELF.
assert 'AUDITED_APK_SHA256' in importer
assert '40e574286ea7123302807cc7989b66d980943df25861e5db28a780216daaab14' in importer
assert 'header[4]!=2||header[5]!=1' in importer
assert '(header[18]&0xff)!=183' in importer
assert 'archive.getEntry("AndroidManifest.xml")' in importer

# Automatic runtime/catalog diagnostics are not exposed as debug buttons in the Game Hub.
assert 'RuntimeHostClient.prepare(host,folder,type,reply->' in hub
assert 'RuntimeCloudCatalog.check(host,result->' in hub
assert 'CHECK PACKAGED PANVK DRIVER' not in hub
assert 'SCAN STOCK VULKAN TEXTURE FORMATS' not in hub

# Original 7 library bytes are staged strictly in app-private read-only nativeDir.
assert 'new File(folder,"native")' in importer
assert 'temp.setReadOnly()' in importer
assert 'temp.renameTo(destination)' in importer
assert 'file.canWrite()' in importer
assert 'System.load(' not in importer

# NativeActivity is a real Android input/Surface lifecycle rather than a fake runtime.
factory=Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/PostlainComponentFactory.java").read_text()
application=Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/PostlainApplication.java").read_text()
assert 'com.thegwchr.fuzzy.GTAVNativeActivity' in factory
assert 'super.instantiateActivity(runtime,name,intent)' in factory
assert 'new DexClassLoader(source(info).getAbsolutePath()' in factory
assert 'super.instantiateActivity(runtime,name,intent)' in factory
assert 'android.app.lib_name' in manifest and 'ANativeActivity_onCreate' in manifest
assert 'android:process=":postlain_runtime"' in manifest
assert 'com.thegwchr.fuzzy.GTAVNativeActivity' in manifest
assert 'RuntimePersonalImporter.launch(host,folder,type)' in hub

# Real NativeActivity receives user-provided APK assets using public API 30 loader.
assert 'ResourcesProvider.loadFromApk(descriptor)' in application
assert 'getResources().addLoaders(personalResources)' in application
assert 'personalResources.addProvider(personalProvider)' in application

# Avoid Android FileUriExposedException when launching the isolated NativeActivity.
assert 'intent.setClipData(android.content.ClipData.newUri(' in importer
assert 'com.postlain.runtime.GAME_FOLDER_PATH' in importer
assert 'intent.setData(gameFolder);' in importer

# Relative GTA native filesystem access is scoped to a validated POSTLAIN/Games path.
pathBridge=Path("kl7-gpu-system-app/app/src/main/cpp/postlain_runtime_path.cpp").read_text()
cmake=Path("kl7-gpu-system-app/app/src/main/cpp/CMakeLists.txt").read_text()
assert 'PostlainNativePath.configure(root.getAbsolutePath())' in factory
assert 'postlain_runtime_path SHARED postlain_runtime_path.cpp' in cmake
assert 'Java_com_postlain_kl7gpusystem_PostlainNativePath_nativeConfigureGameRoot' in pathBridge
assert 'chdir(path)' in pathBridge
assert '"file".equalsIgnoreCase(folder.getScheme())' in hub

# Exact original Java Activity comes from the user-owned DEX, not a rewritten stub.
factory=Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/PostlainComponentFactory.java").read_text()
application=Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/PostlainApplication.java").read_text()
assert 'android:appComponentFactory=".PostlainComponentFactory"' in manifest
assert 'instantiateClassLoader(ClassLoader cl,ApplicationInfo info)' in factory
assert 'com.thegwchr.fuzzy.GTAVNativeActivity' in factory
assert 'RuntimeHostFolderAccess.allowed(' in factory
assert not Path("kl7-gpu-system-app/app/src/main/java/com/thegwchr/fuzzy/GTAVNativeActivity.java").exists()

# Import original GTA V art to private storage; display it automatically without redistribution.
assert 'assets/t2/flat-art/michael.webp' in importer
assert 'assets/t2/img/gtav-title.png' in importer
assert 'runtime-import/artwork/michael.webp' in hub

# The user-provided NGLauncher AndroidManifest.xml identifies ngtr as
# NativeActivity entry; libgtav.so is an internal game engine dependency.
assert 'android.app.lib_name" android:value="ngtr"' in manifest
assert 'new File(libs,"libngtr.so").isFile()' in factory

# Original GTA Java/native process is distinct from POSTLAIN diagnostic service.
assert 'android:process=":game"' in manifest
assert 'android:configChanges="keyboardHidden|navigation|orientation|screenLayout|uiMode|screenSize|smallestScreenSize|density"' in manifest
assert 'currentProcess.equals(getPackageName()+":game")' in application
