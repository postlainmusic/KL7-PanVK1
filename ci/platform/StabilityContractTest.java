package com.postlain.platform;
import java.util.*;
public final class StabilityContractTest {
  private static int assertions;
  private static void check(boolean condition,String message){
    assertions++;if(!condition)throw new AssertionError(message);
  }
  private static final class Unit implements ModuleRegistry.Module {
    final String name;final List<String> trace;final String failingPhase;
    Unit(String name,List<String> trace,String failingPhase){this.name=name;this.trace=trace;this.failingPhase=failingPhase;}
    private void invoke(String phase){trace.add(name+":"+phase);if(phase.equals(failingPhase))throw new IllegalStateException("intentional");}
    public void onStart(){invoke("start");}
    public void onForeground(){invoke("foreground");}
    public void onBackground(){invoke("background");}
    public void onStop(){invoke("stop");}
  }
  private static void dependencyFailure(String phase){
    List<String> trace=new ArrayList<>();
    ModuleRegistry registry=new ModuleRegistry(new RuntimeEvents(8));
    registry.register("base",new Unit("base",trace,phase),Collections.emptySet());
    registry.register("child",new Unit("child",trace,null),Collections.singleton("base"));
    registry.register("grandchild",new Unit("grandchild",trace,null),Collections.singleton("child"));
    registry.start();
    if(!"start".equals(phase)){
      if("background".equals(phase))registry.foreground();
      if("foreground".equals(phase))registry.foreground();
      else registry.background();
    }
    check(registry.health().get("base")==ModuleRegistry.Health.FAILED,"failed provider: "+phase);
    check(registry.health().get("child")==ModuleRegistry.Health.SKIPPED,"quarantine child: "+phase);
    check(registry.health().get("grandchild")==ModuleRegistry.Health.SKIPPED,"quarantine transitive child: "+phase);
    registry.stop();
    registry.stop();
    for(String id:new String[]{"base","child","grandchild"}){
      int count=0;for(String event:trace)if(event.equals(id+":stop"))count++;
      check(count==("start".equals(phase)&&!id.equals("base")?0:1),"cleanup exactly once for entered "+id+":"+phase);
    }
  }
  private static void stopWithoutStart(){
    List<String> trace=new ArrayList<>();
    ModuleRegistry registry=new ModuleRegistry(new RuntimeEvents(8));
    registry.register("never",new Unit("never",trace,null),Collections.emptySet());
    registry.stop();
    registry.stop();
    check(trace.isEmpty(),"must not invoke callbacks without start");
    check(registry.health().get("never")==ModuleRegistry.Health.REGISTERED,"unstarted remains registered");
  }
  private static void partialStartCleanup(){
    List<String> trace=new ArrayList<>();
    ModuleRegistry registry=new ModuleRegistry(new RuntimeEvents(8));
    registry.register("a",new Unit("a",trace,"start"),Collections.emptySet());
    registry.register("b",new Unit("b",trace,null),Collections.singleton("a"));
    registry.start();registry.stop();
    check(trace.equals(Arrays.asList("a:start","a:stop")),"failed partial startup must release own resources");
  }
  public static void main(String[] args){
    dependencyFailure("start");dependencyFailure("foreground");dependencyFailure("background");
    stopWithoutStart();partialStartCleanup();
    System.out.println("POSTLAIN CORE STABILITY: PASS ("+assertions+" assertions)");
  }
}
