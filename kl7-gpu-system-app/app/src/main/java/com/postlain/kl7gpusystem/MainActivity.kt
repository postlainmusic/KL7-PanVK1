package com.postlain.kl7gpusystem

import android.content.Intent
import android.content.pm.ResolveInfo
import android.widget.ImageView
import android.widget.LinearLayout

/** Concrete Android shell binds Home/Library/System feature adapters only. */
class MainActivity : ConsoleHost() {
    private val featurePort:CoreFeaturePort=AppFeaturePort(this)
    override fun features():CoreFeaturePort=featurePort
    override fun showAndroidAppPicker()=LibraryScreen.showAndroidAppPicker(this)
    override fun home()=HomeScreen.render(this)
    override fun loadHomeArtwork(target:ImageView,previous:ImageView,source:String)=
        HomeScreen.loadHomeArtwork(this,target,previous,source)
    override fun loadCover(target:ImageView,source:String,width:Int,fade:Boolean)=
        HomeScreen.loadCover(this,target,source,width,fade)
    override fun showHomeOptions(game:ResolveInfo)=HomeScreen.showHomeOptions(this,game)
    override fun openHomeOverlay()=HomeScreen.openHomeOverlay(this)
    override fun closeHomeOverlay()=HomeScreen.closeHomeOverlay(this)
    override fun homeSheet(title:String,w:Int):LinearLayout=HomeScreen.homeSheet(this,title,w)
    override fun homeAction(parent:LinearLayout,title:String,subtitle:String,action:Runnable)=
        HomeScreen.homeAction(this,parent,title,subtitle,action)
    override fun showGameDetails(game:ResolveInfo)=HomeScreen.showGameDetails(this,game)
    override fun dismissGameHubDrawer():Boolean=GameHub.dismissDrawer(this)
    override fun isGameHubShowing():Boolean=GameHub.isOpen(this)
    override fun library()=LibraryScreen.render(this)
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(RuntimePersonalImporter.onResult(this,requestCode,resultCode,data))return
        RuntimeGameCatalog.onFolderResult(this,requestCode,resultCode,data)
    }
    override fun system()=SystemScreen.render(this)
    override fun v3SystemRight(right:LinearLayout,category:String)=SystemScreen.v3SystemRight(this,right,category)
    override fun showTimings()=SystemScreen.showTimings(this)
    override fun openSystemSection(section:String)=SystemScreen.openSystemSection(this,section)
    override fun systemDetail()=SystemScreen.systemDetail(this)
    override fun showScaleChoices()=SystemScreen.showScaleChoices(this)
    override fun settingRow(parent:LinearLayout,heading:String,detail:String,action:Runnable?)=
        SystemScreen.settingRow(this,parent,heading,detail,action)
    override fun systemPanel():LinearLayout=SystemScreen.systemPanel(this)
}
