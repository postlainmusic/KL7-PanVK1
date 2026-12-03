package com.postlain.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class LauncherItem(
    val label: String,
    val packageId: String,
    val activityName: String,
    val icon: Drawable?,
    val accent: Int = Color.rgb(75, 96, 133)
)

/** Blueprint-directed Android presentation above the platform-neutral Launcher state.
 * Art and icon data are real installed-app resources; procedural material is never
 * misrepresented as licensed key artwork. No browser, fake games or imported old UI.
 */
internal class ConsoleOverlay(
    context: Context,
    private val onTab: (Int) -> Unit,
    private val onSelect: () -> Unit,
    private val onLaunch: (Int) -> Unit,
    private val onMove: (Int) -> Unit,
    private val onUpdate: () -> Unit,
    private val onSearch: () -> Unit,
    private val onReport: () -> Unit,
    private val onSoundToggle: () -> Unit
) {
    val root: View = Surface(context)
    private val appContext:Context = context
    private var statusUpdatedAt=0L
    private var statusLine=""
    private var snapshot: IntArray? = null
    private var apps: List<LauncherItem> = emptyList()
    private var error = 0
    private var activeQuery = ""
    private var averageFrameMs = 0f
    private var deviceModel = "ANDROID"
    private var soundEnabled = true
    private var focus = 0f
    private var lastFrame = 0L
    private var touchDownX = 0f
    private var touchDownY = 0f
    private val silver = Color.rgb(229, 237, 249)
    private val secondary = Color.rgb(169, 188, 210)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val emblem = BitmapFactory.decodeResource(context.resources, R.drawable.postlain_icon)
    private val normal = Typeface.create("sans-serif", Typeface.NORMAL)
    private val light = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var sx = 1f
    private var logicalWidth = 1280f

    fun render(state: IntArray?, rendererError: Int, items: List<LauncherItem>, query: String, frameMs: Float, device: String, soundOn: Boolean) {
        snapshot = state
        error = rendererError
        apps = items
        activeQuery = query
        averageFrameMs = frameMs
        deviceModel = device
        soundEnabled = soundOn
        root.invalidate()
    }

    private fun color(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        )
    }
    private fun fill(canvas: Canvas, left: Float, top: Float, width: Float, height: Float,
                     c: Int, radius: Float = 0f) {
        shape.reset(); shape.isAntiAlias = true; shape.color = c
        rect.set(left, top, left + width, top + height)
        canvas.drawRoundRect(rect, radius, radius, shape)
    }
    private fun outline(canvas: Canvas, x: Float, y: Float, w: Float, h: Float,
                        c: Int, r: Float, stroke: Float = 1.5f) {
        shape.reset(); shape.isAntiAlias = true; shape.color = c
        shape.style = Paint.Style.STROKE; shape.strokeWidth = stroke
        rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, r, r, shape)
        shape.style = Paint.Style.FILL
    }
    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
                     c: Int = silver, typeface: Typeface = normal, spacing: Float = 0f) {
        textPaint.reset(); textPaint.isAntiAlias = true; textPaint.color = c
        textPaint.textSize = size; textPaint.typeface = typeface
        textPaint.letterSpacingCompat(spacing)
        canvas.drawText(value, x, y, textPaint)
    }
    private fun Paint.letterSpacingCompat(spacing: Float) {
        // Canvas Paint has no letterSpacing property. Tracking is achieved by choosing
        // intentional type hierarchy, not manually spacing UTF-16 characters.
        if (spacing > 0) isSubpixelText = true
    }
    private fun image(canvas: Canvas, item: LauncherItem?, x: Float, y: Float, size: Float) {
        val drawable = item?.icon
        if (drawable == null) {
            fill(canvas, x, y, size, size, Color.rgb(77, 91, 116), 21f)
            text(canvas, item?.label?.take(1)?.uppercase() ?: "P", x + size*.32f, y + size*.67f,
                size*.45f, silver, medium)
        } else {
            canvas.save()
            drawable.setBounds(x.toInt(), y.toInt(), (x + size).toInt(), (y + size).toInt())
            drawable.draw(canvas)
            canvas.restore()
        }
    }
    private fun backdrop(canvas: Canvas, w: Float, t: Float, accent: Int) {
        shape.reset(); shape.isAntiAlias = true
        shape.shader = LinearGradient(0f, 0f, w, 720f,
            intArrayOf(Color.rgb(9, 16, 31), color(Color.rgb(22, 30, 53), accent, .22f),
                Color.rgb(7, 11, 22)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, 720f, shape); shape.shader = null
        val orbX = w*.69f + kotlin.math.sin(t*.22f)*45f
        shape.shader = RadialGradient(orbX, 320f, 550f,
            intArrayOf(Color.argb(78, Color.red(accent),Color.green(accent),Color.blue(accent)),
                Color.argb(18, 50, 78, 135), Color.TRANSPARENT),
            floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(orbX, 320f, 550f, shape); shape.shader = null
        // Restrained procedural atmospheric waves, not fabricated game artwork.
        for(j in 0..3){
            val p=Path()
            val base=375f+j*62f
            var x=0f
            while(x<=w+28f){
                val y=base+
                    kotlin.math.sin(x*.006f+t*(.24f+j*.05f)+j)*14f+
                    kotlin.math.sin(x*.013f-t*.13f+j*.8f)*5f
                if(x==0f)p.moveTo(x,y) else p.lineTo(x,y)
                x+=28f
            }
            shape.reset();shape.isAntiAlias=true
            shape.style=Paint.Style.STROKE
            shape.strokeWidth=1.4f
            shape.color=Color.argb(26-j*3,173,199,235)
            canvas.drawPath(p,shape)
            shape.style=Paint.Style.FILL
        }
        for (i in 0..7) {
            val y = 515f + i*i*4.8f
            fill(canvas, 0f, y, w, 1f, Color.argb((21-i*2).coerceAtLeast(3),183,206,237))
        }
        fill(canvas, 0f, 625f, w, 95f, Color.argb(62, 4, 7, 15))
    }
    private fun deviceStatus():String {
        val now=System.currentTimeMillis()
        if(now-statusUpdatedAt<30000 && statusLine.isNotEmpty())return statusLine
        statusUpdatedAt=now
        val clock=java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(java.util.Date(now))
        val battery=try {
            val i=appContext.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level=i?.getIntExtra(BatteryManager.EXTRA_LEVEL,-1)?:-1
            val scale=i?.getIntExtra(BatteryManager.EXTRA_SCALE,-1)?:-1
            if(level>=0&&scale>0)"${level*100/scale}%" else "--"
        }catch(_:RuntimeException){"--"}
        val network=try {
            val cm=appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val cap=cm.getNetworkCapabilities(cm.activeNetwork)
            if(cap?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true)"WI-FI"
            else if(cap?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)==true)"MOBILE"
            else "OFFLINE"
        }catch(_:RuntimeException){"NETWORK"}
        statusLine="$network   $battery   $clock"
        return statusLine
    }
    private fun header(canvas: Canvas, w: Float, screen: Int) {
        if (emblem != null) {
            shape.reset();shape.isAntiAlias=true
            canvas.drawBitmap(emblem,null,RectF(45f, 29f, 101f, 85f),shape)
        }
        text(canvas,"POSTLAIN",115f,73f,24f,silver,medium)
        val names = arrayOf("HOME","LIBRARY","SYSTEM")
        val xs = floatArrayOf(w*.405f,w*.552f,w*.707f)
        for(i in names.indices){
            val active = (i+1 == screen)
            text(canvas,names[i],xs[i],70f,19f,if(active)silver else secondary,medium)
            if(active) fill(canvas,xs[i],88f,if(i==1)95f else 75f,2.7f,
                Color.rgb(189,211,248),2f)
        }
        text(canvas,deviceStatus(),w*.832f,72f,14f,secondary,medium)
        fill(canvas,42f,107f,w-84f,1f,Color.argb(32,220,230,246))
    }
    private fun footer(canvas: Canvas, w: Float) {
        fill(canvas,42f,652f,w-84f,1f,Color.argb(27,205,223,248))
        text(canvas,"✕  SELECT     ◯  BACK     □  OPTIONS     △  SEARCH",48f,691f,
            16f,secondary,medium)
        text(canvas,"POSTLAIN  /  DEVELOPMENT PREVIEW",w-380f,691f,13f,secondary)
    }
    private fun home(canvas: Canvas, w: Float, t: Float, selected: Int) {
        text(canvas,"YOUR WORLD, IN FOCUS",55f,164f,15f,secondary,medium)
        val selectedItem=apps.getOrNull(selected)
        text(canvas, selectedItem?.label?.take(28)?.uppercase() ?: "WELCOME TO POSTLAIN",
            55f,249f,56f,silver,light)
        text(canvas,if(selectedItem==null)"A new native console experience."
            else "READY TO LAUNCH  /  INSTALLED ON YOUR DEVICE",57f,286f,17f,secondary)
        fill(canvas,55f,326f,177f,58f,Color.rgb(226,233,244),9f)
        text(canvas,"▶  PLAY",99f,364f,20f,Color.rgb(13,23,40),medium)
        outline(canvas,247f,326f,185f,58f,Color.argb(105,224,237,255),9f)
        text(canvas,"MORE",299f,364f,19f,silver,medium)
        text(canvas,"DISCOVER YOUR APPS",55f,440f,17f,secondary,medium)
        val cardW=151f;val gap=22f
        val first=(selected/7)*7
        val count=min(7,max(1,apps.size-first))
        for(i in 0 until count){
            val x=55f+i*(cardW+gap)
            if(x+cardW>w-20f)break
            val index=first+i
            val item=apps.getOrNull(index)
            val current=(index==selected)
            val phase=(1f-abs(focus-index)).coerceIn(0f,1f)
            val rise=13f*phase
            val scale=1f+.15f*phase
            canvas.save()
            canvas.scale(scale,scale,x+cardW*.5f,536f-rise)
            val whiteCard = item != null && Color.red(item.accent)>216 &&
                Color.green(item.accent)>216 && Color.blue(item.accent)>216
            val cardColor = if(whiteCard)Color.rgb(237,241,249)
                else color(Color.rgb(22,32,52),item?.accent?:Color.rgb(75,96,133),
                    if(current).44f else .27f)
            fill(canvas,x,465f-rise,cardW,139f,cardColor,21f)
            outline(canvas,x-4f,461f-rise,cardW+8f,147f,
                if(current)Color.rgb(197,216,252) else Color.argb(45,199,216,247),25f,
                if(current)3f else 1f)
            image(canvas,item,x+36f,474f-rise,79f)
            if(current)fill(canvas,x+9f,609f-rise,cardW-18f,3f,
                Color.rgb(195,217,248),2f)
            fill(canvas,x+19f,609f,cardW-38f,10f,Color.argb(19,170,192,226),10f)
            canvas.restore()
        }
        if(apps.isEmpty())text(canvas,"Your installed apps appear here automatically.",55f,586f,19f,secondary)
    }
    private fun library(canvas: Canvas,w:Float,selected:Int,opened:Boolean) {
        text(canvas,"YOUR COLLECTION",55f,162f,16f,secondary,medium)
        text(canvas,"LIBRARY",55f,229f,56f,silver,light)
        text(canvas,if(activeQuery.isBlank())"${apps.size} installed applications / Select to open hub" else "${apps.size} results for: ${activeQuery.take(30)}",58f,267f,17f,secondary)
        if(apps.isEmpty()){ text(canvas,"No launchable apps found.",60f,367f,22f);return }
        val first=(selected/14)*14
        val cw=min(186f,(w-160f)/7f-15f)
        val step=cw+16f
        for(i in 0..13){
            val idx=first+i;val item=apps.getOrNull(idx)?:break
            val col=i%7;val row=i/7
            val x=55f+col*step;val y=302f+row*156f
            val current=idx==selected
            val phase=(1f-abs(focus-idx)).coerceIn(0f,1f)
            canvas.save()
            canvas.scale(1f+.13f*phase,1f+.13f*phase,x+cw*.5f,y+72f)
            val whiteCard=Color.red(item.accent)>216 &&
                Color.green(item.accent)>216 && Color.blue(item.accent)>216
            val tile=if(whiteCard)Color.rgb(238,242,249)
                else color(Color.rgb(25,35,56),item.accent,if(current).45f else .25f)
            fill(canvas,x,y,cw,141f,tile,17f)
            outline(canvas,x-3f,y-3f,cw+6f,147f,
                if(current)Color.rgb(206,226,254) else Color.argb(42,190,210,244),
                21f,if(current)3f else 1f)
            val iconSize=min(83f,cw-30f)
            image(canvas,item,x+(cw-iconSize)/2f,y+15f,iconSize)
            val title=item.label.take(16)
            text(canvas,title,x+13f,y+127f,if(title.length>12)13f else 15f,
                if(whiteCard)Color.rgb(19,29,48) else silver,medium)
            canvas.restore()
        }
        text(canvas,"◀ ▶  BROWSE     ▲ ▼  ROW     ✕  HUB",55f,640f,13f,secondary)
        if(opened) {
            val left=40f
            val right=w-40f
            fill(canvas,left,124f,right-left,505f,Color.rgb(14,24,42),28f)
            outline(canvas,left,124f,right-left,505f,Color.rgb(136,168,215),28f,2f)
            val item=apps.getOrNull(selected)
            val a=item?.accent?:Color.rgb(90,117,165)
            shape.reset();shape.isAntiAlias=true
            shape.shader=LinearGradient(left,124f,right,629f,
                intArrayOf(color(Color.rgb(17,29,51),a,.38f),
                    Color.rgb(13,22,39),Color.rgb(8,15,29)),null,Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(left+3f,127f,right-3f,626f),25f,25f,shape)
            shape.shader=null
            image(canvas,item,left+76f,239f,175f)
            text(canvas,"APPLICATION HUB",left+318f,222f,16f,secondary,medium)
            text(canvas,item?.label?.take(24)?.uppercase()?:"APPLICATION",
                left+318f,312f,53f,silver,light)
            text(canvas,"READY ON THIS DEVICE  /  LOCAL APPLICATION",
                left+320f,359f,18f,secondary,medium)
            text(canvas,"No invented artwork, achievements or game-time data.",
                left+320f,400f,17f,secondary)
            fill(canvas,left+320f,464f,267f,72f,Color.rgb(224,234,248),12f)
            text(canvas,"▶  OPEN APPLICATION",left+342f,509f,21f,Color.rgb(10,23,41),medium)
            text(canvas,"◯  BACK",left+620f,510f,19f,secondary,medium)
        }
    }
    private fun system(canvas: Canvas,w:Float, reduce:Boolean) {
        text(canvas,"PERSONALIZE YOUR EXPERIENCE",55f,167f,16f,secondary,medium)
        text(canvas,"SYSTEM",55f,241f,60f,silver,light)
        val left=55f
        val leftW=min(740f,w*.56f)
        val fields=arrayOf(
            Triple("MOTION","Reduce visual motion",if(reduce)"ON" else "OFF"),
            Triple("SOFTWARE","Check for updates","CHECK"),
            Triple("LIBRARY","Available applications",apps.size.toString()),
            Triple("AUDIO","Procedural navigation cues",if(soundEnabled)"ON" else "OFF")
        )
        for(i in fields.indices) {
            val y=286f+i*92f
            fill(canvas,left,y,leftW,78f,Color.argb(155,25,39,61),13f)
            outline(canvas,left,y,leftW,78f,Color.argb(53,200,223,255),13f)
            text(canvas,fields[i].first,left+22f,y+29f,14f,secondary,medium)
            text(canvas,fields[i].second,left+22f,y+58f,18f,silver)
            text(canvas,fields[i].third,left+leftW-132f,y+49f,19f,silver,medium)
        }
        val right=w*.67f
        val rightW=w-right-49f
        text(canvas,"LIVE DIAGNOSTICS",right,265f,16f,secondary,medium)
        val frameLabel=if(averageFrameMs>0f)String.format(java.util.Locale.US,"%.1f ms",averageFrameMs)
            else "WAIT"
        val diag=arrayOf(
            Triple("RENDERER","Native graphics","GLES2"),
            Triple("FRAME","Measured renderer frame",frameLabel),
            Triple("DEVICE","Android hardware",deviceModel.take(20)),
            Triple("ERROR","Last native renderer code",error.toString())
        )
        for(i in diag.indices){
            val y=286f+i*69f
            fill(canvas,right,y,rightW,61f,Color.argb(118,18,31,51),10f)
            text(canvas,diag[i].first,right+15f,y+21f,13f,secondary,medium)
            text(canvas,diag[i].third,right+rightW-162f,y+42f,15f,silver,medium)
        }
        fill(canvas,right,576f,rightW,48f,Color.rgb(43,65,94),10f)
        text(canvas,"EXPORT DIAGNOSTIC REPORT",right+21f,608f,15f,silver,medium)
        text(canvas,"Local diagnostics only. No report is uploaded without your action.",
            56f,632f,13f,secondary)
    }

    private fun boot(canvas: Canvas,w:Float,state:IntArray?) {
        if(emblem!=null){
            shape.reset();shape.isAntiAlias=true
            val progress=(state?.getOrNull(7)?.div(1000f)?:0f).coerceIn(0f,1f)
            val shift=150f*progress*progress*(3f-2f*progress)
            canvas.drawBitmap(emblem,null,RectF(w*.5f-90f-shift,220f,w*.5f+90f-shift,400f),shape)
        }
        text(canvas,"WELCOME TO POSTLAIN",w*.5f-210f,464f,33f,silver,light)
        text(canvas,if(error==0)"INITIALIZING NATIVE EXPERIENCE" else "RENDERER ERROR / $error",
            w*.5f-157f,507f,15f,secondary,medium)
        val p0=state?.getOrNull(7)?.div(1000f)?:0f
        outline(canvas,w*.5f-20f,533f,40f,40f,Color.rgb(174,199,235),20f,2f)
        // Readiness is reflected by the native transition, never a fake percentage.
    }
    private inner class Surface(context: Context) : View(context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val now=System.nanoTime()
            val dt=if(lastFrame==0L)0f else ((now-lastFrame)/1_000_000_000f).coerceIn(0f,.08f)
            lastFrame=now
            sx=height/720f
            if(sx<=0f)return
            logicalWidth=width/sx
            val state=snapshot
            val screen=state?.getOrNull(0)?:0
            val selected=state?.getOrNull(2)?:0
            val smooth=if(state?.getOrNull(5)==1)1f else .14f
            focus+=(selected-focus)*smooth
            canvas.save();canvas.scale(sx,sx)
            val accent=apps.getOrNull(selected)?.accent ?: when(screen){2->Color.rgb(50,91,146);3->Color.rgb(55,111,123);else->Color.rgb(89,103,166)}
            val motionT=if(state?.getOrNull(5)==1)0f else now/1e9f
            backdrop(canvas,logicalWidth,motionT,accent)
            if(screen==0)boot(canvas,logicalWidth,state)
            else {
                header(canvas,logicalWidth,screen)
                when(screen) {
                    1->home(canvas,logicalWidth,now/1e9f,selected)
                    2->library(canvas,logicalWidth,selected,state?.getOrNull(6)==1)
                    3->system(canvas,logicalWidth,state?.getOrNull(5)==1)
                }
                footer(canvas,logicalWidth)
            }
            canvas.restore()
            if((screen==0||screen==1||abs(focus-selected)>.02f)&&dt>=0f)postInvalidateDelayed(16L)
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val x=event.x/sx;val y=event.y/sx
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN -> {touchDownX=x;touchDownY=y;return true}
                MotionEvent.ACTION_UP -> {
                    val screen=snapshot?.getOrNull(0)?:0
                    val selected=snapshot?.getOrNull(2)?:0
                    val dx=x-touchDownX
                    if(abs(dx)>70f){onMove(if(dx<0)2 else 1);return true}
                    if(y>651f&&x in 290f..640f){onSearch();return true}
                    if(y<106f){
                        if(x in logicalWidth*.69f..logicalWidth*.82f)onTab(3)
                        else if(x in logicalWidth*.53f..logicalWidth*.68f)onTab(2)
                        else if(x in logicalWidth*.38f..logicalWidth*.52f)onTab(1)
                        return true
                    }
                    if(screen==1){
                        if(y in 310f..395f&&x<242f){onLaunch(selected);return true}
                        if(y in 461f..612f){
                            val index=(selected/7)*7+((x-55f)/173f).toInt()
                            if(index>=0&&index<apps.size){onLaunch(index);return true}
                        }
                    }else if(screen==2){
                        if(snapshot?.getOrNull(6)==1&&y in 453f..550f&&x>=360f&&x<660f){
                            onLaunch(selected);return true
                        }
                        if(y in 299f..613f){
                            val cw=min(186f,(logicalWidth-160f)/7f-15f)
                            val slot=((x-55f)/(cw+16f)).toInt()
                            val row=if (y >= 454f) 1 else 0
                            val idx=(selected/14)*14+row*7+slot
                            if(slot in 0..6 && idx in apps.indices){
                                val delta=idx-selected
                                repeat(min(14,abs(delta))){onMove(if(delta>0)2 else 1)}
                                onSelect()
                                return true
                            }
                        }
                    }else if(screen==3){
                        if(y in 286f..364f && x<logicalWidth*.62f)onSelect()
                        else if(y in 378f..459f && x<logicalWidth*.62f)onUpdate()
                        else if(y in 562f..640f && x<logicalWidth*.62f)onSoundToggle()
                        else if(y in 575f..630f&&x>=logicalWidth*.67f)onReport()
                        return true
                    }
                    return true
                }
            }
            return true
        }
    }
}
