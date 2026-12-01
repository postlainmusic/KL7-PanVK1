import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const source = readFileSync("services/diagnostics-worker/src/index.js", "utf8");
const { default: worker } = await import("data:text/javascript;base64," + Buffer.from(source).toString("base64"));
const records = new Map();
const STATE = {
  async get(key, kind) {
    const value = records.get(key);
    return value === undefined ? null : kind === "json" ? JSON.parse(value) : value;
  },
  async put(key, value) { records.set(key, value); },
  async delete(key) { records.delete(key); }
};
const env = { STATE, GITHUB_TOKEN: "test-only-placeholder" };
let githubFailure = true;
const originalFetch = globalThis.fetch;
globalThis.fetch = async (url, options) => {
  if (String(url).includes("api.github.com/repos/") && options?.method === "POST") {
    return Response.json(githubFailure ? { message: "Unreachable test gateway" } : { number: 721 },
      { status: githubFailure ? 503 : 201 });
  }
  throw new Error("Unexpected outbound test call");
};
const id = "11111111-1111-4111-8111-111111111111";
const secret = "a".repeat(64);
const request = () => new Request("https://postlain-diagnostics.example/v1/enroll", {
  method: "POST", headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ id, secret, build: "test" })
});
try {
  const health=await worker.fetch(new Request("https://postlain-diagnostics.example/health"), env);
  assert.equal((await health.json()).githubConfigured,true);
  const first = await worker.fetch(request(), env);
  assert.equal(first.status, 503, "Failed GitHub enrollment must return unavailable");
  assert.equal((await first.json()).error, "github_http_503", "Expose upstream failure code without credentials");
  assert.equal(records.has("device_slot"), false, "Failed enrollment must release orphaned slot");
  assert.equal(records.has("device:" + id), false);

  githubFailure = false;
  const second = await worker.fetch(request(), env);
  assert.equal(second.status, 202, "Retry after failure should be allowed");
  assert.equal(records.get("device_slot"), id);
  assert.equal(JSON.parse(records.get("device:" + id)).enrollIssue, 721);

  const otherId = "22222222-2222-4222-8222-222222222222";
  const conflict = await worker.fetch(new Request("https://postlain-diagnostics.example/v1/enroll", {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ id: otherId, secret, build: "test" })
  }), env);
  assert.equal(conflict.status, 409, "Other device must not take an approved/reserved slot");
  assert.equal(records.get("device_slot"), id);

  const windows = await worker.fetch(new Request("https://postlain-diagnostics.example/v1/enroll", {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({id: otherId, secret, build: "test", platform: "windows"})
  }), env);
  assert.equal(windows.status, 202);
  assert.equal(records.get("device_slot"), id);
  assert.equal(records.get("device_slot:windows"), otherId);

  // Old unpaired slot from an interrupted enrollment must not be silently reassigned.
  records.set("device_slot", otherId);
  records.delete("device:" + otherId);
  const newcomerId = "33333333-3333-4333-8333-333333333333";
  const orphan = await worker.fetch(new Request("https://postlain-diagnostics.example/v1/enroll", {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ id: newcomerId, secret, build: "test" })
  }), env);
  assert.equal(orphan.status, 409);
  assert.equal((await orphan.json()).error, "orphaned_slot_requires_recovery");
  assert.equal(records.get("device_slot"), otherId);
  console.log("DIAGNOSTICS WORKER: enrollment rollback, retry and single-device guards PASS");
} finally {
  globalThis.fetch = originalFetch;
}
