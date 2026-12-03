package com.postlain.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** Text and brand presentation for the real native Launcher snapshot.
 * The GLES2 reference engine renders atmospheric quads, not text or icons.
 * All views are Android-owned; this is NOT a game scanner or a finished UI. */
internal class ConsoleOverlay(
    private val context: Context,
    private val onTab: (Int) -> Unit,
    private val onSelect: () -> Unit,
    private val onLaunch: (Int) -> Unit
) {
    val root = FrameLayout(context)
    private val shell = FrameLayout(context)
    private val boot = LinearLayout(context)
    private val title: TextView
    private val subtitle: TextView
    private val detail: TextView
    private val status: TextView
    private val bootStatus: TextView
    private val launchAction: TextView
    private var selectedLaunchIndex = -1
    private val tabs: List<TextView>
    private var lastKey = ""
    private var bootExiting = false
    private var toggleText: TextView? = null
    private val pale = Color.rgb(237, 241, 249)
    private val dim = Color.rgb(167, 179, 197)
    private fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()
    private fun label(value: String, sp: Float, color: Int = pale, heavy: Boolean = false) =
        TextView(context).apply {
            text = value; setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            if (heavy) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            includeFontPadding = false
        }
    init {
        // A transparent scrim preserves the actual GLES output while making text legible.
        root.addView(View(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xD0091122.toInt(), 0x48071222, 0x95050918.toInt()))
        }, FrameLayout.LayoutParams(-1,-1))
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20),dp(7),dp(20),dp(7))
        }
        header.addView(ImageView(context).apply {
            setImageResource(R.drawable.postlain_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(29),dp(29)))
        header.addView(label("POSTLAIN",12f,pale,true).apply { letterSpacing = .14f },
            LinearLayout.LayoutParams(-2,-2).apply { leftMargin=dp(9) })
        header.addView(View(context), LinearLayout.LayoutParams(0,1,1f))
        tabs = listOf("HOME","LIBRARY","SYSTEM").mapIndexed { index, name ->
            label(name,10f,dim,true).apply {
                setPadding(dp(8),dp(8),dp(8),dp(8))
                setOnClickListener { onTab(index+1) }
            }.also { header.addView(it) }
        }
        shell.addView(header,FrameLayout.LayoutParams(-1,-2,Gravity.TOP))
        val column = LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
        column.addView(label("POSTLAIN  /  DEVELOPER PREVIEW",9f,dim,true).apply { letterSpacing=.15f })
        title = label("WELCOME TO POSTLAIN",29f,pale,true)
        column.addView(title,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(12) })
        subtitle = label("The native console is starting.",13f)
        column.addView(subtitle,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(6) })
        detail = label("",10f,dim)
        column.addView(detail,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10) })
        launchAction = label("OPEN SELECTED APP",11f,pale,true).apply {
            setPadding(dp(16),dp(12),dp(16),dp(12))
            background = GradientDrawable().apply {
                setColor(0x88344763.toInt()); cornerRadius = dp(8).toFloat()
                setStroke(dp(1), 0x888FA7C5.toInt())
            }
            visibility = View.GONE
            setOnClickListener { if (selectedLaunchIndex >= 0) onLaunch(selectedLaunchIndex) }
        }
        column.addView(launchAction,LinearLayout.LayoutParams(-2,-2).apply { topMargin=dp(16) })
        shell.addView(column,FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL).apply {
            leftMargin=dp(38); rightMargin=dp(22)
        })
        val footer = LinearLayout(context).apply {
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(20),dp(7),dp(20),dp(10))
        }
        footer.addView(label("✕ SELECT     ◯ BACK     ↑ ↓ TABS",9f,dim))
        footer.addView(label("   ✕ TOGGLE",9f,dim).apply {
            visibility=View.GONE; setOnClickListener { onSelect() }
        }.also { toggle -> toggleText=toggle })
        footer.addView(View(context),LinearLayout.LayoutParams(0,1,1f))
        status=label("GLES2 / STARTING",9f,dim)
        footer.addView(status)
        shell.addView(footer,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM))
        root.addView(shell,FrameLayout.LayoutParams(-1,-1))
        shell.visibility=View.GONE

        boot.orientation=LinearLayout.VERTICAL
        boot.gravity=Gravity.CENTER
        boot.setBackgroundColor(0xE8090D18.toInt())
        boot.addView(ImageView(context).apply {
            setImageResource(R.drawable.postlain_icon)
            scaleType=ImageView.ScaleType.FIT_CENTER
        },LinearLayout.LayoutParams(dp(82),dp(82)))
        boot.addView(label("WELCOME TO POSTLAIN",17f,pale,true).apply { letterSpacing=.12f },
            LinearLayout.LayoutParams(-2,-2).apply { topMargin=dp(10) })
        bootStatus=label("INITIALIZING CONSOLE",9f,dim).apply { letterSpacing=.12f }
        boot.addView(bootStatus,LinearLayout.LayoutParams(-2,-2).apply { topMargin=dp(10) })
        boot.addView(ProgressBar(context,null,android.R.attr.progressBarStyleSmall),
            LinearLayout.LayoutParams(dp(22),dp(22)).apply { topMargin=dp(12) })
        root.addView(boot,FrameLayout.LayoutParams(-1,-1))
    }
    fun render(snapshot: IntArray?, rendererError: Int, appLabels: List<String>) {
        if (snapshot == null || snapshot.size < 8) {
            if (rendererError != 0) bootStatus.text="NATIVE INITIALIZATION ERROR / "+rendererError
            return
        }
        val screen=snapshot[0]
        if(screen==0)return
        if(boot.visibility==View.VISIBLE && !bootExiting) {
            bootExiting=true
            boot.animate().alpha(0f).setDuration(280L).withEndAction { boot.visibility=View.GONE }.start()
        }
        shell.visibility=View.VISIBLE
        status.text=if(rendererError==0)"GLES2 / LIVE" else "RENDER ERROR / "+rendererError
        val key=listOf(snapshot[0],snapshot[2],snapshot[4],snapshot[5],snapshot[6],appLabels.getOrNull(snapshot[2])).joinToString(":")
        if(key==lastKey)return
        lastKey=key
        tabs.forEachIndexed { i,t ->
            t.setTextColor(if(i+1==screen)pale else dim)
            t.alpha=if(i+1==screen)1f else .65f
        }
        toggleText?.visibility=if(screen==3)View.VISIBLE else View.GONE
        selectedLaunchIndex = -1
        launchAction.visibility = View.GONE
        when(screen){
            1->{title.text="WELCOME TO POSTLAIN";subtitle.text="Your console, taking shape."
                detail.text="HOME / NATIVE DEVELOPMENT PREVIEW"}
            2->{val selected=appLabels.getOrNull(snapshot[2])
                title.text=if(snapshot[4]==0)"NO LAUNCHABLE APPS FOUND" else "LIBRARY"
                subtitle.text=if(selected==null)"Your launchable apps will appear here." else selected+"  /  "+(snapshot[2]+1)+" of "+snapshot[4]
                detail.text=if(selected==null)"Only Android-visible launchable activities are listed." else if(snapshot[6]==1)"Tap OPEN SELECTED APP or press Select again." else "Press Select to preview this app."
                if(selected!=null && snapshot[6]==1) {
                    selectedLaunchIndex=snapshot[2]
                    launchAction.visibility=View.VISIBLE
                }}
            3->{title.text="SYSTEM";subtitle.text="Reduce motion  /  "+if(snapshot[5]==1)"ON" else "OFF"
                detail.text="This preference is session-only. Press X to toggle."}
        }
    }
}
