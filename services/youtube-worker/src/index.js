/**
 * POSTLAIN CINEMA DATA SERVICE
 * Only the official YouTube Data API is used for discovery.
 * YOUTUBE_API_KEY is a Cloudflare secret. No video stream proxy/extractor.
 */
const GOOGLE = "https://www.googleapis.com/youtube/v3/";
const CATEGORIES = new Set(["Explore","Trending","Music","Gaming","Live","Chill / Lo-fi","Shorts / Vertical","History"]);
const DEFAULT_QUERY = {
  Explore:"", Trending:"", Music:"official music video", Gaming:"gameplay",
  Live:"live music", "Chill / Lo-fi":"chill lofi playlist",
  "Shorts / Vertical":"youtube shorts", History:""
};
function response(payload,status=200,ttl=0) {
  return Response.json(payload,{status,headers:{
    "cache-control":ttl>0?"public, max-age="+ttl:"no-store",
    "x-content-type-options":"nosniff",
    "access-control-allow-origin":"*"
  }});
}
function duration(value) {
  const m=/^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(value||"");
  if(!m)return "";
  const h=Number(m[1]||0),mins=Number(m[2]||0),s=Number(m[3]||0);
  return h?h+":"+String(mins).padStart(2,"0")+":"+String(s).padStart(2,"0")
    :mins+":"+String(s).padStart(2,"0");
}
function viewCount(n) {
  const v=Number(n);
  return Number.isFinite(v)&&v>0?Intl.NumberFormat("en",{notation:"compact",maximumFractionDigits:1}).format(v)+" views":"";
}
function normalized(video) {
  if(!video||!(/^[A-Za-z0-9_-]{11}$/).test(video.id||""))return null;
  const s=video.snippet||{},th=s.thumbnails||{};
  return {
    videoId:video.id,
    title:s.title||"Untitled video",
    channel:s.channelTitle||"YouTube",
    description:(s.description||"").slice(0,280),
    thumbnail:th.maxres?.url||th.high?.url||th.medium?.url||"https://i.ytimg.com/vi/"+video.id+"/hqdefault.jpg",
    duration:duration(video.contentDetails?.duration),
    views:viewCount(video.statistics?.viewCount),
    live:s.liveBroadcastContent==="live"
  };
}
async function youtube(method,args,key) {
  const u=new URL(GOOGLE+method);
  for(const [name,value] of Object.entries(args))u.searchParams.set(name,String(value));
  u.searchParams.set("key",key);
  const r=await fetch(u.toString(),{headers:{accept:"application/json"}});
  if(!r.ok){
    // Do not send Google's raw response or private upstream request URLs to clients.
    throw new Error("YOUTUBE_UPSTREAM_"+r.status);
  }
  return r.json();
}
export default {
  async fetch(request,env,ctx) {
    const u=new URL(request.url);
    if(request.method!=="GET")return response({error:"METHOD_NOT_ALLOWED"},405);
    if(u.pathname==="/health"){
      return response({service:"postlain-cinema-api",status:env.YOUTUBE_API_KEY?"ready":"needs_api_key",version:3});
    }
    if(u.pathname!=="/v1/youtube/search")return response({error:"NOT_FOUND"},404);
    if(!env.YOUTUBE_API_KEY)return response({error:"YOUTUBE_KEY_NOT_CONFIGURED"},503);
    const category=(u.searchParams.get("category")||"Explore").trim();
    if(!CATEGORIES.has(category))return response({error:"INVALID_CATEGORY"},400);
    if(category==="History")return response({items:[],category,source:"device_history"});
    const raw=(u.searchParams.get("q")||"").trim();
    if(raw.length>90)return response({error:"QUERY_TOO_LONG"},400);
    const q=(raw||DEFAULT_QUERY[category]||"").replace(/\s+/g," ");
    const region=(u.searchParams.get("region")||"VN").toUpperCase();
    if(!/^[A-Z]{2}$/.test(region))return response({error:"INVALID_REGION"},400);
    const limit=Math.max(1,Math.min(24,Number.parseInt(u.searchParams.get("limit")||"24",10)||24));
    const cacheId=new URL("/cache/v3/"+encodeURIComponent(category)+"/"+encodeURIComponent(q||"popular")+
      "?region="+region+"&limit="+limit,u.origin);
    const cache=caches.default;
    const cached=await cache.match(new Request(cacheId.toString()));
    if(cached)return cached;
    try{
      let videos;
      if((category==="Explore"||category==="Trending")&&!raw){
        const data=await youtube("videos",{part:"snippet,statistics,contentDetails",chart:"mostPopular",
          maxResults:limit,regionCode:region},env.YOUTUBE_API_KEY);
        videos=data.items||[];
      }else{
        const params={part:"snippet",type:"video",q:q||"documentary",regionCode:region,
          maxResults:limit,safeSearch:"moderate",videoEmbeddable:"true"};
        if(category==="Live")params.eventType="live";
        if(category==="Shorts / Vertical")params.videoDuration="short";
        const found=await youtube("search",params,env.YOUTUBE_API_KEY);
        const ids=(found.items||[]).map(x=>x.id?.videoId).filter(x=>/^[A-Za-z0-9_-]{11}$/.test(x));
        if(!ids.length)return response({items:[],category,query:q,source:"youtube_data_api"},200,300);
        const data=await youtube("videos",{part:"snippet,statistics,contentDetails",id:ids.join(",")},env.YOUTUBE_API_KEY);
        const lookup=new Map((data.items||[]).map(x=>[x.id,x]));
        videos=ids.map(x=>lookup.get(x)).filter(Boolean);
      }
      const ttl=category==="Trending"||category==="Explore"?900:3600;
      const answer=response({items:videos.map(normalized).filter(Boolean),category,query:q,
        source:"youtube_data_api",region},200,ttl);
      ctx.waitUntil(cache.put(new Request(cacheId.toString()),answer.clone()));
      return answer;
    }catch(e){
      const message=String(e?.message||"UPSTREAM_ERROR");
      return response({error:"YOUTUBE_TEMPORARILY_UNAVAILABLE",upstream:message.slice(0,64)},502);
    }
  }
};
