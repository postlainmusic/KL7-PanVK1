# accessibility Framework

- `abi/postlain_accessibility.h`: C99 ABI 1.0; Composition semantic and focus delegation plus contrast/motion preferences. Native assistive services and text scaling remain outstanding.
- `src/accessibility.cpp`: implementation; no qualification evidence yet.

- Android virtual accessibility provider source under `framework/integration/android/` is host-view-attached; it does not create a privileged AccessibilityService or native node synchronization without host.
