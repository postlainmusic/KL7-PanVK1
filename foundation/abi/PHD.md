# Foundation ABI map

- `postlain_foundation.h`: sole public C99 ABI, `plf_get_api(major, minimum_minor)`. ABI 1.1 adds eight function pointers after the unmodified v1.0 prefix and appends status values.
- `ABI_RULES.md`: explicit version, ownership and callback-lifetime rules.

Clients check `minor` and `struct_size` before using appended entries. Typed-event schema checks are publisher-side; legacy raw events remain.
