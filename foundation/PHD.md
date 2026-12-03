# Foundation Core map

- `CMakeLists.txt`: single static C++20 target `postlain_foundation`; links host threading library and optional two CTest executables. No APK/EXE.
- `abi/postlain_foundation.h`: C99-compatible version-negotiated public ABI, opaque context, function table, status codes and borrowed callback signatures.
- `src/foundation.cpp`: real private implementations of memory allocation, config, service registry, synchronous events, task worker/queue, log dispatch, status labels.
- `tests/abi_test.c`: compiled C-side ABI integration tests.
- `tests/sdk_test.cpp`: C++ facade, concurrency, callback reentrancy and binary-safe config tests.
- `FOUNDATION_RULES.md`: local rules and lifetime constraints.

Foundation has **no** dependencies on Controllers, module implementations, platform app shells or driver research. Current artifact: static native library on tested Linux host; Windows/Android integration remains untested.
