# Android graphics bridge map
- `gles2_backend.cpp`: GLES2 shader/VBO rendering for Experience commands.
- `jni.cpp`: native session, boot tick/input/surface resize/draw, 8-int snapshot and library count setter. Calls from GL thread.
- `postlain_gles2.h`: GLES2 adapter interface.
- `CMakeLists.txt`: Android-only JNI shared target linked to native Launcher.
- `ANDROID_ADAPTERS_RULES.md`: GL-thread, non-root and correctness boundaries.
