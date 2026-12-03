#include "platforms/android/adapters/postlain_gles2.h"
#include <GLES2/gl2.h>
#include <algorithm>
#include <cmath>
#include <cstddef>

namespace {
GLuint shader_program=0;
GLint a_position=-1,a_gradient=-1,u_viewport=-1,u_left=-1,u_right=-1;
GLuint shader(GLenum kind,const char* src){
    GLuint handle=glCreateShader(kind);
    if(!handle)return 0;
    glShaderSource(handle,1,&src,nullptr);
    glCompileShader(handle);
    GLint ok=0;glGetShaderiv(handle,GL_COMPILE_STATUS,&ok);
    if(!ok){glDeleteShader(handle);return 0;}
    return handle;
}
struct RenderContext {uint32_t width,height;};
plf_status draw_quad(void* ptr,const pxe_quad* q){
    auto* ctx=static_cast<RenderContext*>(ptr);
    if(!q)return PLF_INVALID_ARGUMENT;
    // Pixel coordinates map directly to clip space; fragment interpolation forms a horizontal gradient.
    const GLfloat vertices[]={
        q->x,q->y,0.0F, q->x+q->width,q->y,1.0F,
        q->x,q->y+q->height,0.0F,q->x+q->width,q->y+q->height,1.0F
    };
    glUniform2f(u_viewport,static_cast<GLfloat>(ctx->width),static_cast<GLfloat>(ctx->height));
    glUniform4f(u_left,q->left.r,q->left.g,q->left.b,q->left.a);
    glUniform4f(u_right,q->right.r,q->right.g,q->right.b,q->right.a);
    glVertexAttribPointer(static_cast<GLuint>(a_position),2,GL_FLOAT,GL_FALSE,3*sizeof(GLfloat),vertices);
    glVertexAttribPointer(static_cast<GLuint>(a_gradient),1,GL_FLOAT,GL_FALSE,3*sizeof(GLfloat),vertices+2);
    glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    return glGetError()==GL_NO_ERROR?PLF_OK:PLF_INTERNAL_ERROR;
}
}
extern "C" plf_status postlain_gles2_reset(void){
    // GL context may have been lost/recreated by Android. Never reuse old program handles.
    shader_program=0;
    constexpr char vertex[]=R"(
        attribute vec2 aPosition;
        attribute float aGradient;
        uniform vec2 uViewport;
        varying float vGradient;
        void main(){
            vec2 clip=(aPosition/uViewport)*2.0-1.0;
            gl_Position=vec4(clip.x,-clip.y,0.0,1.0);
            vGradient=aGradient;
        }
    )";
    constexpr char fragment[]=R"(
        precision mediump float;
        varying float vGradient;
        uniform vec4 uLeft;
        uniform vec4 uRight;
        void main(){gl_FragColor=mix(uLeft,uRight,clamp(vGradient,0.0,1.0));}
    )";
    GLuint vs=shader(GL_VERTEX_SHADER,vertex),fs=shader(GL_FRAGMENT_SHADER,fragment);
    if(!vs||!fs){if(vs)glDeleteShader(vs);if(fs)glDeleteShader(fs);return PLF_INTERNAL_ERROR;}
    const GLuint program=glCreateProgram();
    if(!program){glDeleteShader(vs);glDeleteShader(fs);return PLF_INTERNAL_ERROR;}
    glAttachShader(program,vs);glAttachShader(program,fs);glLinkProgram(program);
    glDeleteShader(vs);glDeleteShader(fs);
    GLint ok=0;glGetProgramiv(program,GL_LINK_STATUS,&ok);
    if(!ok){glDeleteProgram(program);return PLF_INTERNAL_ERROR;}
    a_position=glGetAttribLocation(program,"aPosition");
    a_gradient=glGetAttribLocation(program,"aGradient");
    u_viewport=glGetUniformLocation(program,"uViewport");
    u_left=glGetUniformLocation(program,"uLeft");
    u_right=glGetUniformLocation(program,"uRight");
    if(a_position<0||a_gradient<0||u_viewport<0||u_left<0||u_right<0){glDeleteProgram(program);return PLF_INTERNAL_ERROR;}
    shader_program=program;
    return PLF_OK;
}
extern "C" void postlain_gles2_shutdown(void){
    if(shader_program)glDeleteProgram(shader_program);
    shader_program=0;
}
extern "C" plf_status postlain_gles2_draw(const pxe_api_v1* api,pxe_frame* frame,uint32_t width,uint32_t height){
    if(!api||!frame||!shader_program||!width||!height)return PLF_INVALID_ARGUMENT;
    glViewport(0,0,static_cast<GLsizei>(width),static_cast<GLsizei>(height));
    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glClearColor(0,0,0,1);
    glClear(GL_COLOR_BUFFER_BIT);
    glUseProgram(shader_program);
    glEnableVertexAttribArray(static_cast<GLuint>(a_position));
    glEnableVertexAttribArray(static_cast<GLuint>(a_gradient));
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
    RenderContext context{width,height};
    const plf_status result=api->frame_visit(frame,draw_quad,&context);
    glDisableVertexAttribArray(static_cast<GLuint>(a_position));
    glDisableVertexAttribArray(static_cast<GLuint>(a_gradient));
    return result;
}
