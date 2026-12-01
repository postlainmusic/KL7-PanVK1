#!/usr/bin/env python3
"""Validate bounded data-only native layout packages before publication."""
import json
from pathlib import Path
SOURCE=Path(__file__).with_name("experience_postlain.json")
LIMITS={"navigation":{"padding":(12,72),"textSize":(16,40),"underlineWidth":(8,120),"underlineHeight":(1,10)},"home":{"heroLeft":(0,600),"heroTop":(0,600),"heroTitleSize":(24,128),"railBottom":(0,400),"railHeight":(180,720),"railStart":(20,220),"railTail":(20,250),"railTopPadding":(0,140),"railBottomPadding":(0,140),"railStep":(300,650)},"library":{"paddingLeft":(24,200),"paddingTop":(48,230),"paddingRight":(24,200),"paddingBottom":(24,180),"headerHeight":(60,165),"filterHeight":(60,165),"filterBottomMargin":(0,65)},"system":{"paddingLeft":(24,200),"paddingTop":(80,250),"paddingRight":(24,220),"paddingBottom":(24,180),"leftWeight":(40,150),"rightWeight":(100,300),"dividerLeft":(0,75),"dividerRight":(0,85)},"cinema":{"paddingLeft":(0,120),"paddingTop":(70,220),"paddingRight":(0,120),"paddingBottom":(30,160),"sidebarCollapsed":(60,130),"sidebarExpanded":(170,350),"contentPaddingLeft":(0,70),"contentPaddingRight":(0,60)}}
def validate(data):
    if not isinstance(data,dict) or set(data)!={"schema","id","minEngineApi","navigation","home","library","system","cinema"}:raise ValueError("invalid experience root")
    if type(data["schema"]) is not int or data["schema"]!=1 or data["id"]!="postlain.experience.default" or type(data["minEngineApi"]) is not int or data["minEngineApi"]!=1:raise ValueError("incompatible experience engine")
    for section,limits in LIMITS.items():
        values=data[section]
        if not isinstance(values,dict) or set(values)!=set(limits):raise ValueError("invalid section")
        for key,(minimum,maximum) in limits.items():
            value=values[key]
            if type(value) is not int or not minimum<=value<=maximum:raise ValueError("out of bounds "+key)
    return data
def reject_duplicate(pairs):
    result={}
    for k,v in pairs:
        if k in result:raise ValueError("duplicate key")
        result[k]=v
    return result
def read_file(path=SOURCE):
    path=Path(path)
    if path.stat().st_size>65536:raise ValueError("oversized")
    return validate(json.loads(path.read_text(encoding="utf-8"),object_pairs_hook=reject_duplicate))
if __name__=="__main__":
    read_file()
    print("POSTLAIN Experience schema PASS")
