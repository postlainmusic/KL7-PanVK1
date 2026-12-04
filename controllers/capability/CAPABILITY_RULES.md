# Capability Controller rules

Owns only evaluation of declared/observed capability bitmasks. A platform adapter must supply truthful device/OS capabilities; this component must not fabricate hardware probes, permissions, graphics support or user entitlements.

- C99 interface, size-checked result, pure deterministic function with no side effects.
- Report exact missing capability bits rather than silently enabling unsupported features.
- Master Lifecycle calls this validator for module activation; avoid a duplicate capability check implementation.
- Not a security/permission grant, device detection library, GPU optimizer or dynamic module loader.
