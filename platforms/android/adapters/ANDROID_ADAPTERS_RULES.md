# Android JNI/GLES2 adapter rules
- JNI is glue between GLSurfaceView GL thread and the portable Launcher ABI. All native render/input calls must be serialized on that GL thread.
- `postlain_gles2_draw` consumes sorted Experience quads and draws GLES2 triangles; no GPU driver override, binary injection, protected game access or system process modification.
- GL handles are recreated on GLSurfaceView surface/context recreation; NativeSession frees CPU objects after the GL thread pauses.
- Validate output/GL program errors and keep ABI strict. Host-only syntax checks cannot prove Android graphics integration; test on NDK/device before release.
- Use GLES2 VBOs rather than client-side pointers so drawing does not depend on residual GL_ARRAY_BUFFER binding; always handle context reset, GLSL compilation failure and GL errors without claiming device proof.
