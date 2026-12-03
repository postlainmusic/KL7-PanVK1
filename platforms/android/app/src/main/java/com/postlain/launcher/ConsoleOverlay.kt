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

    // The scene is an original optical environment, not generated game cover art.
    private fun backdrop(canvas: Canvas, w: Float, t: Float, accent: Int) {
        shape.reset(); shape.isAntiAlias=true
        shape.shader=LinearGradient(0f,0f,w*.9f,720f,
            intArrayOf(Color.rgb(7,12,22),Color.rgb(17,28,44),
                color(Color.rgb(10,17,29),accent,.16f),Color.rgb(5,9,17)),
            null,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,720f,shape); shape.shader=null
        val cx=w*.74f+kotlin.math.sin(t*.12f)*22f
        shape.shader=RadialGradient(cx,299f,max(420f,w*.39f),
            intArrayOf(Color.argb(85,Color.red(accent),Color.green(accent),Color.blue(accent)),
                Color.argb(16,96,133,170),Color.TRANSPARENT),
            floatArrayOf(0f,.52f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,299f,max(420f,w*.39f),shape);shape.shader=null
        val horizon=Path()
        horizon.moveTo(0f,514f)
        horizon.cubicTo(w*.3f,478f,w*.7f,525f,w,480f)
        shape.style=Paint.Style.STROKE;shape.strokeWidth=1.2f
        shape.color=Color.argb(45,188,211,236)
        canvas.drawPath(horizon,shape);shape.style=Paint.Style.FILL
        shape.shader=LinearGradient(0f,500f,0f,720f,
            intArrayOf(Color.argb(9,184,208,235),Color.argb(28,49,71,99),Color.argb(85,4,8,16)),
            null,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,505f,w,720f,shape);shape.shader=null
        for(i in 0..4)fill(canvas,0f,543f+i*i*8f,w,1f,
            Color.argb((22-i*4).coerceAtLeast(4),180,204,235))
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
        if(emblem!=null) {
            shape.reset();shape.isAntiAlias=true
            canvas.drawBitmap(emblem,null,RectF(43f,24f,97f,78f),shape)
        }
        text(canvas,"POSTLAIN",110f,65f,23f,silver,medium)
        text(canvas,"EXPERIENCE",111f,84f,10f,secondary,medium)
        val tabs=arrayOf("HOME","LIBRARY","SYSTEM")
        val base=max(380f,w*.39f)
        for(i in tabs.indices){
            val x=base+i*146f
            val active=screen==i+1
            text(canvas,tabs[i],x,65f,17f,if(active)silver else secondary,medium)
            if(active)fill(canvas,x,84f,if(i==1)83f else 70f,2.6f,Color.rgb(195,215,242),2f)
        }
        text(canvas,deviceStatus(),w-257f,66f,13f,secondary,medium)
        fill(canvas,45f,105f,w-90f,1f,Color.argb(33,209,225,243))
    }
    private fun footer(canvas: Canvas, w: Float) {
        fill(canvas,45f,652f,w-90f,1f,Color.argb(39,201,219,240))
        text(canvas,"✕  SELECT     ◯  BACK     □  OPTIONS     △  SEARCH",48f,690f,15f,secondary,medium)
        text(canvas,"DEVELOPER PREVIEW",w-222f,690f,12f,secondary,medium)
    }

    private fun home(canvas: Canvas, w: Float, t: Float, selected: Int) {
        val item=apps.getOrNull(selected)
        val accent=item?.accent?:Color.rgb(105,136,184)
        text(canvas,"HOME   /   YOUR EXPERIENCE",55f,161f,13f,secondary,medium)
        val title=item?.label?.uppercase()?.take(23)?:"WELCOME TO POSTLAIN"
        text(canvas,title,54f,242f,if(title.length>17)42f else 54f,silver,light)
        fill(canvas,56f,266f,50f,2f,color(accent,silver,.5f),1f)
        text(canvas,if(item==null)"YOUR APPS. ONE CONNECTED SPACE."
            else "READY TO LAUNCH   /   INSTALLED ON DEVICE",56f,300f,15f,secondary,medium)
        // The authentic icon is suspended within a designed, subtle optical stage.
        // Never enlarge a tiny icon and claim it is genuine game artwork.
        val cx=w*.76f
        shape.reset();shape.isAntiAlias=true
        shape.shader=RadialGradient(cx,280f,236f,
            intArrayOf(Color.argb(75,Color.red(accent),Color.green(accent),Color.blue(accent)),
                Color.argb(8,206,225,247),Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,280f,236f,shape);shape.shader=null
        shape.style=Paint.Style.STROKE;shape.strokeWidth=1.4f
        shape.color=Color.argb(67,199,222,248)
        canvas.drawArc(RectF(cx-190f,120f,cx+190f,455f),210f,236f,false,shape)
        shape.strokeWidth=1f;shape.color=Color.argb(36,199,222,248)
        canvas.drawArc(RectF(cx-154f,154f,cx+154f,419f),45f,246f,false,shape)
        shape.style=Paint.Style.FILL
        shape.color=Color.argb(28,184,211,241)
        canvas.drawOval(RectF(cx-143f,416f,cx+143f,437f),shape)
        if(item!=null){
            val bob=if(snapshot?.getOrNull(5)==1)0f else kotlin.math.sin(t*.8f)*4f
            image(canvas,item,cx-70f,230f+bob,140f)
        }else if(emblem!=null)
            canvas.drawBitmap(emblem,null,RectF(cx-80f,204f,cx+80f,364f),shape)
        fill(canvas,55f,329f,172f,56f,Color.rgb(225,234,246),10f)
        text(canvas,if(item==null)"EXPLORE" else "▶  PLAY",if(item==null)85f else 100f,
            366f,19f,Color.rgb(12,24,42),medium)
        outline(canvas,242f,329f,164f,56f,Color.argb(125,201,220,246),10f)
        text(canvas,"LIBRARY",273f,366f,17f,silver,medium)
        text(canvas,"RECENTLY DISCOVERED",55f,448f,13f,secondary,medium)
        val cardW=min(156f,(w-120f-6f*18f)/7f)
        val step=cardW+18f
        val first=(selected/7)*7
        for(i in 0..6){
            val idx=first+i
            val app=apps.getOrNull(idx)?:break
            val x=55f+i*step
            val phase=(1f-abs(focus-idx)).coerceIn(0f,1f)
            val lift=10f*phase
            val white=Color.red(app.accent)>216&&Color.green(app.accent)>216&&Color.blue(app.accent)>216
            val tile=if(white)Color.rgb(238,242,249)
                else color(Color.rgb(23,33,50),app.accent,if(idx==selected).47f else .22f)
            canvas.save()
            canvas.scale(1f+.15f*phase,1f+.15f*phase,x+cardW*.5f,535f-lift)
            fill(canvas,x,475f-lift,cardW,128f,tile,17f)
            outline(canvas,x-5f,470f-lift,cardW+10f,138f,
                if(idx==selected)Color.rgb(212,229,253) else Color.argb(31,184,206,235),
                21f,if(idx==selected)2.8f else 1f)
            val size=min(81f,cardW-28f)
            image(canvas,app,x+(cardW-size)/2f,490f-lift,size)
            canvas.restore()
            fill(canvas,x+18f,614f,cardW-36f,6f,Color.argb(19,191,215,245),6f)
        }
        if(apps.isEmpty())text(canvas,"Your installed apps appear here.",55f,548f,18f,secondary)
    }

    private fun library(canvas: Canvas,w:Float,selected:Int,opened:Boolean) {
        text(canvas,"LIBRARY   /   ALL APPLICATIONS",55f,161f,13f,secondary,medium)
        text(canvas,"YOUR COLLECTION",54f,231f,48f,silver,light)
        val selectedItem=apps.getOrNull(selected)
        val detail=if(activeQuery.isBlank())apps.size.toString()+" APPLICATIONS   /   SELECT TO VIEW"
            else apps.size.toString()+" RESULTS   /   "+activeQuery.take(23)
        text(canvas,detail,57f,268f,14f,secondary,medium)
        if(selectedItem!=null)text(canvas,selectedItem.label.take(24),w-340f,268f,16f,silver,medium)
        if(apps.isEmpty()){text(canvas,"NO LAUNCHABLE APPLICATIONS FOUND",56f,370f,20f);return}
        val first=(selected/14)*14
        val cw=min(164f,(w-122f-6f*16f)/7f)
        for(i in 0..13){
            val idx=first+i
            val item=apps.getOrNull(idx)?:break
            val col=i%7;val row=i/7
            val x=55f+col*(cw+16f);val y=308f+row*156f
            val phase=(1f-abs(focus-idx)).coerceIn(0f,1f)
            val white=Color.red(item.accent)>216&&Color.green(item.accent)>216&&Color.blue(item.accent)>216
            val tile=if(white)Color.rgb(238,242,249)
                else color(Color.rgb(22,31,48),item.accent,if(idx==selected).48f else .21f)
            canvas.save()
            canvas.scale(1f+.12f*phase,1f+.12f*phase,x+cw*.5f,y+63f)
            fill(canvas,x,y,cw,113f,tile,16f)
            outline(canvas,x-4f,y-4f,cw+8f,121f,
                if(idx==selected)Color.rgb(215,231,253) else Color.argb(30,182,202,232),
                20f,if(idx==selected)2.7f else 1f)
            val icon=min(79f,cw-30f)
            image(canvas,item,x+(cw-icon)/2f,y+17f,icon)
            canvas.restore()
            val label=item.label.take(16)
            text(canvas,label,x+4f,y+137f,if(label.length>12)12f else 14f,
                if(idx==selected)silver else secondary,medium)
        }
        if(opened) {
            val accent=selectedItem?.accent?:Color.rgb(99,132,173)
            shape.reset();shape.isAntiAlias=true
            shape.shader=LinearGradient(0f,119f,w,649f,
                intArrayOf(color(Color.rgb(10,19,34),accent,.25f),
                    Color.rgb(10,18,32),Color.rgb(6,12,22)),null,Shader.TileMode.CLAMP)
            canvas.drawRect(0f,119f,w,649f,shape);shape.shader=null
            fill(canvas,45f,120f,w-90f,1f,Color.argb(62,200,219,241))
            val cx=w*.22f
            shape.style=Paint.Style.STROKE;shape.strokeWidth=1f
            shape.color=Color.argb(45,201,219,244)
            canvas.drawCircle(cx,362f,173f,shape);shape.style=Paint.Style.FILL
            image(canvas,selectedItem,cx-94f,268f,188f)
            val tx=w*.42f
            text(canvas,"POSTLAIN   /   APPLICATION HUB",tx,219f,14f,secondary,medium)
            val name=selectedItem?.label?.uppercase()?.take(22)?:"APPLICATION"
            text(canvas,name,tx,311f,if(name.length>16)39f else 49f,silver,light)
            text(canvas,"READY   /   LOCAL APPLICATION",tx+2f,361f,15f,secondary,medium)
            fill(canvas,tx,450f,273f,67f,Color.rgb(227,234,247),10f)
            text(canvas,"▶   OPEN APPLICATION",tx+22f,492f,19f,Color.rgb(11,23,40),medium)
            text(canvas,"◯  BACK",tx+299f,490f,17f,secondary,medium)
        }
    }

    private fun system(canvas: Canvas,w:Float,reduce:Boolean) {
        text(canvas,"SYSTEM   /   PREFERENCES",55f,162f,13f,secondary,medium)
        text(canvas,"MAKE IT YOURS",54f,237f,51f,silver,light)
        text(canvas,"Simple controls. Precise behavior.",57f,268f,16f,secondary)
        val left=55f
        val leftW=min(740f,w*.55f)
        val fields=arrayOf(
            Triple("01   MOTION","Reduce visual motion",if(reduce)"ON" else "OFF"),
            Triple("02   SOFTWARE","Check for updates","CHECK"),
            Triple("03   LIBRARY","Available applications",apps.size.toString()),
            Triple("04   AUDIO","Navigation sound",if(soundEnabled)"ON" else "OFF")
        )
        for(i in fields.indices) {
            val y=294f+i*88f
            fill(canvas,left,y,leftW,1f,Color.argb(62,196,213,238))
            text(canvas,fields[i].first,left+7f,y+27f,13f,secondary,medium)
            text(canvas,fields[i].second,left+7f,y+59f,18f,silver)
            text(canvas,fields[i].third,left+leftW-100f,y+51f,16f,silver,medium)
        }
        val right=w*.69f
        fill(canvas,right-30f,288f,1f,327f,Color.argb(48,202,220,242))
        text(canvas,"DEVICE STATUS",right,310f,14f,secondary,medium)
        val frame=if(averageFrameMs>0f)String.format(java.util.Locale.US,"%.1f ms",averageFrameMs) else "WAIT"
        val metrics=arrayOf("GRAPHICS  /  GLES2","FRAME  /  "+frame,
            "DEVICE  /  "+deviceModel.take(20),"RENDER ERROR  /  "+error.toString())
        for(i in metrics.indices)text(canvas,metrics[i],right,356f+i*48f,14f,
            if(i==3&&error!=0)Color.rgb(242,180,167) else silver,medium)
        outline(canvas,right,553f,w-right-52f,58f,Color.argb(97,196,217,244),10f)
        text(canvas,"EXPORT REPORT",right+18f,590f,16f,silver,medium)
        text(canvas,"Diagnostics remain local until you share them.",57f,640f,13f,secondary)
    }

    private fun boot(canvas: Canvas,w:Float,state:IntArray?) {
        val p=(state?.getOrNull(7)?.div(1000f)?:0f).coerceIn(0f,1f)
        val shift=120f*p*p*(3f-2f*p)
        if(emblem!=null){
            shape.reset();shape.isAntiAlias=true
            canvas.drawBitmap(emblem,null,RectF(w*.5f-88f-shift,200f,
                w*.5f+88f-shift,376f),shape)
        }
        text(canvas,"WELCOME TO POSTLAIN",w*.5f-204f+shift*.4f,461f,32f,silver,light)
        text(canvas,if(error==0)"PREPARING YOUR EXPERIENCE" else "RENDERER ERROR / "+error.toString(),
            w*.5f-121f,503f,14f,secondary,medium)
        shape.reset();shape.isAntiAlias=true;shape.color=Color.rgb(195,215,240)
        shape.style=Paint.Style.STROKE;shape.strokeWidth=2f
        canvas.drawArc(RectF(w*.5f-19f,539f,w*.5f+19f,577f),p*280f,106f,false,shape)
        shape.style=Paint.Style.FILL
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
                        val start=max(380f,logicalWidth*.39f)
                        if(x in start+262f..start+402f)onTab(3)
                        else if(x in start+118f..start+260f)onTab(2)
                        else if(x in start-27f..start+114f)onTab(1)
                        return true
                    }
                    if(screen==1){
                        if(y in 326f..392f&&x<232f){onLaunch(selected);return true}
                        if(y in 326f..392f&&x in 241f..411f){onTab(2);return true}
                        if(y in 461f..612f){
                            val cardW=min(156f,(logicalWidth-120f-6f*18f)/7f)
                            val index=(selected/7)*7+((x-55f)/(cardW+18f)).toInt()
                            if(index>=0&&index<apps.size){onLaunch(index);return true}
                        }
                    }else if(screen==2){
                        if(snapshot?.getOrNull(6)==1&&y in 443f..528f&&x>=logicalWidth*.42f&&x<logicalWidth*.42f+278f){
                            onLaunch(selected);return true
                        }
                        if(y in 299f..613f){
                            val cw=min(164f,(logicalWidth-122f-6f*16f)/7f)
                            val slot=((x-55f)/(cw+16f)).toInt()
                            val row=if (y >= 461f) 1 else 0
                            val idx=(selected/14)*14+row*7+slot
                            if(slot in 0..6 && idx in apps.indices){
                                val delta=idx-selected
                                repeat(min(14,abs(delta))){onMove(if(delta>0)2 else 1)}
                                onSelect()
                                return true
                            }
                        }
                    }else if(screen==3){
                        if(y in 294f..379f && x<logicalWidth*.62f)onSelect()
                        else if(y in 382f..466f && x<logicalWidth*.62f)onUpdate()
                        else if(y in 562f..640f && x<logicalWidth*.62f)onSoundToggle()
                        else if(y in 550f..623f&&x>=logicalWidth*.69f)onReport()
                        return true
                    }
                    return true
                }
            }
            return true
        }
    }
}
