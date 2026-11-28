#version 450
layout(location=0) in vec3 vWorld;
layout(location=1) in vec3 vNormal;
layout(location=2) in vec3 vColor;
layout(push_constant) uniform Params {
    mat4 viewProj;
    float time;
    uint mode;
    uint terrainResolution;
    uint treeCount;
    uint shaderComplexity;
} pc;
layout(location=0) out vec4 outColor;
void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(vec3(-0.45,0.82,0.34));
    vec3 V = normalize(vec3(0.0,5.0,12.0)-vWorld);
    float diffuse = max(dot(N,L),0.0);
    float hemi = 0.35 + 0.35 * max(N.y,0.0);
    vec3 H = normalize(L+V);
    float spec = pow(max(dot(N,H),0.0),24.0)*0.12;
    vec3 lit = vColor * (hemi + diffuse*0.78) + vec3(spec);
    float detail = 0.0;
    for(uint i=0u;i<pc.shaderComplexity;i++){
        float fi=float(i+1u);
        detail += sin(vWorld.x*0.31*fi + cos(vWorld.z*0.27*fi))*cos(vWorld.z*0.19*fi);
    }
    lit *= 1.0 + detail * (0.012 / max(float(pc.shaderComplexity),1.0));
    float distanceFog = smoothstep(28.0,65.0,length(vWorld.xz));
    vec3 fog = vec3(0.42,0.55,0.62);
    lit = mix(lit,fog,distanceFog*0.72);
    lit = lit / (lit + vec3(0.65));
    outColor = vec4(pow(lit,vec3(1.0/2.2)),1.0);
}