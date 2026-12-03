# Launcher native state implementation map
- `launcher.cpp`: Foundation-registered Controller-owned session and versioned C99 Launcher ABI. Native Boot waits for an explicit Android library scan result (including valid empty); Home/Library share selected app index; SELECT opens native Hub preview on both screens and BACK closes it; reference Experience drawing remains independent of View UI.
- HOME left/right uses Experience's focus window, never changes tabs unexpectedly. Tab transitions are explicit. No user app/process access in native code.
