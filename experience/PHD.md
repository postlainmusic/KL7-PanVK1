# Experience Engine map

- CMakeLists.txt: independently compiled postlain_experience C++20 static target and seven CTest consumers.
- EXPERIENCE_RULES.md: local scope, ownership, threading and ABI restrictions.
- abi/: versioned public C99 Experience ABI 1.0 with opaque handles.
- bridge/: independently compiled technology bridge C99 ABI 1.0, Android Vulkan WSI/AAudio/native input, host-only contract tests.
- src/: actual bounded owner-thread lifecycle, frame tokens, surface generations and event ring.
- tests/: C consumer, negative lifecycle/capacity tests and C++ no-heap kernel soak.
- Documentation: docs/architecture/decisions/0011-experience-architecture-contracts.md.
No renderer, audio engine, scene graph or product APK is claimed by this milestone.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `CMakeLists.txt`
- `EXPERIENCE_RULES.md`
- `abi/`
- `bridge/`
- `src/`
- `tests/`
<!-- POSTLAIN-INVENTORY:END -->
