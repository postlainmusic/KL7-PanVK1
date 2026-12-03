# Controllers map

- `CMakeLists.txt`: one `postlain_controller` static C++20 target using Foundation; two CTest C consumer executables.
- `master/`: real Master Controller public C ABI and lifecycle orchestration implementation, tests and local maps/rules.
- `lifecycle/`: reusable dependency/compatibility/capability planner with deterministic topological order, local maps/rules.
- `capability/`: actual C99 mask validation consumed by Lifecycle and Resource.
- `policy/`: actual user/safety/adaptive/default decision resolution.
- `resource/`: actual advisory workload priority and eligibility decisions.
- `tests/`: actual compiled C client test of all three specialists.
- Other planned Specialists remain unimplemented.
