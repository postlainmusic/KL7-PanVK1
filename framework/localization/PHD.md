# Localization Framework

- `abi/postlain_localization.h`: versioned C ABI for locale registry, offline messages, fallback and RTL metadata.
- `src/localization.cpp`: strict UTF-8 validation, English fallback, bounded message registration and locale selection.

- Android text integration uses `framework/integration/android/java/com/postlain/framework/PostlainTextServices.java` with public Android ICU, BiDiFormatter and Paint shaped text runs; does not automatically integrate font atlas in Composition until host wires it.
