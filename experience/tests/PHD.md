# Experience qualification

- experience_abi_test.c: real C consumer, Platform host, negative transitions, bounded input, stale frames and fault recovery.
- experience_kernel_test.c: ABI 1.1 C consumer, timeline, pause clock, state revisions, routing priority, purge and session reset.
- experience_kernel_edges_test.c: state/route saturation, frame token corruption, monotonic clocks and fallback route.
- experience_kernel_soak_test.cpp: 100,000 owner-thread kernel frame/timeline/state/route cycles and zero steady-state heap.
- experience_stress_test.cpp: 100000 cycles, wrong-thread rejection, heap allocation instrumentation and host timing.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `experience_abi_test.c`
- `experience_kernel_edges_test.c`
- `experience_kernel_soak_test.cpp`
- `experience_kernel_test.c`
- `experience_stress_test.cpp`
<!-- POSTLAIN-INVENTORY:END -->
