package com.postlain.platform;
import java.nio.charset.StandardCharsets;
import java.util.*;
public final class PlatformContractTest {
  private static int count;
  static void ok(boolean pass){count++;if(!pass)throw new AssertionError("Assertion "+count);}
  static void bad(Runnable action){
    boolean failed=false;
    try{action.run();}catch(IllegalArgumentException|IllegalStateException|SecurityException|UnsupportedOperationException ex){failed=true;}
    ok(failed);
  }
  static final class MockHost implements PlatformHost {
    boolean fail;
    public PlatformIdentity identity(){return new PlatformIdentity(PlatformIdentity.OS.MOCK,"desktop");}
    public Map<String,Capability> inspectCapabilities(){
      if(fail)throw new IllegalStateException("Offline probe");
      return Collections.singletonMap("input.gamepad",new Capability("input.gamepad",
        Capability.Status.AVAILABLE,Capability.Source.MOCK,"Simulated gamepad response"));
    }
  }
  static final class M implements ModuleRegistry.Module {
    final List<String> trace;final String name;final boolean fail;
    M(List<String> trace,String name,boolean fail){this.trace=trace;this.name=name;this.fail=fail;}
    public void onStart(){trace.add(name+":start");if(fail)throw new IllegalStateException("expected");}
    public void onStop(){trace.add(name+":stop");}
  }
  public static void main(String[] args){
    ok("mock".equals(new PlatformIdentity(PlatformIdentity.OS.MOCK,"desktop").platformKey()));
    bad(()->new PlatformIdentity(PlatformIdentity.OS.WINDOWS,"../bad"));
    CapabilityRegistry cr=new CapabilityRegistry();
    ok(cr.get("gpu.vulkan").status()==Capability.Status.UNKNOWN);
    bad(()->new Capability("gpu.vulkan",Capability.Status.AVAILABLE,Capability.Source.POLICY,"unproven"));
    bad(()->new Capability("bad id",Capability.Status.UNKNOWN,Capability.Source.POLICY,"invalid"));
    Map<String,Capability> mutable=new LinkedHashMap<>();
    mutable.put("gpu.vulkan",new Capability("gpu.vulkan",Capability.Status.RESTRICTED,Capability.Source.POLICY,"Restricted"));
    cr.replace(mutable);mutable.clear();
    ok(cr.snapshot().size()==1);
    bad(()->cr.snapshot().clear());
    ok(cr.get("gpu.vulkan").status()==Capability.Status.RESTRICTED);

    MockHost host=new MockHost();
    UniversalRuntime runtime=new UniversalRuntime(host);
    List<String> trace=new ArrayList<>();
    runtime.modules().register("system",new M(trace,"system",false),Collections.emptySet());
    runtime.modules().register("library",new M(trace,"library",false),Collections.singleton("system"));
    runtime.events().subscribe(e->{throw new IllegalStateException("bad listener");});
    for(int i=0;i<40;i++)runtime.events().publish(RuntimeEvents.Type.CAPABILITIES_CHANGED,"simulation");
    ok(runtime.events().snapshot().size()==32);
    runtime.foreground();
    ok(runtime.state()==UniversalRuntime.State.FOREGROUND);
    ok(trace.equals(Arrays.asList("system:start","library:start")));
    ok(runtime.capabilities().get("input.gamepad").available());
    host.fail=true;runtime.refreshCapabilities();
    ok(runtime.capabilities().get("input.gamepad").status()==Capability.Status.UNKNOWN);
    runtime.background();ok(runtime.state()==UniversalRuntime.State.BACKGROUND);
    runtime.stop();runtime.stop();
    ok(trace.equals(Arrays.asList("system:start","library:start","library:stop","system:stop")));
    ok(runtime.state()==UniversalRuntime.State.STOPPED);
    ok(runtime.capabilities().snapshot().isEmpty());

    ModuleRegistry fail=new ModuleRegistry(new RuntimeEvents(4));
    fail.register("base",new M(new ArrayList<>(),"base",true),Collections.emptySet());
    fail.register("dependent",new M(new ArrayList<>(),"dependent",false),Collections.singleton("base"));
    fail.start();
    ok(fail.health().get("base")==ModuleRegistry.Health.FAILED);
    ok(fail.health().get("dependent")==ModuleRegistry.Health.SKIPPED);
    ModuleRegistry cycle=new ModuleRegistry(new RuntimeEvents(4));
    cycle.register("a",new M(new ArrayList<>(),"a",false),Collections.singleton("b"));
    cycle.register("b",new M(new ArrayList<>(),"b",false),Collections.singleton("a"));
    bad(cycle::start);
    ModuleRegistry missing=new ModuleRegistry(new RuntimeEvents(4));
    missing.register("a",new M(new ArrayList<>(),"a",false),Collections.singleton("unavailable"));
    bad(missing::start);
    ok(missing.health().get("a")==ModuleRegistry.Health.REGISTERED);

    byte[] content="abc".getBytes(StandardCharsets.UTF_8);
    StateEnvelope initial=new StateEnvelope("prism",1,content);
    content[0]=0;
    ok(initial.bytes()[0]=='a');
    byte[] extracted=initial.bytes();extracted[0]=0;ok(initial.bytes()[0]=='a');
    ok(initial.sha256().length()==64);
    InMemoryStateStore store=new InMemoryStateStore();
    ok(store.load("prism")==null);
    store.save(initial);
    ok(store.load("prism").samePayload(initial));
    bad(()->new StateEnvelope("prism",1,new byte[StateEnvelope.MAX_BYTES+1]));
    StateMigrations migration=new StateMigrations("prism");
    migration.add(1,e->new StateEnvelope("prism",2,new byte[]{1,2}));
    ok(migration.migrate(initial,2).version()==2);
    StateEnvelope next=migration.migrate(initial,2);
    store.save(next);
    bad(()->store.save(initial));
    ok(store.load("prism").samePayload(next));
    bad(()->migration.migrate(initial,3));
    bad(()->migration.migrate(initial,0));
    bad(()->migration.add(1,e->e));

    bad(()->CloudBoundary.requireTrustedHttps("http://postlain.example/v1",Collections.singleton("postlain.example")));
    bad(()->CloudBoundary.requireTrustedHttps("https://evil.example/v1",Collections.singleton("postlain.example")));
    ok("postlain.example".equals(CloudBoundary.requireTrustedHttps("https://postlain.example/v1",
       Collections.singleton("postlain.example")).getHost()));
    bad(()->CloudBoundary.requireSignedData(CloudBoundary.Payload.SIGNED_DATA,false));
    bad(()->CloudBoundary.requireSignedData(CloudBoundary.Payload.APPLICATION_INSTALLER,true));
    ok(CloudBoundary.requiresPlatformInstaller(CloudBoundary.Payload.APPLICATION_INSTALLER));
    ok(!CloudBoundary.requiresPlatformInstaller(CloudBoundary.Payload.SIGNED_DATA));
    ok(PlatformPorts.Result.unavailable(Capability.Status.RESTRICTED,"OS denies").value()==null);
    bad(()->PlatformPorts.Result.unavailable(Capability.Status.AVAILABLE,"invalid"));
    PlatformVersion.requireCompatible(1);
    bad(()->PlatformVersion.requireCompatible(999));
    System.out.println("POSTLAIN UNIVERSAL PLATFORM CONTRACTS: PASS ("+count+" assertions)");
  }
}
