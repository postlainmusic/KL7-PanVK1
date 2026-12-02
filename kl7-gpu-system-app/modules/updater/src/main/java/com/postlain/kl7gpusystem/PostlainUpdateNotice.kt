package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/** Acknowledgement is persisted until the user explicitly presses Close. */
class PostlainUpdateNotice {
private constructor() {}
companion object {
private val PREF: String = "postlain_update_notices"
private @JvmField val LOCK: Any = Object()
private lateinit var showing: Dialog
private lateinit var owner: Activity
@JvmStatic private fun store(c: Context): SharedPreferences {
        return c.getApplicationContext().getSharedPreferences(PREF,Context.MODE_PRIVATE)

    }
@JvmStatic private fun array(text: String): JSONArray {
        try{return JSONArray(text)
}catch (ignored: Exception){return JSONArray()
}
    }
@JvmStatic private fun record(context: Context, id: String, title: String, detail: String): Unit {
        synchronized(LOCK){
            var p: SharedPreferences = store(context)

            var known: JSONArray = array(p.getString("known","[]"))

            for (i in 0 until (known.length()))if(id.equals(known.optString(i)))return

            var pending: JSONArray = array(p.getString("pending","[]"))

            try{
                var event: JSONObject = JSONObject()

                event.put("id",id)
event.put("title",title)

                event.put("detail",detail)
event.put("timestamp",System.currentTimeMillis())

                pending.put(event)
known.put(id)

                if(known.length()>100){
                    var last: JSONArray = JSONArray()

                    for(var i: Int =known.length()-100
i<known.length()
i++)last.put(known.optString(i))

                    known=last

                }
                if(!p.edit().putString("known",known.toString())
                    .putString("pending",pending.toString()).commit())
                    PostlainLogger.warn("updater","NOTICE_PERSIST_FAILED","Pending update notice was not saved")

            }catch (e: Exception){PostlainLogger.error("updater","NOTICE_RECORD_FAILED",e)
}
        }
    }
@JvmStatic public fun recordApk(c: Context, from: Int, target: Int, version: String, changelog: String): Unit {
        if(target<=0||target<=from)return

        var title: String = "Core APK · "+from+" → "+target

        if(version!=null&&!version.isEmpty())title+=" ("+version+")"

        record(c,"apk-"+target,title,changelog==(if (null||changelog.isEmpty()) "POSTLAIN Launcher Core updated." else changelog))

    }
@JvmStatic public fun recordModule(c: Context, module: String, previous: String, current: String, changelog: String): Unit {
        if(module==null||!module.matches("[a-z0-9][a-z0-9-]{0,63}")||
           current==null||!current.matches("[0-9A-Za-z][0-9A-Za-z.+-]{0,63}"))return

        record(c,"module-"+module+"-"+current,module+" · "+previous+" → "+current,
            changelog==(if (null||changelog.isEmpty()) "Component updated." else changelog))

    }
@JvmStatic private fun dp(a: Activity, value: Float): Int {
        return Math.round(a.getResources().getDisplayMetrics().density*value)

    }
@JvmStatic private fun text(a: Activity, content: String, size: Int, color: Int, bold: Boolean): TextView {
        var v: TextView = TextView(a)

        v.setText(content)
v.setTextSize(size)
v.setTextColor(color)

        v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL))

        v.setPadding(0,dp(a,4),0,dp(a,4))
return v

    }
@JvmStatic private fun background(top: Int, bottom: Int, radius: Float, a: Activity): GradientDrawable {
        var shape: GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(top,bottom))

        shape.setCornerRadius(dp(a,radius))
shape.setStroke(dp(a,1),0xff607eaa.toInt())

        return shape

    }
@JvmStatic public fun showPending(a: Activity): Unit {
        if(a==null||a.isFinishing()||a.isDestroyed())return

        synchronized(LOCK){
            var pending: JSONArray = array(store(a).getString("pending","[]"))

            if(pending.length()==0)return

            if(showing!=null&&showing.isShowing()){
                if(owner==a)return

                showing.dismiss()

            }
            var dialog: Dialog = Dialog(a)

            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

            dialog.setCancelable(false)
dialog.setCanceledOnTouchOutside(false)

            var content: LinearLayout = LinearLayout(a)

            content.setOrientation(LinearLayout.VERTICAL)

            content.setPadding(dp(a,28),dp(a,20),dp(a,28),dp(a,20))

            content.setBackground(background(0xff1b2d4c.toInt(),0xff080e1b.toInt(),22,a))

            content.addView(text(a,"POSTLAIN  /  SYSTEM SOFTWARE",12,0xffa9c5ef.toInt(),true))

            content.addView(text(a,"Update completed",28,Color.WHITE,true))

            content.addView(text(a,pending.length()+" updated component(s)",14,0xffadc2e1.toInt(),false))

            var scroll: ScrollView = ScrollView(a)

            var rows: LinearLayout = LinearLayout(a)

            rows.setOrientation(LinearLayout.VERTICAL)

            rows.setPadding(0,dp(a,10),0,dp(a,10))

            for (i in 0 until (pending.length())){
                var event: JSONObject = pending.optJSONObject(i)
if(event==null)continue

                var block: LinearLayout = LinearLayout(a)

                block.setOrientation(LinearLayout.VERTICAL)

                block.setPadding(dp(a,13),dp(a,9),dp(a,13),dp(a,9))

                block.setBackground(background(0xff273955.toInt(),0xff172338.toInt(),10,a))

                block.addView(text(a,event.optString("title","Update"),17,Color.WHITE,true))

                block.addView(text(a,event.optString("detail","Updated."),13,0xffbdcfe7.toInt(),false))

                LinearLayout.LayoutParams box=LinearLayout.LayoutParams(-1,-2)

                box.bottomMargin=dp(a,9)
rows.addView(block,box)

            }
            scroll.addView(rows)

            content.addView(scroll,LinearLayout.LayoutParams(-1,0,1))

            var close: TextView = text(a,"✕   CLOSE",18,Color.WHITE,true)

            close.setGravity(Gravity.CENTER)

            close.setFocusable(true)
close.setClickable(true)

            close.setPadding(dp(a,16),dp(a,12),dp(a,16),dp(a,12))

            close.setBackground(background(0xff416baf.toInt(),0xff254777.toInt(),12,a))

            LinearLayout.LayoutParams action=LinearLayout.LayoutParams(-1,-2)

            action.topMargin=dp(a,10)
content.addView(close,action)

            close.setOnClickListener({ v ->
                synchronized(LOCK){
                    store(a).edit().putString("pending","[]").commit()

                    dialog.dismiss()

                    if(showing==dialog){showing=null
owner=null
}
                }
            })

            dialog.setContentView(content)

            dialog.show()

            var w: Window = dialog.getWindow()

            if(w!=null){
                w.setBackgroundDrawableResource(android.R.color.transparent)

                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)

                WindowManager.LayoutParams p=w.getAttributes()

                p.dimAmount=0.85f

                var m: DisplayMetrics = a.getResources().getDisplayMetrics()

                p.width=Math.round(m.widthPixels*.90f)

                p.height=Math.round(m.heightPixels*.90f)

                w.setAttributes(p)

            }
            showing=dialog
owner=a

            close.requestFocus()

        }
    }
}

}

