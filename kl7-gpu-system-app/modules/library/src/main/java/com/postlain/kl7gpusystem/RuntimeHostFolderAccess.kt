package com.postlain.kl7gpusystem
import android.net.Uri
import java.io.File
import java.io.IOException

/** SAF access or canonical app-managed Games directory only. */
internal object RuntimeHostFolderAccess {
 @JvmStatic fun allowed(folder:Uri?):Boolean {
  if(folder==null)return false
  if(folder.scheme.equals("content",ignoreCase=true))return true
  if(!folder.scheme.equals("file",ignoreCase=true) || !PostlainStorage.hasAllFilesAccess())return false
  val path=folder.path ?: return false
  return try {
   val games=File(PostlainStorage.publicPath(),"Games").canonicalFile
   val target=File(path).canonicalFile
   target.isDirectory && (target==games || target.path.startsWith(games.path+File.separator))
  }catch(_:IOException){false}catch(_:SecurityException){false}
 }
}
