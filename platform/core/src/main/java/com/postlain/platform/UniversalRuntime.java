package com.postlain.platform;
import java.util.Collections;
import java.util.Objects;
/** Host-effect adapter; Kotlin commonMain owns lifecycle state and decisions. */
public final class UniversalRuntime {
 public enum State { NEW,STARTED,FOREGROUND,BACKGROUND,STOPPED }
 private final PlatformHost host;
 private final CapabilityRegistry capabilities=new CapabilityRegistry();
 private final RuntimeEvents events=new RuntimeEvents(32);
 private final ModuleRegistry modules=new ModuleRegistry(events);
 private final com.postlain.foundation.PortableRuntimeCoordinator coordinator=
     new com.postlain.foundation.PortableRuntimeCoordinator();
 public UniversalRuntime(PlatformHost host){this.host=Objects.requireNonNull(host);Objects.requireNonNull(host.identity());}
 public PlatformIdentity identity(){return host.identity();}
 public CapabilityRegistry capabilities(){return capabilities;}
 public RuntimeEvents events(){return events;}
 public ModuleRegistry modules(){return modules;}
 public synchronized State state(){return State.valueOf(coordinator.state());}
 public synchronized void refreshCapabilities(){
  com.postlain.foundation.PortableRuntimeOperations.Plan plan=coordinator.refresh();
  if(!plan.getRefreshCapabilities())return;
  try{capabilities.replace(host.inspectCapabilities());}
  catch(RuntimeException failed){capabilities.replace(Collections.emptyMap());}
  events.publish(RuntimeEvents.Type.CAPABILITIES_CHANGED,identity().platformKey());
 }
 public synchronized void start(){
  com.postlain.foundation.PortableRuntimeCoordinator.Transition transition=coordinator.start();
  if(!transition.getPlan().getStartModules())return;
  modules.start();coordinator.commit(transition);refreshCapabilities();
  events.publish(RuntimeEvents.Type.STARTED,"");
 }
 public synchronized void foreground(){
  if(coordinator.start().getPlan().getStartModules())start();
  com.postlain.foundation.PortableRuntimeCoordinator.Transition transition=coordinator.foreground();
  if(!transition.getPlan().getForegroundModules())return;
  refreshCapabilities();modules.foreground();coordinator.commit(transition);
  events.publish(RuntimeEvents.Type.FOREGROUND,"");
 }
 public synchronized void background(){
  com.postlain.foundation.PortableRuntimeCoordinator.Transition transition=coordinator.background();
  if(!transition.getPlan().getBackgroundModules())return;
  modules.background();coordinator.commit(transition);
  events.publish(RuntimeEvents.Type.BACKGROUND,"");
 }
 public synchronized void stop(){
  com.postlain.foundation.PortableRuntimeCoordinator.Transition transition=coordinator.stop();
  if(!transition.getPlan().getStopModules())return;
  modules.stop();capabilities.invalidate();coordinator.commit(transition);
  events.publish(RuntimeEvents.Type.STOPPED,"");
 }
}
