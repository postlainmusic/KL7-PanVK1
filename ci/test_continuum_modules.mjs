import assert from 'node:assert/strict';
import {webcrypto,createHash,createPublicKey,verify as verifySignature} from 'node:crypto';
import {readFile} from 'node:fs/promises';
if(!globalThis.crypto)Object.defineProperty(globalThis,'crypto',{value:webcrypto});
const js=await readFile(new URL('../services/continuum-worker/src/index.js',import.meta.url));
const worker=(await import('data:text/javascript;base64,'+js.toString('base64'))).default;
const keypair=await crypto.subtle.generateKey({name:'RSASSA-PKCS1-v1_5',modulusLength:2048,
 publicExponent:new Uint8Array([1,0,1]),hash:'SHA-256'},true,['sign','verify']);
const jwk=await crypto.subtle.exportKey('jwk',keypair.publicKey);jwk.kid='module-test';
const signaturePair=await crypto.subtle.generateKey({name:'ECDSA',namedCurve:'P-256'},true,['sign','verify']);
const privateKey=Buffer.from(await crypto.subtle.exportKey('pkcs8',signaturePair.privateKey)).toString('base64');
const publicKey=createPublicKey({key:Buffer.from(await crypto.subtle.exportKey('spki',signaturePair.publicKey)),format:'der',type:'spki'});
globalThis.fetch=async()=>Response.json({keys:[jwk]});
const encode=value=>Buffer.from(JSON.stringify(value)).toString('base64url');
const now=Math.floor(Date.now()/1000),commit='a'.repeat(40);
const claims={iss:'https://token.actions.githubusercontent.com',aud:'postlain-continuum-android-publish-v1',
 repository:'postlainmusic/postlain_launcher',repository_id:'1475152926',
 ref:'refs/heads/postlain-console-v4',
 workflow_ref:'postlainmusic/postlain_launcher/.github/workflows/postlain-build.yml@refs/heads/postlain-console-v4',
 runner_environment:'github-hosted',event_name:'push',exp:now+300,nbf:now-1,
 sha:commit,run_id:'110',run_attempt:'1',run_number:'45'};
async function token(other={}){
 const input=encode({alg:'RS256',kid:'module-test'})+'.'+encode({...claims,...other});
 const sig=await crypto.subtle.sign('RSASSA-PKCS1-v1_5',keypair.privateKey,new TextEncoder().encode(input));
 return input+'.'+Buffer.from(sig).toString('base64url');
}
const data=new Map();let counter=0;
const bucket={
 head:async k=>data.get(k)||null,
 get:async k=>{const x=data.get(k);return x?{...x,text:async()=>x.bytes.toString(),body:new Response(x.bytes).body}:null},
 put:async(k,body,opts={})=>{
  const old=data.get(k);if((opts.onlyIf?.etagDoesNotMatch==='*'&&old)||
   (opts.onlyIf?.etagMatches&&old?.etag!==opts.onlyIf.etagMatches))return null;
  const bytes=Buffer.from(typeof body==='string'?body:await new Response(body).arrayBuffer());
  if(opts.sha256&&opts.sha256!==createHash('sha256').update(bytes).digest('hex'))throw Error('incorrect sha');
  const item={bytes,size:bytes.length,etag:String(++counter),customMetadata:opts.customMetadata};
  data.set(k,item);return item;
 }
};
const env={RELEASES:bucket,MODULE_SIGNING_PKCS8:privateKey};
const prefix='https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/';
async function req(route,method='GET',body=null,auth=null){
 const headers={};if(auth)headers.authorization='Bearer '+auth;
 if(body!==null){headers['content-length']=String(Buffer.byteLength(body));
 headers['x-sha256']=createHash('sha256').update(body).digest('hex');}
 return worker.fetch(new Request(prefix+route,{method,headers,
  ...(body!==null?{body,duplex:'half'}:{})}),env,{waitUntil(){}});
}
const published=await token();
const first=await (await req('manifest')).json();
assert.equal(first.purpose,'postlain-modules-v1');
assert.ok(verifySignature('sha256',Buffer.from(first.payload,'base64'),publicKey,Buffer.from(first.signature,'base64')));
assert.equal(JSON.parse(Buffer.from(first.payload,'base64').toString()).generation,0);
const body='p'.repeat(1300),sha=createHash('sha256').update(body).digest('hex');
assert.equal((await req('panvk-kl7/1.0.0.pkg','PUT',body,await token({ref:'refs/heads/other'}))).status,401);
assert.equal((await req('panvk-kl7/1.0.0.pkg','PUT',body,published)).status,200);
assert.equal((await req('110/1/panvk-kl7/1.0.0.pkg')).status,404);
const hardware={profile:'tecno-kl7-mali-g57-mc2-v1',manufacturer:'TECNO',device:'KL7',
 gpu:'Mali-G57 MC2',gpuId:'0x90930010',architecture:'Valhall',kernelInterface:'Mali JM',
 uapiReference:'r54p1',qualification:'unverified'};
const mod={id:'panvk-kl7',hardware,version:'1.0.0',sha256:sha,size:Buffer.byteLength(body),
 activation:'restart',kind:'driver',abi:'arm64-v8a',minSdk:34,changelog:'KL7 PanVK'};
assert.equal((await req('publish','PUT',JSON.stringify({modules:[{...mod,hardware:{...hardware,gpuId:'0x1234'}}]}),published)).status,400);
assert.equal((await req('publish','PUT',JSON.stringify({modules:[mod]}),published)).status,200);
const manifest=await(await req('manifest')).json();
assert.ok(verifySignature('sha256',Buffer.from(manifest.payload,'base64'),publicKey,Buffer.from(manifest.signature,'base64')));
const inner=JSON.parse(Buffer.from(manifest.payload,'base64').toString());
assert.equal(inner.generation,1);assert.equal(inner.modules[0].sourceCommit,commit);
assert.equal(inner.modules[0].url,prefix+'110/1/panvk-kl7/1.0.0.pkg');
assert.equal(await(await req('110/1/panvk-kl7/1.0.0.pkg')).text(),body);
assert.equal((await req('publish','PUT',JSON.stringify({modules:[mod]}),published)).status,409);
assert.equal((await req('panvk-kl7/1.0.0.pkg','PUT',body,published)).status,409);
console.log('POSTLAIN modules: signed manifest, OIDC, immutable artifacts, generation and download PASS');
