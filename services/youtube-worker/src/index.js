/** Operator-owned YouTube Data API gateway for POSTLAIN CINEMA. Never put keys in the APK. */
const API="https://www.googleapis.com/youtube/v3/";
const categories=new Set(["Explore","Trending","Music","Gaming","Live","Chill / Lo-fi","Shorts / Vertical","History"]);
function respond(data,status=200,extra={}){
 return new Response(JSON.stringify(data),{status,headers:{"content-type":"application/json; charset=utf-8",
  "cache-control":status===200?"public, max-age=60":"no-store",
  "access-control-allow-origin":"*","x-content-type-options":"nosniff",...extra}});
}
function duration(raw){
 const m=/^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(raw||"");
 if(!m)return "";
 const h=Number(m[1]||0),min=Number(m[2]||0),s=Number(m[3]||0);
 return h?h+":"+String(min).padStart(2,"0")+":"+String(s).padStart(2,"0"):
  min+":"+String(s).padStart(2,"0");
}
function normalized(it){
 const id=typeof it.id==="string"?it.id:it.id?.videoId||"";
 if(!/^[A-Za-z0-9_-]{11}$/.test(id))return null;
 const sn=it.snippet||{},stats=it.statistics||{};
 return {videoId:id,title:sn.title||"",channel:sn.channelTitle||"",
  description:(sn.description||"").slice(0,350),
  thumbnail:sn.thumbnails?.high?.url||sn.thumbnails?.medium?.url||"https://i.ytimg.com/vi/"+id+"/hqdefault.jpg",
  duration:duration(it.contentDetails?.duration),
  views:stats.viewCount?Intl.NumberFormat("en",{notation:"compact"}).format(Number(stats.viewCount))+" views":""};
}
async function google(endpoint,params,key){
 const url=new URL(API+endpoint);
 for(const [name,value] of Object.entries(params))url.searchParams.set(name,value);
 url.searchParams.set("key",key);
 const response=await fetch(url,{headers:{accept:"application/json"}});
 if(!response.ok)throw Error("YouTube API "+response.status);
 return response.json();
}
export default {
 async fetch(request,env,ctx){
  const url=new URL(request.url);
  if(url.pathname==="/health")return respond({status:"ok",provider:"YouTube Data API"});
  if(url.pathname!=="/v1/youtube/search"||request.method!=="GET")return respond({error:"not_found"},404);
  const q=(url.searchParams.get("q")||"documentary 4K").trim();
  const category=(url.searchParams.get("category")||"Explore").trim();
  const limit=Math.min(24,Math.max(1,Number(url.searchParams.get("limit")||24)||24));
  if(!q||q.length>120||!categories.has(category))return respond({error:"invalid_query"},400);
  if(!env.YOUTUBE_API_KEY)return respond({error:"service_unavailable"},503);
  const key=new Request(new URL("/cache/v1/youtube/"+encodeURIComponent(category)+"/"+encodeURIComponent(q)+"?limit="+limit,url.origin));
  const cache=caches.default,hit=await cache.match(key);
  if(hit)return hit;
  try{
   let items=[];
   if(category==="Trending"){
    const data=await google("videos",{part:"snippet,contentDetails,statistics",chart:"mostPopular",
     regionCode:env.REGION_CODE||"VN",maxResults:String(limit)},env.YOUTUBE_API_KEY);
    items=data.items||[];
   }else{
    const args={part:"snippet",type:"video",maxResults:String(limit),safeSearch:"moderate",q:q,
     regionCode:env.REGION_CODE||"VN"};
    if(category==="Live")args.eventType="live";
    if(category==="Shorts / Vertical")args.videoDuration="short";
    const found=await google("search",args,env.YOUTUBE_API_KEY);
    const ids=(found.items||[]).map(it=>it.id?.videoId).filter(id=>/^[A-Za-z0-9_-]{11}$/.test(id));
    if(ids.length){
     const data=await google("videos",{part:"snippet,contentDetails,statistics",id:ids.join(",")},env.YOUTUBE_API_KEY);
     const byId=new Map((data.items||[]).map(it=>[it.id,it]));
     items=ids.map(id=>byId.get(id)).filter(Boolean);
    }
   }
   const entries=items.map(normalized).filter(Boolean),ttl=category==="Trending"?1800:21600;
   const result=respond({items:entries,category,query:q},200,{"cache-control":"public, max-age="+ttl});
   ctx.waitUntil(cache.put(key,result.clone()));
   return result;
  }catch(e){return respond({error:"youtube_upstream_unavailable",message:String(e.message||"")},502);}
 }
};
