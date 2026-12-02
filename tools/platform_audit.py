#!/usr/bin/env python3
"""GEN01 architecture inventory. Static heuristics, NOT a device/security/legal certification."""
import argparse
import json
import re
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parent.parent
APP=ROOT/"kl7-gpu-system-app"
MODS=APP/"modules"
def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--out")
    args=ap.parse_args()
    settings=(APP/"settings.gradle.kts").read_text()
    names=sorted(p.parent.name for p in MODS.glob("*/build.gradle.kts"))
    declared=set(re.findall(r'include\(":modules:([\w-]+)"\)',settings))
    lifecycle=json.loads((ROOT/"ci/forge/module_lifecycle.json").read_text(encoding="utf-8"))
    assert lifecycle.get("schema")==1 and lifecycle.get("default")=="ACTIVE"
    suspended={name for name,state in lifecycle.get("modules",{}).items()
               if state=="SUSPENDED"}
    assert suspended=={"cinema"} and suspended.isdisjoint(names), "Unexpected suspended modules"
    assert set(names)-suspended==declared, "Active modules do not match settings.gradle.kts"
    graph={}
    entries={}
    total=bound=pure=0
    for n in names:
        root=MODS/n
        gradle=(root/"build.gradle.kts").read_text()
        assert "com.android.library" in gradle
        deps=sorted(set(re.findall(r'project\(":modules:([\w-]+)"\)',gradle)))
        assert set(deps)<=set(names), f"Unknown module dependency {n}"
        if n not in suspended:
            assert not (set(deps)&suspended), f"Active module depends on suspended module: {n}"
        graph[n]=deps
        files=sorted(root.rglob("*.java"))
        platform=[]
        portable=[]
        for p in files:
            source=p.read_text()
            target=platform if re.search(r'(?m)^\s*import\s+(?:android\.|androidx\.|com\.google\.android\.)',source) or "android." in source else portable
            target.append(p.relative_to(ROOT).as_posix())
        total+=len(files);bound+=len(platform);pure+=len(portable)
        entries[n]={"deps":deps,"java":len(files),"platform_heuristic":len(platform),
                    "portable_heuristic":len(portable),"portable_candidates":portable,
                    "platform_sources":platform,"java_bytes":sum(x.stat().st_size for x in files)}
    complete=set()
    active=set()
    def visit(n):
        assert n not in active, f"Module dependency cycle {n}"
        if n in complete:return
        active.add(n)
        for d in graph[n]:visit(d)
        active.remove(n);complete.add(n)
    for n in names:visit(n)
    host=MODS/"android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.kt"
    assert "class ConsoleHost : FeatureHost()" in host.read_text()
    feature_host=MODS/"ui/src/main/java/com/postlain/kl7gpusystem/FeatureHost.kt"
    assert "class FeatureHost : Activity()" in feature_host.read_text()
    manifest=ET.parse(APP/"app/src/main/AndroidManifest.xml").getroot()
    ns="{http://schemas.android.com/apk/res/android}"
    perms=sorted({p.get(ns+"name","") for p in manifest.findall("uses-permission")})
    home=any(c.get(ns+"name")=="android.intent.category.HOME" for c in manifest.iter("category"))
    assert home
    app_gradle=(APP/"app/build.gradle.kts").read_text()
    sdk={}
    for k in ("compileSdk","minSdk","targetSdk"):
        m=re.search(r"\b"+k+r"\s*=\s*(\d+)",app_gradle)
        sdk[k]=int(m.group(1)) if m else None
    assert sdk=={"compileSdk":35,"minSdk":29,"targetSdk":35}, "Update baseline if SDK changes"
    data={"schema":1,"evidence":"STATIC_SOURCE_ONLY","repo":"postlainmusic/KL7-PanVK1",
          "android":{"modules":len(names),"active_modules":len(declared),
                     "suspended_modules":sorted(suspended),
                     "java_sources":total,"portable_candidates_heuristic":pure,
                     "android_bound_heuristic":bound,"console_host_bytes":host.stat().st_size,
                     "permissions_declared":perms,"home_intent_declared":home,"sdk":sdk},
          "graph":graph,"module_inventory":entries,
          "mesa_driver_separate":(ROOT/"meson.build").is_file() and (ROOT/"src/panfrost").exists(),
          "acceptance_open":["physical_KL7","production_signing","release_publication","licenses","privacy"]}
    if args.out:
        out=Path(args.out);out.parent.mkdir(parents=True,exist_ok=True)
        out.write_text(json.dumps(data,ensure_ascii=False,indent=2)+"\n")
    print(f"POSTLAIN STATIC AUDIT PASS: {len(declared)} ACTIVE / {len(suspended)} SUSPENDED; {total} Java sources inventoried; portable candidates {pure}; Android-bound {bound}")
    print("Cannot infer device acceptance, licensing compliance, production signing or OTA success.")
if __name__=="__main__":main()
