package com.postlain.kl7gpusystem

import android.content.Context
import android.os.Environment
import android.os.Build
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.*

/** POSTLAIN-owned, non-root diagnostic journal; never reads other applications' logs. */
class PostlainLogger {
private constructor() {}
companion object {
private val MAX_LOG: Long = 1024L*1024L, MAX_QUEUE=2L*1024L*1024L
private @JvmField val LOCK: Any = Object()
private @JvmField val IO: ExecutorService = Executors.newSingleThreadExecutor(r->{
        Thread t=Thread(r,"POSTLAIN-LogWriter");t.setDaemon(true);return t;
    })
@Volatile private lateinit var app: Context
@Volatile private var initialized: Boolean = false
@Volatile private var storageFailure: String = ""
@JvmStatic public fun initialize(context: Context): Unit {
        if(initialized)return

        synchronized(LOCK){if(initialized)return
app=context.getApplicationContext()
initialized=true
}
        info("launcher","BOOT","POSTLAIN application initialized")

        syncPublic()

    }
@JvmStatic private fun sanitize(value: String, max: Int): String {
        if(value==null)return ""

        var text: String = value.replace('\n',' ').replace('\r',' ')

        text=text.replaceAll("(?i)Bearer\\s+[A-Za-z0-9._-]+","Bearer [REDACTED]")

        text=text.replaceAll("(?i)(authorization|password|token|secret|api[_-]?key)\\s*[:=]\\s*[^\\s,]+","$1=[REDACTED]")

        text=text.replaceAll("(?i)(/storage/emulated/0|/data/user/0|/data/data)/[^\\s,]+","[LOCAL_PATH]")

        text=text.replaceAll("[\\p{Cntrl}]"," ")

        return (if (text.length()<=max) text else text.substring(0),max)

    }
@JvmStatic private fun component(name: String): String {
        var result: String = (if (name==null) "launcher" else name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]"),"")

        return result.isEmpty()?"launcher":result.substring(0,Math.min(result.length(),24))

    }
@JvmStatic private fun stack(failure: Throwable): String {
        if(failure==null)return "unknown"

        var result: StringBuilder = StringBuilder(failure.getClass().getName())

        var trace: Array<StackTraceElement> = failure.getStackTrace()

        for (i in 0 until (Math.min(5,trace.length))){
            var f: StackTraceElement = trace[i]

            result.append(" | ").append(f.getClassName()).append('.')
                .append(f.getMethodName()).append(':').append(f.getLineNumber())

        }
        return sanitize(result.toString(),350)

    }
@JvmStatic private fun make(level: String, part: String, code: String, message: String): JSONObject {
        var item: JSONObject = JSONObject()

        try{
            item.put("id",UUID.randomUUID().toString())

            item.put("ts",System.currentTimeMillis())

            item.put("level",level)

            item.put("component",component(part))

            item.put("code",sanitize(code,64))

            item.put("message",sanitize(message,360))

            item.put("pid",android.os.Process.myPid())

            item.put("sdk",Build.VERSION.SDK_INT)

            item.put("thread",sanitize(Thread.currentThread().getName(),60))

        }catch (ignored: Exception){}
        return item

    }
@JvmStatic public fun info(part: String, code: String, message: String): Unit {record("INFO",part,code,message,false)
}
@JvmStatic public fun warn(part: String, code: String, message: String): Unit {record("WARN",part,code,message,true)
}
@JvmStatic public fun error(part: String, code: String, message: String): Unit {record("ERROR",part,code,message,true)
}
@JvmStatic public fun error(part: String, code: String, failure: Throwable): Unit {record("ERROR",part,code,stack(failure),true)
}
@JvmStatic public fun fatal(part: String, code: String, failure: Throwable): Unit {
        synchronized(LOCK){store(make("FATAL",part,code,stack(failure)),true)
}
    }
@JvmStatic public fun captureReport(part: String, code: String, report: String): Unit {
        if(report==null){warn(part,code+"_EMPTY","Native report not available")
return
}
        var lines: Array<String> =report.split("\\r?\\n")

        var n: Int =0

        for (line in lines){
            if(line.isBlank())continue

            if(line.matches("(?i).*\\b(FAIL|FAILED|ERROR|VK_ERROR|CRASH)\\b.*"))
                warn(part,code+"_FAIL",line)

            else if(n<40)info(part,code,line)

            if(++n>=120)break

        }
        info(part,code+"_DONE","Native report lines="+n)

    }
@JvmStatic private fun record(level: String, part: String, code: String, message: String, pending: Boolean): Unit {
        if(!initialized)return

        var entry: JSONObject = make(level,part,code,message)

        IO.execute({synchronized(LOCK){store(entry,pending)
}})

    }
@JvmStatic private fun privateDir(): File {
        if(app==null)return null

        var folder: File = File(app.getFilesDir(),"postlain-diagnostics")

        return (if (folder.isDirectory()||folder.mkdirs()) folder else null)

    }
@JvmStatic private fun publicDir(): File {
        if(!(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R && Environment.isExternalStorageManager())||
            !Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState()))return null

        var folder: File = File(File(Environment.getExternalStorageDirectory(),"POSTLAIN_LAUNCHER/launcherdata"),"Logs")

        return (folder.isDirectory()||(if (folder.mkdirs())&&folder.canWrite()) folder else null)

    }
@JvmStatic private fun name(entry: JSONObject): String {
        var date: String = SimpleDateFormat("yyyyMMdd",Locale.ROOT)
            .format(Date(entry.optLong("ts",System.currentTimeMillis())))

        return component(entry.optString("component"))+"-"+date+".jsonl"

    }
@JvmStatic private fun rotate(file: File): Unit {
        for (i in (3) downTo (1)){
            var old: File = File(file.getPath()+"."+i)

            if(i==3)old.delete()

            else if(old.exists())old.renameTo(File(file.getPath()+"."+(i+1)))

        }
        if(file.exists())file.renameTo(File(file.getPath()+".1"))

    }
@JvmStatic private fun append(file: File, value: String, limit: Long): Unit {
        if(file.length()>limit)rotate(file)

        try { val output = FileOutputStream(file,true)
 
            output.write(value.getBytes(StandardCharsets.UTF_8))

            output.write('\n')

            output.getFD().sync()

        }
    }
@JvmStatic private fun copy(input: File, output: File): Unit {
        try(var src: FileInputStream = FileInputStream(input)

            var dst: FileOutputStream = FileOutputStream(output)){
            var chunk: ByteArray =ByteArray(8192)

var n: Int = 0

            while((n=src.read(chunk))!=-1)dst.write(chunk,0,n)

        }
    }
@JvmStatic private fun prune(dir: File): Unit {
        if(dir==null)return

        var files: Array<File> = dir.listFiles()
if(files==null)return

        var cutoff: Long =System.currentTimeMillis()-10L*86400000L

        for (f in files)if(f.isFile()&&f.lastModified()<cutoff&&
            f.getName().matches("[a-z0-9_-]+-[0-9]{8}[.]jsonl([.][1-3])?"))f.delete()

    }
@JvmStatic private fun store(entry: JSONObject, pending: Boolean): Unit {
        var line: String = entry.toString()

        var privateFolder: File = privateDir()

        if(privateFolder!=null)try{
            append(File(privateFolder,name(entry)),line,MAX_LOG)

            if(pending)append(File(privateFolder,"pending.jsonl"),line,MAX_QUEUE)

        }catch (failure: IOException){
            storageFailure=failure.javaClass.simpleName

            Log.e("POSTLAIN_LOGS","Private journal write failed",failure)

        }
        var shared: File = publicDir()

        if(shared!=null)try{
            var dest: File = File(shared,name(entry))

            if(!dest.exists()&&privateFolder!=null){
                var origin: File = File(privateFolder,name(entry))

                if(origin.isFile())copy(origin,dest)

            }else append(dest,line,MAX_LOG)

            prune(shared)

        }catch (failure: Exception){
            storageFailure=failure.javaClass.simpleName

            Log.w("POSTLAIN_LOGS","Shared Logs mirror unavailable; private journal remains")

        }
    }
@JvmStatic public fun syncPublic(): Unit {
        if(!initialized)return

        IO.execute({
            synchronized(LOCK){
                var src: File = privateDir(),dst=publicDir()

                if(src==null||dst==null)return

                var files: Array<File> = src.listFiles((d,n)->
                    n.matches("[a-z0-9_-]+-[0-9]{8}[.]jsonl([.][1-3])?"))

                if(files==null)return

                for (file in files)if(!File(dst,file.getName()).exists()){
                    try{copy(file,File(dst,file.getName()))
}
                    catch (failure: IOException){storageFailure=failure.javaClass.simpleName
}
                }
                prune(src)
prune(dst)

            }
        })

    }

