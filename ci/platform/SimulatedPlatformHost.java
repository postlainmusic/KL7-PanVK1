package com.postlain.kl7gpusystem.corepro;
import com.postlain.platform.*;
import java.util.Map;
final class SimulatedPlatformHost implements PlatformHost {
 private final PlatformIdentity identity=new PlatformIdentity(PlatformIdentity.OS.MOCK,"test");
 @Override public PlatformIdentity identity(){return identity;}
 @Override public Map<String,Capability> inspectCapabilities(){return Map.of();}
}
