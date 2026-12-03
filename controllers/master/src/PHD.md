# Master implementation map

- `controller.cpp`: C API function table and the real Master orchestration state machine. Registers copied module IDs/dependencies, holds borrowed callbacks, creates one Foundation context, dispatches lifecycle callbacks, and rolls back on activation failure.
