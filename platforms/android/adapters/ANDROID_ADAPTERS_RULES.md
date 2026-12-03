# Android JNI/GLES2 adapter rules
- The active original Android View console uses a single dedicated Controller HandlerThread for JNI create/tick/input/snapshot/catalog/destroy. Never call the mutable Launcher session from the UI thread or other workers.
- GLES2 remains an independent inactive reference renderer. If a future product scene enables it, all native GLES rendering must be serialized on its GL context thread; never double-render underneath the active Android View console without an approved and measured reason.
- `postlain_gles2_draw` consumes sorted Experience quads and draws GLES2 triangles; no GPU driver override, binary injection, protected game access or system process modification.
- GL handles are recreated on EGL context recreation if the GLES reference path is used; the live View path does not initialize or draw GLES. NativeSession CPU teardown is ordered after queued tasks on its owning Controller thread.
- Validate output/GL program errors and keep ABI strict. Host-only syntax checks cannot prove Android graphics integration; test on NDK/device before release.
- Use GLES2 VBOs rather than client-side pointers so drawing does not depend on residual GL_ARRAY_BUFFER binding; always handle context reset, GLSL compilation failure and GL errors without claiming device proof.
