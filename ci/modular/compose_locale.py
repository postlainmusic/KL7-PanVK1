#!/usr/bin/env python3
"""Compose a signed-module language catalog from bundled and system translations."""
import json
import pathlib
import sys

def compose(locale, destination):
    if locale not in ("en", "vi"):
        raise ValueError("Unsupported locale")
    root=pathlib.Path("kl7-gpu-system-app/app/src/main/assets/lingua")
    with (root / (locale+".json")).open(encoding="utf-8") as file:
        entries=json.load(file)
    with (root / "system" / (locale+".json")).open(encoding="utf-8") as file:
        system=json.load(file)
    if not isinstance(entries,dict) or not isinstance(system,dict):
        raise ValueError("Localization catalog must be a JSON object")
    for key,value in system.items():
        if key in entries and entries[key]!=value:
            raise ValueError("Conflicting localization key: "+key)
        entries[key]=value
    if len(entries)<8 or any(not isinstance(k,str) or not isinstance(v,str) or not v.strip()
                              for k,v in entries.items()):
        raise ValueError("Invalid locale message")
    output=pathlib.Path(destination)
    output.parent.mkdir(parents=True,exist_ok=True)
    output.write_text(json.dumps(entries,sort_keys=True,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print("LOCALE COMPOSED:",locale,len(entries),"messages")

if __name__ == "__main__":
    compose(sys.argv[1],sys.argv[2])
