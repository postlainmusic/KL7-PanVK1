import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {webcrypto} from "node:crypto";
import worker from "../cloudflare/lingua/worker.mjs";

globalThis.crypto ??= webcrypto;
const updaterSource=readFileSync("kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/lingua/AndroidLinguaPackUpdater.java","utf8");
const pinned=updaterSource.match(/private static final String PUBLIC_KEY="([^"]+)"/)?.[1];
assert.ok(pinned,"Android public signing key missing");
const ownerPublicKey="MCowBQYDK2VwAyEAR0moRq9GZ/pBk3tLdGBYe+AV09P5AWZ05xHhKZ4dD84=";
assert.equal(pinned,ownerPublicKey,"Unexpected or stale owner signing key");
assert.equal(Buffer.from(pinned,"base64").length,44,"Expected SPKI DER Ed25519 public key");

const base="https://postlain-lingua.test";
const fetchWorker=(route,env={})=>worker.fetch(new Request(base+route),env);

const health=await fetchWorker("/health");
assert.equal(health.status,200);
assert.equal((await health.json()).schema,1);

const listing=await fetchWorker("/v1/catalogs");
assert.equal(listing.status,200);
const catalogList=(await listing.json()).locales;
assert.deepEqual(catalogList.map(x=>x.locale),["en","vi"]);
assert.equal((await fetchWorker("/v1/catalog/es")).status,404);
assert.equal((await fetchWorker("/v1/catalog/en")).status,503);

const pair=await crypto.subtle.generateKey({name:"Ed25519"},true,["sign","verify"]);
const privateKey=Buffer.from(await crypto.subtle.exportKey("pkcs8",pair.privateKey)).toString("base64");
for(const locale of ["en","vi"]){
    const response=await fetchWorker("/v1/catalog/"+locale,{LINGUA_SIGNING_KEY:privateKey});
    assert.equal(response.status,200);
    const pack=await response.json();
    assert.equal(pack.schema,1);
    assert.equal(pack.locale,locale);
    assert.equal(pack.version,2);
    const payload=Buffer.from(pack.payload,"base64");
    assert.ok(payload.length>100);
    const hash=Buffer.from(await crypto.subtle.digest("SHA-256",payload)).toString("hex");
    assert.equal(hash,pack.sha256);
    const sig=Buffer.from(pack.signature,"base64");
    assert.equal(sig.length,64);
    const signed=new TextEncoder().encode("postlain.lingua.v1\n"+locale+"\n"+pack.version+"\n"+hash+"\n");
    assert.equal(await crypto.subtle.verify("Ed25519",pair.publicKey,sig,signed),true);
    assert.equal(await crypto.subtle.verify("Ed25519",pair.publicKey,sig,new TextEncoder().encode(signed.toString()+"tampered")),false);
    const official=JSON.parse(readFileSync("kl7-gpu-system-app/app/src/main/assets/lingua/"+locale+".json","utf8"));
    assert.deepEqual(JSON.parse(payload.toString("utf8")),official);
}
console.log("LINGUA WORKER SIGNED DELIVERY CONTRACT PASS");
