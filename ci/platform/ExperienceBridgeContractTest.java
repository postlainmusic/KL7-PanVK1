package com.postlain.platform;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import com.postlain.kl7gpusystem.prism.PrismRuntime;
import com.postlain.kl7gpusystem.prism.PrismTheme;
import com.postlain.kl7gpusystem.experience.UniversalExperienceAdapters;
import com.postlain.kl7gpusystem.corepro.CoreProExperienceNavigator;
import com.postlain.kl7gpusystem.corepro.CoreProInputContract;
import com.postlain.kl7gpusystem.corepro.CoreProSessionState;
public final class ExperienceBridgeContractTest {
  public static void main(String[] unused) throws java.io.IOException {
    LinguaRuntime lingua=new LinguaRuntime();
    PrismRuntime prism=new PrismRuntime();
    PlatformPorts.Localization l=UniversalExperienceAdapters.localization(lingua);
    PlatformPorts.Theme t=UniversalExperienceAdapters.theme(prism);
    if(!"en".equals(l.languageTag().value()))throw new AssertionError("Default English");
    if(!"postlain.default".equals(t.themeId().value()))throw new AssertionError("Default PRISM");
    long langBefore=l.revision().value();
    long themeBefore=t.revision().value();
    lingua.select("ar");
    if(l.revision().value()<=langBefore)throw new AssertionError("LINGUA revision");
    if(!"ar".equals(l.languageTag().value()))throw new AssertionError("Live locale binding");
    PrismTheme custom=new PrismTheme("postlain.test",0xff010203,0xffeeeeee,0xff555555,0xff6789ab,
        "sans-serif","sans-serif-light","sans-serif-medium",false,false);
    prism.activate(custom);
    if(t.revision().value()<=themeBefore)throw new AssertionError("PRISM revision");
    if(!"postlain.test".equals(t.themeId().value()))throw new AssertionError("Live theme binding");
    LinguaRuntime offline = new LinguaRuntime();
    for (String tag : BundledCatalogs.LANGUAGES) {
      java.nio.file.Path catalog = java.nio.file.Path.of("kl7-gpu-system-app/app/src/main/assets/lingua", tag + ".json");
      try (java.io.InputStream input = java.nio.file.Files.newInputStream(catalog)) {
        BundledCatalogs.register(offline, tag, input);
      }
    }
    ExperiencePreferences migrated = ExperiencePreferences.load(null, "vi");
    ExperiencePreferences reopened = ExperiencePreferences.load(migrated.serialize(), "en");
    reopened.applyLanguage(offline, "en");
    if (!"vi".equals(reopened.language()) || !"TRANG CHỦ".equals(offline.text("nav.home"))
        || reopened.theme().accent != PrismTheme.defaults().accent) {
      throw new AssertionError("Shared offline language and theme round trip");
    }
    ExperiencePreferences.load("broken", "vi").applyLanguage(offline, "en");
    if (!"vi".equals(offline.selected())) throw new AssertionError("Legacy preference fallback");
    reopened.withLanguage("system").applyLanguage(offline, "vi-VN");
    if (!"TRANG CHỦ".equals(offline.text("nav.home"))) throw new AssertionError("System locale fallback");
    CoreProInputContract.Command controllerNext = new CoreProInputContract.Command(
        CoreProInputContract.Source.CONTROLLER, CoreProInputContract.Action.NEXT_SECTION, true);
    CoreProInputContract.Command keyboardPrevious = new CoreProInputContract.Command(
        CoreProInputContract.Source.KEYBOARD, CoreProInputContract.Action.PREVIOUS_SECTION, true);
    CoreProInputContract.Command keyboardBack = new CoreProInputContract.Command(
        CoreProInputContract.Source.KEYBOARD, CoreProInputContract.Action.BACK, true);
    CoreProSessionState.View home = CoreProSessionState.View.HOME;
    if (CoreProExperienceNavigator.reduce(home, controllerNext) != CoreProSessionState.View.CINEMA
        || CoreProExperienceNavigator.reduce(CoreProSessionState.View.SYSTEM, controllerNext) != home
        || CoreProExperienceNavigator.reduce(home, keyboardPrevious) != CoreProSessionState.View.SYSTEM
        || CoreProExperienceNavigator.reduce(CoreProSessionState.View.LIBRARY, keyboardBack) != home
        || CoreProExperienceNavigator.reduce(home, new CoreProInputContract.Command(
            CoreProInputContract.Source.KEYBOARD, CoreProInputContract.Action.NEXT_SECTION, false)) != home) {
      throw new AssertionError("Shared section input, wraparound and release behavior");
    }
    System.out.println("SHARED EXPERIENCE SECTION INPUT CONTRACT: PASS");
    System.out.println("PRISM + LINGUA UNIVERSAL EXPERIENCE PORTS AND OFFLINE SCHEMA: PASS");
  }
}
