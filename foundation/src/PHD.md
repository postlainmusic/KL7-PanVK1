# Foundation implementation map

- `foundation.cpp`: private, portable implementation of Context + C ABI function table. A worker thread drains a bounded FIFO task queue; events dispatch synchronously with listener snapshots; config/service registry use per-context mutex; log records carry level/category/message.
- All API entry points prevent C++ exceptions crossing the boundary where applicable. No static global mutable context, no OS-specific adapters.
