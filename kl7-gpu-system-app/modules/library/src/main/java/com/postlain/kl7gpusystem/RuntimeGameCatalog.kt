package com.postlain.kl7gpusystem

import android.app.Activity
import android.content.Intent
import android.content.UriPermission
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.DocumentsContract
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.documentfile.provider.DocumentFile
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import java.util.HashMap
import java.util.HashSet
import java.util.List
import java.util.Locale
import java.util.Map
import java.util.Set


class RuntimeGameCatalog {

private class Game {
lateinit var id: String
lateinit var title: String
lateinit var type: String
lateinit var status: String
lateinit var folder: Uri
constructor(id: String, title: String, type: String, status: String, folder: Uri) {
            this.id=id
this.title=title
this.type=type
this.status=status

            this.folder=folder

        }
}
private class Pending {
lateinit var folder: DocumentFile
var depth: Int = 0
constructor(folder: DocumentFile, depth: Int) {this.folder=folder
this.depth=depth
}
}
companion object {
private val REQUEST_FOLDER: Int = 4928
private val PREFS: String = "postlain_game_folders"
private val KEY: String = "tree_uris"
private val MAX_DEPTH: Int = 4
private val MAX_DIRECTORIES: Int = 1200
private val MAX_GAMES: Int = 200
private val MAX_CHILDREN: Int = 2048
@JvmStatic fun choose(host: FeatureHost): Unit {
        var intent: Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)

        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)

        try{host.startActivityForResult(intent,REQUEST_FOLDER)
}
        catch (error: RuntimeException){host.showInfo("GAME IMPORT",
            host.configText("Android cannot open the folder picker.",
                "Không mở được trình chọn thư mục."))
}
    }
@JvmStatic fun onFolderResult(host: FeatureHost, code: Int, result: Int, data: Intent?): Boolean {
        if(code!=REQUEST_FOLDER)return false

        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true

        val uri: Uri = data.data ?: return true

        var flags: Int =data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION

        if(flags==0){
            host.showInfo("GAME IMPORT","Folder read access was not granted.")

            return true

        }
        try{host.getContentResolver().takePersistableUriPermission(uri,flags)
}
        catch (error: SecurityException){
            host.showInfo("GAME IMPORT","Android did not persist the folder permission.")

            return true

        }
        Thread({
            var failure: String? = null

            try{
                val folder: DocumentFile? = DocumentFile.fromTreeUri(host,uri)

                if(folder==null||!folder.isDirectory()||!folder.canRead())
                    throw IllegalArgumentException("Selected folder is not accessible")

                var saved: MutableSet<String> = HashSet<>(
                    host.getSharedPreferences(PREFS,0).getStringSet(KEY,emptySet()) ?: emptySet())

                saved.add(uri.toString())

                host.getSharedPreferences(PREFS,0).edit().putStringSet(KEY,saved).apply()

            }catch (error: RuntimeException){
                failure=(if (error.getMessage()==null) "Import failed" else error.getMessage())

            }
            val problem = failure

            host.runOnUiThread({
                if(host.isFinishing || host.isDestroyed) return@runOnUiThread

                if(problem!=null)host.showInfo("GAME IMPORT",problem)

                else if("LIBRARY".equals(host.featureTab()))host.showTab("LIBRARY")

            })

        },"Postlain-Game-Import").start()

        return true

    }
@JvmStatic private fun canReadTree(host: FeatureHost, uri: Uri): Boolean {
        for (permission in host.getContentResolver().getPersistedUriPermissions())
            if(permission.isReadPermission()&&uri.equals(permission.getUri()))return true

        return false

    }
@JvmStatic private fun roots(host: FeatureHost): MutableList<DocumentFile> {
        var roots: ArrayList<DocumentFile> = ArrayList<>()

        if(PostlainStorage.hasAllFilesAccess()){
            val games = java.io.File(PostlainStorage.publicPath(),"Games")

            if(games.isDirectory())roots.add(DocumentFile.fromFile(games))

        }else{
            val games = PostlainStorage.folder(host,"Games")

            if(games!=null&&games.isDirectory())roots.add(games)

        }
        val selected: Set<String> = host.getSharedPreferences(PREFS,0)
            .getStringSet(KEY,emptySet()) ?: emptySet()

        for (raw in selected){
            try{
                var uri: Uri = Uri.parse(raw)

                if(PostlainStorage.hasAllFilesAccess()&&
                    "com.android.externalstorage.documents".equals(uri.getAuthority())){
                    var folderId: String = DocumentsContract.getTreeDocumentId(uri)
                        .toLowerCase(Locale.ROOT)

                    if(folderId.equals("primary:postlain_launcher")||
                        folderId.equals("primary:postlain_launcher/games")||
                        folderId.startsWith("primary:postlain_launcher/games/"))continue

                }
                if(!canReadTree(host,uri))continue

                val folder: DocumentFile? = DocumentFile.fromTreeUri(host,uri)

                if(folder!=null&&folder.isDirectory()&&folder.canRead())roots.add(folder)

            }catch (ignored: RuntimeException){}
        }
        return roots

    }
@JvmStatic private fun names(directory: DocumentFile, filesOnly: Boolean): MutableSet<String> {
        var result: MutableSet<String> = HashSet<>()

        if(directory==null||!directory.isDirectory())return result

        var entries: Array<DocumentFile> = directory.listFiles()

        if(entries.size>MAX_CHILDREN)return result

        for (file in entries){
            if(filesOnly&&file.isFile())result.add(GameFolderSignature.lower(file.getName()))

            if(!filesOnly&&file.isDirectory())result.add(GameFolderSignature.lower(file.getName()))

        }
        return result

    }
