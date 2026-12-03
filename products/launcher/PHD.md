# Launcher product map
- `postlain_launcher.h`: public C99 versioned Launcher API, snapshot and input contracts.
- `src/launcher.cpp`: native Boot/Home/Library/System state, Controller service and Experience reference scene commands.
- `tests/launcher_test.c`: compiled host integration of lifecycle, catalog-readiness gate, focus, Hub, navigation and draw.
- `CMakeLists.txt`: static Launcher target linking Controller/Experience, CTest executable.
- `LAUNCHER_RULES.md`: native ownership, no fake apps, preview/launch separation and ABI limits.
