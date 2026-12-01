// POSTLAIN CONTINUUM control plane V1. Read-only release mirror.
// Clients cannot publish release metadata. GitHub CI must finish release publication first.
const RELEASE="https://github.com/postlainmusic/KL7-PanVK1/releases/download/console-dev/latest.json";
const RELEASE_API="https://api.github.com/repos/postlainmusic/KL7-PanVK1/releases/tags/console-dev";
const APK="https://github.com/postlainmusic/KL7-PanVK1/releases/download/console-dev/POSTLAIN-Console.apk";
const headers={"content-type":"application/json; charset=utf-8","cache-control":"public, max-age=20, stale-if-error=60","access-control-allow-origin":"*"};
const encode=(o,code=200)=>new Response(JSON.stringify(o),{status:code,headers});


async function getPublishedRelease(){
 let apiReason="none";
 try {
  const response=await fetch(RELEASE_API,{headers:{
   "accept":"application/vnd.github+json","user-agent":"POSTLAIN-Continuum/1",
   "x-github-api-version":"2022-11-28"
  },cf:{cacheTtl:30,cacheEverything:true}});
  if(!response.ok)throw Error("github_api_"+response.status);
  const raw=await response.text();
  if(raw.length>350000)throw Error("github_release_oversized");
  const release=JSON.parse(raw);
  const apk=(release.assets||[]).find(v=>v.name==="POSTLAIN-Console.apk");
  if(!apk||apk.state!=="uploaded"||!Number.isInteger(apk.size)||apk.size<1024)throw Error("apk_asset_missing");
  const digest=apk.digest;
  if(typeof digest!=="string"||!/^sha256:[a-f0-9]{64}$/.test(digest))throw Error("apk_digest_missing");
  const notes=String(release.body||"");
  const versionCode=Number(notes.match(/(?:^|\n)POSTLAIN_VERSION_CODE=(\d+)(?:\n|$)/)?.[1]);
  const versionName=notes.match(/(?:^|\n)POSTLAIN_VERSION_NAME=([a-zA-Z0-9.+-]{1,90})(?:\n|$)/)?.[1];
  if(!Number.isSafeInteger(versionCode)||versionCode<1||!versionName)throw Error("version_missing");
  return {versionCode,versionName,apkUrl:APK,sha256:digest.slice(7),
    changelog:"POSTLAIN CONTINUUM automated build "+versionName,mandatory:false};
 }catch(e){apiReason=String(e.message||e);}
 try{
  const upstream=await fetch(RELEASE,{headers:{"accept":"application/json","user-agent":"POSTLAIN-CONTINUUM/1"},redirect:"follow"});
  if(!upstream.ok)throw Error("github_asset_"+upstream.status);
  const txt=await upstream.text();
  if(txt.length>16384)throw Error("manifest_oversized");
  return JSON.parse(txt);
 }catch(e){
  throw Error("upstream_failed:"+apiReason+":"+String(e.message||e));
 }
}

const b64bytes=bytes=>btoa(String.fromCharCode(...bytes));
const canonicalFirmware=data=>{
 if(!data||data.schema!==1||!Number.isSafeInteger(data.generation)||data.generation<1||data.generation>2147483647||
    data.channel!=="developer"||typeof data.animation_enabled!=="boolean")throw Error("invalid_firmware");
 return {schema:1,generation:data.generation,channel:"developer",animation_enabled:data.animation_enabled,apply:"on_idle"};
};
function asnInt(array){
 let i=0;while(i<array.length-1&&array[i]===0)i++;
 let bytes=array.slice(i);
 if(bytes[0]&0x80)bytes=new Uint8Array([0,...bytes]);
 return new Uint8Array([2,bytes.length,...bytes]);
}
function toDerP256(signature){
 if(signature.byteLength!==64)throw Error("unsupported_signature_format");
 const first=asnInt(signature.slice(0,32)),second=asnInt(signature.slice(32));
 return new Uint8Array([0x30,first.length+second.length,...first,...second]);
}
async function signedFirmware(env){
 if(!env.FIRMWARE||!env.FIRMWARE_SIGNING_PKCS8)throw Error("firmware_not_configured");
 const source=await env.FIRMWARE.get("firmware-developer","json");
 const config=canonicalFirmware(source);
 const payload=new TextEncoder().encode(JSON.stringify(config));
 const keyBytes=Uint8Array.from(atob(env.FIRMWARE_SIGNING_PKCS8),x=>x.charCodeAt(0));
 const key=await crypto.subtle.importKey("pkcs8",keyBytes,{name:"ECDSA",namedCurve:"P-256"},false,["sign"]);
 const signature=new Uint8Array(await crypto.subtle.sign({name:"ECDSA",hash:"SHA-256"},key,payload));
 return new Response(JSON.stringify({
   schema:1,algorithm:"ES256",payload:b64bytes(payload),signature:b64bytes(toDerP256(signature))
 }),{headers:{"content-type":"application/json; charset=utf-8","cache-control":"no-store","access-control-allow-origin":"*"}});
}


