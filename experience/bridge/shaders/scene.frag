#version 450
struct Shape { vec4 rect; vec4 clip; vec4 startColor; vec4 endColor; vec4 effects; };
layout(set=0,binding=0,std430) readonly buffer Shapes { Shape shapes[]; };
layout(location=0) flat in int shapeIndex;
layout(location=0) out vec4 color;
void main() {
  Shape item=shapes[shapeIndex];
  vec2 pixel=gl_FragCoord.xy;
  if(any(lessThan(pixel,item.clip.xy)) || any(greaterThanEqual(pixel,item.clip.xy+item.clip.zw))) discard;
  vec2 halfExtent=item.rect.zw*0.5;
  vec2 center=item.rect.xy+halfExtent;
  float radius=clamp(item.effects.x,0.0,min(halfExtent.x,halfExtent.y));
  vec2 dist=abs(pixel-center)-halfExtent+vec2(radius);
  float outside=length(max(dist,vec2(0.0)))+min(max(dist.x,dist.y),0.0)-radius;
  float coverage=clamp(0.5-outside,0.0,1.0);
  if(coverage<=0.0)discard;
  vec2 uv=clamp((pixel-item.rect.xy)/max(item.rect.zw,vec2(1.0)),vec2(0.0),vec2(1.0));
  float t=clamp(0.5+(uv.x-0.5)*cos(item.effects.z)+(uv.y-0.5)*sin(item.effects.z),0.0,1.0);
  vec4 c=mix(item.startColor,item.endColor,t);
  float light=item.effects.w*(0.2+0.8*(1.0-uv.y));
  c.rgb=min(c.rgb+vec3(light),vec3(1.0));
  color=vec4(c.rgb,c.a*item.effects.y*coverage);
}
