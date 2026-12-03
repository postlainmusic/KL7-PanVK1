# Android graphics bridge map
- `gles2_backend.cpp`: GLES2 shaders with a streaming vertex buffer object (VBO), gradient quad drawing, alpha blend and layer-order command visitor.
- `jni.cpp`: native session, boot tick/input/surface resize/draw, Java entrypoints. Requires actual Android thread/lifecycle validation.
- `postlain_gles2.h`: internal GLES2 adapter interface, must have current EGL/GLES2 context.
- `CMakeLists.txt`: Android-only `postlain_android` JNI shared library target linked to native Launcher.
- `ANDROID_ADAPTERS_RULES.md`: GL-thread and non-root boundaries.

- JNI exposes read-only 8-int snapshot of current Launcher screen/tab/library/motion, called on GL thread.