const REPO="postlainmusic/KL7-PanVK1";
const REF="refs/heads/postlain-console-v4";
const AUD="postlain-continuum-publish-v2";
const files={"windows-update.properties":8192,"windows-update.bundle.jsonl":2097152,"POSTLAIN.exe":100000000};
const noStore={"cache-control":"no-store","content-type":"text/plain; charset=utf-8"};
const reply=(body,status=200)=>new Response(body,{status,headers:noStore});
const decode64=s=>Uint8Array.from(atob(s.replace(/-/g,"+").replace(/_/g,"/").padEnd(Math.ceil(s.length/4)*4,"=")),c=>c.charCodeAt(0));
const json64=s=>JSON.parse(new TextDecoder().decode(decode64(s)));
async function publisher(request,platform="windows"){
 const token=request.headers.get("authorization")?.match(/^Bearer ([A-Za-z0-9_.-]{1,16000})$/)?.[1];
 if(!token)throw Error("missing_token");
 const bits=token.split(".");if(bits.length!==3)throw Error("bad_token");
 const h=json64(bits[0]),c=json64(bits[1]),now=Math.floor(Date.now()/1000);
 const audience=platform==="android"?"postlain-continuum-android-publish-v1":AUD;
 const workflow=platform==="android"?"postlain-build.yml":"postlain-windows-poc.yml";
 if(h.alg!=="RS256"||typeof h.kid!=="string"||c.iss!=="https://token.actions.githubusercontent.com"||
 c.aud!==audience||c.repository!==REPO||String(c.repository_id)!=="1475152926"||c.ref!==REF||
 c.workflow_ref!==REPO+"/.github/workflows/"+workflow+"@"+REF||
 c.runner_environment!=="github-hosted"||!["push","workflow_dispatch"].includes(c.event_name)||
 !Number.isSafeInteger(c.exp)||c.exp<=now||c.exp>now+900||!Number.isSafeInteger(c.nbf)||c.nbf>now+30||
 !/^[a-f0-9]{40}$/.test(c.sha)||!/^\d{1,20}$/.test(c.run_id)||!/^\d{1,10}$/.test(c.run_attempt)||
 !/^\d{1,10}$/.test(c.run_number))throw Error("invalid_claims");
 const keys=await fetch("https://token.actions.githubusercontent.com/.well-known/jwks",{cf:{cacheTtl:300,cacheEverything:true}});
 if(!keys.ok)throw Error("jwks_unavailable");const jwk=(await keys.json()).keys.find(k=>k.kid===h.kid&&k.kty==="RSA");
 if(!jwk)throw Error("unknown_key");
 const key=await crypto.subtle.importKey("jwk",jwk,{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["verify"]);
 if(!await crypto.subtle.verify("RSASSA-PKCS1-v1_5",key,decode64(bits[2]),new TextEncoder().encode(bits[0]+"."+bits[1])))throw Error("invalid_signature");
 return c;
}
const WINDOWS="windows-x64/developer/";
const prop=s=>Object.fromEntries(s.trim().split(/\r?\n/).map(line=>{const i=line.indexOf("=");return [line.slice(0,i),line.slice(i+1)];}));
async function distribution(request,env,u){
 if(!env.RELEASES)return reply("distribution unavailable",503);
 const bucket=env.RELEASES,base="/v2/"+WINDOWS;
 if(request.method==="GET"){
  const path=u.pathname.slice(base.length);
  if(path==="latest.properties"){
   const object=await bucket.get(WINDOWS+"latest.properties");return object?new Response(object.body,{headers:noStore}):reply("not published",404);
  }
  const m=path.match(/^(\d{1,20}\/\d{1,10})\/(windows-update\.properties|windows-update\.bundle\.jsonl|POSTLAIN\.exe)$/);
  if(!m)return reply("not found",404);
  if(!await bucket.head(WINDOWS+m[1]+"/published"))return reply("not published",404);
  const object=await bucket.get(WINDOWS+path);if(!object)return reply("not found",404);
  return new Response(object.body,{headers:{"content-type":m[2]==="POSTLAIN.exe"?"application/octet-stream":"text/plain","content-length":String(object.size),"cache-control":"public,max-age=31536000,immutable"}});
 }
 if(request.method!=="PUT")return reply("method not allowed",405);
 let c;try{c=await publisher(request);}catch(e){console.error(JSON.stringify({component:"continuum-publish",reason:String(e.message||e)}));return reply("unauthorized",401);}
 const prefix=WINDOWS+c.run_id+"/"+c.run_attempt+"/";
 const name=u.pathname.slice(base.length);
 if(name==="publish"){
  const [manifest,bundle,exe]=await Promise.all(Object.keys(files).map(n=>bucket.head(prefix+n)));
  if(!manifest||!bundle||!exe)return reply("incomplete release",409);
  const data=prop(await (await bucket.get(prefix+"windows-update.properties")).text());
  if(data.schema!=="1"||data.platform!=="windows-x64"||data.sequence!==String(c.run_number)||data.commit!==c.sha||
   !/^[a-f0-9]{64}$/.test(data.sha256)||data.sha256!==exe.customMetadata?.sha256)return reply("manifest mismatch",409);
  const pointer="sequence="+c.run_number+"\ncommit="+c.sha+"\nrun="+c.run_id+"\nattempt="+c.run_attempt+"\n";
  const latest=WINDOWS+"latest.properties";
  for(let i=0;i<4;i++){
   const old=await bucket.get(latest);
   if(old){const previous=prop(await old.text());if(Number(previous.sequence)>Number(c.run_number))return reply("older build",409);
    if(Number(previous.sequence)===Number(c.run_number)&&Number(previous.attempt)>=Number(c.run_attempt))return previous.run===String(c.run_id)&&previous.attempt===String(c.run_attempt)?reply("already published"):reply("older attempt",409);}
   await bucket.put(prefix+"published","1",{onlyIf:{etagDoesNotMatch:"*"}});
   const put=await bucket.put(latest,pointer,{onlyIf:old?{etagMatches:old.etag}:{etagDoesNotMatch:"*"}});
   if(put)return reply("published");
  }
  return reply("publication conflict",409);
 }
 if(!Object.hasOwn(files,name))return reply("unknown upload",404);
 const len=Number(request.headers.get("content-length")),hash=request.headers.get("x-sha256");
 if(!Number.isSafeInteger(len)||len<1||len>files[name]||!hash||!/^[a-f0-9]{64}$/.test(hash)||!request.body)return reply("invalid upload",400);
 if(await bucket.head(prefix+"published"))return reply("already published",409);
 const key=prefix+name;
 const result=await bucket.put(key,request.body,{sha256:hash,customMetadata:{sha256:hash},onlyIf:{etagDoesNotMatch:"*"}});
 if(!result){const existing=await bucket.head(key);if(existing?.size===len&&existing.customMetadata?.sha256===hash)return reply("already uploaded");return reply("immutable conflict",409);}
 return reply("uploaded");
}


const ANDROID="android-arm64/developer/";
const ANDROID_PUBLIC="https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/";
const ANDROID_FILES={"POSTLAIN-Console.apk":100000000,"latest.json":8192};

async function androidDistribution(request,env,u){
 if(!env.RELEASES)return reply("distribution unavailable",503);
 const bucket=env.RELEASES,base="/v2/android/developer/",name=u.pathname.slice(base.length);
 if(request.method==="GET"){
  const match=name.match(/^(\d{1,20}\/\d{1,10})\/POSTLAIN-Console\.apk$/);
  if(!match)return reply("not found",404);
  if(!await bucket.head(ANDROID+match[1]+"/published"))return reply("not published",404);
  const object=await bucket.get(ANDROID+name);
  if(!object)return reply("not found",404);
  return new Response(object.body,{headers:{"content-type":"application/vnd.android.package-archive",
   "content-length":String(object.size),"cache-control":"public,max-age=31536000,immutable"}});
 }
 if(request.method!=="PUT")return reply("method not allowed",405);
 let claims;
 try{claims=await publisher(request,"android");}
 catch(error){console.error(JSON.stringify({component:"android-publish",reason:String(error.message||error)}));return reply("unauthorized",401);}
 const prefix=ANDROID+claims.run_id+"/"+claims.run_attempt+"/";
 if(name==="publish"){
  const [meta,apk]=await Promise.all([bucket.get(prefix+"latest.json"),bucket.head(prefix+"POSTLAIN-Console.apk")]);
  if(!meta||!apk||apk.size<1024)return reply("incomplete release",409);
  let data;
  try{if(meta.size>8192)throw Error("oversized");data=JSON.parse(await meta.text());}
  catch{return reply("invalid manifest",409);}
  const expectedCode=100000+(300+Number(claims.run_number))*100+Number(claims.run_attempt);
  const expectedName="0.7."+(300+Number(claims.run_number));
  if(!Number.isSafeInteger(expectedCode)||data.versionCode!==expectedCode||data.versionName!==expectedName||
   typeof data.sha256!=="string"||!/^[a-f0-9]{64}$/.test(data.sha256)||
   data.sha256!==apk.customMetadata?.sha256)return reply("manifest mismatch",409);
  const manifest={protocol:1,channel:"developer",versionCode:expectedCode,versionName:expectedName,
   apkUrl:ANDROID_PUBLIC+claims.run_id+"/"+claims.run_attempt+"/POSTLAIN-Console.apk",
   sha256:data.sha256,changelog:String(data.changelog||"POSTLAIN Launcher update").slice(0,600),
   mandatory:data.mandatory===true,source:"cloudflare-r2",commit:claims.sha,checkedAt:new Date().toISOString()};
  const latest=ANDROID+"latest.json";
  for(let i=0;i<4;i++){
   const old=await bucket.get(latest);
   if(old){
    const previous=JSON.parse(await old.text());
    if(previous.versionCode>manifest.versionCode)return reply("older build",409);
    if(previous.versionCode===manifest.versionCode)
     return previous.sha256===manifest.sha256?reply("already published"):reply("version conflict",409);
   }
   await bucket.put(prefix+"published","1",{onlyIf:{etagDoesNotMatch:"*"}});
   const result=await bucket.put(latest,JSON.stringify(manifest),
    {onlyIf:old?{etagMatches:old.etag}:{etagDoesNotMatch:"*"}});
   if(result)return reply("published");
  }
  return reply("publication conflict",409);
 }
 if(!Object.hasOwn(ANDROID_FILES,name))return reply("unknown upload",404);
 const len=Number(request.headers.get("content-length")),hash=request.headers.get("x-sha256");
 if(!Number.isSafeInteger(len)||len<1||len>ANDROID_FILES[name]||
  !/^[a-f0-9]{64}$/.test(hash||"")||!request.body)return reply("invalid upload",400);
 if(await bucket.head(prefix+"published"))return reply("already published",409);
 const key=prefix+name;
 const result=await bucket.put(key,request.body,{sha256:hash,customMetadata:{sha256:hash},
  onlyIf:{etagDoesNotMatch:"*"}});
 if(!result){
  const old=await bucket.head(key);
  if(old?.size===len&&old.customMetadata?.sha256===hash)return reply("already uploaded");
  return reply("immutable conflict",409);
 }
 return reply("uploaded");
}

async function getAndroidRelease(env){
 if(env.RELEASES){
  const object=await env.RELEASES.get(ANDROID+"latest.json");
  if(object){
   if(object.size>8192)throw Error("r2_manifest_oversized");
   const data=JSON.parse(await object.text());
   if(!Number.isSafeInteger(data.versionCode)||data.versionCode<1||
      typeof data.sha256!=="string"||!/^[a-f0-9]{64}$/.test(data.sha256)||
      typeof data.apkUrl!=="string"||!data.apkUrl.startsWith(ANDROID_PUBLIC)||
      !/^[0-9]{1,20}\/[0-9]{1,10}\/POSTLAIN-Console\.apk$/.test(data.apkUrl.slice(ANDROID_PUBLIC.length)))
    throw Error("r2_manifest_invalid");
   return data;
  }
 }
 return getPublishedRelease();
}

export default {
 async fetch(request,env,ctx){
  const u=new URL(request.url);
  if(u.pathname.startsWith("/v2/"+WINDOWS))return distribution(request,env,u);
  if(u.pathname.startsWith("/v2/android/developer/")&&!["/v2/android/developer/release","/v2/android/developer/signal"].includes(u.pathname))return androidDistribution(request,env,u);
  if(request.method!=="GET")return encode({error:"method_not_allowed"},405);
  if(u.pathname==="/health")return encode({service:"postlain-continuum",status:"ready",protocol:1,releaseSource:"cloudflare-r2-primary-github-fallback",cache:"20s",firmwareConfigured:!!env.FIRMWARE&&!!env.FIRMWARE_SIGNING_PKCS8});
  if(u.pathname==="/v1/firmware"){
   try{return await signedFirmware(env);}catch(e){console.error(JSON.stringify({component:"continuum-firmware",error:String(e.message||e)}));return encode({error:"firmware_unavailable"},503);}
  }
  if(u.pathname!=="/v1/release"&&u.pathname!=="/v1/signal"&&u.pathname!=="/v2/android/developer/release"&&u.pathname!=="/v2/android/developer/signal")return encode({error:"not_found"},404);
  try{
   const cache=await caches.open("continuum-release-v1");
   const key=new Request("https://postlain-continuum.internal/v2/android-release");
   let response=await cache.match(key);
   if(!response){
    const manifest=await getAndroidRelease(env);
    if(!Number.isInteger(manifest.versionCode)||manifest.versionCode<1||
       typeof manifest.sha256!=="string"||!/^[a-f0-9]{64}$/.test(manifest.sha256)||
       !(manifest.apkUrl===APK||manifest.apkUrl.startsWith(ANDROID_PUBLIC)&&/^[0-9]{1,20}\/[0-9]{1,10}\/POSTLAIN-Console\.apk$/.test(manifest.apkUrl.slice(ANDROID_PUBLIC.length)))||typeof manifest.versionName!=="string"||manifest.versionName.length>90)throw new Error("invalid_release");
    // Limit outbound fields. Do not inject unverified executable flags from GitHub.
    const body={
     protocol:1,channel:"developer",versionCode:manifest.versionCode,versionName:manifest.versionName,
     apkUrl:manifest.apkUrl,sha256:manifest.sha256,changelog:String(manifest.changelog||"").slice(0,600),
     mandatory:manifest.mandatory===true,source:manifest.apkUrl===APK?"github-release":"cloudflare-r2",checkedAt:new Date().toISOString()
    };
    response=encode(body);
    ctx.waitUntil(cache.put(key,response.clone()));
   }
   if(u.pathname==="/v1/signal"||u.pathname==="/v2/android/developer/signal"){
    const info=await response.json();
    return encode({protocol:1,channel:"developer",versionCode:info.versionCode,sha256:info.sha256,checkedAt:info.checkedAt});
   }
   return response;
  }catch(e){
   console.error(JSON.stringify({component:"continuum",path:u.pathname,error:String(e.message||e)}));
   const reason=String(e.message||e).slice(0,180).replace(/[^a-zA-Z0-9:_-]/g,"_");
   return encode({error:"release_unavailable",reason},503);
  }
 }
};
