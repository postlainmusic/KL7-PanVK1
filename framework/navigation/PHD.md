# Navigation Framework map

- `abi/postlain_navigation.h`: C99 route definition, bounded history and focus restoration API.
- `src/navigation.cpp`: fixed-capacity graph and route history, exact internal deep-link matching, owner-driven transitions, no renderer/OS side effects.

- ABI 1.1: checksum-checked checkpoint export/import, edge-push scroll alignment, delegated Composition spatial focus and motion-backed route transitions. No OS deep-link interception.
