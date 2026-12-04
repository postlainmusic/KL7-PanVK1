# UI Framework rules

Use only public Composition Runtime APIs; do not implement another renderer, duplicate OS input hooks, Control policies, GPU allocator or timeline. UI session borrows a live Composition runtime and must be destroyed first. Hosts retain exclusive ownership of Composition-managed nodes; UI controls only nodes that it created and cannot safely reconcile if another producer mutates those IDs. Failure mid-reconcile leaves existing engine state and owned node mapping for an explicit retry; it is NOT atomic. Source unbuilt/untested under owner gate.
