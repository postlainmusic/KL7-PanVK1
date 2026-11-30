#!/usr/bin/env node
// Offline Cloudflare Worker contract: no Google network calls or account secrets.
import {readFileSync} from "node:fs";
import {strict as assert} from "node:assert";
import {resolve} from "node:path";

const path=resolve("services/youtube-worker/src/index.js");
const workerSource=readFileSync(path,"utf8");
const {default:worker}=await import("data:text/javascript;base64,"+Buffer.from(workerSource).toString("base64"));
const cache=new Map();
globalThis.caches={default:{
  async match(req){let value=cache.get(req.url);return value?value.clone():undefined;},
  async put(req,res){cache.set(req.url,res.clone());}
}};
let upstreamCalls=0;
globalThis.fetch=async input=>{
  upstreamCalls++;
  const url=new URL(input);
  assert.equal(url.hostname,"www.googleapis.com","official Data API only");
  assert.equal(url.searchParams.get("key"),"test-only","secret stays server side");
  const v={id:"dQw4w9WgXcQ",snippet:{title:"Official Example",
    channelTitle:"Official Channel",description:"Description",
    thumbnails:{high:{url:"https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"}}},
    contentDetails:{duration:"PT2M3S"},statistics:{viewCount:"1245"}};
  if(url.pathname.endsWith("/videos"))return Response.json({items:[v]});
  if(url.pathname.endsWith("/search"))return Response.json({items:[{id:{videoId:v.id}}]});
  throw new Error("Unknown upstream path");
};
const tasks=[];
const ctx={waitUntil(task){tasks.push(task);}};
const env={YOUTUBE_API_KEY:"test-only"};
const ask=(path,options={})=>worker.fetch(new Request("https://cinema.test"+path,options),env,ctx);
let result=await ask("/health");
assert.equal(result.status,200);
assert.equal((await result.json()).status,"ready");
result=await ask("/v1/youtube/search?category=Explore&region=VN&limit=4");
assert.equal(result.status,200);
const browse=await result.json();
assert.equal(browse.source,"youtube_data_api");
assert.equal(browse.items.length,1);
assert.equal(browse.items[0].videoId,"dQw4w9WgXcQ");
assert.equal(browse.items[0].duration,"2:03");
assert.ok(!JSON.stringify(browse).includes("test-only"),"API secret not leaked");
await Promise.all(tasks);
const before=upstreamCalls;
result=await ask("/v1/youtube/search?category=Explore&region=VN&limit=4");
assert.equal(result.status,200);
assert.equal(upstreamCalls,before,"cache must avoid duplicate upstream requests");
result=await ask("/v1/youtube/search?category=Music&region=VN");
assert.equal(result.status,200);
assert.equal((await result.json()).items[0].channel,"Official Channel");
result=await ask("/v1/youtube/search?category=Invalid");
assert.equal(result.status,400);
result=await ask("/v1/youtube/search?q="+encodeURIComponent("x".repeat(91)));
assert.equal(result.status,400);
result=await ask("/v1/youtube/search?region=XYZ");
assert.equal(result.status,400);
result=await ask("/v1/youtube/search",{method:"POST"});
assert.equal(result.status,405);
result=await worker.fetch(new Request("https://cinema.test/v1/youtube/search"),{},ctx);
assert.equal(result.status,503);
assert.equal(upstreamCalls,before+2,"Music must use search and video detail requests");
console.log("POSTLAIN CINEMA CLOUDFLARE DATA CONTRACT: PASS");
