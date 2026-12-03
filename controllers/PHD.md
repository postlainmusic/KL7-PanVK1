# Controllers map

- `CMakeLists.txt`: one `postlain_controller` static C++20 target using Foundation; one CTest C consumer executable.
- `master/`: real Master Controller public C ABI and lifecycle orchestration implementation, tests and local maps/rules.
- `lifecycle/`: reusable dependency/compatibility/capability planner with deterministic topological order, local maps/rules.
- Specialist controllers outside lifecycle are not yet implemented; none are simulated.
