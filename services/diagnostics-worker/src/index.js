// POSTLAIN Diagnostics V1. GitHub owns authorization; Worker never executes app code.
const REPO="postlainmusic/KL7-PanVK1", OWNER="postlainmusic", PROTOCOL="postlain-diag-v1";
const PAIRING_ISSUE=18;
const ALLOWED=new Set(["PING","SNAPSHOT","PERFORMANCE","NAVIGATE","FOCUS","KEY","SCENARIO"]);
const json=(v,status=200)=>new Response(JSON.stringify(v),{status,headers:{"content-type":"application/json","cache-control":"no-store"}});
const err=(v,status=400)=>json({error:v},status);
const idOK=v=>typeof v==="string"&&/^[0-9a-f-]{36}$/.test(v);
const secOK=v=>typeof v==="string"&&/^[0-9a-f]{64}$/.test(v);
const clipped=(v,n)=>typeof v==="string"?v.slice(0,n):"";
const safeText=(v,n)=>clipped(v,n).replace(/Bearer\s+[A-Za-z0-9_.-]{12,}/gi,"Bearer [REDACTED]").replace(/\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b/g,"[REDACTED_EMAIL]").replace(/\/(?:storage|data)\/[^\s,;]+/g,"[REDACTED_PATH]");
const safeDetail=v=>{const out={};if(!v||typeof v!=="object"||Array.isArray(v))return out;for(const key of ["component","event","code","phase","version","driver","status","result","module","reason"]){const val=v[key];if(typeof val==="string")out[key]=safeText(val,160);else if(typeof val==="number"&&Number.isFinite(val))out[key]=val;else if(typeof val==="boolean")out[key]=val;}return out;};
const sha=async v=>Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(v)))).map(n=>n.toString(16).padStart(2,"0")).join("");
const equal=(a,b)=>{if(typeof a!=="string"||typeof b!=="string"||a.length!==b.length)return false;let x=0;for(let i=0;i<a.length;i++)x|=a.charCodeAt(i)^b.charCodeAt(i);return x===0};
async function gh(env,path,options={}){
 const method=options.method||"GET",canRead=method==="GET";
 if(!env.GITHUB_TOKEN&&!canRead)throw Error("secret_not_configured");
 async function request(token){
  const headers={"accept":"application/vnd.github+json","x-github-api-version":"2022-11-28","user-agent":"POSTLAIN-Diagnostics/1","content-type":"application/json"};
  if(token)headers.authorization="Bearer "+token;
  const res=await fetch("https://api.github.com/repos/"+REPO+path,{...options,headers});
  const value=await res.json().catch(()=>({}));
  return {status:res.status,ok:res.ok,value};
 }
 let response=await request(env.GITHUB_TOKEN);
 // Only public reads can safely fall back. Never retry writes anonymously.
 if(canRead&&!response.ok&&(response.status===401||response.status===403)&&env.GITHUB_TOKEN)
  response=await request(null);
 if(!response.ok)throw Error("github_http_"+response.status);
 return response.value;
}
const githubWriteDenied=error=>["github_http_401","github_http_403","secret_not_configured"].includes(String(error?.message||error));
async function postOrQueue(env,path,body,key){
 try{return {value:await gh(env,path,{method:"POST",body:JSON.stringify(body)}),queued:false};}
 catch(failure){
  if(!githubWriteDenied(failure))throw failure;
  // Private KV outbox: preserve reports/results for a later authorized GitHub delivery.
  await env.STATE.put(key,JSON.stringify({path,body,createdAt:new Date().toISOString()}),{expirationTtl:604800});
  console.warn(JSON.stringify({service:"postlain-diagnostics",action:"github_write_queued",reason:String(failure.message)}));
  return {queued:true};
 }
}
async function flushOutbox(env){
 if(!env.GITHUB_TOKEN||await env.STATE.get("outbox-backoff"))return;
 const entries=await env.STATE.list({prefix:"outbox:",limit:5});
 for(const item of entries.keys||[]){
  const record=await env.STATE.get(item.name,"json");
  if(!record){await env.STATE.delete(item.name);continue;}
  if(typeof record.path!=="string"||!record.path.startsWith("/issues")||!record.body){continue;}
  try{
   await gh(env,record.path,{method:"POST",body:JSON.stringify(record.body)});
   await env.STATE.delete(item.name);
  }catch(e){
   if(githubWriteDenied(e))await env.STATE.put("outbox-backoff","1",{expirationTtl:300});
   console.warn(JSON.stringify({service:"postlain-diagnostics",action:"github_outbox_retry",reason:String(e.message||e)}));
   break;
  }
 }
}
async function payload(req){if(Number(req.headers.get("content-length")||0)>24000)throw Error("too_large");const s=await req.text();if(s.length>24000)throw Error("too_large");return JSON.parse(s)}
async function auth(req,env){
 const id=req.headers.get("x-postlain-device"),a=req.headers.get("authorization")||"";
 if(!idOK(id)||!a.startsWith("Bearer ")||!secOK(a.slice(7)))return null;
 const record=await env.STATE.get("device:"+id,"json");
 if(!record||!equal(record.hash,await sha(a.slice(7))))return null;
 return {id,record};
}
async function approved(env,d){
 if(d.record.approved)return true;
 if(!d.record.enrollIssue)return false;
 const comments=await gh(env,"/issues/"+d.record.enrollIssue+"/comments?per_page=100");
 if(!comments.some(c=>c.user?.login===OWNER&&c.body?.trim()==="/postlain approve "+d.id))return false;
 d.record.approved=true;await env.STATE.put("device:"+d.id,JSON.stringify(d.record));return true;
}
async function enroll(req,env){
 const b=await payload(req);
 if(!idOK(b.id)||!secOK(b.secret))return err("invalid_identity");
 if(b.platform&&b.platform!=="android")return err("unsupported_platform");
 const hash=await sha(b.secret);
 const existing=await env.STATE.get("device:"+b.id,"json");
 if(existing){if(!equal(hash,existing.hash))return err("invalid_identity",403);return json({status:existing.approved?"approved":"pending",device:b.id,issue:existing.enrollIssue})}
 const slotKey="device_slot";
 const slot=await env.STATE.get(slotKey);
 if(slot&&slot!==b.id){
  // A reserved slot without a device record is an incomplete registration.
  // Never silently steal another device's slot; the owner must recover it.
  const owner=await env.STATE.get("device:"+slot,"json");
  return err(owner?"single_device_reserved":"orphaned_slot_requires_recovery",409);
 }
 await env.STATE.put(slotKey,b.id);
 try{
  let issue;
  try{
   issue=await gh(env,"/issues",{method:"POST",body:JSON.stringify({title:"POSTLAIN DIAGNOSTICS | Pair device "+b.id.slice(0,8),body:"Pending device ID: "+b.id+"\nBuild: "+clipped(b.build,80)+"\nApprove with a comment authored by postlainmusic:\n/postlain approve "+b.id+"\nNo device secret should be posted here."})});
  }catch(failure){
   if(!githubWriteDenied(failure))throw failure;
   // A pre-existing, owner-authored GitHub issue remains an authenticated
   // approval channel even when the Worker cannot create GitHub issues.
   issue=await gh(env,"/issues/"+PAIRING_ISSUE);
   if(issue.user?.login!==OWNER||issue.state!=="open"||
      issue.title!=="POSTLAIN DIAGNOSTICS | Secure device pairing approvals")
    throw Error("pairing_approval_issue_invalid");
  }
  await env.STATE.put("device:"+b.id,JSON.stringify({hash,approved:false,enrollIssue:issue.number,platform:"android"}));
  return json({status:"pending",device:b.id,issue:issue.number},202);
 }catch(failure){
  // GitHub create-issue and KV writes are not atomic. A failed registration
  // must not reserve the one-device slot forever.
  try{
   const owner=await env.STATE.get(slotKey);
   const record=await env.STATE.get("device:"+b.id,"json");
   if(owner===b.id&&!record)await env.STATE.delete(slotKey);
  }catch(cleanupError){
   console.error(JSON.stringify({service:"postlain-diagnostics",action:"recover_enroll_slot",error:String(cleanupError.message||cleanupError)}));
  }
  throw failure;
 }
}
async function commands(env,d){
 if(!await approved(env,d))return json({status:"pending",issue:d.record.enrollIssue,commands:[]});
 await flushOutbox(env);
 const items=await gh(env,"/issues?state=open&per_page=50&sort=created&direction=desc");
 const commands=[];
 for(const issue of items){
  if(issue.pull_request||issue.user?.login!==OWNER||!issue.title?.startsWith("POSTLAIN DIAG COMMAND"))continue;
  if(await env.STATE.get("done:"+issue.number))continue;
  let cmd;try{cmd=JSON.parse(issue.body||"")}catch{continue}
  if(cmd.protocol!==PROTOCOL||!ALLOWED.has(cmd.action)||!(cmd.target==="*"||cmd.target===d.id))continue;
  const expiry=Date.parse(cmd.expires_at);
  if(!Number.isFinite(expiry)||expiry<=Date.now()||expiry>Date.now()+604800000)continue;
  if(cmd.args&&(typeof cmd.args!=="object"||Array.isArray(cmd.args)))continue;
  commands.push({issue:issue.number,action:cmd.action,args:cmd.args||{}});
  if(commands.length===3)break;
 }
 return json({status:"approved",commands});
}
async function complete(req,env,d){
 if(!await approved(env,d))return err("pending_approval",403);
 const b=await payload(req);
 if(!Number.isInteger(b.issue)||b.issue<1||!ALLOWED.has(b.action)||!["passed","failed","partial"].includes(b.status))return err("bad_result");
 if(await env.STATE.get("done:"+b.issue))return json({status:"duplicate"});
 const issue=await gh(env,"/issues/"+b.issue);
 if(issue.user?.login!==OWNER||!issue.title?.startsWith("POSTLAIN DIAG COMMAND"))return err("unauthorized_command",403);
 let cmd;try{cmd=JSON.parse(issue.body||"")}catch{return err("bad_command",403)}
 if(cmd.protocol!==PROTOCOL||cmd.action!==b.action||!(cmd.target==="*"||cmd.target===d.id))return err("mismatched_command",403);
 const record={protocol:PROTOCOL,issue:b.issue,action:b.action,status:b.status,date:new Date().toISOString(),summary:safeText(b.summary,500),detail:safeDetail(b.detail)};
 const body=JSON.stringify(record,null,2).slice(0,12000).replaceAll("\u0060","'");
 const delivered=await postOrQueue(env,"/issues/"+b.issue+"/comments",
  {body:"POSTLAIN DEVICE REPORT\n\n"+body},"outbox:result:"+d.id+":"+b.issue);
 await env.STATE.put("done:"+b.issue,d.id);
 return json({status:"stored",issue:b.issue,delivery:delivered.queued?"queued":"github"});
}
async function report(req,env,d){
 if(!await approved(env,d))return err("pending_approval",403);
 const b=await payload(req);
 if(!["crash","warning","manual"].includes(b.kind))return err("unsupported_kind");
 const key="rate:"+d.id+":"+b.kind;
 if(await env.STATE.get(key))return json({status:"throttled"});
 const data=JSON.stringify({protocol:PROTOCOL,kind:b.kind,summary:safeText(b.summary,400),detail:safeDetail(b.detail)}).slice(0,12000);
 const delivered=await postOrQueue(env,"/issues",
  {title:"POSTLAIN DIAG REPORT | "+b.kind.toUpperCase()+" | ANDROID",body:data},
  "outbox:report:"+d.id+":"+b.kind+":"+Date.now());
 await env.STATE.put(key,"1",{expirationTtl:600});
 return json({status:"stored",issue:delivered.value?.number||null,delivery:delivered.queued?"queued":"github"});
}
async function githubReadiness(env){
 if(!env.GITHUB_TOKEN)return json({service:"postlain-diagnostics",github:"missing_secret",issuesReadStatus:0},503);
 try{
  const response=await fetch("https://api.github.com/repos/"+REPO+"/issues?state=open&per_page=1",{
   headers:{"authorization":"Bearer "+env.GITHUB_TOKEN,"accept":"application/vnd.github+json",
    "x-github-api-version":"2022-11-28","user-agent":"POSTLAIN-Diagnostics/1"}
  });
  return json({service:"postlain-diagnostics",github:response.ok?"readable":"rejected",
   issuesReadStatus:response.status},response.ok?200:503);
 }catch(e){
  console.error(JSON.stringify({service:"postlain-diagnostics",route:"/health/github",error:String(e.message||e)}));
  return json({service:"postlain-diagnostics",github:"network_failed",issuesReadStatus:0},503);
 }
}

