# Application Framework map

- `abi/postlain_application.h`: C99 API 1.0, lifecycle, module forwarding and actual Platform snapshot.
- `src/application.cpp`: isolated per-context owned Platform host, lazy prepare, explicit app state and delegated Controller operations. No extra worker and no automatic activation of foreign services.
- Application holds a borrowed adapter callback/user pointer, while Platform host is owned and destroyed with checked bounded shutdown; failed teardown retains ownership for retry.

- ABI 1.1 appends truthful Platform device/capability/extended-budget forwarding and Controller-authorized module recovery without altering the ABI 1.0 prefix.

- ABI 1.2 append-only: actual Experience Kernel/Composition ownership from Platform host with explicit render/surface/lifecycle, borrowed Composition session and app teardown retention.
