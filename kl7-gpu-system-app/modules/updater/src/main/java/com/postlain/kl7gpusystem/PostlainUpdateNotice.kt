package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** Update acknowledgements remain pending until explicitly closed by the user. */
object PostlainUpdateNotice {
    private const val PREF = "postlain_update_notices"
    private val LOCK = Any()
    private var showing: Dialog? = null
    private var owner: Activity? = null

    private fun store(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun array(raw: String?): JSONArray = try {
        JSONArray(raw ?: "[]")
    } catch (_: Exception) { JSONArray() }

    private fun record(context: Context, id: String, title: String, detail: String) {
        synchronized(LOCK) {
            val prefs = store(context)
            var known = array(prefs.getString("known", "[]"))
            if ((0 until known.length()).any { known.optString(it) == id }) return
            val pending = array(prefs.getString("pending", "[]"))
            try {
                pending.put(JSONObject().put("id", id).put("title", title)
                    .put("detail", detail).put("timestamp", System.currentTimeMillis()))
                known.put(id)
                if (known.length() > 100) {
                    val recent = JSONArray()
                    for (i in known.length() - 100 until known.length()) recent.put(known.optString(i))
                    known = recent
                }
                if (!prefs.edit().putString("known", known.toString())
                        .putString("pending", pending.toString()).commit())
                    PostlainLogger.warn("updater", "NOTICE_PERSIST_FAILED", "Pending update notice was not saved")
            } catch (error: Exception) {
                PostlainLogger.error("updater", "NOTICE_RECORD_FAILED", error)
            }
        }
    }

    @JvmStatic fun recordApk(context: Context, from: Int, target: Int,
                             version: String?, changelog: String?) {
        if (target <= 0 || target <= from) return
        val title = "Core APK · $from → $target" +
            if (!version.isNullOrEmpty()) " ($version)" else ""
        record(context, "apk-$target", title,
            if (changelog.isNullOrEmpty()) "POSTLAIN Launcher Core updated." else changelog)
    }

    @JvmStatic fun recordModule(context: Context, module: String?, previous: String?,
                                current: String?, changelog: String?) {
        if (module == null || !module.matches(Regex("[a-z0-9][a-z0-9-]{0,63}")) ||
            current == null || !current.matches(Regex("[0-9A-Za-z][0-9A-Za-z.+-]{0,63}"))) return
        record(context, "module-$module-$current", "$module · $previous → $current",
            if (changelog.isNullOrEmpty()) "Component updated." else changelog)
    }

    private fun dp(activity: Activity, value: Float): Int =
        (activity.resources.displayMetrics.density * value).roundToInt()

    private fun label(activity: Activity, value: String, size: Int, color: Int, bold: Boolean) =
        TextView(activity).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            setPadding(0, dp(activity, 4f), 0, dp(activity, 4f))
        }

    private fun gradient(activity: Activity, top: Int, bottom: Int, radius: Int) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
            cornerRadius = dp(activity, radius.toFloat()).toFloat()
            setStroke(dp(activity, 1f), 0xff607eaa.toInt())
        }

    @JvmStatic fun showPending(activity: Activity?) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        synchronized(LOCK) {
            val events = array(store(activity).getString("pending", "[]"))
            if (events.length() == 0) return
            if (showing?.isShowing == true) {
                if (owner === activity) return
                showing?.dismiss()
            }
            val dialog = Dialog(activity)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            dialog.setCancelable(false)
            dialog.setCanceledOnTouchOutside(false)
            val content = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(activity, 28f), dp(activity, 20f),
                    dp(activity, 28f), dp(activity, 20f))
                background = gradient(activity, 0xff1b2d4c.toInt(), 0xff080e1b.toInt(), 22)
            }
            content.addView(label(activity, "POSTLAIN / SYSTEM SOFTWARE", 12, 0xffa9c5ef.toInt(), true))
            content.addView(label(activity, "Update completed", 28, Color.WHITE, true))
            content.addView(label(activity, events.length().toString() + " updated component(s)", 14,
                0xffadc2e1.toInt(), false))
            val scroll = ScrollView(activity)
            val rows = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(activity, 10f), 0, dp(activity, 10f))
            }
            for (i in 0 until events.length()) {
                val event = events.optJSONObject(i) ?: continue
                val item = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(activity, 13f), dp(activity, 9f),
                        dp(activity, 13f), dp(activity, 9f))
                    background = gradient(activity, 0xff273955.toInt(), 0xff172338.toInt(), 10)
                }
                item.addView(label(activity, event.optString("title", "Update"), 17, Color.WHITE, true))
                item.addView(label(activity, event.optString("detail", "Updated."), 13, 0xffbdcfe7.toInt(), false))
                rows.addView(item, LinearLayout.LayoutParams(-1, -2)
                    .apply { bottomMargin = dp(activity, 9f) })
            }
            scroll.addView(rows)
            content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            val close = label(activity, "✕   CLOSE", 18, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                setPadding(dp(activity, 16f), dp(activity, 12f),
                    dp(activity, 16f), dp(activity, 12f))
                background = gradient(activity, 0xff416baf.toInt(), 0xff254777.toInt(), 12)
            }
            content.addView(close, LinearLayout.LayoutParams(-1, -2)
                .apply { topMargin = dp(activity, 10f) })
            close.setOnClickListener {
                synchronized(LOCK) {
                    store(activity).edit().putString("pending", "[]").commit()
                    dialog.dismiss()
                    if (showing === dialog) {
                        showing = null
                        owner = null
                    }
                }
            }
            dialog.setContentView(content)
            dialog.show()
            dialog.window?.let { window ->
                window.setBackgroundDrawableResource(android.R.color.transparent)
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                val metrics = activity.resources.displayMetrics
                val attrs = window.attributes
                attrs.dimAmount = .85f
                attrs.width = (metrics.widthPixels * .90f).roundToInt()
                attrs.height = (metrics.heightPixels * .90f).roundToInt()
                window.attributes = attrs
            }
            showing = dialog
            owner = activity
            close.requestFocus()
        }
    }
}
