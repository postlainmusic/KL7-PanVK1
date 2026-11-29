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

export default {
 async fetch(request,env,ctx){
  const u=new URL(request.url);
  if(request.method!=="GET")return encode({error:"method_not_allowed"},405);
  if(u.pathname==="/health")return encode({service:"postlain-continuum",status:"ready",protocol:1,releaseSource:"github",cache:"20s",firmwareConfigured:!!env.FIRMWARE&&!!env.FIRMWARE_SIGNING_PKCS8});
  if(u.pathname==="/v1/firmware"){
   try{return await signedFirmware(env);}catch(e){console.error(JSON.stringify({component:"continuum-firmware",error:String(e.message||e)}));return encode({error:"firmware_unavailable"},503);}
  }
  if(u.pathname!=="/v1/release"&&u.pathname!=="/v1/signal")return encode({error:"not_found"},404);
  try{
   const cache=await caches.open("continuum-release-v1");
   const key=new Request("https://postlain-continuum.internal/v1/release");
   let response=await cache.match(key);
   if(!response){
    const manifest=await getPublishedRelease();
    if(!Number.isInteger(manifest.versionCode)||manifest.versionCode<1||
       typeof manifest.sha256!=="string"||!/^[a-f0-9]{64}$/.test(manifest.sha256)||
       manifest.apkUrl!==APK||typeof manifest.versionName!=="string"||manifest.versionName.length>90)throw new Error("invalid_release");
    // Limit outbound fields. Do not inject unverified executable flags from GitHub.
    const body={
     protocol:1,channel:"developer",versionCode:manifest.versionCode,versionName:manifest.versionName,
     apkUrl:manifest.apkUrl,sha256:manifest.sha256,changelog:String(manifest.changelog||"").slice(0,600),
     mandatory:manifest.mandatory===true,source:"github-release",checkedAt:new Date().toISOString()
    };
    response=encode(body);
    ctx.waitUntil(cache.put(key,response.clone()));
   }
   if(u.pathname==="/v1/signal"){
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
