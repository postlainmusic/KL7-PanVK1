package com.postlain.kl7gpusystem.corepro

import android.content.Context
import com.postlain.platform.Capability
import com.postlain.platform.UniversalRuntime
import java.util.Collections
import java.util.function.Consumer
import java.util.function.Supplier

/** Android capability snapshot and Core PRO+ lifecycle host adapter. */
class AndroidCoreProBridge(context:Context) {
    private val app=context.applicationContext
    private val capabilityState=CoreProCapabilities()
    private val sessions=AndroidSessionJournal(app)
    private val runtime=CoreProRuntime(AndroidUniversalPlatformHost(app,capabilityState),
        Supplier { AndroidResourceProbe.sample(app) },sessions.load(),
        Consumer { snapshot -> sessions.save(snapshot) })

    fun start() {
        if(runtime.state()!=UniversalRuntime.State.NEW)return
        refreshAndroidCapabilities()
        runtime.start()
    }
    fun foreground() {
        if(runtime.state()==UniversalRuntime.State.STOPPED)return
        refreshAndroidCapabilities()
        if(runtime.state()==UniversalRuntime.State.FOREGROUND)runtime.refresh()
        else runtime.foreground()
    }
    fun background()=runtime.background()
    fun stop()=runtime.stop()
    fun refreshNow() {
        if(runtime.state()==UniversalRuntime.State.STOPPED)return
        refreshAndroidCapabilities()
        runtime.refresh()
    }
    private fun refreshAndroidCapabilities() {
        try { capabilityState.replace(AndroidCapabilityProbe.inspect(app)) }
        catch (_:RuntimeException) { capabilityState.replace(Collections.emptyMap()) }
    }
    fun platformCapabilities(): Map<String, Capability> = runtime.platformCapabilities()
    fun capabilities(): Map<CoreProCapabilities.Key, CoreProCapabilities.Entry> = capabilityState.snapshot()
    fun state():CoreProSupervisor.State=CoreProSupervisor.State.valueOf(runtime.state().name)
    fun lastConsoleTab():String=runtime.session().consoleTab().name
    fun recordView(view:String)=runtime.enterView(CoreProSessionState.safeView(view))
    fun navigateInput(source:CoreProInputContract.Source,action:CoreProInputContract.Action):String {
        val next=CoreProExperienceNavigator.reduce(runtime.session().consoleTab(),
            CoreProInputContract.Command(source,action,true))
        runtime.enterView(next)
        return next.name
    }
    fun resourceBudget():CoreProResourcePolicy.Budget=runtime.resourceBudget()
    fun recordFrame(durationNanos:Long)=runtime.recordFrame(durationNanos)
    fun frameStatistics():CoreProFrameTimeline.Snapshot=runtime.frameStatistics()
    fun contentIndex():CoreProContentIndex=runtime.contentIndex()
    fun outbox():CoreProOutbox=runtime.outbox()
    fun presencePolicy():CoreProPresencePolicy=runtime.presencePolicy()
    fun realtimeState():CoreProRealtimeState.State=runtime.realtimeState()
    fun diagnosticReport():String=runtime.diagnosticReport()
}
