const VERSION = "postlain-runtime-catalog-v1";
const JSON_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "public, max-age=300",
  "x-content-type-options": "nosniff"
};
const respond = (value, status = 200) => new Response(JSON.stringify(value), { status, headers: JSON_HEADERS });
export default {
  async fetch(request) {
    const url = new URL(request.url);
    if (request.method !== "GET") return respond({ error: "method_not_allowed" }, 405);
    if (url.pathname === "/health") return respond({ service: "postlain-runtime-catalog", version: VERSION, status: "ready" });
    if (url.pathname !== "/v1/catalog") return respond({ error: "not_found" }, 404);
    const device = url.searchParams.get("device") || "generic";
    if (device !== "kl7" && device !== "generic") return respond({ error: "unsupported_device" }, 400);
    const kl7 = device === "kl7";
    return respond({
      protocol: VERSION,
      runtime: "gtav",
      gameDataType: "GTA_V_NATIVE_DATA",
      platform: "android-arm64",
      device: kl7 ? "TECNO_KL7" : "GENERIC_ARM64",
      minimumSdk: 29,
      selection: "client-side-verified",
      defaultProfile: {
        mode: kl7 ? "PERFORMANCE" : "ADAPTIVE",
        width: 960, height: 540,
        renderScalePercent: kl7 ? 75 : 100,
        targetFps: 30,
        quality: kl7 ? "LOW" : "AUTO"
      },
      drivers: [
        { id: "STOCK_ANDROID_VULKAN", state: "DEVICE_QUALIFICATION_REQUIRED", downloadUrl: null },
        { id: "PANVK_KL7", state: "UNQUALIFIED_FOR_GTAV", downloadUrl: null,
          requiredGpuId: "0x90930010", requiredGates: [
            "LOAD", "DEVICE", "PRESENT", "TEXTURES", "SHADERS", "SCENE", "GAMEPLAY", "ENDURANCE"
          ] }
      ],
      executableUpdatesAllowed: false,
      documentation: "Catalog is advisory metadata only; it cannot authorize executing downloaded code.",
      gameplayVerified: false
    });
  }
};
