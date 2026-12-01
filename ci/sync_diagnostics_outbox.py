#!/usr/bin/env python3
"""Relay Cloudflare diagnostics to GitHub with a short-lived Actions token."""
import json
import os
import re
import urllib.request

BASE="https://postlain-diagnostics.postlain-music.workers.dev"
GH="https://api.github.com/repos/postlainmusic/KL7-PanVK1"

def request_json(url,method="GET",headers=None,payload=None):
    data=None if payload is None else json.dumps(payload).encode()
    req=urllib.request.Request(url,data=data,method=method,headers=headers or {})
    with urllib.request.urlopen(req,timeout=45) as response:
        raw=response.read(65537)
        if len(raw)>65536: raise ValueError("response too large")
        return json.loads(raw) if raw else {}

def identity():
    url=os.environ["ACTIONS_ID_TOKEN_REQUEST_URL"]
    suffix="&" if "?" in url else "?"
    result=request_json(url+suffix+"audience=postlain-diagnostics-relay-v1",
        headers={"Authorization":"Bearer "+os.environ["ACTIONS_ID_TOKEN_REQUEST_TOKEN"]})
    token=result["value"]
    if not isinstance(token,str) or len(token)<30: raise ValueError("missing identity token")
    print("::add-mask::"+token)
    return token

def main():
    token=identity()
    own={"Authorization":"Bearer "+token,"Accept":"application/json"}
    batch=request_json(BASE+"/v1/admin/outbox",headers=own).get("items",[])
    if not isinstance(batch,list) or len(batch)>20: raise ValueError("invalid outbox response")
    delivered=0
    for item in batch:
        path,key,body=item["path"],item["key"],item["body"]
        if not (path=="/issues" or re.fullmatch(r"/issues/[1-9][0-9]*/comments",path)):
            raise ValueError("unsafe GitHub path")
        if not isinstance(body,dict) or not re.fullmatch(r"outbox:(report|result):[a-zA-Z0-9:-]{1,150}",key):
            raise ValueError("invalid outbox item")
        request_json(GH+path,"POST",{
            "Authorization":"Bearer "+os.environ["GH_TOKEN"],
            "Accept":"application/vnd.github+json",
            "X-GitHub-Api-Version":"2022-11-28",
            "User-Agent":"POSTLAIN-Diagnostics-Relay/1",
            "Content-Type":"application/json"},body)
        request_json(BASE+"/v1/admin/outbox/ack","POST",
                     {**own,"Content-Type":"application/json"},{"keys":[key]})
        delivered+=1
    print("POSTLAIN diagnostics delivered to GitHub:",delivered)

if __name__=="__main__": main()
