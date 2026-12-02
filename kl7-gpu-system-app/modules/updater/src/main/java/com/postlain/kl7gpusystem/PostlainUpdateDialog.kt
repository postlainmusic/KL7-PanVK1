package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.*
import android.widget.*
import java.util.Locale

/** Immersive console OTA: edge-to-edge atmosphere, actual blurred backdrop and focused status. */
class PostlainUpdateDialog {
lateinit var activity: Activity
lateinit var dialog: Dialog
lateinit var title: TextView
lateinit var detail: TextView
lateinit var status: TextView
lateinit var primary: TextView
lateinit var secondary: TextView
lateinit var metric: TextView
lateinit var steps: TextView
lateinit var bar: ProgressBar
lateinit var halo: Halo
var scale: Float = 0f
private var locked: Boolean = false
fun isShowing(): Boolean {return dialog.isShowing()
}
fun dismiss(): Unit {if(dialog.isShowing())dialog.dismiss()
}
private fun px(n: Float): Int {return Math.max(1,Math.round(n*scale))
}
private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView {
  var v: TextView = TextView(activity)

  v.setText(text)
v.setTextColor(color)

  v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size))

  v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL))

  v.setIncludeFontPadding(false)
v.setGravity(Gravity.CENTER_VERTICAL)

  return v

 }
private fun place(parent: FrameLayout, child: View, width: Int, height: Int, gravity: Int, left: Int, top: Int, right: Int, bottom: Int): Unit {
  FrameLayout.LayoutParams lp=FrameLayout.LayoutParams(width,height,gravity)

  lp.setMargins(px(left),px(top),px(right),px(bottom))

  parent.addView(child,lp)

 }
private fun action(caption: String, filled: Boolean): TextView {
  var t: TextView = label(caption,23,Color.WHITE,true)

  t.setGravity(Gravity.CENTER)

  t.setFocusable(true)
t.setClickable(true)

  t.setBackground(gradient(filled?intArrayOf(0xff4c76b1.toInt(),0xff294b86.toInt()):intArrayOf(0x8051688e.toInt(),0x80354462.toInt()),
   px(48),filled?0xffb0d4ff.toInt():0x8898b1d9.toInt()))

  t.setOnFocusChangeListener((v,focused)->v.animate().scaleX(focused?1.04f:1f).scaleY(focused?1.04f:1f).setDuration(180).start())

  return t

 }
private constructor(a: Activity, current: Int, latest: Int, versionName: String, changelog: String, mandatory: Boolean) {
  activity=a

  var m: DisplayMetrics = a.getResources().getDisplayMetrics()

  scale=Math.min(m.widthPixels/1920f,m.heightPixels/900f)

  dialog=Dialog(a)

  dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

  var root: FrameLayout = FrameLayout(a)

  root.setBackgroundColor(0xff030711.toInt())

  var atmosphere: GlassMotionView = GlassMotionView(a)

  atmosphere.setBaseColor(0xff050a16.toInt())

  root.addView(atmosphere,FrameLayout.LayoutParams(-1,-1))

  var shade: View = View(a)

  shade.setBackground(gradient(intArrayOf(0xa6030918.toInt(),0x99121a30.toInt(),0xd0040813.toInt()),0,0))

  root.addView(shade,FrameLayout.LayoutParams(-1,-1))


  var cw: Int =Math.round(m.widthPixels*.91f)

  var ch: Int =Math.round(m.heightPixels*.81f)

  var glass: FrameLayout = FrameLayout(a)

  glass.setBackground(gradient(intArrayOf(0xab192c48.toInt(),0xd2111b32.toInt(),0xdb0a1222.toInt()),px(28),0x887d9bcb.toInt()))

  glass.setClipToOutline(true)

  var backdrop: Bitmap = FrostedGlass.capture(a.getWindow().getDecorView())

  if(backdrop!=null)FrostedGlass.attach(glass,backdrop)

  var smoked: View = View(a)

  smoked.setBackground(gradient(intArrayOf(0x98192a45.toInt(),0xc3121d34.toInt(),0xe2081122.toInt()),px(28),0x668aa8d5))

  glass.addView(smoked,FrameLayout.LayoutParams(-1,-1))

  FrameLayout.LayoutParams gp=FrameLayout.LayoutParams(cw,ch,Gravity.CENTER)

  root.addView(glass,gp)


  var accent: View = View(a)

  accent.setBackground(gradient(intArrayOf(0xffa5caff.toInt(),0xff567aa9.toInt(),0x005878ba),px(4),0))

  place(glass,accent,px(3),ch-px(120),Gravity.TOP|Gravity.LEFT,0,px(60),0,0)


  var eyebrow: TextView = label("POSTLAIN  /  UPDATE",20,0xffb0caf4.toInt(),true)

  place(glass,eyebrow,cw-px(320),px(40),Gravity.TOP|Gravity.LEFT,54,35,0,0)

  var ver: TextView = label("BUILD  "+latest,20,0xffc5d5f0.toInt(),false)

  ver.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL)

  place(glass,ver,px(250),px(40),Gravity.TOP|Gravity.RIGHT,0,35,54,0)

  var line: View = View(a)
