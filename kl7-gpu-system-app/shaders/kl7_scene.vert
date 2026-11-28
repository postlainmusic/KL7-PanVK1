#version 450
layout(push_constant) uniform Params {
    mat4 viewProj;
    float time;
    uint mode;
    uint terrainResolution;
    uint treeCount;
} pc;

layout(location=0) out vec3 vWorld;
layout(location=1) out vec3 vNormal;
layout(location=2) out vec3 vColor;

float terrainHeight(float x, float z) {
    float rolling = 0.55 * sin(x * 0.17) * cos(z * 0.13)
                  + 0.28 * sin(z * 0.31 + x * 0.07);
    float ridge = exp(-pow((z + 17.0) * 0.075, 2.0)) *
                  (2.2 + 1.2 * sin(x * 0.23));
    float peaks = exp(-pow((z + 24.0) * 0.12, 2.0)) *
                  (1.8 + 0.7 * cos(x * 0.31));
    return rolling + ridge + peaks;
}
vec3 terrainNormal(float x, float z) {
    float e = 0.08;
    float dx = terrainHeight(x + e, z) - terrainHeight(x - e, z);
    float dz = terrainHeight(x, z + e) - terrainHeight(x, z - e);
    return normalize(vec3(-dx, 2.0 * e, -dz));
}
uint hashU(uint x) {
    x ^= x >> 16; x *= 0x7feb352du; x ^= x >> 15;
    x *= 0x846ca68bu; x ^= x >> 16; return x;
}
void main() {
    vec3 p = vec3(0.0);
    vec3 n = vec3(0.0,1.0,0.0);
    vec3 color = vec3(0.2,0.35,0.18);

    if (pc.mode == 0u) {
        uint res = clamp(pc.terrainResolution, 8u, 128u);
        uint cell = uint(gl_VertexIndex) / 6u;
        uint tri = uint(gl_VertexIndex) % 6u;
        const vec2 corners[6] = vec2[6](
            vec2(0,0),vec2(1,0),vec2(1,1),
            vec2(0,0),vec2(1,1),vec2(0,1));
        vec2 c = corners[tri];
        float gx = float(cell % res) + c.x;
        float gz = float(cell / res) + c.y;
        p.x = (gx / float(res) - 0.5) * 64.0;
        p.z = (gz / float(res) - 0.5) * 64.0;
        p.y = terrainHeight(p.x,p.z);
        n = terrainNormal(p.x,p.z);
        float h = p.y;
        color = h > 2.0 ? vec3(0.34,0.31,0.27) :
                h > 1.1 ? vec3(0.25,0.29,0.19) :
                          vec3(0.12,0.27,0.16);
        float variation = 0.92 + 0.08 * sin(p.x*1.7+p.z*2.1);
        color *= variation;
    } else {
        uint inst = uint(gl_InstanceIndex);
        uint side = uint(sqrt(float(max(pc.treeCount,1u))));
        uint sx = inst % max(side,1u);
        uint sz = inst / max(side,1u);
        uint seed = hashU(inst + 17u);
        float jitterX = float(seed & 1023u) / 1023.0 - 0.5;
        float jitterZ = float((seed >> 10) & 1023u) / 1023.0 - 0.5;
        float spacing = 58.0 / float(max(side,1u));
        float wx = (float(sx) + 0.5) * spacing - 29.0 + jitterX * spacing * 0.55;
        float wz = (float(sz) + 0.5) * spacing - 29.0 + jitterZ * spacing * 0.55;
        float baseY = terrainHeight(wx,wz);
        uint v = uint(gl_VertexIndex);
        if (v < 48u) {
            uint face = v / 6u;
            uint corner = v % 6u;
            const vec2 quad[6] = vec2[6](
                vec2(0,0),vec2(1,0),vec2(1,1),
                vec2(0,0),vec2(1,1),vec2(0,1));
            float angle = 6.2831853 * (float(face) + quad[corner].x) / 8.0;
            float radius = 0.14;
            p = vec3(cos(angle)*radius, quad[corner].y*1.25, sin(angle)*radius);
            n = normalize(vec3(cos(angle),0.12,sin(angle)));
            color = vec3(0.24,0.13,0.065);
        } else {
            uint q = v - 48u;
            uint segment = q / 3u;
            uint corner = q % 3u;
            float aa = 6.2831853 * float(segment) / 8.0;
            float ab = 6.2831853 * float(segment+1u) / 8.0;
            float angle = corner == 1u ? ab : aa;
            float radius = corner == 2u ? 0.0 : 1.4;
            float y = corner == 2u ? 3.9 : 1.0;
            p = vec3(cos(angle)*radius,y,sin(angle)*radius);
            n = normalize(vec3(cos(angle),0.55,sin(angle)));
            color = vec3(0.055,0.24,0.105) * (0.9 + 0.1*sin(float(inst)*0.7));
        }
        p += vec3(wx,baseY,wz);
    }

    vWorld = p;
    vNormal = normalize(n);
    vColor = color;
    gl_Position = pc.viewProj * vec4(p,1.0);
}