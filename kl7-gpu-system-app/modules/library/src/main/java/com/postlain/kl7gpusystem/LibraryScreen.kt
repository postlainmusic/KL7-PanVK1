package com.postlain.kl7gpusystem

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import android.media.AudioTrack
import android.media.AudioFormat
import android.media.AudioAttributes
import java.util.*
import java.io.*

/** Separate LIBRARY presentation. Navigation and lifecycle remain owned by FeatureHost. */
class LibraryScreen {
private constructor() {}
companion object {
@JvmStatic fun render(host: FeatureHost): Unit {
        var scene: FrameLayout = FrameLayout(host)

        host.featureStage().addView(scene,FrameLayout.LayoutParams(-1,-1))

        var page: LinearLayout = LinearLayout(host)
page.setOrientation(LinearLayout.VERTICAL)

        page.setPadding(host.ux(host.featureExperienceConfig().libraryPaddingLeft),host.uy(host.featureExperienceConfig().libraryPaddingTop),host.ux(host.featureExperienceConfig().libraryPaddingRight),host.uy(host.featureExperienceConfig().libraryPaddingBottom))

        scene.addView(page,FrameLayout.LayoutParams(-1,-1))

        var header: LinearLayout = LinearLayout(host)
header.setGravity(Gravity.CENTER_VERTICAL)

        page.addView(header,LinearLayout.LayoutParams(-1,host.uy(host.featureExperienceConfig().libraryHeaderHeight)))

        var heading: TextView = host.cinematicText(host.L("nav.library"),51,false)

        header.addView(heading,LinearLayout.LayoutParams(0,-1,1))

        var games: MutableList<ResolveInfo> = host.selectedApps()

        var count: TextView = host.cinematicText(host.linguaFormat("library.count",games.size()),24,false)

        count.setTextColor(0xffb6c8db.toInt())
header.addView(count)

        var controls: LinearLayout = LinearLayout(host)
controls.setGravity(Gravity.CENTER_VERTICAL)

        LinearLayout.LayoutParams filters=LinearLayout.LayoutParams(-1,host.uy(host.featureExperienceConfig().libraryFilterHeight))

        filters.bottomMargin=host.uy(host.featureExperienceConfig().libraryFilterBottomMargin)
page.addView(controls,filters)

        var all: TextView = host.consoleTab(host.L("library.all"),com.postlain.foundation.PortableConsoleLibrary.filterSelected(host.featureFilter(),"NAME"))

        var recent: TextView = host.consoleTab("RECENT",com.postlain.foundation.PortableConsoleLibrary.filterSelected(host.featureFilter(),"RECENT"))

        var searchButton: TextView = host.consoleTab(host.L("library.search"),com.postlain.foundation.PortableConsoleLibrary.hasSearch(host.featureSearch()))

        var add: TextView = host.v3Action(host.L("library.add"),true)

        var remove: TextView = host.consoleTab(host.L("library.remove"),false)

        TextView[] actions={all,recent,searchButton,add,remove}

        var widths: IntArray ={210,190,196,255,220}

        remove.setOnClickListener({ v ->if(host.featureSelected()!=null&&host.featureSelectedPackages().contains(host.featureSelected().activityInfo.packageName))host.showGameDetails(host.featureSelected())
else host.showInfo(host.L("library.remove"),host.L("library.select_first"))
})

        for (i in 0 until (actions.length)){
            LinearLayout.LayoutParams lp=LinearLayout.LayoutParams(host.ux(widths[i]),host.uy(65))

            lp.rightMargin=host.ux(17)
controls.addView(actions[i],lp)

        }
        all.setOnClickListener({ v ->host.featureSetFilter("NAME")
host.featureSetSearch("")
host.showTab("LIBRARY")
})

        recent.setOnClickListener({ v ->host.featureSetFilter("RECENT")
host.showTab("LIBRARY")
})

        searchButton.setOnClickListener({ v ->
            var query: EditText = EditText(host)
query.setTextColor(Color.WHITE)

            query.setSingleLine(true)
query.setText(host.featureSearch())
query.setHint(host.L("library.search_hint"))

            var form: LinearLayout = LinearLayout(host)
form.setOrientation(LinearLayout.VERTICAL)

            form.addView(query,LinearLayout.LayoutParams(-1,host.dp(55)))

            android.app.Dialog d=host.panel(host.L("library.search_title"),form)

            var submit: TextView = host.v3Action(host.L("library.search"),true)

            form.addView(submit,LinearLayout.LayoutParams(-1,host.dp(52)))

            submit.setOnClickListener({ button ->host.featureSetSearch(query.getText().toString().trim())
d.dismiss()
host.showTab("LIBRARY")
})

            d.show()

        })

        add.setOnClickListener({ v -> host.showAndroidAppPicker()) }
        var addFolder: TextView = host.v3Action(host.configText("IMPORT FOLDER","NHẬP THƯ MỤC"),false)

        LinearLayout.LayoutParams folderButton=LinearLayout.LayoutParams(host.ux(255),host.uy(65))

        folderButton.leftMargin=host.ux(12)
controls.addView(addFolder,folderButton)

        addFolder.setOnClickListener({ v -> RuntimeGameCatalog.choose(host)) }
        var normalizedLabels: MutableList<String> = ArrayList<>(games.size())

        var playedAt: MutableList<Long> = ArrayList<>(games.size())

        for (game in games){
            normalizedLabels.add(game.loadLabel(host.getPackageManager()).toString().toLowerCase(Locale.ROOT))

            playedAt.add(host.getPreferences(host.MODE_PRIVATE).getLong("played_"+game.activityInfo.packageName,0))

        }
        var visibleGames: MutableList<ResolveInfo> = ArrayList<>()

        for (index in com.postlain.foundation.PortableConsoleLibrary.selectIndices(
                normalizedLabels,playedAt,host.featureFilter(),host.featureSearch().toLowerCase(Locale.ROOT)))
            visibleGames.add(games.get(index))

        var scroll: ScrollView = ScrollView(host)
scroll.setVerticalScrollBarEnabled(false)

        scroll.setClipToPadding(false)
scroll.setClipChildren(false)

        page.addView(scroll,LinearLayout.LayoutParams(-1,0,1))

        var available: Int =Math.max(1,host.getResources().getDisplayMetrics().widthPixels-host.ux(host.featureExperienceConfig().libraryPaddingLeft+host.featureExperienceConfig().libraryPaddingRight))

        var scale: Double =host.getResources().getDisplayMetrics().heightPixels/(com.postlain.experience.ExperienceTokens.REFERENCE_HEIGHT).toDouble()

        com.postlain.experience.ExperienceLayout.Gallery geometry=com.postlain.experience.ExperienceLayout.gallery(available,scale)

        var grid: GridLayout = GridLayout(host)
grid.setColumnCount(geometry.columns)
grid.setClipChildren(false)

        grid.setClipToPadding(false)
scroll.addView(grid)

        var cellW: Int =geometry.cellWidth

        var cardH: Int =geometry.artworkHeight

        RuntimeGameCatalog.mount(host,grid,cellW,cardH,geometry.gap)

        for (game in visibleGames){
            var pkg: String = game.activityInfo.packageName

            var name: String = game.loadLabel(host.getPackageManager()).toString()

            var cell: LinearLayout = LinearLayout(host)
cell.setOrientation(LinearLayout.VERTICAL)

            cell.setFocusable(true)
cell.setFocusableInTouchMode(true)
cell.setClickable(true)

            GridLayout.LayoutParams gp=GridLayout.LayoutParams()

            gp.width=cellW
gp.height=cardH+host.uy(35)
gp.setMargins(geometry.gap/2,host.uy(12),geometry.gap-geometry.gap/2,host.uy(13))

            grid.addView(cell,gp)

            var card: FrameLayout = FrameLayout(host)
card.setClipChildren(false)

            android.graphics.drawable.Drawable appIcon=game.loadIcon(host.getPackageManager())

            card.setBackground(host.adaptiveCard(appIcon,false))

            card.setClipToOutline(true)

            cell.addView(card,LinearLayout.LayoutParams(-1,cardH))

            var art: String = host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getString("hero_art_"+pkg,"")

            var image: ImageView = ImageView(host)

            // Art is a subtle backdrop. The actual installed application's icon remains visible.
            if(!art.isEmpty()){
                var cover: ImageView = ImageView(host)

                cover.setScaleType(ImageView.ScaleType.CENTER_CROP)

                card.addView(cover,FrameLayout.LayoutParams(-1,-1))

                cover.setAlpha(.42f)

                host.loadCover(cover,art,cellW*2,false)

                var scrim: View = View(host)

                scrim.setBackground(GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0xc7152038.toInt(),0x65152236,0x9c0c1427.toInt())))

                card.addView(scrim,FrameLayout.LayoutParams(-1,-1))

            }
            image.setImageDrawable(appIcon)
image.setScaleType(ImageView.ScaleType.FIT_CENTER)

            FrameLayout.LayoutParams ip=FrameLayout.LayoutParams(cellW/3,cellW/3,Gravity.LEFT|Gravity.CENTER_VERTICAL)

            ip.leftMargin=host.ux(14)
card.addView(image,ip)

            var label: TextView = host.cinematicText(name,25,true)

            label.setSingleLine(false)
label.setMaxLines(2)
label.setGravity(Gravity.CENTER_VERTICAL)

            (if (label.setTextColor(Color.luminance(host.iconEdgeColor(appIcon))>.42) 0xff132033.toInt() else Color.WHITE))

            FrameLayout.LayoutParams titlePos=FrameLayout.LayoutParams(cellW*5/9,-1,Gravity.RIGHT|Gravity.CENTER_VERTICAL)

            titlePos.rightMargin=host.ux(14)
card.addView(label,titlePos)

            var platform: TextView = host.cinematicText(host.isGame(game)?host.L("library.game"):host.L("library.app"),17,false)

            platform.setTextColor(0xff9cb5ce.toInt())

            cell.addView(platform,LinearLayout.LayoutParams(-1,host.uy(35)))

            cell.setOnClickListener({ v ->host.featureSetSelected(game)
host.showGameDetails(game)
})

            cell.setOnLongClickListener({ v ->host.featureSetSelected(game)
host.showGameDetails(game)
return true
})

            cell.setOnFocusChangeListener({ v,focus ->
                if(focus){host.cue(0)
host.featureSetSelected(game)
}
                card.setBackground(host.adaptiveCard(appIcon,focus))

                cell.animate().scaleX(focus?1.055f:1f).scaleY(focus?1.055f:1f)
                    .setDuration(host.v3MotionEnabled()?220:0).start()

            })

        }
    
    }
