// POSTLAIN CONTINUUM control plane V1. Read-only release mirror.
// Clients cannot publish release metadata. GitHub CI must finish release publication first.
const RELEASE="https://github.com/postlainmusic/KL7-PanVK1/releases/download/console-dev/latest.json";
const APK="https://github.com/postlainmusic/KL7-PanVK1/releases/download/console-dev/POSTLAIN-Console.apk";
const headers={"content-type":"application/json; charset=utf-8","cache-control":"public, max-age=20, stale-if-error=60","access-control-allow-origin":"*"};
const encode=(o,code=200)=>new Response(JSON.stringify(o),{status:code,headers});
export default {
 async fetch(request,env,ctx){
  const u=new URL(request.url);
  if(request.method!=="GET")return encode({error:"method_not_allowed"},405);
  if(u.pathname==="/health")return encode({service:"postlain-continuum",status:"ready",protocol:1,releaseSource:"github",cache:"20s"});
  if(u.pathname!=="/v1/release"&&u.pathname!=="/v1/signal")return encode({error:"not_found"},404);
  try{
   const cache=await caches.open("continuum-release-v1");
   const key=new Request("https://postlain-continuum.internal/v1/release");
   let response=await cache.match(key);
   if(!response){
    const upstream=await fetch(RELEASE,{headers:{"accept":"application/json","user-agent":"POSTLAIN-CONTINUUM/1"},redirect:"follow",cf:{cacheTtl:20,cacheEverything:true}});
    if(!upstream.ok)throw new Error("github_status_"+upstream.status);
    const txt=await upstream.text();
    if(txt.length>16384)throw new Error("manifest_oversized");
    const manifest=JSON.parse(txt);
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
   return encode({error:"release_unavailable"},503);
  }
 }
};
