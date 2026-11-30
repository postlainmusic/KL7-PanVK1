package com.postlain.platform;
import java.util.Collections;
import java.util.Objects;
/** Domain coordinator. Host owns scheduling and all actual hardware access. */
public final class UniversalRuntime {
  public enum State { NEW,STARTED,FOREGROUND,BACKGROUND,STOPPED }
  private final PlatformHost host;
  private final CapabilityRegistry capabilities=new CapabilityRegistry();
  private final RuntimeEvents events=new RuntimeEvents(32);
  private final ModuleRegistry modules=new ModuleRegistry(events);
  private State state=State.NEW;
  public UniversalRuntime(PlatformHost host){this.host=Objects.requireNonNull(host);Objects.requireNonNull(host.identity());}
  public PlatformIdentity identity(){return host.identity();}
  public CapabilityRegistry capabilities(){return capabilities;}
  public RuntimeEvents events(){return events;}
  public ModuleRegistry modules(){return modules;}
  public synchronized State state(){return state;}
  public synchronized void refreshCapabilities(){
    if(state==State.STOPPED)return;
    try{capabilities.replace(host.inspectCapabilities());}
    catch(RuntimeException probeFailed){capabilities.replace(Collections.emptyMap());}
    events.publish(RuntimeEvents.Type.CAPABILITIES_CHANGED,identity().platformKey());
  }
  public synchronized void start(){
    if(state!=State.NEW)return;
    modules.start();
    state=State.STARTED;refreshCapabilities();events.publish(RuntimeEvents.Type.STARTED,"");
  }
  public synchronized void foreground(){
    if(state==State.NEW)start();
    if(state!=State.STARTED&&state!=State.BACKGROUND)return;
    refreshCapabilities();modules.foreground();
    state=State.FOREGROUND;events.publish(RuntimeEvents.Type.FOREGROUND,"");
  }
  public synchronized void background(){
    if(state!=State.FOREGROUND)return;
    modules.background();state=State.BACKGROUND;events.publish(RuntimeEvents.Type.BACKGROUND,"");
  }
  public synchronized void stop(){
    if(state==State.STOPPED)return;
    modules.stop();capabilities.invalidate();state=State.STOPPED;events.publish(RuntimeEvents.Type.STOPPED,"");
  }
}
