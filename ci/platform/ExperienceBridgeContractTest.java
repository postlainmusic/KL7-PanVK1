package com.postlain.platform;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import com.postlain.kl7gpusystem.prism.PrismRuntime;
import com.postlain.kl7gpusystem.prism.PrismTheme;
import com.postlain.kl7gpusystem.experience.UniversalExperienceAdapters;
public final class ExperienceBridgeContractTest {
  public static void main(String[] unused) {
    LinguaRuntime lingua=new LinguaRuntime();
    PrismRuntime prism=new PrismRuntime();
    PlatformPorts.Localization l=UniversalExperienceAdapters.localization(lingua);
    PlatformPorts.Theme t=UniversalExperienceAdapters.theme(prism);
    if(!"en".equals(l.languageTag().value()))throw new AssertionError("Default English");
    if(!"postlain.default".equals(t.themeId().value()))throw new AssertionError("Default PRISM");
    lingua.select("ar");
    if(!"ar".equals(l.languageTag().value()))throw new AssertionError("Live locale binding");
    PrismTheme custom=new PrismTheme("postlain.test",0xff010203,0xffeeeeee,0xff555555,0xff6789ab,
        "sans-serif","sans-serif-light","sans-serif-medium",false,false);
    prism.activate(custom);
    if(!"postlain.test".equals(t.themeId().value()))throw new AssertionError("Live theme binding");
    System.out.println("PRISM + LINGUA UNIVERSAL EXPERIENCE PORTS: PASS");
  }
}
