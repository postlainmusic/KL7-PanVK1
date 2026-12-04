# Master implementation map

- `controller.cpp`: single control-plane implementation; no periodic polling, dedicated threads or render/input hooks. Registry uses transparent lookup, full dependency plans cache until registry/capability change, selected activations resolve the requested closure, callbacks run without registry locks. Reconcile is caller-event-driven and applies bounded runtime budgets through the Foundation C ABI.
