# Experience Engine map

- CMakeLists.txt: independently compiled postlain_experience C++20 static target and seven CTest consumers.
- EXPERIENCE_RULES.md: local scope, ownership, threading and ABI restrictions.
- abi/: versioned public C99 Experience ABI 1.1 with opaque handles.
- bridge/: Technology Bridge C99 ABI 1.1, Vulkan RGBA8 staging/present, SPIR-V module cache, AAudio/native input.
- composition/: independent native C++20 composition runtime, public C99 ABI 1.0 and C++ SDK for EE stages 04–12.
- src/: actual bounded owner-thread lifecycle, frame tokens, surface generations and event ring.
- tests/: C consumer, negative lifecycle/capacity tests and C++ no-heap kernel soak.
- Documentation: docs/architecture/decisions/0011-experience-architecture-contracts.md.
A bounded RGBA8 scene compositor and procedural audio generator now exist as source. No GPU shader-based scene draw, device-tested audio/haptics or release APK is claimed.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `CMakeLists.txt`
- `EXPERIENCE_RULES.md`
- `abi/`
- `bridge/`
- `composition/`
- `src/`
- `tests/`
<!-- POSTLAIN-INVENTORY:END -->
