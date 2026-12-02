package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.Dialog
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.LruCache
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.ArrayList
import java.util.concurrent.ExecutorService
import java.util.function.Consumer
import java.util.function.IntConsumer

/** UI contract for Android-only modules; platform-neutral Core remains separate. */
abstract class FeatureHost : Activity() {
    enum class ReportResult { SENT, PAIRING_REQUIRED, THROTTLED, FAILED }
    abstract fun L(key: String): String
    abstract fun linguaFormat(key: String, vararg args: Any): String
    abstract fun interfaceLanguage(): String
    abstract fun linguaLocaleTag(): String
    abstract fun linguaRegionTag(): String
    abstract fun showLanguagePicker(): Unit
    abstract fun ux(size: Float): Int
    abstract fun uy(size: Float): Int
    abstract fun dp(size: Float): Int
    abstract fun iconEdgeColor(icon: Drawable): Int
    abstract fun isGame(app: ResolveInfo): Boolean
    abstract fun v3MotionEnabled(): Boolean
    abstract fun deviceProfile(): String
    abstract fun configText(english: String, vietnamese: String): String
    abstract fun profileLabel(): String
    abstract fun applyDeviceConfiguration(): Unit
    abstract fun openAndroidSetting(action: String): Unit
    abstract fun text(value: String, size: Float, color: Int, bold: Boolean): TextView
    abstract fun cinematicText(value: String, size: Float, medium: Boolean): TextView
    abstract fun shape(color: Int, border: Int, radius: Float): GradientDrawable
    open fun ux(size: Int): Int = ux(size.toFloat())
    open fun uy(size: Int): Int = uy(size.toFloat())
    open fun dp(size: Int): Int = dp(size.toFloat())
    open fun text(value: String, size: Int, color: Int, bold: Boolean): TextView = text(value, size.toFloat(), color, bold)
    open fun cinematicText(value: String, size: Int, medium: Boolean): TextView = cinematicText(value, size.toFloat(), medium)
    open fun shape(color: Int, border: Int, radius: Int): GradientDrawable = shape(color, border, radius.toFloat())

    abstract fun v3Glass(high: Int, low: Int, border: Int, corner: Int): GradientDrawable
    abstract fun adaptiveCard(icon: Drawable, focused: Boolean): GradientDrawable
    abstract fun v3Action(label: String, filled: Boolean): TextView
    abstract fun consoleTab(label: String, active: Boolean): TextView
    abstract fun v3Toggle(body: LinearLayout, name: String, key: String, defaultValue: Boolean): Unit
    abstract fun v3Option(body: LinearLayout, title: String, value: String, description: String, action: Runnable): Unit
    abstract fun addSystemOption(body: LinearLayout, title: String, value: String, description: String, action: Runnable): TextView
    abstract fun refreshSystemSetting(body: LinearLayout): Unit
    abstract fun panel(title: String, content: View): Dialog
    abstract fun compactPanel(title: String, content: View): Dialog
    abstract fun showSystemChoices(title: String, labels: Array<String>, selected: Int, onChoice: IntConsumer): Unit
    abstract fun showInfo(title: String, message: String): Unit
    abstract fun cue(index: Int): Unit
    abstract fun showTab(tab: String): Unit
    abstract fun openSystemSection(section: String): Unit
    abstract fun backFromSystemDetail(): Unit
    abstract fun rebuildSystemWithFocus(): Unit
    abstract fun firstFocusable(root: View): View?
    abstract fun scanApps(): Unit
    abstract fun persistSelectedApps(): Unit
    abstract fun selectedApps(): List<ResolveInfo>
    abstract fun launch(app: ResolveInfo): Unit
    abstract fun chooseHeroArtwork(): Unit
    abstract fun showAndroidAppPicker(): Unit
    abstract fun showHomeOptions(app: ResolveInfo): Unit
    abstract fun showGameDetails(app: ResolveInfo): Unit
    abstract fun openHomeOverlay(): Unit
    abstract fun closeHomeOverlay(): Unit
    abstract fun homeSheet(title: String, width: Int): LinearLayout
    abstract fun homeAction(parent: LinearLayout, title: String, detail: String, action: Runnable): Unit
    abstract fun loadHomeArtwork(target: ImageView, previous: ImageView, source: String): Unit
    abstract fun loadCover(target: ImageView, source: String, width: Int, fade: Boolean): Unit
    abstract fun v3SystemRight(right: LinearLayout, category: String): Unit
    abstract fun systemDetail(): Unit
    abstract fun showScaleChoices(): Unit
    abstract fun showTimings(): Unit
    abstract fun settingRow(parent: LinearLayout, title: String, detail: String, action: Runnable): Unit
    abstract fun requestCoreHomeRole(): Unit
    abstract fun requestCoreNotifications(): Unit
    abstract fun coreDiagnosticReport(): String
    abstract fun nativeSystemReport(): String
    abstract fun benchmark(privateDriver: Boolean): Unit
    abstract fun phoneMode(phone: Boolean): Unit
    abstract fun featureBackgroundView(): View
    abstract fun featureDiagnosticsEnabled(): Boolean
    abstract fun featureSetDiagnosticsEnabled(enabled: Boolean): Unit
    abstract fun featureDiagnosticsStatus(): String
    abstract fun featureDiagnosticsDetail(): String
    abstract fun featureDiagnosticsDeviceId(): String
    abstract fun featureDiagnosticsCheck(): Unit
    abstract fun featureDiagnosticsManualReport(callback: Consumer<ReportResult>): Unit
    abstract fun featureCorePermissionStatus(capability: String): String
    abstract fun featureStage(): FrameLayout
    abstract fun featureOverlayHost(): FrameLayout
    abstract fun featureExperienceConfig(): PostlainExperienceConfig
    abstract fun featureHomeCards(): ArrayList<View>
    abstract fun featureSelected(): ResolveInfo?
    abstract fun featureSetSelected(value: ResolveInfo?): Unit
    abstract fun featureQuickOpen(): Boolean
    abstract fun featureSetQuickOpen(value: Boolean): Unit
    abstract fun featureQuickReturn(): View?
    abstract fun featureSetQuickReturn(value: View?): Unit
    abstract fun featureHomeFooter(): View
    abstract fun featureNav(): LinearLayout
    abstract fun featureApps(): List<ResolveInfo>
    abstract fun featureSelectedPackages(): Set<String>
    abstract fun featureTab(): String
    abstract fun featureFilter(): String
    abstract fun featureSetFilter(value: String): Unit
    abstract fun featureSearch(): String
    abstract fun featureSetSearch(value: String): Unit
    abstract fun featureSystemSection(): String
    abstract fun featureSetSystemSection(value: String): Unit
    abstract fun featureV3SystemCategory(): String
    abstract fun featureSetV3SystemCategory(value: String): Unit
    abstract fun featureSystemDetailFocus(): Map<String,Any>
    abstract fun featureFrameCount(): Int
    abstract fun featureFrames(): LongArray
    abstract fun featureLateFrames(): Int
    abstract fun featureImages(): LruCache<String,Bitmap>
    abstract fun featureArtworkWorker(): ExecutorService
    abstract fun featurePrefs(): String
    abstract fun featureMuted(): Int
    abstract fun featureTextColor(): Int
}