@JvmStatic fun showAndroidAppPicker(host: FeatureHost): Unit {
        host.scanApps()
host.openHomeOverlay()

        var sheet: LinearLayout = host.homeSheet(host.L("library.add_title"),1100)

        var scroll: ScrollView = ScrollView(host)
scroll.setVerticalScrollBarEnabled(false)

        sheet.addView(scroll,LinearLayout.LayoutParams(-1,host.uy(490)))

        var list: LinearLayout = LinearLayout(host)
list.setOrientation(LinearLayout.VERTICAL)
scroll.addView(list)

        var count: Int =0

        for (game in host.featureApps()){
            var pkg: String = game.activityInfo.packageName
if(host.featureSelectedPackages().contains(pkg))continue
count++

            var row: LinearLayout = LinearLayout(host)
row.setGravity(Gravity.CENTER_VERTICAL)

            row.setPadding(host.ux(18),0,host.ux(18),0)
row.setFocusable(true)
row.setClickable(true)

            var icon: ImageView = ImageView(host)
icon.setImageDrawable(game.loadIcon(host.getPackageManager()))

            row.addView(icon,LinearLayout.LayoutParams(host.uy(60),host.uy(60)))

            var label: TextView = host.cinematicText(game.loadLabel(host.getPackageManager()).toString(),26,true)

            LinearLayout.LayoutParams lp=LinearLayout.LayoutParams(0,-1,1)
lp.leftMargin=host.ux(22)

            row.addView(label,lp)
var plus: TextView = host.cinematicText("+",30,false)
row.addView(plus)

            LinearLayout.LayoutParams rp=LinearLayout.LayoutParams(-1,host.uy(84))
rp.bottomMargin=host.uy(5)
list.addView(row,rp)

            row.setBackground(host.v3Glass(0x17324b67,0x10151e30,0,12))

            row.setOnFocusChangeListener({ v,f ->if(f)host.cue(0)
row.setBackground(host.v3Glass(f?0x865e7e9c.toInt():0x17324b67,0x10151e30,f?0xffd9e8ff.toInt():0,12))
})

            row.setOnClickListener({ v ->host.cue(1)
host.featureSelectedPackages().add(pkg)
host.persistSelectedApps()

                host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putString("focused_game",pkg).apply()

                if("SYSTEM".equals(host.featureTab())){
                    host.rebuildSystemWithFocus()

                }else{
                    host.closeHomeOverlay()
host.showTab("HOME")

                }
            })

        }
        if(count==0)host.homeAction(list,host.L("library.all_added"),host.L("library.all_added_desc"),host::closeHomeOverlay)

        host.homeAction(sheet,"○  "+host.L("library.back"),host.L("library.close_picker"),host::closeHomeOverlay)

        var focus: View = host.firstFocusable(list)
if(focus!=null)focus.requestFocus()

    
    }
}

}

