package com.postlain.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.AbsListView
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/** Restored Android View-based console, adapted from backup_launcher/postlain-console-v4.
 * Native Launcher snapshot is authoritative. The old Foundation and CorePro are NOT imported.
 * Only presentation primitives, composition metrics, input/focus and art behavior are retained.
 */
internal class LegacyConsoleOverlay(
    private val activity: Activity,
    private val onTab: (Int) -> Unit,
    private val onSelect: () -> Unit,
    private val onLaunch: (Int) -> Unit,
    private val onMoveTo: (Int) -> Unit,
    private val onHub: (Int) -> Unit,
    private val onBack: () -> Unit,
    private val onUpdate: () -> Unit,
    private val onSearch: () -> Unit,
    private val onReport: () -> Unit,
    private val onSoundToggle: () -> Unit,
    private val onLibraryFilter: (String) -> Unit,
    private val onRefreshApps: () -> Unit
) {
    val context: Context get() = activity
    val root: FrameLayout = FrameLayout(activity).apply {
        setBackgroundColor(Color.BLACK)
        clipChildren=false
        clipToPadding=false
    }
    private var apps: List<LauncherItem> = emptyList()
    private var screen = -1
    private var selected = -1
    private var opened = false
    private var reduceMotion = false
    private var soundEnabled = true
    private var rendererError = 0
    private var frameTime = 0f
    private var deviceModel = ""
    private var queryText = ""
    private var selectedCard: LauncherItem? = null
    private var activeIndex = 0
    private var scrollOffset = 0
    private var contentReady = false
    private var heroLabel: TextView? = null
    private var heroMeta: TextView? = null
    private var headerTabs = ArrayList<TextView>()
    private val cards = HashMap<Int,HomeCardRenderer.Tile>()
    private val homeSlots = ArrayList<FrameLayout>()
    private var railScroll: HorizontalScrollView? = null
    private var libraryGrid: GridView? = null
    private class GalleryCell(val card:FrameLayout,val art:ImageView,
                              val icon:ImageView,val title:TextView)
    private var hubRoot: View? = null
    private var cachedFrameWidth = 0
    private var cachedFrameHeight = 0

    private val stage=FrameLayout(activity).apply { clipChildren=false;clipToPadding=false }
    private val background=MainBackground(activity,true)
    private val overlayHost=FrameLayout(activity).apply { visibility=View.GONE }
    private val header=FrameLayout(activity).apply {
        background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x8f07101d.toInt(),0x2007101d,0x0007101d))
    }
    private val footer=TextView(activity)
    private val transition=ConsoleTabTransition(
        { color, phase, energy -> background.setEnvironment(color,phase,energy) },0f)

    init {
        root.addView(background,FrameLayout.LayoutParams(-1,-1))
        root.addView(stage,FrameLayout.LayoutParams(-1,-1))
        root.addView(header,FrameLayout.LayoutParams(-1,uy(105f),Gravity.TOP))
        root.addView(overlayHost,FrameLayout.LayoutParams(-1,-1))
        footer.apply {
            setTextColor(0xffafc4d8.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_PX,uy(27f).toFloat().coerceAtLeast(10f))
            typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)
            text="✥  Navigate       ✕  Select       ◯  Back       □  Options       △  Search       L1 / R1  Tabs"
            gravity=Gravity.CENTER_VERTICAL
        }
        root.addView(footer,FrameLayout.LayoutParams(-1,uy(76f),Gravity.BOTTOM).apply {
            leftMargin=ux(92f)
        })
        footer.bringToFront()
        root.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
            if(root.width>0&&root.height>0&&
                (root.width!=cachedFrameWidth||root.height!=cachedFrameHeight)) {
                cachedFrameWidth=root.width;cachedFrameHeight=root.height
                screen=-1
                contentReady=false
                val current=lastSnapshot
                if(current!=null)render(current,rendererError,apps,queryText,frameTime,deviceModel,soundEnabled)
            }
        }
        rebuildHeader(1)
    }

    private var lastSnapshot:IntArray?=null
    fun ux(v:Float):Int=max(1,((root.width.takeIf {it>0}
        ?:activity.resources.displayMetrics.widthPixels)*v/1920f).toInt())
    fun uy(v:Float):Int=max(1,((root.height.takeIf {it>0}
        ?:activity.resources.displayMetrics.heightPixels)*v/1080f).toInt())

    private fun label(text:String,size:Float,medium:Boolean=false,color:Int=Color.WHITE):TextView =
        TextView(activity).apply {
            this.text=text
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_PX,max(10,uy(size)).toFloat())
            typeface=Typeface.create(if(medium)"sans-serif-medium" else "sans-serif-light",Typeface.NORMAL)
            gravity=Gravity.CENTER_VERTICAL
            isSingleLine=true
            ellipsize=TextUtils.TruncateAt.END
        }

    private fun glass(filled:Boolean):GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        if(filled)intArrayOf(0xfff0f4fb.toInt(),0xffd9e6f4.toInt(),0xfff8fbff.toInt())
        else intArrayOf(0x7a20354d,0x66121e30,0x557c91a8)
    ).apply { cornerRadius=ux(8f).toFloat() }

    private fun action(text:String,filled:Boolean,click:()->Unit):TextView =
        label(text,27f,true,if(filled)0xff101923.toInt() else 0xffe2ebf6.toInt()).apply {
            background=glass(filled)
            gravity=Gravity.CENTER
            letterSpacing=.035f
            isFocusable=true;isClickable=true
            setOnClickListener { click() }
        }

    private fun rebuildHeader(active:Int) {
        header.removeAllViews();headerTabs.clear()
        val emblem=ImageView(activity).apply {
            setImageResource(R.drawable.postlain_icon)
            scaleType=ImageView.ScaleType.FIT_CENTER
        }
        header.addView(emblem,FrameLayout.LayoutParams(ux(92f),uy(84f),Gravity.LEFT or Gravity.CENTER_VERTICAL).apply{
            leftMargin=ux(45f)
        })
        val wordmark=label("POSTLAIN",36f,false,0xffc1ccdc.toInt()).apply {
            letterSpacing=.25f
        }
        header.addView(wordmark,FrameLayout.LayoutParams(ux(250f),-1,Gravity.LEFT).apply {
            leftMargin=ux(151f)
        })
        val navigation=LinearLayout(activity).apply { gravity=Gravity.CENTER }
        header.addView(navigation,FrameLayout.LayoutParams(-2,-1,Gravity.CENTER))
        val names=arrayOf("HOME","LIBRARY","SYSTEM")
        names.forEachIndexed { index,name ->
            val entry=LinearLayout(activity).apply {
                orientation=LinearLayout.VERTICAL
                gravity=Gravity.CENTER
                setPadding(ux(30f),0,ux(30f),0)
                isClickable=true
                setOnClickListener { onTab(index+1) }
            }
            val tab=label(name,27f,index+1==active,
                if(index+1==active)Color.WHITE else 0xffa5b2c4.toInt()).apply {
                letterSpacing=.10f;gravity=Gravity.CENTER
            }
            entry.addView(tab,LinearLayout.LayoutParams(-2,0,1f))
            val underline=View(activity).apply {
                setBackgroundColor(if(index+1==active)0xffb1d6ff.toInt() else Color.TRANSPARENT)
            }
            entry.addView(underline,LinearLayout.LayoutParams(ux(38f),uy(3f)).apply {
                bottomMargin=uy(6f)
            })
            navigation.addView(entry,LinearLayout.LayoutParams(-2,-1))
            headerTabs.add(tab)
        }
        val clock=TextClock(activity).apply {
            format24Hour="HH:mm";format12Hour="h:mm"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX,max(11,uy(31f)).toFloat())
            gravity=Gravity.RIGHT or Gravity.CENTER_VERTICAL
        }
        header.addView(clock,FrameLayout.LayoutParams(ux(120f),-1,Gravity.RIGHT).apply {
            rightMargin=ux(44f)
        })
        header.addView(ConsoleStatusIcons(activity),
            FrameLayout.LayoutParams(ux(210f),uy(67f),Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply {
                rightMargin=ux(186f)
            })
    }

    fun render(state:IntArray?,error:Int,items:List<LauncherItem>,
               query:String,frameMs:Float,device:String,soundOn:Boolean) {
        lastSnapshot=state
        rendererError=error;frameTime=frameMs;deviceModel=device;queryText=query
        val changedApps=items!==apps
        val soundChanged=soundEnabled!=soundOn
        apps=items;soundEnabled=soundOn
        val current=state?.getOrNull(0)?:0
        val motion=state?.getOrNull(5)==1
        val index=(state?.getOrNull(2)?:0).coerceIn(0,max(0,apps.lastIndex))
        val isOpen=state?.getOrNull(6)==1
        if(root.width<=0||root.height<=0)return
        background.setSceneAnimated(!motion&&current==1)
        if(current!=screen||changedApps||!contentReady) {
            screen=current
            selected=-1
            opened=false
            contentReady=true
            stage.removeAllViews()
            overlayHost.removeAllViews();overlayHost.visibility=View.GONE
            cards.clear();homeSlots.clear();railScroll=null;libraryGrid=null
            selectedCard=null;scrollOffset=0
            heroLabel=null;heroMeta=null;hubRoot=null
            if(current>0)rebuildHeader(current)
            header.visibility=if(current==0)View.GONE else View.VISIBLE
            footer.visibility=if(current==0)View.GONE else View.VISIBLE
            when(current) {
                0 -> buildBoot()
                1 -> buildHome()
                2 -> buildLibrary()
                3 -> buildSystem(motion)
            }
            transition.enter(when(current){2->"LIBRARY";3->"SYSTEM";else->"HOME"},
                stage,!motion,true)
        }
        if(current==1&&index!=selected)syncHome(index,!motion)
        if(current==2&&index!=selected)syncLibrary(index)
        if(current==3&&(motion!=reduceMotion||soundChanged))updateSystemState(motion)
        if(isOpen!=opened&&(current==1||current==2)) {
            opened=isOpen
            if(isOpen)showHub(index) else closeHub()
        }
        reduceMotion=motion
        selected=index
    }

    private fun buildBoot() {
        background.setEnvironment(0xff345a9a.toInt(),.15f,1f)
        val emblem=ImageView(activity).apply {
            setImageResource(R.drawable.postlain_icon)
            scaleType=ImageView.ScaleType.FIT_CENTER
        }
        stage.addView(emblem,FrameLayout.LayoutParams(ux(260f),uy(270f),Gravity.CENTER).apply {
            topMargin=-uy(150f)
        })
        val title=label("Welcome to Postlain Launcher",43f,false).apply {
            gravity=Gravity.CENTER;letterSpacing=.045f
        }
        stage.addView(title,FrameLayout.LayoutParams(ux(940f),uy(92f),Gravity.CENTER).apply{
            topMargin=uy(210f)
        })
        val loading=android.widget.ProgressBar(activity,null,android.R.attr.progressBarStyleSmall)
        stage.addView(loading,FrameLayout.LayoutParams(uy(64f),uy(64f),Gravity.CENTER).apply{
            topMargin=uy(385f)
        })
    }

    private val bannerCache=android.util.LruCache<String,Drawable.ConstantState>(8)
    private val missingBanners=HashSet<String>()
    private fun getBanner(item:LauncherItem):Drawable? {
        val key=item.packageId+"/"+item.activityName
        bannerCache.get(key)?.let {return it.newDrawable(activity.resources)}
        if(key in missingBanners)return null
        val banner=try {
            val pm=activity.packageManager
            pm.getActivityBanner(ComponentName(item.packageId,item.activityName))
                ?:pm.getApplicationBanner(item.packageId)
        }catch(_:Exception){null}
        if(banner==null)missingBanners.add(key)
        else banner.constantState?.let {bannerCache.put(key,it)}
        return banner
    }

    private fun buildHome() {
        val hero=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL;tag="postlain-home-hero"
        }
        stage.addView(hero,FrameLayout.LayoutParams(ux(1100f),uy(420f),
            Gravity.TOP or Gravity.LEFT).apply {
            leftMargin=ux(125f);topMargin=uy(245f)
        })
        hero.addView(label("SELECTED EXPERIENCE",22f,false,0xffaabfdf.toInt()).apply {
            letterSpacing=.24f
        },LinearLayout.LayoutParams(-1,uy(52f)))
        val title=label("YOUR COLLECTION",76f,false).apply{
            letterSpacing=.13f
            setShadowLayer(ux(22f).toFloat(),0f,uy(3f).toFloat(),0x8b050915.toInt())
        }
        heroLabel=title
        hero.addView(title,LinearLayout.LayoutParams(-1,uy(112f)))
        val meta=label("ANDROID  ·  APPLICATION",27f,false,0xffb8c9df.toInt())
        heroMeta=meta
        hero.addView(meta,LinearLayout.LayoutParams(-1,uy(50f)))
        val buttons=LinearLayout(activity).apply {gravity=Gravity.CENTER_VERTICAL}
        hero.addView(buttons,LinearLayout.LayoutParams(-1,uy(103f)).apply {
            topMargin=uy(16f)
        })
        val play=action(if(apps.isEmpty())"ADD APPS" else "▶  PLAY",true) {
            if(apps.isEmpty())onTab(2) else onLaunch(activeIndex)
        }
        buttons.addView(play,LinearLayout.LayoutParams(ux(245f),uy(80f)))
        val more=action("···",false){onHub(activeIndex)}
        buttons.addView(more,LinearLayout.LayoutParams(ux(94f),uy(80f)).apply{
            leftMargin=ux(20f)
        })
        if(apps.isEmpty()){
            stage.addView(label("Your installed applications will appear here.",32f,false,0xffa4b7d4.toInt()),
                FrameLayout.LayoutParams(ux(1200f),uy(86f),Gravity.BOTTOM or Gravity.LEFT).apply {
                    leftMargin=ux(125f);bottomMargin=uy(200f)
                })
            background.setFallback(null,0xff26324e.toInt(),false)
            return
        }
        val scroll=HorizontalScrollView(activity).apply {
            tag="postlain-home-rail"
            clipChildren=false;clipToPadding=false
            isHorizontalScrollBarEnabled=false
            isFillViewport=false
            isSmoothScrollingEnabled=true
        }
        railScroll=scroll
        stage.addView(scroll,FrameLayout.LayoutParams(-1,uy(405f),Gravity.BOTTOM).apply{
            bottomMargin=uy(116f)
        })
        val rail=LinearLayout(activity).apply {
            gravity=Gravity.CENTER_VERTICAL
            clipChildren=false;clipToPadding=false
            setPadding(ux(104f),uy(62f),ux(120f),uy(58f))
        }
        scroll.addView(rail,FrameLayout.LayoutParams(-2,-1))
        // Keep the full edge-push geometry, instantiate heavy glass/artwork tiles only near focus.
        // A library with hundreds of apps no longer allocates hundreds of GL-backed View layers.
        apps.indices.forEach { _ ->
            val slot=FrameLayout(activity).apply {clipChildren=false;clipToPadding=false}
            rail.addView(slot,LinearLayout.LayoutParams(ux(490f),uy(320f)))
            homeSlots.add(slot)
        }
        scroll.post {syncHome(activeIndex,!reduceMotion)}
    }

    private fun moveTo(index:Int) {
        if(index != activeIndex) onMoveTo(index)
    }

    private fun populateHomeCards(index:Int) {
        if(apps.isEmpty())return
        val first=(index-3).coerceAtLeast(0)
        val last=(index+6).coerceAtMost(apps.lastIndex)
        val drop=cards.keys.filter { it<first || it>last }
        for(i in drop){
            cards.remove(i)
            homeSlots[i].removeAllViews()
        }
        for(i in first..last) {
            if(cards.containsKey(i))continue
            val item=apps[i]
            val tile=HomeCardRenderer.build(this,item,
                item.icon?:android.graphics.drawable.ColorDrawable(item.accent),
                getBanner(item),null,ux(400f),uy(220f))
            homeSlots[i].addView(tile.slot,FrameLayout.LayoutParams(ux(490f),uy(320f)))
            tile.card.setOnClickListener {if(i==activeIndex)onLaunch(i) else moveTo(i)}
            tile.card.setOnLongClickListener {onHub(i);true}
            cards[i]=tile
        }
    }

    private fun syncHome(index:Int,animate:Boolean) {
        val previous=activeIndex
        activeIndex=index.coerceIn(0,max(0,apps.lastIndex))
        populateHomeCards(activeIndex)
        val item=apps.getOrNull(activeIndex)
        if(selectedCard!==item) {
            selectedCard=item
            heroLabel?.text=item?.label?.uppercase()?:"YOUR COLLECTION"
            heroMeta?.text=if(item==null)"ANDROID  ·  APPLICATIONS" else "ANDROID  ·  APPLICATION"
            val accent=HomeColorEngine.accent(item?.accent?:0xff26324e.toInt())
            background.base.setAccent(accent)
            background.atmosphere.setAccent(accent)
            background.generatedArtwork.setGame(item?.icon,item?.accent?:accent,false)
            val banner=item?.let(::getBanner)
            background.atmosphere.setArtworkPresent(banner!=null)
            if(banner!=null){
                background.previous.setImageDrawable(background.backdrop.drawable)
                background.previous.alpha=background.backdrop.alpha
                background.backdrop.setImageDrawable(banner)
                background.backdrop.alpha=0f
                background.backdrop.animate().alpha(1f).setDuration(if(animate)630L else 0L).start()
                background.previous.animate().alpha(0f).setDuration(if(animate)630L else 0L).start()
            }else{
                background.backdrop.setImageDrawable(null)
                background.backdrop.alpha=0f
                background.previous.alpha=0f
            }
            background.setFallback(item?.icon,item?.accent?:accent,banner==null)
        }
        if(previous!=activeIndex)cards[previous]?.setSelected(this,false,animate)
        cards[activeIndex]?.setSelected(this,true,animate)
        val scroll=railScroll?:return
        val step=ux(490f)
        val available=max(1,scroll.width-ux(104f)-ux(120f))
        val count=max(1,available/step)
        val wanted=when {
            activeIndex<scrollOffset -> activeIndex
            activeIndex>=scrollOffset+count -> activeIndex-count+1
            else -> scrollOffset
        }.coerceAtLeast(0)
        if(wanted!=scrollOffset) {
            scrollOffset=wanted
            if(animate)scroll.smoothScrollTo(wanted*step,0) else scroll.scrollTo(wanted*step,0)
        }
    }

    private fun buildLibrary() {
        val page=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(ux(92f),uy(118f),ux(92f),uy(94f))
        }
        stage.addView(page,FrameLayout.LayoutParams(-1,-1))
        val heading=LinearLayout(activity).apply {gravity=Gravity.CENTER_VERTICAL}
        page.addView(heading,LinearLayout.LayoutParams(-1,uy(103f)))
        heading.addView(label("LIBRARY",51f),LinearLayout.LayoutParams(0,-1,1f))
        heading.addView(label(apps.size.toString()+" APPS",24f,false,0xffb6c8db.toInt()))
        val actions=LinearLayout(activity).apply {gravity=Gravity.CENTER_VERTICAL}
        page.addView(actions,LinearLayout.LayoutParams(-1,uy(126f)).apply {
            bottomMargin=uy(21f)
        })
        val filters=arrayOf("ALL","RECENT","SEARCH","REFRESH","DETAILS")
        val widths=intArrayOf(210,190,196,255,220)
        filters.forEachIndexed { i,text ->
            val button=action(text,i==3){
                when(i) {
                    0 -> onLibraryFilter("NAME")
                    1 -> onLibraryFilter("RECENT")
                    2 -> onSearch()
                    3 -> onRefreshApps()
                    4 -> if(apps.isNotEmpty())onHub(activeIndex)
                }
            }
            actions.addView(button,LinearLayout.LayoutParams(ux(widths[i].toFloat()),uy(65f)).apply{
                rightMargin=ux(17f)
            })
        }

        val available=max(1,root.width-ux(184f))
        val desired=max(1,ux(390f))
        val columns=(available/(desired+ux(24f))).coerceIn(1,6)
        val cellWidth=max(ux(220f),(available-ux(24f)*columns)/columns)
        val artHeight=max(uy(165f),(cellWidth*.47f).toInt())
        // GridView recycles actual Views while preserving the original scrollable gallery.
        // Never allocate a drawable hierarchy for every installed application on one frame.
        val grid=GridView(activity).apply {
            numColumns=columns
            columnWidth=cellWidth
            horizontalSpacing=ux(24f)
            verticalSpacing=uy(25f)
            stretchMode=GridView.NO_STRETCH
            gravity=Gravity.CENTER_HORIZONTAL
            isVerticalScrollBarEnabled=false
            clipChildren=false
            clipToPadding=false
            selector=android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }
        libraryGrid=grid
        page.addView(grid,LinearLayout.LayoutParams(-1,0,1f))
        grid.adapter=object:BaseAdapter() {
            override fun getCount():Int=apps.size
            override fun getItem(position:Int):Any=apps[position]
            override fun getItemId(position:Int):Long=position.toLong()
            override fun getView(position:Int,convertView:View?,parent:ViewGroup):View {
                val cell=convertView as? LinearLayout ?: LinearLayout(activity).apply {
                    orientation=LinearLayout.VERTICAL
                    clipChildren=false
                    clipToPadding=false
                    layoutParams=AbsListView.LayoutParams(cellWidth,artHeight+uy(35f))
                }
                val tile=(cell.tag as? GalleryCell) ?: run {
                    val frame=FrameLayout(activity).apply {clipToOutline=true}
                    val image=ImageView(activity).apply {
                        scaleType=ImageView.ScaleType.CENTER_CROP
                        alpha=.42f
                    }
                    frame.addView(image,FrameLayout.LayoutParams(-1,-1))
                    val icon=ImageView(activity).apply {scaleType=ImageView.ScaleType.FIT_CENTER}
                    frame.addView(icon,FrameLayout.LayoutParams(cellWidth/3,cellWidth/3,
                        Gravity.LEFT or Gravity.CENTER_VERTICAL).apply {leftMargin=ux(14f)})
                    cell.addView(frame,LinearLayout.LayoutParams(-1,artHeight))
                    val title=label("",25f,false,0xffcddcf0.toInt())
                    cell.addView(title,LinearLayout.LayoutParams(-1,uy(35f)))
                    GalleryCell(frame,image,icon,title).also {cell.tag=it}
                }
                val item=apps[position]
                tile.card.background=GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(HomeColorEngine.blend(item.accent,0xff14243f.toInt(),.25f),
                        HomeColorEngine.shade(item.accent,.28f))).apply {
                    cornerRadius=ux(24f).toFloat()
                    setStroke(if(position==activeIndex)ux(4f) else ux(1f),
                        if(position==activeIndex)0xffdcecff.toInt() else 0x448da6c4)
                }
                val banner=getBanner(item)
                tile.art.visibility=if(banner==null)View.GONE else View.VISIBLE
                tile.art.setImageDrawable(banner)
                tile.icon.setImageDrawable(item.icon)
                tile.title.text=item.label
                val scale=if(position==activeIndex)1.06f else 1f
                tile.card.scaleX=scale;tile.card.scaleY=scale
                return cell
            }
        }
        grid.setOnItemClickListener { _,_,position,_ ->
            if(position==activeIndex)onHub(position) else moveTo(position)
        }
        grid.post {syncLibrary(activeIndex)}
    }

    private fun syncLibrary(index:Int) {
        val previous=activeIndex
        activeIndex=index
        val grid=libraryGrid?:return
        val first=grid.firstVisiblePosition
        for(i in 0 until grid.childCount) {
            val position=first+i
            if(position!=previous && position!=index)continue
            val tile=(grid.getChildAt(i)?.tag as? GalleryCell)?:continue
            val chosen=position==index
            (tile.card.background as? GradientDrawable)?.setStroke(
                if(chosen)ux(4f) else ux(1f),
                if(chosen)0xffdcecff.toInt() else 0x448da6c4)
            tile.card.animate().cancel()
            val scale=if(chosen)1.06f else 1f
            if(reduceMotion) {
                tile.card.scaleX=scale;tile.card.scaleY=scale
            }else tile.card.animate().scaleX(scale).scaleY(scale).setDuration(190).start()
        }
        if(index < first || index >= first+grid.childCount) {
            grid.smoothScrollToPosition(index)
        }
    }

    private fun buildSystem(reduce:Boolean) {
        val page=LinearLayout(activity).apply {
            orientation=LinearLayout.HORIZONTAL
            setPadding(ux(92f),uy(148f),ux(112f),uy(88f))
        }
        stage.addView(page,FrameLayout.LayoutParams(-1,-1))
        val left=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
        page.addView(left,LinearLayout.LayoutParams(0,-1,1f))
        left.addView(label("SYSTEM",56f),LinearLayout.LayoutParams(-1,uy(108f)))
        val groups=arrayOf("APPEARANCE","AUDIO","DEVICE","LIBRARY","SUPPORT")
        groups.forEachIndexed { i,name ->
            val row=label(name,29f,i==0,if(i==0)Color.WHITE else 0xffb4c3d9.toInt()).apply {
                isClickable=true
                setPadding(ux(18f),0,0,0)
                background=if(i==0)glass(false) else null
                setOnClickListener {
                    when(i) {
                        0 -> onSelect()
                        1 -> onSoundToggle()
                        2 -> onReport()
                        3 -> onTab(2)
                        else -> onReport()
                    }
                }
            }
            left.addView(row,LinearLayout.LayoutParams(-1,uy(104f)))
        }
        val divider=View(activity).apply{setBackgroundColor(0x4dc8d7e9)}
        page.addView(divider,LinearLayout.LayoutParams(ux(2f),-1).apply{
            leftMargin=ux(40f);rightMargin=ux(46f)
        })
        val right=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL}
        page.addView(right,LinearLayout.LayoutParams(0,-1,2f))
        right.addView(label("POSTLAIN  /  SYSTEM",26f,true,0xffadc4df.toInt()),
            LinearLayout.LayoutParams(-1,uy(65f)))
        right.addView(label("Appearance",44f),LinearLayout.LayoutParams(-1,uy(108f)))
        right.addView(action(if(reduce)"REDUCE MOTION   ON" else "REDUCE MOTION   OFF",false){
            onSelect()
        },LinearLayout.LayoutParams(-1,uy(96f)))
        right.addView(action("CHECK FOR UPDATES",false){onUpdate()},
            LinearLayout.LayoutParams(-1,uy(96f)).apply{topMargin=uy(12f)})
        right.addView(action("NAVIGATION AUDIO",false){onSoundToggle()},
            LinearLayout.LayoutParams(-1,uy(96f)).apply{topMargin=uy(12f)})
        right.addView(action("EXPORT DIAGNOSTICS",false){onReport()},
            LinearLayout.LayoutParams(-1,uy(96f)).apply{topMargin=uy(12f)})
    }

    private fun updateSystemState(motion:Boolean) {
        if(screen==3) {
            buildSystemForChange()
        }
    }
    private fun buildSystemForChange() {
        stage.removeAllViews()
        buildSystem(lastSnapshot?.getOrNull(5)==1)
    }

    private fun showHub(index:Int) {
        if(apps.isEmpty())return
        val chosen=apps.getOrNull(index)?:return
        activeIndex=index
        overlayHost.removeAllViews()
        overlayHost.visibility=View.VISIBLE
        val dim=View(activity).apply {
            setBackgroundColor(0xba050a16.toInt())
            setOnClickListener {onBack()}
        }
        overlayHost.addView(dim,FrameLayout.LayoutParams(-1,-1))
        val sheet=FrameLayout(activity).apply {
            background=GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xec3c5371.toInt(),0xf80c1729.toInt()))
        }
        overlayHost.addView(sheet,FrameLayout.LayoutParams(-1,uy(690f),Gravity.BOTTOM))
        val icon=ImageView(activity).apply{
            setImageDrawable(chosen.icon);scaleType=ImageView.ScaleType.FIT_CENTER
        }
        sheet.addView(icon,FrameLayout.LayoutParams(ux(150f),uy(150f)).apply{
            leftMargin=ux(50f);topMargin=uy(95f)
        })
        sheet.addView(label(chosen.label.uppercase(),59f),FrameLayout.LayoutParams(ux(1020f),uy(92f)).apply{
            leftMargin=ux(226f);topMargin=uy(105f)
        })
        sheet.addView(label("APPLICATION  /  READY ON DEVICE",29f,false,0xffb4cce7.toInt()),
            FrameLayout.LayoutParams(ux(940f),uy(65f)).apply {
                leftMargin=ux(230f);topMargin=uy(191f)
            })
        sheet.addView(action("▶  PLAY",true){onBack();onLaunch(index)},
            FrameLayout.LayoutParams(ux(270f),uy(80f)).apply{
                leftMargin=ux(1500f);topMargin=uy(110f)
            })
        sheet.addView(action("◯  BACK",false){onBack()},
            FrameLayout.LayoutParams(ux(230f),uy(80f)).apply{
                leftMargin=ux(1500f);topMargin=uy(212f)
            })
        hubRoot=sheet
        footer.bringToFront()
    }

    private fun closeHub() {
        overlayHost.removeAllViews()
        overlayHost.visibility=View.GONE
        hubRoot=null
        opened=false
        footer.bringToFront()
    }

    fun loadCover(target:ImageView,source:String,width:Int,fade:Boolean) {
        // Existing SAF artwork is permitted, but never synthesize a fake game banner.
        if(source.isBlank())return
        try {
            val uri=android.net.Uri.parse(source)
            val bitmap=activity.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)
            }
            if(bitmap!=null)target.setImageBitmap(bitmap)
        }catch(_:Exception) { target.setImageDrawable(null) }
    }

    fun openSelectedHub() { if(screen==1||screen==2)onHub(activeIndex) }

    fun handleBack():Boolean {
        if(overlayHost.visibility==View.VISIBLE) {onBack();return true}
        return false
    }
}
