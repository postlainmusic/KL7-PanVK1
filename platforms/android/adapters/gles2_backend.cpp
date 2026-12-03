#include "platforms/android/adapters/postlain_gles2.h"
#include <GLES2/gl2.h>
#include <cstddef>
#include <cstdint>

namespace {
GLuint shader_program = 0;
GLuint vertex_buffer = 0;
GLint a_position = -1, a_gradient = -1, u_viewport = -1, u_left = -1, u_right = -1;

GLuint compile_shader(GLenum kind, const char* src) {
    const GLuint handle = glCreateShader(kind);
    if (!handle) return 0;
    glShaderSource(handle, 1, &src, nullptr);
    glCompileShader(handle);
    GLint compiled = GL_FALSE;
    glGetShaderiv(handle, GL_COMPILE_STATUS, &compiled);
    if (compiled != GL_TRUE) { glDeleteShader(handle); return 0; }
    return handle;
}

struct RenderContext { uint32_t width, height; };

plf_status draw_quad(void* ptr, const pxe_quad* quad) {
    if (!ptr || !quad) return PLF_INVALID_ARGUMENT;
    const auto* context = static_cast<const RenderContext*>(ptr);
    const GLfloat vertices[] = {
        quad->x, quad->y, 0.0F,
        quad->x + quad->width, quad->y, 1.0F,
        quad->x, quad->y + quad->height, 0.0F,
        quad->x + quad->width, quad->y + quad->height, 1.0F
    };
    glUniform2f(u_viewport, static_cast<GLfloat>(context->width), static_cast<GLfloat>(context->height));
    glUniform4f(u_left, quad->left.r, quad->left.g, quad->left.b, quad->left.a);
    glUniform4f(u_right, quad->right.r, quad->right.g, quad->right.b, quad->right.a);

    // GLES2 on every supported device can consume a bound VBO. Do not rely on
    // client pointer arrays or whatever GL_ARRAY_BUFFER the previous draw left bound.
    glBindBuffer(GL_ARRAY_BUFFER, vertex_buffer);
    glBufferSubData(GL_ARRAY_BUFFER, 0, sizeof(vertices), vertices);
    glVertexAttribPointer(static_cast<GLuint>(a_position), 2, GL_FLOAT, GL_FALSE,
                          3 * sizeof(GLfloat), nullptr);
    glVertexAttribPointer(static_cast<GLuint>(a_gradient), 1, GL_FLOAT, GL_FALSE,
                          3 * sizeof(GLfloat), reinterpret_cast<const void*>(2 * sizeof(GLfloat)));
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    return glGetError() == GL_NO_ERROR ? PLF_OK : PLF_INTERNAL_ERROR;
}
} // namespace

extern "C" plf_status postlain_gles2_reset(void) {
    // Android may have destroyed the old EGL context. Old handles must not be
    // deleted using the new context: they are not guaranteed to name our objects.
    shader_program = 0;
    vertex_buffer = 0;
    constexpr char vertex[] = R"(
        attribute vec2 aPosition;
        attribute float aGradient;
        uniform vec2 uViewport;
        varying float vGradient;
        void main() {
            vec2 clip = (aPosition / uViewport) * 2.0 - 1.0;
            gl_Position = vec4(clip.x, -clip.y, 0.0, 1.0);
            vGradient = aGradient;
        }
    )";
    constexpr char fragment[] = R"(
        precision mediump float;
        varying float vGradient;
        uniform vec4 uLeft;
        uniform vec4 uRight;
        void main() { gl_FragColor = mix(uLeft, uRight, clamp(vGradient, 0.0, 1.0)); }
    )";
    const GLuint vs = compile_shader(GL_VERTEX_SHADER, vertex);
    const GLuint fs = compile_shader(GL_FRAGMENT_SHADER, fragment);
    if (!vs || !fs) {
        if (vs) glDeleteShader(vs);
        if (fs) glDeleteShader(fs);
        return PLF_INTERNAL_ERROR;
    }
    const GLuint program = glCreateProgram();
    if (!program) { glDeleteShader(vs); glDeleteShader(fs); return PLF_INTERNAL_ERROR; }
    glAttachShader(program, vs);
    glAttachShader(program, fs);
    glLinkProgram(program);
    glDeleteShader(vs);
    glDeleteShader(fs);
    GLint linked = GL_FALSE;
    glGetProgramiv(program, GL_LINK_STATUS, &linked);
    if (linked != GL_TRUE) { glDeleteProgram(program); return PLF_INTERNAL_ERROR; }

    a_position = glGetAttribLocation(program, "aPosition");
    a_gradient = glGetAttribLocation(program, "aGradient");
    u_viewport = glGetUniformLocation(program, "uViewport");
    u_left = glGetUniformLocation(program, "uLeft");
    u_right = glGetUniformLocation(program, "uRight");
    if (a_position < 0 || a_gradient < 0 || u_viewport < 0 || u_left < 0 || u_right < 0) {
        glDeleteProgram(program);
        return PLF_INTERNAL_ERROR;
    }

    glGenBuffers(1, &vertex_buffer);
    if (!vertex_buffer) { glDeleteProgram(program); return PLF_INTERNAL_ERROR; }
    glBindBuffer(GL_ARRAY_BUFFER, vertex_buffer);
    glBufferData(GL_ARRAY_BUFFER, 12 * sizeof(GLfloat), nullptr, GL_STREAM_DRAW);
    glBindBuffer(GL_ARRAY_BUFFER, 0);
    if (glGetError() != GL_NO_ERROR) {
        glDeleteBuffers(1, &vertex_buffer);
        vertex_buffer = 0;
        glDeleteProgram(program);
        return PLF_INTERNAL_ERROR;
    }
    shader_program = program;
    return PLF_OK;
}

extern "C" void postlain_gles2_shutdown(void) {
    // Must be called on the GL context's thread before destroying that context.
    if (vertex_buffer) glDeleteBuffers(1, &vertex_buffer);
    if (shader_program) glDeleteProgram(shader_program);
    vertex_buffer = 0;
    shader_program = 0;
}

extern "C" plf_status postlain_gles2_draw(const pxe_api_v1* api, pxe_frame* frame,
                                           uint32_t width, uint32_t height) {
    if (!api || !frame || !shader_program || !vertex_buffer || !width || !height ||
        api->struct_size < sizeof(pxe_api_v1) || !api->frame_visit) return PLF_INVALID_ARGUMENT;
    glViewport(0, 0, static_cast<GLsizei>(width), static_cast<GLsizei>(height));
    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glClearColor(0, 0, 0, 1);
    glClear(GL_COLOR_BUFFER_BIT);
    glUseProgram(shader_program);
    glEnableVertexAttribArray(static_cast<GLuint>(a_position));
    glEnableVertexAttribArray(static_cast<GLuint>(a_gradient));
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    RenderContext context {width, height};
    const plf_status result = api->frame_visit(frame, draw_quad, &context);
    glDisableVertexAttribArray(static_cast<GLuint>(a_position));
    glDisableVertexAttribArray(static_cast<GLuint>(a_gradient));
    glBindBuffer(GL_ARRAY_BUFFER, 0);
    if (result == PLF_OK && glGetError() != GL_NO_ERROR) return PLF_INTERNAL_ERROR;
    return result;
}