line.setBackgroundColor(0x5d91acd2)

  place(glass,line,cw-px(108),Math.max(1,px(1)),Gravity.TOP|Gravity.LEFT,54,97,0,0)


  title=label("System update",72,0xfff5f8ff.toInt(),true)

  title.setLetterSpacing(-.025f)

  place(glass,title,Math.round(cw*.60f),px(104),Gravity.TOP|Gravity.LEFT,54,129,0,0)

  detail=label("Version "+versionName,25,0xffb3c6e3.toInt(),false)

  place(glass,detail,Math.round(cw*.62f),px(50),Gravity.TOP|Gravity.LEFT,56,232,0,0)

  status=label("Ready to update",24,0xffd0ddf4.toInt(),false)

  status.setMaxLines(2)

  place(glass,status,Math.round(cw*.59f),px(72),Gravity.TOP|Gravity.LEFT,56,304,0,0)


  halo=Halo(a)

  place(glass,halo,px(298),px(298),Gravity.RIGHT|Gravity.CENTER_VERTICAL,0,10,px(115),0)


  metric=label("Connecting…",21,0xffa5c2e9.toInt(),false)

  place(glass,metric,cw-px(110),px(40),Gravity.BOTTOM|Gravity.LEFT,55,0,0,150)

  bar=ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal)

  bar.setMax(1000)
bar.setProgress(0)

  bar.setProgressTintList(ColorStateList.valueOf(0xffa3cbff.toInt()))

  bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x7760779e))

  place(glass,bar,cw-px(110),px(9),Gravity.BOTTOM|Gravity.LEFT,55,0,0,130)

  steps=label("",19,0xff93a9c9.toInt(),false)

  steps.setLetterSpacing(.08f)

  place(glass,steps,cw-px(110),px(42),Gravity.BOTTOM|Gravity.LEFT,56,0,0,45)


  var actions: LinearLayout = LinearLayout(a)

  actions.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL)

  secondary=action("LATER",false)
primary=action("UPDATE NOW",true)

  actions.addView(secondary,LinearLayout.LayoutParams(px(180),px(56)))

  LinearLayout.LayoutParams main=LinearLayout.LayoutParams(px(280),px(56))

  main.leftMargin=px(14)
actions.addView(primary,main)

  place(glass,actions,px(492),px(60),Gravity.BOTTOM|Gravity.RIGHT,0,0,54,32)

  secondary.setOnClickListener({ v -> dialog.dismiss()) }

  dialog.setContentView(root,ViewGroup.LayoutParams(-1,-1))

  dialog.setCancelable(false)

  var w: Window = dialog.getWindow()

  if(w!=null){
   w.setBackgroundDrawable(ColorDrawable(Color.BLACK))

   w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)

   w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)

   if(Build.VERSION.SDK_INT>=28){
    WindowManager.LayoutParams p=w.getAttributes()

    p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES

    w.setAttributes(p)

   }
  }
 }
private fun fullScreen(): Unit {
  dialog.show()

  var w: Window = dialog.getWindow()

  if(w!=null){
   w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT)

   w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE)

  }
 }
fun setState(heading: String, body: String, showProgress: Boolean): Unit {
  if(activity.isDestroyed())return

  title.setText(heading)
status.setText(body)

  bar.setVisibility(showProgress?View.VISIBLE:View.INVISIBLE)

 }
fun progress(bytes: Long, total: Long, speed: Double): Unit {
  if(activity.isDestroyed()||!dialog.isShowing())return

  var amount: String = String.format(Locale.US,"%.1f MB",bytes/1048576d)

  var full: String = total>0?String.format(Locale.US," / %.1f MB",total/1048576d):""

  var rate: String = String.format(Locale.US,"%.1f MB/s",speed/1048576d)

  metric.setText(amount+full+"    ·    "+rate)

  bar.setIndeterminate(total<=0)

  if(total>0){
   var ratio: Float =Math.min(.98f,bytes/(total).toFloat())

   bar.setProgress(Math.round(ratio*1000))

   halo.value(ratio,"DOWNLOADING")

  }
  title.setText("Updating POSTLAIN")

  status.setText("Downloading update…")

 }
fun reconnecting(attempt: Int, delay: Long): Unit {
  if(activity.isDestroyed()||!dialog.isShowing())return

  title.setText("Reconnecting")

  status.setText("Connection interrupted. Saved progress is safe.")

  metric.setText("AUTOMATIC RESUME    ·    "+(delay/1000)+"s"+(if ((attempt>0) "    ·    TRY "+attempt else "")))

  halo.setLabel("RECONNECTING")

  bar.setVisibility(View.VISIBLE)

 }
