#version 450
struct Shape { vec4 rect; vec4 clip; vec4 startColor; vec4 endColor; vec4 effects; };
layout(set=0,binding=0,std430) readonly buffer Shapes { Shape shapes[]; };
layout(push_constant) uniform Viewport { vec2 size; } viewport;
layout(location=0) flat out int shapeIndex;
void main() {
  Shape item=shapes[gl_InstanceIndex];
  vec2 corner;
  uint vertex=uint(gl_VertexIndex);
  if(vertex==0u) corner=vec2(0.0,0.0);
  else if(vertex==1u) corner=vec2(1.0,0.0);
  else if(vertex==2u) corner=vec2(0.0,1.0);
  else if(vertex==3u) corner=vec2(0.0,1.0);
  else if(vertex==4u) corner=vec2(1.0,0.0);
  else corner=vec2(1.0,1.0);
  vec2 pixel=item.rect.xy+corner*item.rect.zw;
  gl_Position=vec4(2.0*pixel/viewport.size-1.0,0.0,1.0);
  shapeIndex=gl_InstanceIndex;
}