    /** Upload only after owner-approved Diagnostics consent and pairing. */@JvmStatic public fun pendingBatch(count: Int): JSONArray {
        var out: JSONArray = JSONArray()

        if(!initialized)return out

        try{IO.submit({}).get(3,TimeUnit.SECONDS)
}catch (ignored: Exception){}
        synchronized(LOCK){
            var dir: File = privateDir()
if(dir==null)return out

            for (n in (3) downTo (0)){
                var file: File = File(dir,(if (n==0) "pending.jsonl" else "pending.jsonl."+n))

                if(!file.isFile())continue

                try { val reader = BufferedReader(InputStreamReader(
                    FileInputStream(file),StandardCharsets.UTF_8))

var line: String = ""
var chars: Int =0

                    while((line=reader.readLine())!=null&&out.length()<Math.min(24,count)){
                        if(chars+line.length()>7400)break

                        out.put(JSONObject(line))
chars+=line.length()

                    }
                }catch (ignored: Exception){}
                if(out.length()>0)break

            }
            return out

        }
    }
@JvmStatic public fun acknowledge(sent: JSONArray): Unit {
        if(!initialized||sent==null||sent.length()==0)return

        var ids: MutableSet<String> = HashSet<>()

        for (i in 0 until (sent.length())){
            var item: JSONObject = sent.optJSONObject(i)
if(item!=null)ids.add(item.optString("id"))

        }
        IO.execute({
            synchronized(LOCK){
                var dir: File = privateDir()
if(dir==null)return

                for (n in (3) downTo (0)){
                    var from: File = File(dir,(if (n==0) "pending.jsonl" else "pending.jsonl."+n))

                    if(!from.isFile())continue

                    var temp: File = File(dir,"pending-ack-"+n)

                    try(var reader: BufferedReader = BufferedReader(InputStreamReader(
                            FileInputStream(from),StandardCharsets.UTF_8))

                        var writer: BufferedWriter = BufferedWriter(OutputStreamWriter(
                            FileOutputStream(temp),StandardCharsets.UTF_8))){
var line: String = ""

                        while((line=reader.readLine())!=null){
                            var item: JSONObject = JSONObject(line)

                            if(!ids.contains(item.optString("id"))){writer.write(line)
writer.newLine()
}
                        }
                    }catch (fail: Exception){temp.delete()
continue
}
                    if(!temp.renameTo(from))temp.delete()

                }
            }
        })

    }
@JvmStatic public fun location(): String {
        return "POSTLAIN_LAUNCHER/launcherdata/Logs (when storage access is granted); "+
            "private journal enabled"+(storageFailure.isEmpty()?"":"; last I/O="+storageFailure)

    }
}

}

