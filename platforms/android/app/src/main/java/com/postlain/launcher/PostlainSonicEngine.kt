package com.postlain.launcher

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Original procedurally synthesized, non-blocking POSTLAIN navigation cues.
 * No bundled borrowed sounds; respects the system sonification volume.
 */
internal class PostlainSonicEngine : AutoCloseable {
    private val busy=AtomicBoolean(false)
    private val last=AtomicLong(0L)
    private val worker=Executors.newSingleThreadExecutor(ThreadFactory { task ->
        Thread(task,"postlain-sonic").apply {isDaemon=true}
    })
    fun cue(action:Int){
        val time=System.nanoTime()
        if(time-last.get()<70000000L)return
        if(!last.compareAndSet(last.get(),time))return
        if(!busy.compareAndSet(false,true))return
        worker.execute {
            var track:AudioTrack?=null
            try {
                val rate=44100
                val ms=when(action){5->140;6->100;else->65}
                val n=rate*ms/1000
                val pcm=ShortArray(n)
                val base=when(action){5->710.0;6->380.0;else->535.0}
                for(i in 0 until n){
                    val t=i.toDouble()/rate
                    val attack=min(1.0,t/.006)
                    val release=exp(-t*if(action==5)14.0 else 24.0)
                    val chirp=if(action==5)70.0*t else -40.0*t
                    val fundamental=sin(2.0*PI*(base*t+chirp*t*t))
                    val overtone=sin(2.0*PI*base*1.502*t)
                    val sample=(fundamental*.74+overtone*.19)*attack*release*.13
                    pcm[i]=(sample*Short.MAX_VALUE).toInt().coerceIn(-32768,32767).toShort()
                }
                val playback=AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder()
                        .setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.size*2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track=playback
                if(playback.state!=AudioTrack.STATE_INITIALIZED) return@execute
                val written=playback.write(pcm,0,pcm.size)
                if(written!=pcm.size)return@execute
                playback.play()
                Thread.sleep(ms.toLong()+15L)
                playback.stop()
            } catch(e:Exception) {
                Log.w("PostlainSonic","Navigation cue unavailable",e)
            } finally {
                track?.release()
                busy.set(false)
            }
        }
    }
    override fun close(){worker.shutdownNow()}
}
