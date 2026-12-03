package com.postlain.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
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
    val icon: Drawable?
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
    private val onUpdate: () -> Unit
) {
    val root: View = Surface(context)
    private var snapshot: IntArray? = null
    private var apps: List<LauncherItem> = emptyList()
    private var error = 0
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

    fun render(state: IntArray?, rendererError: Int, items: List<LauncherItem>) {
        snapshot = state
        error = rendererError
        apps = items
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
        for (i in 0..7) {
            val y = 515f + i*i*4.8f
            fill(canvas, 0f, y, w, 1f, Color.argb((21-i*2).coerceAtLeast(3),183,206,237))
        }
        fill(canvas, 0f, 625f, w, 95f, Color.argb(62, 4, 7, 15))
    }
    private fun header(canvas: Canvas, w: Float, screen: Int) {
        if (emblem != null) {
            shape.reset();shape.isAntiAlias=true
            canvas.drawBitmap(emblem,null,RectF(45f, 29f, 101f, 85f),shape)
        }
        text(canvas,"POSTLAIN",115f,73f,24f,silver,medium)
        val names = arrayOf("HOME","LIBRARY","SYSTEM")
        val xs = floatArrayOf(w*.53f,w*.675f,w*.84f)
        for(i in names.indices){
            val active = (i+1 == screen)
            text(canvas,names[i],xs[i],70f,19f,if(active)silver else secondary,medium)
            if(active) fill(canvas,xs[i],88f,if(i==1)95f else 75f,2.7f,
                Color.rgb(189,211,248),2f)
        }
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
        val count=min(7,max(1,apps.size))
        for(i in 0 until count){
            val x=55f+i*(cardW+gap)
            if(x+cardW>w-20f)break
            val item=apps.getOrNull(i)
            val current=(i==selected.coerceAtMost(6))
            val rise=if(current)13f else 0f
            fill(canvas,x,465f-rise,cardW,139f,
                if(current)Color.rgb(40,56,82) else Color.rgb(23,35,56),21f)
            outline(canvas,x,465f-rise,cardW,139f,
                if(current)Color.rgb(197,216,252) else Color.argb(45,199,216,247),21f,
                if(current)3f else 1f)
            image(canvas,item,x+36f,474f-rise,79f)
            if(current)fill(canvas,x+9f,609f-rise,cardW-18f,3f,
                Color.rgb(195,217,248),2f)
            fill(canvas,x+19f,609f,cardW-38f,10f,Color.argb(19,170,192,226),10f)
        }
        if(apps.isEmpty())text(canvas,"Your installed apps appear here automatically.",55f,586f,19f,secondary)
    }
    private fun library(canvas: Canvas,w:Float,selected:Int,opened:Boolean) {
        text(canvas,"YOUR COLLECTION",55f,162f,16f,secondary,medium)
        text(canvas,"LIBRARY",55f,229f,56f,silver,light)
        text(canvas,"${apps.size} installed applications  /  Select an icon to open its hub",58f,267f,17f,secondary)
        if(apps.isEmpty()){ text(canvas,"No launchable apps found.",60f,367f,22f);return }
        val first=(selected/7)*7
        val cw=min(162f,(w-130f)/7f-12f);val step=cw+14f
        for(i in 0..6){
            val idx=first+i;val item=apps.getOrNull(idx)?:break
            val x=55f+i*step
            val focus=idx==selected
            fill(canvas,x,322f,cw,219f,if(focus)Color.rgb(41,56,82) else Color.argb(135,27,40,62),19f)
            outline(canvas,x,322f,cw,219f,if(focus)Color.rgb(214,230,252)
                else Color.argb(50,183,207,237),19f,if(focus)3f else 1f)
            val iconSize=min(100f,cw-30f)
            image(canvas,item,x+(cw-iconSize)/2f,350f,iconSize)
            val name=item.label.take(17)
            text(canvas,name,x+13f,494f,if(name.length>13)14f else 16f,silver,medium)
            if(focus)fill(canvas,x+15f,531f,cw-30f,4f,Color.rgb(203,220,245),3f)
        }
        text(canvas,"◀  ▶  BROWSE     ✕  OPEN HUB",55f,587f,15f,secondary)
        if(opened) {
            val right=w*.40f
            fill(canvas,right,185f,w-right-40f,410f,Color.rgb(16,28,48),27f)
            outline(canvas,right,185f,w-right-40f,410f,Color.rgb(146,176,219),27f)
            val item=apps.getOrNull(selected)
            image(canvas,item,right+33f,233f,105f)
            text(canvas,item?.label?.take(22) ?: "APPLICATION",right+160f,284f,30f,silver,medium)
            text(canvas,"LOCAL APPLICATION  /  VERIFIED DEVICE ENTRY",right+160f,318f,13f,secondary)
            fill(canvas,right+33f,454f,251f,65f,Color.rgb(224,232,247),12f)
            text(canvas,"▶  OPEN APPLICATION",right+55f,495f,20f,Color.rgb(12,25,46),medium)
            text(canvas,"◯ BACK",right+308f,492f,18f,secondary)
        }
    }
    private fun system(canvas: Canvas,w:Float, reduce:Boolean) {
        text(canvas,"PERSONALIZE YOUR EXPERIENCE",55f,167f,16f,secondary,medium)
        text(canvas,"SYSTEM",55f,241f,60f,silver,light)
        val start=55f
        val panelW=min(740f,w*.61f)
        val fields=arrayOf(
            Triple("MOTION","Reduce visual motion",if(reduce)"ON" else "OFF"),
            Triple("SOFTWARE","Check for updates","CHECK"),
            Triple("DEVICE","Android native renderer","GLES2"),
            Triple("LIBRARY","Detected installed applications",apps.size.toString())
        )
        for(i in fields.indices) {
            val y=286f+i*80f
            fill(canvas,start,y,panelW,68f,Color.argb(120,26,39,60),13f)
            outline(canvas,start,y,panelW,68f,Color.argb(46,200,223,255),13f)
            text(canvas,fields[i].first,start+22f,y+26f,14f,secondary,medium)
            text(canvas,fields[i].second,start+22f,y+52f,18f,silver)
            text(canvas,fields[i].third,start+panelW-115f,y+44f,19f,silver,medium)
        }
        text(canvas,"Settings and release metadata are kept local unless you request an update check.",
            60f,632f,14f,secondary)
    }
    private fun boot(canvas: Canvas,w:Float,state:IntArray?) {
        if(emblem!=null){
            shape.reset();shape.isAntiAlias=true
            canvas.drawBitmap(emblem,null,RectF(w*.5f-90f,220f,w*.5f+90f,400f),shape)
        }
        text(canvas,"WELCOME TO POSTLAIN",w*.5f-210f,464f,33f,silver,light)
        text(canvas,if(error==0)"INITIALIZING NATIVE EXPERIENCE" else "RENDERER ERROR / $error",
            w*.5f-157f,507f,15f,secondary,medium)
        val p0=state?.getOrNull(7)?.div(1000f)?:0f
        outline(canvas,w*.5f-20f,533f,40f,40f,Color.rgb(174,199,235),20f,2f)
        fill(canvas,w*.5f-38f,584f,76f*p0,2f,Color.rgb(205,225,247),2f)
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
            val accent=when(screen){2->Color.rgb(50,91,146);3->Color.rgb(55,111,123);else->Color.rgb(89,103,166)}
            backdrop(canvas,logicalWidth,now/1e9f,accent)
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
            if((screen==0||screen==1)&&dt>=0f)postInvalidateDelayed(32L)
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
                    if(y<106f){
                        if(x>logicalWidth*.80f)onTab(3)
                        else if(x>logicalWidth*.64f)onTab(2)
                        else if(x>logicalWidth*.50f)onTab(1)
                        return true
                    }
                    if(screen==1){
                        if(y in 310f..395f&&x<242f){onLaunch(selected);return true}
                        if(y in 461f..612f){
                            val index=((x-55f)/173f).toInt()
                            if(index>=0&&index<apps.size){onLaunch(index);return true}
                        }
                    }else if(screen==2){
                        if(snapshot?.getOrNull(6)==1&&y in 451f..530f&&x>=logicalWidth*.40f){
                            onLaunch(selected);return true
                        }
                        if(y in 319f..553f){
                            val cw=min(162f,(logicalWidth-130f)/7f-12f)
                            val slot=((x-55f)/(cw+14f)).toInt()
                            val idx=(selected/7)*7+slot
                            if(idx in apps.indices) {
                                val delta=idx-selected
                                repeat(min(7,abs(delta))){onMove(if(delta>0)2 else 1)}
                                onSelect()
                                return true
                            }
                        }
                    }else if(screen==3){
                        if(y in 286f..353f)onSelect()
                        else if(y in 365f..434f)onUpdate()
                        return true
                    }
                    return true
                }
            }
            return true
        }
    }
}
