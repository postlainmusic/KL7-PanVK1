# Master Controller local rules

Master owns module registry, Foundation context lifetime, versioned C control API, activation, reverse shutdown, and rollback. It must never gate the render/input hot path or assume OS-granted privileges.

- Validate all module dependencies and capability requirements before invoking callbacks.
- Maintain callback and user pointer borrowing: caller owns lifetimes, serializes Master operations, and must not call destroy from a callback.
- Start in dependency order; stop/shutdown in reverse dependency order. Cleanup after failed initialization/start must be best effort and must not hide the first error.
- Use the lifecycle planner instead of introducing a second duplicate DAG implementation. No dynamic loader or arbitrary module download.
- Preserve C-compatible return codes, opaque controller and explicit version handshake. Do not expose C++ types across ABI.
