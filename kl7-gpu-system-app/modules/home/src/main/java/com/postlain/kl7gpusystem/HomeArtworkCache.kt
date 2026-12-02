package com.postlain.kl7gpusystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.widget.ImageView
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/** Bounded disk and memory cache for user-selected hero artwork. */
internal object HomeArtworkCache {
    private fun digest(value:String):String=try {
        val bytes=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
        val digits="0123456789abcdef"
        buildString {
            for(i in 0 until 16) {
                append(digits[(bytes[i].toInt() ushr 4) and 15])
                append(digits[bytes[i].toInt() and 15])
            }
        }
    }catch(_:Exception){Integer.toHexString(value.hashCode())}

    @JvmStatic fun decode(host:FeatureHost,uri:String?,width:Int):Bitmap? {
        if(uri.isNullOrEmpty())return null
        val key="$uri@$width"
        val cached=host.featureImages().get(key)
        if(cached!=null && !cached.isRecycled)return cached
        val dir=File(host.cacheDir,"postlain-artwork")
        if(!dir.exists())dir.mkdirs()
        val disk=File(dir,digest(key)+".webp")
        return try {
            var bitmap:Bitmap?=if(disk.isFile)BitmapFactory.decodeFile(disk.absolutePath) else null
            if(bitmap==null) {
                val source=Uri.parse(uri)
                val options=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                host.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it,null,options) }
                options.inJustDecodeBounds=false;options.inSampleSize=1
                while(maxOf(options.outWidth,options.outHeight)/options.inSampleSize>width && options.inSampleSize<64)
                    options.inSampleSize*=2
                bitmap=host.contentResolver.openInputStream(source)?.use {
                    BitmapFactory.decodeStream(it,null,options)
                }
                if(bitmap!=null) {
                    val tmp=File(dir,disk.name+".tmp")
                    FileOutputStream(tmp).use { bitmap.compress(Bitmap.CompressFormat.WEBP,95,it) }
                    if(!tmp.renameTo(disk))tmp.delete()
                    trim(dir,disk)
                }
            }
            if(bitmap!=null){
                disk.setLastModified(System.currentTimeMillis())
                host.featureImages().put(key,bitmap)
            }
            bitmap
        }catch(error:Exception){
            Log.w("PostlainArtwork","Artwork unavailable",error)
            null
        }
    }
    @JvmStatic fun load(host:FeatureHost,view:ImageView,source:String?,width:Int,fade:Boolean) {
        if(source.isNullOrEmpty())return
        view.tag=source
        val memory=host.featureImages().get("$source@$width")
        if(memory!=null){apply(host,view,memory,source,fade);return}
        host.featureArtworkWorker().execute {
            val bitmap=decode(host,source,width)
            if(bitmap!=null)host.runOnUiThread{apply(host,view,bitmap,source,fade)}
        }
    }
    private fun trim(dir:File,keep:File) {
        val files=dir.listFiles { _,name -> name.endsWith(".webp") } ?: return
        files.sortBy { it.lastModified() }
        var total=files.sumOf { it.length() }
        for(file in files) {
            if(total<=64L*1024*1024)break
            if(file==keep)continue
            val size=file.length()
            if(file.delete())total-=size
        }
    }
    private fun apply(host:FeatureHost,view:ImageView,bitmap:Bitmap,token:String,fade:Boolean) {
        if(host.isDestroyed || token!=view.tag)return
        view.scaleType=ImageView.ScaleType.CENTER_CROP
        view.setImageBitmap(bitmap)
        if(fade){
            view.alpha=0f
            view.animate().alpha(1f).setDuration(if(host.v3MotionEnabled())520L else 0L).start()
        }else view.alpha=1f
    }
}
