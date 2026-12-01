import assert from "node:assert/strict";
import { createHash, createPublicKey, verify } from "node:crypto";
import { readFileSync } from "node:fs";

const origin="https://postlain-lingua.postlain-music.workers.dev";
const src=readFileSync("kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/lingua/AndroidLinguaPackUpdater.java","utf8");
const pinned=src.match(/private static final String PUBLIC_KEY="([^"]+)"/)?.[1];
assert.ok(pinned,"App must pin an Ed25519 public key");
const publicKey=createPublicKey({key:Buffer.from(pinned,"base64"),format:"der",type:"spki"});
async function getJson(path){
  const response=await fetch(origin+path,{redirect:"manual",signal:AbortSignal.timeout(15000),headers:{Accept:"application/json"}});
  assert.equal(response.status,200,origin+path+" returned HTTP "+response.status);
  assert.ok((response.headers.get("content-type")||"").includes("application/json"),"Expected JSON response");
  return response.json();
}
const health=await getJson("/health");
assert.equal(health.service,"postlain-lingua");
assert.equal(health.schema,1);
const inventory=await getJson("/v1/catalogs");
assert.equal(inventory.schema,1);
assert.deepEqual(inventory.locales.map(x=>x.locale).sort(),["en","vi"]);
for(const {locale,version} of inventory.locales){
  const pack=await getJson("/v1/catalog/"+encodeURIComponent(locale));
  assert.equal(pack.schema,1);
  assert.equal(pack.locale,locale);
  assert.equal(pack.version,version);
  const bytes=Buffer.from(pack.payload,"base64");
  assert.ok(bytes.length>2&&bytes.length<=256*1024);
  const hash=createHash("sha256").update(bytes).digest("hex");
  assert.equal(pack.sha256,hash,"Catalog SHA-256 mismatch");
  const message=Buffer.from("postlain.lingua.v1\n"+locale+"\n"+version+"\n"+hash+"\n","utf8");
  assert.ok(verify(null,message,publicKey,Buffer.from(pack.signature,"base64")),"PRODUCTION SIGNATURE DOES NOT MATCH ANDROID PIN");
  const local=JSON.parse(readFileSync("kl7-gpu-system-app/app/src/main/assets/lingua/"+locale+".json","utf8"));
  assert.deepEqual(JSON.parse(bytes.toString("utf8")),local,"Production catalog drift");
  console.log("LIVE LINGUA SIGNATURE PASS "+locale+" v"+version+" ("+bytes.length+" bytes)");
}
console.log("LIVE CLOUDFLARE ED25519 ATTESTATION PASS");
