#!/usr/bin/env python3
"""Read-only source inventory and topological dependency map for Android modules."""
import argparse,json,re
from pathlib import Path
ROOT=Path(__file__).resolve().parent.parent
def analyze():
 mods={}
 for gradle in sorted((ROOT/"kl7-gpu-system-app/modules").glob("*/build.gradle.kts")):
  name=gradle.parent.name
  deps=sorted(set(re.findall(r'project\(":modules:([a-z0-9-]+)"\)',gradle.read_text())))
  mods[name]={"depends_on":deps,"java_sources":len(list((gradle.parent/"src").rglob("*.java")))}
 visited={};order=[]
 def visit(n):
  if n not in mods:raise AssertionError("Unknown module "+n)
  if visited.get(n)==1:raise AssertionError("Dependency cycle "+n)
  if visited.get(n)==2:return
  visited[n]=1
  for x in mods[n]["depends_on"]:visit(x)
  visited[n]=2;order.append(n)
 for n in mods:visit(n)
 return {"schema":1,"evidence":"static_only","active_product":"android","workflow_files":sorted(p.name for p in (ROOT/".github/workflows").glob("*.yml")),"module_count":len(mods),"dependency_order":order,"modules":mods,"diagnostic_index":"diagnostics/reports/latest.json"}
if __name__=="__main__":
 p=argparse.ArgumentParser();p.add_argument("--out");a=p.parse_args();data=analyze()
 if a.out:
  path=Path(a.out);path.parent.mkdir(parents=True,exist_ok=True);path.write_text(json.dumps(data,indent=2)+"\n")
 print("POSTLAIN module graph PASS",data["module_count"],"modules",len(data["workflow_files"]),"workflows")
