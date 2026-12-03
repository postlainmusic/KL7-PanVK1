# Launcher product map
- `postlain_launcher.h`: C99 versioned Launcher ABI, screen/input/snapshot/draw interface.
- `src/launcher.cpp`: actual Master-managed Launcher session service, Boot transition, Home/Library/System navigation and Experience quad commands.
- `tests/launcher_test.c`: compiled C integration test covering lifecycle, controller linkage, navigation, scene output, library focus, animated focus vs reduced-motion behavior and preference state.
- `CMakeLists.txt`: one `postlain_launcher` static library, links actual Controller and Experience targets, plus a CTest executable.
- `LAUNCHER_RULES.md`: state, visuals, input and privacy boundaries.
