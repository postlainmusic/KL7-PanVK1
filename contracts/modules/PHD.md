# Module contracts map

- `postlain_module.h`: C99-compatible module descriptor, exact-major/minimum-minor dependency versions, optional dependencies, required device capabilities, lifecycle callbacks and exposed states.
- `MODULES_RULES.md`: module ABI, ownership and lifecycle requirements.

Only imports `foundation/abi/postlain_foundation.h`.

- ABI 1.1 adds optional `suspend`/`resume` callback suffix and `PLM_SUSPENDED`; legacy v1.0 descriptors ending before the suffix remain readable.

- Caller maintains borrowed callback/userdata lifetime; Controller manages nonblocking operation admission but does not own user objects.
