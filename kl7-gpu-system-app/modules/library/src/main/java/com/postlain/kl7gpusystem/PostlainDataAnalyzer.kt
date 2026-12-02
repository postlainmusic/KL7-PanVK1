package com.postlain.kl7gpusystem

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.ArrayDeque
import java.util.HashSet
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** Read-only, bounded Android SAF scanner. No copyrighted payloads are exported. */
class PostlainDataAnalyzer {
class Result {
var files: Long = 0L
var bytes: Long = 0L
var completed: Boolean = false
lateinit var output: String
var errors: Int = 0
constructor(files: Long, bytes: Long, completed: Boolean, output: String, errors: Int) {
            this.files=files
this.bytes=bytes
this.completed=completed
this.output=output
this.errors=errors

        }
fun summary(): String {
            return "Files: "+files+"\nIndexed bytes: "+bytes+"\nComplete: "+completed+
                "\nRead errors: "+errors+"\nReport: "+output+
                "\nRPF content and GTA V gameplay have NOT been verified."

        }
}
private class Item {
lateinit var node: DocumentFile
lateinit var path: String
var depth: Int = 0
constructor(node: DocumentFile, path: String, depth: Int) {this.node=node
this.path=path
this.depth=depth
}
}

companion object {
private const val MAX_FILES = 250000
private const val MAX_DEPTH = 24
private const val MAX_REPORT_ENTRIES = 20000
private val MAX_ERRORS: Int = 100
@JvmStatic private fun signedRecognition(rules: JSONObject?, filename: String, magic: ByteArray, read: Int): String? {
        if(rules==null||rules.optInt("schema")!=1)return null

        val patterns: JSONArray? = rules.optJSONArray("signatures")

        if(patterns==null||patterns.length()>128)return null

        for (i in 0 until (patterns.length())){
            val item: JSONObject? = patterns.optJSONObject(i)
if(item==null)continue

            var extension: String = item.optString("extension","").toLowerCase(Locale.ROOT)

            var header: String = item.optString("header","")

            if(extension.length()<2||extension.length()>16||header.length()<1||
               header.length()>4||!filename.toLowerCase(Locale.ROOT).endsWith(extension))continue

            var expected: ByteArray =header.toByteArray(StandardCharsets.US_ASCII)

            if(read<expected.size)continue

            var same: Boolean = true

            for (j in expected.indices)if(magic[j]!=expected[j])same=false

            if(!same)continue

            if(".rpf".equals(extension))return "RPF_HEADER_" + (if (read >= 4) magic[3].toInt().toChar() else '?')

            if(".exe".equals(extension))return "WINDOWS_EXECUTABLE_CANDIDATE"

            return "MODULE_RECOGNIZED"

        }
        return null

    }
@JvmStatic fun scan(context: Context, uri: Uri, gameType: String): Result {
        if(uri==null)throw IllegalArgumentException("Game folder not selected")

        val recognition: JSONObject? = PostlainModuleManager.dataModule(context,"analyzer-rules")

        val root: DocumentFile? = if ("file".equals(uri.scheme, ignoreCase = true)) DocumentFile.fromFile(File(uri.path ?: "")) else DocumentFile.fromTreeUri(context,uri)

        if(root==null||!root.isDirectory()||!root.canRead())
            throw IllegalArgumentException("Folder not readable. Re-grant Storage Access permission.")

        var queue: ArrayDeque<Item> = ArrayDeque<>()

        queue.add(Item(root,"",0))

        var seen: MutableSet<String> = HashSet<>()

        var entries: JSONArray = JSONArray(),problems=JSONArray()

        var types: JSONObject = JSONObject()

        var files: Long = 0L
        var bytes: Long = 0L

        var errors: Int =0

        var complete: Boolean = true

        while(!queue.isEmpty()) {
            var node: Item = queue.removeFirst()

            if(node.depth>MAX_DEPTH){complete=false
continue
}
            var key: String = node.node.getUri().toString()

            if(!seen.add(key)){continue
}
            var children: Array<DocumentFile>

            try{children=node.node.listFiles()
}
            catch (e: RuntimeException){
                errors++

                if(problems.length()<MAX_ERRORS)problems.put(node.path+": "+e.javaClass.simpleName)

                continue

            }
            for (child in children) {
                val name: String? = child.name

                if(name==null||name.isEmpty())continue

                val path: String = if (node.path.isEmpty()) name else node.path + "/" + name

                if(child.isDirectory()) {
                    if(node.depth<MAX_DEPTH)queue.addLast(Item(child,path,node.depth+1))

                    else complete=false

                    continue

                }
                if(!child.isFile())continue

                if(files>=MAX_FILES){complete=false
queue.clear()
break
}
                files++

                var size: Long =Math.max(0,child.length())

                bytes = if (Long.MAX_VALUE - bytes < size) Long.MAX_VALUE else bytes + size

                var signature: String = "OTHER"

                try {
                    val magic = ByteArray(4)
                    var read = 0
                    context.contentResolver.openInputStream(child.uri)?.use { input ->
                        while (read < magic.size) {
                            val count = input.read(magic, read, magic.size - read)
                            if (count <= 0) break
                            read += count
                        }
                    } ?: throw java.io.IOException("No input stream")
                    signature = signedRecognition(recognition, name, magic, read) ?: when {
                        name.endsWith(".rpf", ignoreCase = true) ->
                            if (read >= 3 && magic[0] == 'R'.code.toByte() &&
                                magic[1] == 'P'.code.toByte() && magic[2] == 'F'.code.toByte())
                                "RPF_HEADER_" + (if (read >= 4) magic[3].toInt().toChar() else '?')
                            else "RPF_UNRECOGNIZED"
                        name.endsWith(".dat", ignoreCase = true) -> "METADATA_CANDIDATE"
                        else -> "OTHER"
                    }
                } catch (e: Exception) {
                    signature="READ_ERROR"

                    errors++

                    if(problems.length()<MAX_ERRORS)problems.put(path+": "+e.javaClass.simpleName)

                }
                types.put(signature,types.optLong(signature)+1)

                if(entries.length()<MAX_REPORT_ENTRIES) {
                    var record: JSONObject = JSONObject()

                    record.put("path",path).put("bytes",size).put("signature",signature)

                    entries.put(record)

                }else complete=false

            }
        }
        var report: JSONObject = JSONObject()

        report.put("protocol","postlain-analyzer-report-v1")

        report.put("game","gtav").put("gameType",gameType).put("device","kl7")

        report.put("scanMode","headers").put("filesIndexed",files).put("bytesIndexed",bytes)

        report.put("recognitionRules",PostlainModuleManager.moduleVersion(context,"analyzer-rules"))

        report.put("completed",complete).put("readErrors",errors)

        report.put("signatures",types).put("sampleEntries",entries).put("errors",problems)

        report.put("gameplayVerified",false).put("engineVerified",false)

        report.put("note","Read-only inventory. RPF payload decoding not implemented.")

        val base = if (PostlainStorage.hasAllFilesAccess()) File(PostlainStorage.publicDataPath(),"Analyzer/Reports") else File(context.getExternalFilesDir(null),"Analyzer/Reports")

        if(!base.isDirectory()&&!base.mkdirs())throw java.io.IOException("Cannot create reports directory")

        var target: File = File(base,"gtav-analysis-"+System.currentTimeMillis()+".json")

        var data: ByteArray =report.toString(2).toByteArray(StandardCharsets.UTF_8)

        FileOutputStream(target).use { out ->
            out.write(data)
            out.fd.sync()
        }
        PostlainLogger.info("gtav","DATA_ANALYZER_SCAN",
            "FILES="+files+" BYTES="+bytes+" COMPLETE="+complete+" ERRORS="+errors)

        return Result(files,bytes,complete,target.getAbsolutePath(),errors)

    }
}

}

