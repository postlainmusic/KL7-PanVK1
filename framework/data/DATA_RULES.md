# Data Framework rules

Only host-approved app-scoped I/O is allowed. Never open arbitrary paths inside this library or claim a durable transaction unless callback atomic_replace provides actual OS-level durability. No encryption or safe credential vault built into this layer. Use immutable account namespace; maintain integrity, version, overflow, callback and ownership checks. No build/tests during Group 1+2 source-writing gate.
