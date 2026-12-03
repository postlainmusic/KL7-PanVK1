# Experience Engine map

- `CMakeLists.txt`: one static C++20 `postlain_experience` library with CTest C consumer, independent of Foundation/Controller binaries.
- `postlain_experience.h`: public C99 versioned function-table ABI for frames, rendering, easing and focus.
- `internal.hpp`: private cross-source C function declarations; not an external SDK.
- `src/abi.cpp`: version negotiation and immutable function table.
- `rendering/`: sorted draw commands, clipping, CPU RGBA8 alpha/gradient reference output.
- `motion/`: deterministic interpolation easing.
- `interaction/`: minimal edge-push focus window primitive.
- `tests/`: C ABI and actual pixel/motion/focus integration tests.
- `EXPERIENCE_RULES.md`: local ownership and safety constraints.

No GPU API, Launcher screen, runtime theme, audio engine, image decoder or OS-specific rendering adapter exists in this component.
