#!/usr/bin/env python3
from pathlib import Path
import re
r=Path("kl7-gpu-system-app")
a=(r/"app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
h=(r/"modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
assert "public final class MainActivity extends ConsoleHost" in a
assert "public abstract class ConsoleHost extends Activity" in h
assert "shell.addView(mainBackground" in h
assert 'new String[]{"HOME","CINEMA","LIBRARY","SYSTEM"}' in h
assert "stage.removeAllViews()" in h
m={"boot":["WelcomeExperience"],"background":["MainBackground","HomeArtworkView","HomeGlass"],"home":["HomeScreen"],"cinema":["CinemaScreen"],"library":["LibraryScreen"],"system":["SystemScreen"],"audio":["HomeAudio"],"ui":["GlassMotionView"],"gpu":["DisplayCapability"],"core":["ConsoleHost"]}
for module,classes in m.items():
 for klass in classes:
  assert (r/"modules"/module/"src/main/java/com/postlain/kl7gpusystem"/(klass+".java")).is_file(),(module,klass)
for module in ("home","cinema","library","system"):
 klass=module.capitalize()+"Screen"
 s=(r/"modules"/module/"src/main/java/com/postlain/kl7gpusystem"/(klass+".java")).read_text()
 assert "static void render(ConsoleHost host)" in s
 assert klass+".render(this)" in a
 assert klass+".render(this)" not in h
 assert re.search(r"abstract void "+module+r"\(\);",h)
assert all(f'include(":modules:{x}")' in (r/"settings.gradle.kts").read_text() for x in m)
print("POSTLAIN MODULE BOUNDARIES: PASS")

# Native non-modal Home Game Hub and separate options drawer.
hub_path = root / "home" / "GameHub.java"
if not hub_path.exists():
    hub_path = Path("kl7-gpu-system-app/modules/home/src/main/java/com/postlain/kl7gpusystem/GameHub.java")
hub = hub_path.read_text(encoding="utf-8")
assert 'showHub(ConsoleHost' in hub and 'showOptions(ConsoleHost' in hub
assert 'confirmRemoval(ConsoleHost' in hub and 'dismissDrawer(ConsoleHost' in hub
assert 'postlain-gamehub' in hub and 'postlain-options-drawer' in hub
assert 'GameHub.showHub(host,game)' in (Path("kl7-gpu-system-app/modules/home/src/main/java/com/postlain/kl7gpusystem/HomeScreen.java").read_text(encoding="utf-8"))
