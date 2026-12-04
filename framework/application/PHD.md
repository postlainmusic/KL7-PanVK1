# Application Framework map

- `abi/postlain_application.h`: C99 API 1.0, lifecycle, module forwarding and actual Platform snapshot.
- `src/application.cpp`: isolated per-context owned Platform host, lazy prepare, explicit app state and delegated Controller operations. No extra worker and no automatic activation of foreign services.
- Application holds a borrowed adapter callback/user pointer, while Platform host is owned and destroyed with checked bounded shutdown; failed teardown retains ownership for retry.
