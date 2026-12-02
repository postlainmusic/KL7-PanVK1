package com.postlain.kl7gpusystem

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** POSTLAIN original, low-volume, layered UI sounds. No third-party console samples. */
class HomeAudio {
private val worker: ExecutorService = Executors.newSingleThreadExecutor()
private val main: Handler = Handler(Looper.getMainLooper())
@Volatile private var wanted: Boolean = false
@Volatile private var closed: Boolean = false
private lateinit var pool: SoundPool
private val ids: IntArray = IntArray(3)
private val ready: BooleanArray = BooleanArray(3)
private lateinit var ambient: AudioTrack
private var lastTick: Long = 0L
private var ambientVolume: Int = 14
constructor(context: Context) {
        pool=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()

        pool.setOnLoadCompleteListener({ p,sample,status ->
            for (i in 0 until (ids.length))if(ids[i]==sample)ready[i]=status==0

        })

        worker.execute({
            try{
                for (i in 0 until (3)){
                    var length: Int =(if (i==0) 2400 else (if (i==1)) 7400 else 5200)

                    var pcm: ShortArray =ShortArray(length)

                    for (j in 0 until (length)){
                        var t: Double =j/(RATE).toDouble()

                        var attack: Double =Math.min(1.0,t*900)

                        var decay: Double =Math.exp(-t*(if ((i==0) 95 else (if (i==1)) 24 else 37)))

                        var envelope: Double =attack*decay

                        // A subdued glassy tick, a warm layered confirm, and a falling back cue.
                        var low: Double =(if (i==0) 510 else (if (i==1)) 310 else 360)

                        var high: Double =(if (i==0) 1250 else (if (i==1)) 620 else 480)

                        var phase: Double =2*Math.PI*(low*t+(if ((i==2) -220*t*t else 35*t*t)))

                        var wave: Double =.70*Math.sin(phase)+.22*Math.sin(2*Math.PI*high*t)+
                            .08*Math.sin(2*Math.PI*(high*1.45)*t)

                        pcm[j]=(Math.max).toShort()(-32767,Math.min(32767,Math.round(wave*envelope*7700)))

                    }
                    var bytes: ByteBuffer = ByteBuffer.allocate(44+length*2).order(ByteOrder.LITTLE_ENDIAN)

                    bytes.put(byteArrayOf('R','I','F','F')).putInt(36+length*2)

                    bytes.put(byteArrayOf('W','A','V','E','f','m','t',' ')).putInt(16)

                    bytes.putShort((1).toShort()).putShort((1).toShort()).putInt(RATE)

                    bytes.putInt(RATE*2).putShort((2).toShort()).putShort((16).toShort())

                    bytes.put(byteArrayOf('d','a','t','a')).putInt(length*2)

                    for (sample in pcm)bytes.putShort(sample)

                    var f: File = File(context.getCacheDir(),"postlain-ui-"+i+".wav")

                    try { val out = FileOutputStream(f)
 out.write(bytes.array())
}
                    val var index: Int =i

                    main.post({if(!closed)ids[index]=pool.load(f.getAbsolutePath(),1)
})

                }
                // Quiet, seamless, independent stereo ambience. No prominent melodic loop.
                var frames: Int =RATE*12

                var stereo: ShortArray =ShortArray(frames*2)

                for (j in 0 until (frames)){
                    var t: Double =j/(RATE).toDouble()

                    var cycle: Double =2*Math.PI*t/12.0

                    var motion: Double =.67+.33*Math.sin(cycle-.6)

                    var base: Double =Math.sin(2*Math.PI*110*t)*.30+
                        Math.sin(2*Math.PI*164.813*t)*.18+
                        Math.sin(2*Math.PI*220*t)*.12

                    var breath: Double =.55+.45*Math.sin(cycle)

                    stereo[j*2]=(short)(base*motion*breath*1450)

                    stereo[j*2+1]=(short)(base*(.77+.23*Math.cos(cycle))*1450)

                }
                main.post({
                    if(closed)return

                    try{
                        ambient=AudioTrack.Builder()
                            .setAudioAttributes(AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .setBufferSizeInBytes(stereo.length*2).build()

                        ambient.write(stereo,0,stereo.length)

                        ambient.setLoopPoints(0,frames,-1)

                        ambient.setVolume(ambientVolume/100f)

                        if(wanted)ambient.play()

                    }catch (error: RuntimeException){
                        android.util.Log.w("PostlainAudio","Ambient unavailable",error)

                    }
                })

            }catch (error: Exception){
                android.util.Log.w("PostlainAudio","UI sound generation unavailable",error)

            }
        })

    }
fun setVolume(volume: Int): Unit {
        ambientVolume=Math.max(0,Math.min(100,volume))

        if(ambient!=null)ambient.setVolume(ambientVolume/100f)

    }
fun cue(index: Int): Boolean {
        if(closed||index<0||index>=ids.length)return false

        var now: Long =SystemClock.uptimeMillis()

        if(index==0&&now-lastTick<105)return true

        if(index==0)lastTick=now

        if(!ready[index])return false

        var volume: Float =(if (index==0) .28f else .43f)

        return pool.play(ids[index],volume,volume,1,0,1f)!=0

    }
fun setAmbient(enabled: Boolean): Unit {
        wanted=enabled

        if(ambient==null||closed)return

        try{
            if(enabled&&ambient.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING)ambient.play()

            if(!enabled&&ambient.getPlayState()==AudioTrack.PLAYSTATE_PLAYING)ambient.pause()

        }catch (error: IllegalStateException){
            android.util.Log.w("PostlainAudio","Playback state",error)

        }
    }
fun close(): Unit {
        closed=true
worker.shutdownNow()
pool.release()

        if(ambient!=null)ambient.release()

    }
companion object {
private val RATE: Int = 32000
}

}

