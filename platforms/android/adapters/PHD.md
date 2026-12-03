# Android JNI and reference graphics adapter map
- `jni.cpp`: native Launcher C ABI lifecycle, catalog, input, snapshot and tick. The active Android View console calls only state operations from the dedicated Controller HandlerThread.
- `gles2_backend.cpp`, `postlain_gles2.h`: separately compiled inactive GLES2 quad/reference renderer; never drawn under active Android Views.
- `CMakeLists.txt`: shared JNI target linking native Launcher and reference graphics backend.
- `ANDROID_ADAPTERS_RULES.md`: threading, EGL separation and correctness requirements.