const RELAY_AUDIENCE="postlain-diagnostics-relay-v1";
const tokenBytes=s=>Uint8Array.from(atob(s.replace(/-/g,"+").replace(/_/g,"/").padEnd(Math.ceil(s.length/4)*4,"=")),c=>c.charCodeAt(0));
async function verifyRelay(request){
 const token=request.headers.get("authorization")?.match(/^Bearer ([A-Za-z0-9_.-]{1,16000})$/)?.[1];
 if(!token)throw Error("token_required");
 const parts=token.split(".");
 if(parts.length!==3)throw Error("invalid_token");
 let h,c;
 try{h=JSON.parse(new TextDecoder().decode(tokenBytes(parts[0])));c=JSON.parse(new TextDecoder().decode(tokenBytes(parts[1])));}
 catch{throw Error("invalid_token");}
 const now=Math.floor(Date.now()/1000);
 if(h.alg!=="RS256"||typeof h.kid!=="string"||
    c.iss!=="https://token.actions.githubusercontent.com"||c.aud!==RELAY_AUDIENCE||
    c.repository!==REPO||String(c.repository_id)!=="1475152926"||
    c.ref!=="refs/heads/postlain-console-v4"||
    c.workflow_ref!==REPO+"/.github/workflows/postlain-build.yml@refs/heads/postlain-console-v4"||
    c.runner_environment!=="github-hosted"||c.event_name!=="schedule"||
    !Number.isSafeInteger(c.exp)||c.exp<=now||c.exp>now+900||
    !Number.isSafeInteger(c.nbf)||c.nbf>now+30||
    !/^[a-f0-9]{40}$/.test(c.sha))
   throw Error("invalid_claims");
 const response=await fetch("https://token.actions.githubusercontent.com/.well-known/jwks",
   {cf:{cacheTtl:300,cacheEverything:true}});
 if(!response.ok)throw Error("jwks_unavailable");
 const jwk=(await response.json()).keys?.find(x=>x.kid===h.kid&&x.kty==="RSA");
 if(!jwk)throw Error("unknown_key");
 const key=await crypto.subtle.importKey("jwk",jwk,{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["verify"]);
 if(!await crypto.subtle.verify("RSASSA-PKCS1-v1_5",key,tokenBytes(parts[2]),
    new TextEncoder().encode(parts[0]+"."+parts[1])))throw Error("invalid_signature");
 return c;
}
async function diagnosticsRelay(req,env,u){
 try{await verifyRelay(req);}
 catch(e){console.warn(JSON.stringify({service:"postlain-diagnostics",action:"relay_auth",reason:String(e.message||e)}));return err("unauthorized",401);}
 if(!env.STATE)return err("storage_unavailable",503);
 if(req.method==="GET"&&u.pathname==="/v1/admin/outbox"){
  const keys=await env.STATE.list({prefix:"outbox:",limit:20});
  const items=[];
  for(const k of keys.keys||[]){
   const record=await env.STATE.get(k.name,"json");
   if(record&&typeof record.path==="string"&&
      (record.path==="/issues"||/^\/issues\/[1-9][0-9]*\/comments$/.test(record.path))&&
      record.body&&typeof record.body==="object")
    items.push({key:k.name,path:record.path,body:record.body});
  }
  return json({items});
 }
 if(req.method==="POST"&&u.pathname==="/v1/admin/outbox/ack"){
  const body=await payload(req);
  if(!Array.isArray(body.keys)||body.keys.length>20||
     !body.keys.every(x=>typeof x==="string"&&/^outbox:(report|result):[a-zA-Z0-9:-]{1,150}$/.test(x)))
   return err("invalid_ack");
  for(const key of body.keys)await env.STATE.delete(key);
  return json({status:"acknowledged",count:body.keys.length});
 }
 return err("not_found",404);
}

export default {async fetch(request,env){
 const url=new URL(request.url);
 if(request.method==="GET"&&url.pathname==="/health")return json({service:"postlain-diagnostics",protocol:PROTOCOL,githubConfigured:!!env.GITHUB_TOKEN,storageConfigured:!!env.STATE});
 if(request.method==="GET"&&url.pathname==="/health/github")return await githubReadiness(env);
 if(url.pathname.startsWith("/v1/admin/outbox"))return await diagnosticsRelay(request,env,url);
 try{
  if(!env.STATE)return err("storage_unavailable",503);
  if(request.method==="POST"&&url.pathname==="/v1/enroll")return await enroll(request,env);
  const d=await auth(request,env);
  if(!d)return err("device_unauthorized",401);
  if(request.method==="GET"&&url.pathname==="/v1/commands")return await commands(env,d);
  if(request.method==="POST"&&url.pathname==="/v1/result")return await complete(request,env,d);
  if(request.method==="POST"&&url.pathname==="/v1/report")return await report(request,env,d);
  return err("not_found",404);
 }catch(ex){console.error(JSON.stringify({service:"postlain-diagnostics",route:url.pathname,error:String(ex.message||ex)}));return err(/^github_http_[0-9]{3}$/.test(String(ex.message||""))?String(ex.message):String(ex.message)==="secret_not_configured"?"github_credentials_missing":"gateway_unavailable",503)}
}};
