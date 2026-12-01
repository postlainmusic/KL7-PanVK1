#!/usr/bin/env python3
from pathlib import Path

root=Path("kl7-gpu-system-app")
storage=(root/"modules/storage/src/main/java/com/postlain/kl7gpusystem/PostlainStorage.java").read_text()
host=(root/"modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
adapter=(root/"app/src/main/java/com/postlain/kl7gpusystem/AppFeaturePort.java").read_text()
port=(root/"modules/android-host/src/main/java/com/postlain/kl7gpusystem/CoreFeaturePort.java").read_text()
manifest=(root/"app/src/main/AndroidManifest.xml").read_text()

assert 'android.permission.MANAGE_EXTERNAL_STORAGE' in manifest
assert 'new File(Environment.getExternalStorageDirectory(),NAME)' in storage
assert 'public static final String NAME="POSTLAIN_LAUNCHER"' in storage
assert 'Environment.isExternalStorageManager()' in storage
assert 'Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION' in storage
assert 'Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION' in storage
assert 'Intent.ACTION_OPEN_DOCUMENT_TREE' in storage
assert 'takePersistableUriPermission(uri,flags)' in storage
assert 'features().storageResume()' in host
assert 'PostlainStorage.onResume(host)' in adapter
assert 'void storageResume();' in port
assert 'features().storageFirstRun()' in host
assert 'PostlainStorage.firstRun(host)' in adapter
assert 'void storageFirstRun();' in port
assert 'features().storageResult(requestCode,resultCode,data)' in host
assert 'PostlainStorage.result(host,request,result,data)' in adapter
assert 'boolean storageResult(int requestCode, int resultCode, Intent data);' in port
assert 'private static boolean ensurePublicFolders()' in storage
assert 'directory.mkdirs()' in storage and 'folder.mkdirs()' in storage
assert 'public static void onResume(Context c)' in storage
assert 'root!=null&&root.isDirectory()&&root.canWrite()' in storage
assert 'getPersistedUriPermissions()' in storage
for name in ["Analyzer","Artwork","Backups","Cache","Cinema","Config","Drivers",
             "Languages","Logs","Manifests","Media","Mods","Modules","Music",
             "Profiles","Runtimes","Saves","Screenshots","Themes","Updates"]:
    assert '"'+name+'"' in storage, name
assert 'deleteRecursive' not in storage and 'deleteOnExit' not in storage
assert 'SCHEMA_MARKER=".postlain-storage-v2"' in storage
assert 'publicDataPath()' in storage and 'new File(publicPath(),"launcherdata")' in storage
assert 'if("Games".equals(entry.getName())||"launcherdata".equals(entry.getName()))continue;' in storage
assert 'Protected Games path encountered' in storage
assert 'Files.isSymbolicLink' in storage
assert 'migrateSharedStorage(directory)' in storage
assert '"Games".equals(name)' in storage
assert 'MANAGE_EXTERNAL_STORAGE' not in host
print("POSTLAIN exact shared-storage root, permission gate, directory repair and SAF fallback: PASS")
