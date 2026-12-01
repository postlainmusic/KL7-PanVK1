#!/usr/bin/env python3
"""Sync sanitized diagnostic Issue metadata into public repository, never raw logs."""
import base64,json,os,re,urllib.error,urllib.request
from diagnostics_contract import validate_index
REPO="postlainmusic/KL7-PanVK1"
BRANCH="postlain-console-v4"
PATH="diagnostics/reports/latest.json"
API="https://api.github.com/repos/"+REPO
TOKEN=os.environ.get("GH_TOKEN","")
def api(method,path,data=None):
 headers={"Accept":"application/vnd.github+json","User-Agent":"POSTLAIN-Diagnostics-Index/1","X-GitHub-Api-Version":"2022-11-28"}
 if TOKEN:headers["Authorization"]="Bearer "+TOKEN
 if data is not None:headers["Content-Type"]="application/json"
 req=urllib.request.Request(API+path,method=method,headers=headers,data=json.dumps(data).encode() if data is not None else None)
 with urllib.request.urlopen(req,timeout=25) as res:return json.load(res)
def sanitized(issues):
 reports=[];commands=[]
 for issue in issues:
  if not isinstance(issue,dict) or issue.get("pull_request") or not isinstance(issue.get("number"),int):continue
  title=issue.get("title","")
  if not isinstance(title,str):continue
  n=issue["number"];e={"issue":n,"state":"open" if issue.get("state")=="open" else "closed","updated_at":issue.get("updated_at"),"url":"https://github.com/"+REPO+"/issues/"+str(n)}
  m=re.match(r"^POSTLAIN DIAG REPORT \| (CRASH|WARNING|MANUAL) \| ",title,re.I)
  if m:e["kind"]=m.group(1).lower();reports.append(e)
  elif title.startswith("POSTLAIN DIAG COMMAND | "):commands.append(e)
 reports.sort(key=lambda v:v["issue"],reverse=True);commands.sort(key=lambda v:v["issue"],reverse=True)
 result={"schema":2,"source":"GitHub Issues metadata; latest 100 updated Issues","privacy":"public-safe metadata only; no raw logs, device IDs, Issue bodies or secrets","device_evidence_state":"NOT_IN_PUBLIC_INDEX","reports":reports[:50],"commands":commands[:20]}
 validate_index(result)
 return result
def main():
 if not TOKEN:raise SystemExit("GH_TOKEN required")
 desired=sanitized(api("GET","/issues?state=all&per_page=100&sort=updated&direction=desc"))
 try:
  file=api("GET","/contents/"+PATH+"?ref="+BRANCH)
  old=json.loads(base64.b64decode(file["content"]).decode());sha=file["sha"]
 except urllib.error.HTTPError as exc:
  if exc.code!=404:raise
  old=None;sha=None
 if old==desired:print("Diagnostic index unchanged; no commit");return
 content=base64.b64encode((json.dumps(desired,indent=2,ensure_ascii=False)+"\n").encode()).decode()
 payload={"branch":BRANCH,"message":"chore(diagnostics): sync sanitized index\n\nGenerated-by: LLM","content":content}
 if sha:payload["sha"]=sha
 result=api("PUT","/contents/"+PATH,payload)
 print("Diagnostic index updated",result.get("commit",{}).get("sha"))
if __name__=="__main__":main()
