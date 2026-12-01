/** POSTLAIN Analyzer Gateway: metadata only; never accept game archive uploads. */
const reply=(body,status=200)=>new Response(JSON.stringify(body),{status,headers:{"content-type":"application/json;charset=utf-8","cache-control":"no-store","access-control-allow-origin":"null"}});
function validNumber(n){return Number.isSafeInteger(n)&&n>=0;}
async function authenticated(request,env) {
 const value=request.headers.get("authorization")||"";
 const prefix="Bearer ";
 const token=value.startsWith(prefix)?value.slice(prefix.length):"";
 if(!token||!env.RESEARCH_TOKEN||token.length!==env.RESEARCH_TOKEN.length)return false;
 const data=new TextEncoder();
 const a=await crypto.subtle.digest("SHA-256",data.encode(token));
 const b=await crypto.subtle.digest("SHA-256",data.encode(env.RESEARCH_TOKEN));
 const x=new Uint8Array(a),y=new Uint8Array(b);let mismatch=0;
 for(let i=0;i<x.length;i++)mismatch|=x[i]^y[i];
 return mismatch===0;
}
export default {
 async fetch(request,env){
  const url=new URL(request.url);
  if(url.pathname==="/health"&&request.method==="GET")
    return reply({protocol:"postlain-analyzer-gateway-v1",status:"online",ingest:"authenticated"});
  if(!["/v1/analyzer/report","/v1/analyzer/latest"].includes(url.pathname))return reply({error:"not_found"},404);
  if(!await authenticated(request,env))return reply({error:"unauthorized"},401);
  if(url.pathname==="/v1/analyzer/latest"&&request.method==="GET"){
   const rows=await env.ANALYZER_DB.prepare("SELECT id,created_at,device,files_indexed,bytes_indexed,completed,scan_mode FROM reports ORDER BY id DESC LIMIT 20").all();
   return reply({protocol:"postlain-analyzer-gateway-v1",reports:rows.results||[]});
  }
  if(url.pathname!=="/v1/analyzer/report"||request.method!=="POST")return reply({error:"method_not_allowed"},405);
  if(Number(request.headers.get("content-length")||0)>16384)return reply({error:"payload_too_large"},413);
  let body;
  try {
   const raw=await request.text();
   if(raw.length>16384)return reply({error:"payload_too_large"},413);
   body=JSON.parse(raw);
  }catch{return reply({error:"invalid_json"},400);}
  if(body?.protocol!=="postlain-analyzer-report-v1"||body.game!=="gtav"||
     body.device!=="kl7"||!["headers","sha256"].includes(body.scanMode)||
     typeof body.completed!=="boolean"||!validNumber(body.filesIndexed)||
     !validNumber(body.bytesIndexed)||body.gameplayVerified!==false||
     body.engineVerified!==false||!body.signatures||typeof body.signatures!=="object"||
     Array.isArray(body.signatures))return reply({error:"invalid_report_contract"},400);
  const sig=JSON.stringify(body.signatures);
  if(sig.length>8192||Object.values(body.signatures).some(x=>!validNumber(x)))
    return reply({error:"invalid_signatures"},400);
  const res=await env.ANALYZER_DB.prepare(
   "INSERT INTO reports(device,files_indexed,bytes_indexed,completed,scan_mode,signatures) VALUES(?,?,?,?,?,?)"
  ).bind(body.device,body.filesIndexed,body.bytesIndexed,body.completed?1:0,body.scanMode,sig).run();
  return reply({protocol:"postlain-analyzer-gateway-v1",accepted:true,id:res.meta?.last_row_id||null},201);
 }
};