@JvmStatic private fun recognize(folder: DocumentFile, files: MutableMap<String,DocumentFile>, directories: MutableMap<String,DocumentFile>): Game? {
        val nestedGame: DocumentFile? = directories["game"]

        val directFiles: Set<String> = files.keys

        val directFolders: Set<String> = directories.keys

        val nestedFiles: Set<String> = nestedGame?.let { names(it, true) } ?: emptySet()

        val nestedFolders: Set<String> = nestedGame?.let { names(it, false) } ?: emptySet()

        var update: DocumentFile? = directories["update"]

        if(update==null&&nestedGame!=null){
            for (child in nestedGame.listFiles()){
                if(child.isDirectory()&&
                   "update".equals(GameFolderSignature.lower(child.getName()))){
                    update=child

                    break

                }
            }
        }
        val recognized = GameFolderSignature.detect(
            directFiles,directFolders,nestedFiles,nestedFolders,update?.let { names(it, true) } ?: emptySet())

        return if (recognized == null) null else Game(folder.uri.toString(), recognized.title, recognized.type, recognized.status, folder.uri)

    }
@JvmStatic private fun discover(host: FeatureHost): MutableList<Game> {
        var games: ArrayList<Game> = ArrayList<>()

        var visited: MutableSet<String> = HashSet<>()

        var queue: ArrayList<Pending> = ArrayList<>()

        for (root in roots(host))queue.add(Pending(root,0))

        var position: Int =0

        var scanned: Int =0

        while(position<queue.size()&&scanned<MAX_DIRECTORIES&&games.size()<MAX_GAMES){
            var item: Pending = queue.get(position++)

            var folder: DocumentFile = item.folder

            if(folder==null||!folder.isDirectory()||!folder.canRead())continue

            var key: String = folder.getUri().toString()

            if(!visited.add(key))continue

            scanned++

            var children: Array<DocumentFile>

            try{children=folder.listFiles()
}
            catch (error: RuntimeException){continue
}
            if(children.size>MAX_CHILDREN)continue

            var files: MutableMap<String,DocumentFile> = HashMap<>()

            var dirs: MutableMap<String,DocumentFile> = HashMap<>()

            for (child in children){
                var name: String = GameFolderSignature.lower(child.getName())

                if(child.isDirectory())dirs.put(name,child)

                else if(child.isFile())files.put(name,child)

            }
            val game: Game? = recognize(folder,files,dirs)

            if(game!=null){
                games.add(game)

                continue

            }
            if(item.depth>=MAX_DEPTH)continue

            for (child in dirs.values()){
                var name: String = GameFolderSignature.lower(child.getName())

                if(name.equals("cache")||name.equals("logs")||name.equals("saves")||
                    name.equals("mods")||name.equals("screenshots")||
                    name.equals("updates")||name.equals("drivers"))continue

                queue.add(Pending(child,item.depth+1))

            }
        }
        games.sortBy { it.title.lowercase(Locale.ROOT) }
        return games

    }
@JvmStatic fun mount(host: FeatureHost, grid: GridLayout, cellWidth: Int, cardHeight: Int, gap: Int): Unit {
        Thread({
            var games: MutableList<Game> = discover(host)

            host.runOnUiThread({
                if(host.isDestroyed || host.isFinishing || !grid.isAttachedToWindow) return@runOnUiThread

                for (game in games){
                    if(!game.title.toLowerCase(Locale.ROOT)
                        .contains(host.featureSearch().toLowerCase(Locale.ROOT)))continue

                    var cell: LinearLayout = LinearLayout(host)

                    cell.setOrientation(LinearLayout.VERTICAL)

                    cell.setFocusable(true)

                    cell.setClickable(true)

                    val gp = GridLayout.LayoutParams()

                    gp.width=cellWidth

                    gp.height=cardHeight+host.uy(35f)

                    gp.setMargins(gap/2,host.uy(12f),gap-gap/2,host.uy(13f))

                    grid.addView(cell,gp)

                    var card: FrameLayout = FrameLayout(host)

                    var background: GradientDrawable = GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(0xff294968.toInt(),0xff0a1327.toInt()))

                    background.setCornerRadius(host.ux(22f))

                    card.setBackground(background)

                    cell.addView(card,LinearLayout.LayoutParams(-1,cardHeight))

                    var title: TextView = host.cinematicText(game.title,27f,true)

                    title.setSingleLine(false)

                    title.setMaxLines(3)

                    title.setGravity(Gravity.CENTER)

                    title.setPadding(host.ux(14f),0,host.ux(14f),0)

                    card.addView(title,FrameLayout.LayoutParams(-1,-1))

                    var type: TextView = host.cinematicText("Runtime · "+game.status,16f,false)

                    type.setTextColor(0xffc4d4e8.toInt())

                    type.setEllipsize(android.text.TextUtils.TruncateAt.END)

                    cell.addView(type,LinearLayout.LayoutParams(-1,host.uy(35f)))

                    cell.setOnClickListener({ v -> details(host,game)) }
                    cell.setOnFocusChangeListener({ v,focus ->
                        if(focus)host.cue(0)

                        cell.animate().scaleX(if (focus) 1.055f else 1f)
                            .scaleY(if (focus) 1.055f else 1f)
                            .setDuration(if (host.v3MotionEnabled()) 220L else 0L).start()

                    })

                }
            })

        },"Postlain-Game-Discovery").start()

    }
@JvmStatic private fun details(host: FeatureHost, game: Game): Unit {
        val engines = GameRuntimeBridge.find(host,game.type,game.folder)

        RuntimeGameHub.open(host,game.title,game.type,game.folder,game.status,engines)

    }
}

}

