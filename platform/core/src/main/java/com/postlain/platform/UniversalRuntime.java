package com.postlain.platform;
import java.util.Collections;
import java.util.Objects;
/** Java host coordinator; portable lifecycle transitions live in Kotlin commonMain. */
public final class UniversalRuntime {
 public enum State { NEW,STARTED,FOREGROUND,BACKGROUND,STOPPED }
 private final PlatformHost host;
 private final CapabilityRegistry capabilities=new CapabilityRegistry();
 private final RuntimeEvents events=new RuntimeEvents(32);
 private final ModuleRegistry modules=new ModuleRegistry(events);
 private final com.postlain.foundation.PortableRuntimeLifecycle lifecycle=
     new com.postlain.foundation.PortableRuntimeLifecycle();
 public UniversalRuntime(PlatformHost host){this.host=Objects.requireNonNull(host);Objects.requireNonNull(host.identity());}
 public PlatformIdentity identity(){return host.identity();}
 public CapabilityRegistry capabilities(){return capabilities;}
 public RuntimeEvents events(){return events;}
 public ModuleRegistry modules(){return modules;}
 public synchronized State state(){return State.valueOf(lifecycle.state());}
 public synchronized void refreshCapabilities(){
  com.postlain.foundation.PortableRuntimeOperations.Plan plan =
      com.postlain.foundation.PortableRuntimeOperations.refresh(lifecycle.state());
  if(!plan.getRefreshCapabilities())return;
  try{capabilities.replace(host.inspectCapabilities());}
  catch(RuntimeException failed){capabilities.replace(Collections.emptyMap());}
  events.publish(RuntimeEvents.Type.CAPABILITIES_CHANGED,identity().platformKey());
 }
 public synchronized void start(){
  if(!com.postlain.foundation.PortableRuntimeOperations.start(lifecycle.state()).getStartModules())return;
  modules.start();lifecycle.start();refreshCapabilities();
  events.publish(RuntimeEvents.Type.STARTED,"");
 }
 public synchronized void foreground(){
  if(com.postlain.foundation.PortableRuntimeOperations.start(lifecycle.state()).getStartModules())start();
  if(!com.postlain.foundation.PortableRuntimeOperations.foreground(lifecycle.state()).getForegroundModules())return;
  refreshCapabilities();modules.foreground();lifecycle.foreground();
  events.publish(RuntimeEvents.Type.FOREGROUND,"");
 }
 public synchronized void background(){
  if(!com.postlain.foundation.PortableRuntimeOperations.background(lifecycle.state()).getBackgroundModules())return;
  modules.background();lifecycle.background();
  events.publish(RuntimeEvents.Type.BACKGROUND,"");
 }
 public synchronized void stop(){
  if(!com.postlain.foundation.PortableRuntimeOperations.stop(lifecycle.state()).getStopModules())return;
  modules.stop();capabilities.invalidate();lifecycle.stop();
  events.publish(RuntimeEvents.Type.STOPPED,"");
 }
}
