# Framework root map

- `CMakeLists.txt`: fourteen independent C++20 native targets (Application, Information, Resource, Settings, Navigation, UI, Reliability, Activity and Module), linked only to public lower-layer contracts; source-only, unbuilt and untested.
- `application/`: Application Runtime owner of an isolated Platform host and typed lifecycle; never becomes a second Controller.
- `information/`: bounded app-level typed/revisioned in-memory state with atomic multi-key operations, independent of Experience Kernel frame state.
- `resource/`: bounded app-owned RAM asset cache and safe pin/lease reclamation; not a GPU or disk cache.
- `settings/`: layered typed profiles over Information, with bounded capability-aware resolution.
- `navigation/`: route registry, navigation back-stack and focus preservation independent of renderer.
- `ui/`: declarative keyed node reconciliation directly over existing Composition Runtime; not a second renderer.
- `reliability/`: bounded event-driven service failure registry reusing Controller's recovery policy, not a second policy authority.
- `activity/`: bounded session/activity stack and caller-owned state checkpoint, delegating module activation/suspension to Application/Controller.
- `module/`: app-scoped manifest and registration front-end; dependency/version/policy remain existing Controller authority.
- `data/`: bounded app-scoped durable snapshots via authorized host callbacks.
- `localization/`: offline locale registry and English fallback with strict UTF-8 validation.
- `interaction/`: explicit multi-device input normalization and controller remap, delegates actual focus/actions to Composition.
- `sensory/`: native sonic/haptic adapter over Composition existing engine.
- `design/`: first-party visual/motion style adapter over existing Composition design engine.
- Higher Group 1 and Group 2 domains are tracked as PENDING in `docs/framework/MASTER_PROGRESS.md` until implemented and subsequently verified.
