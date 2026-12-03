# Foundation ABI map

- `postlain_foundation.h`: only public binary contract. `plf_get_api(major, minimum_minor)` selects a provider-owned immutable `plf_api_v1` table or returns NULL.
- `ABI_RULES.md`: C ABI, pointer ownership, compatibility and callback-lifetime requirements.
