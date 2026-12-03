# Rendering map

- `src/frame.cpp`: opaque frame, stable ordering, quad validation, command visits, CPU RGBA8 clipping, gradient and alpha composition.
- `RENDERING_RULES.md`: validation, callback ownership and color/runtime limits.
- Public API is `experience/postlain_experience.h`; covered by `experience/tests/experience_test.c`.
