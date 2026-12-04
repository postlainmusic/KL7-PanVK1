# Platform test rules

- Assertions must not vanish under Release/NDEBUG; native test executables must visibly fail on contract violations.
- Host tests verify real linkage through Controller and Foundation, not mock implementations of either.
- Do not label finite native runner tests as real Android execution, 72-hour endurance, battery efficiency or production ABI certification.

- Every adapter measurement must identify its provenance. Benchmarked synthetic event latency and transformed CPU/RAM/thermal/battery policy tiers are not performance or energy gains.
