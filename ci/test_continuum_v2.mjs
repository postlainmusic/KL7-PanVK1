import assert from 'node:assert/strict';
import { webcrypto, createHash } from 'node:crypto';
if (!globalThis.crypto) Object.defineProperty(globalThis,'crypto',{value:webcrypto});
const source=await import('data:text/javascript;base64,'+Buffer.from(await (await import('node:fs/promises')).readFile(new URL('../services/continuum-worker/src/index.js',import.meta.url))).toString('base64'));
const worker=source.default, ctx={waitUntil(){}};
const pair=await crypto.subtle.generateKey({name:'RSASSA-PKCS1-v1_5',modulusLength:2048,publicExponent:new Uint8Array([1,0,1]),hash:'SHA-256'},true,['sign','verify']);
const jwk=await crypto.subtle.exportKey('jwk',pair.publicKey);jwk.kid='test-key';
globalThis.fetch=async()=>Response.json({keys:[jwk]});
const b64=x=>Buffer.from(JSON.stringify(x)).toString('base64url');
const now=Math.floor(Date.now()/1000), commit='a'.repeat(40);
const claims={iss:'https://token.actions.githubusercontent.com',aud:'postlain-continuum-publish-v2',repository:'postlainmusic/KL7-PanVK1',repository_id:'1475152926',ref:'refs/heads/postlain-console-v4',workflow_ref:'postlainmusic/KL7-PanVK1/.github/workflows/postlain-windows-poc.yml@refs/heads/postlain-console-v4',runner_environment:'github-hosted',event_name:'push',exp:now+300,nbf:now-1,sha:commit,run_id:'100',run_attempt:'1',run_number:'33'};
async function token(overrides={}){const body=b64({alg:'RS256',kid:'test-key'})+'.'+b64({...claims,...overrides});const sig=await crypto.subtle.sign('RSASSA-PKCS1-v1_5',pair.privateKey,new TextEncoder().encode(body));return body+'.'+Buffer.from(sig).toString('base64url');}
const data=new Map();let serial=0;
const bucket={head:async k=>data.get(k)||null,get:async k=>{const d=data.get(k);return d?{...d,body:new Response(d.bytes).body,text:async()=>d.bytes.toString()}:null},
put:async(k,value,o={})=>{const old=data.get(k);if(o.onlyIf?.etagDoesNotMatch==='*'&&old||o.onlyIf?.etagMatches&&old?.etag!==o.onlyIf.etagMatches)return null;const bytes=Buffer.from(typeof value==='string'?value:await new Response(value).arrayBuffer());const hash=createHash('sha256').update(bytes).digest('hex');if(o.sha256&&o.sha256!==hash)throw Error('hash mismatch');const item={bytes,size:bytes.length,etag:String(++serial),customMetadata:o.customMetadata};data.set(k,item);return item;}};
const env={RELEASES:bucket};
const base='https://test.invalid/v2/windows-x64/developer/';
async function req(path,method='GET',body,auth){const headers={};if(auth)headers.authorization='Bearer '+auth;if(body){headers['content-length']=String(Buffer.byteLength(body));headers['x-sha256']=createHash('sha256').update(body).digest('hex');}return worker.fetch(new Request(base+path,{method,headers,body,...(body?{duplex:'half'}:{})}),env,ctx);}
const valid=await token();
assert.equal((await req('POSTLAIN.exe','PUT','exe')).status,401);
assert.equal((await req('POSTLAIN.exe','PUT','exe',await token({ref:'refs/heads/other'}))).status,401);
assert.equal((await req('publish','PUT',undefined,valid)).status,409);
assert.equal((await req('latest.properties')).status,404);
const exe='test executable',sha=createHash('sha256').update(exe).digest('hex');
const manifest='schema=1\nplatform=windows-x64\nsequence=33\ncommit='+commit+'\nsha256='+sha+'\n';
for(const [name,body] of [['windows-update.properties',manifest],['windows-update.bundle.jsonl','fixture bundle'],['POSTLAIN.exe',exe]])assert.equal((await req(name,'PUT',body,valid)).status,200);
assert.equal((await req('100/1/POSTLAIN.exe')).status,404);
assert.equal((await req('publish','PUT',undefined,valid)).status,200);
assert.match(await (await req('latest.properties')).text(),/sequence=33/);
assert.equal(await (await req('100/1/POSTLAIN.exe')).text(),exe);
assert.equal((await req('POSTLAIN.exe','PUT','modified',valid)).status,409);
console.log('CONTINUUM V2: authenticated publication, immutable files and pointer gate PASS');