fun verified(): Unit {
  setState("Download verified","SHA-256 and Android signature checks passed.",true)

  metric.setText("SECURE DOWNLOAD COMPLETE")

  bar.setIndeterminate(false)
bar.setProgress(1000)
halo.value(1f,"VERIFIED")

 }
fun installing(): Unit {
  setState("Installing update","Applying the verified package through Android.",false)

  steps.setText("")

  halo.value(1f,"INSTALLING")

 }
fun error(text: String, retry: Runnable): Unit {
  setState("Update interrupted",text,false)

  halo.setLabel("FAILED")

  if(locked){locked=false
dialog.setCancelable(true)
}
  primary.setVisibility(View.VISIBLE)
secondary.setVisibility(View.VISIBLE)

  secondary.setText("CLOSE")
secondary.setOnClickListener({ v -> dialog.dismiss()) }
  primary.setText("RETRY NOW")
primary.setOnClickListener({ v ->primary.setVisibility(View.GONE)

   secondary.setVisibility(View.GONE)
setState("Reconnecting","Resuming secure transfer…",true)
retry.run()
})

 }
private class Halo : View() {
private val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
private var progress: Float = 0f
private var label: String = "STARTING"
constructor(a: Activity) {super(a)
setLayerType(View.LAYER_TYPE_SOFTWARE,null)
}
fun value(next: Float, text: String): Unit {progress=Math.max(0f,Math.min(1f,next))
label=text
invalidate()
}
fun setLabel(text: String): Unit {label=text
invalidate()
}
protected override fun onDraw(c: Canvas): Unit {
   super.onDraw(c)

   var cx: Float =getWidth()/2f,cy=getHeight()/2f

   var r: Float =Math.min(getWidth(),getHeight())*.37f

   paint.setShader(RadialGradient(cx,cy,r*1.35f,intArrayOf(0x443e7db8,0x1643679b,0x00152248),null,Shader.TileMode.CLAMP))

   paint.setStyle(Paint.Style.FILL)
c.drawCircle(cx,cy,r*1.35f,paint)
paint.setShader(null)

   paint.setStyle(Paint.Style.STROKE)
paint.setStrokeWidth(Math.max(3f,r*.065f))

   paint.setColor(0x557f9bc8)
c.drawCircle(cx,cy,r,paint)

   paint.setStrokeCap(Paint.Cap.ROUND)

   paint.setShader(SweepGradient(cx,cy,intArrayOf(0xffb9e7ff.toInt(),0xff538ee0.toInt(),0xffdaeaff.toInt(),0xffb9e7ff.toInt()),null))

   var rect: RectF = RectF(cx-r,cy-r,cx+r,cy+r)

   c.drawArc(rect,-90,Math.max(3,progress*360),false,paint)

   paint.setShader(null)
paint.setStyle(Paint.Style.FILL)

   paint.setColor(0xfff4f9ff.toInt())
paint.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL))

   paint.setTextSize(r*.42f)
paint.setTextAlign(Paint.Align.CENTER)

   c.drawText(Math.round(progress*100)+"%",cx,cy+r*.10f,paint)

   paint.setColor(0xffa4c3ea.toInt())
paint.setTextSize(r*.12f)

   paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL))

   c.drawText(label,cx,cy+r*.37f,paint)

  }
}
companion object {
@JvmStatic private fun gradient(colors: IntArray, radius: Int, stroke: Int): GradientDrawable {
  var shape: GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR,colors)

  shape.setCornerRadius(radius)

  if(stroke!=0)shape.setStroke(1,stroke)

  return shape

 }
@JvmStatic fun showAuto(a: Activity, current: Int, latest: Int, versionName: String, changelog: String, mandatory: Boolean): PostlainUpdateDialog {
  if(a.isFinishing()||a.isDestroyed())return null

  var ui: PostlainUpdateDialog = PostlainUpdateDialog(a,current,latest,versionName,changelog,mandatory)

  ui.locked=true

  ui.primary.setVisibility(View.GONE)
ui.secondary.setVisibility(View.GONE)

  ui.setState("Updating POSTLAIN","Preparing download…",true)

  ui.fullScreen()
return ui

 }
@JvmStatic fun show(a: Activity, current: Int, latest: Int, versionName: String, changelog: String, mandatory: Boolean, onDownload: java.util.function.Consumer<PostlainUpdateDialog>): PostlainUpdateDialog {
  if(a.isFinishing()||a.isDestroyed())return null

  var ui: PostlainUpdateDialog = PostlainUpdateDialog(a,current,latest,versionName,changelog,mandatory)

  ui.primary.setOnClickListener({ v ->ui.primary.setVisibility(View.GONE)
ui.secondary.setVisibility(View.GONE)

   ui.setState("Downloading","Secure transfer in progress…",true)
onDownload.accept(ui)
})

  ui.fullScreen()
ui.primary.requestFocus()
return ui

 }
}

}

