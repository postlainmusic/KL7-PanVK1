# Framework root map

- `CMakeLists.txt`: two independent C++20 native targets (Application and Information), linked only to public lower-layer contracts; source-only, unbuilt and untested.
- `application/`: Application Runtime owner of an isolated Platform host and typed lifecycle; never becomes a second Controller.
- `information/`: bounded app-level typed/revisioned in-memory state with atomic multi-key operations, independent of Experience Kernel frame state.
- Higher Group 1 and Group 2 domains are tracked as PENDING in `docs/framework/MASTER_PROGRESS.md` until implemented and subsequently verified.
