# Host adapter rules
- Read only public host OS metadata; no system settings mutation, root/private driver access, telemetry, user documents or network.
- Never infer GPU availability, permissions, performance budget, energy or OS scheduling authority from CPU/RAM.
- Missing observation is UNKNOWN, not zero utilization or falsely unavailable hardware.
- Platform ABI 1.0 and Foundation/Controller ownership are immutable. No background worker or timer.
- Real OS implementation requires toolchain and host qualification; cross-compilation alone does not establish physical device support.
