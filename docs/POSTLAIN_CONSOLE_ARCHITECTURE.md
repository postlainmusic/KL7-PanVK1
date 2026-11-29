# POSTLAIN Console architecture

## Objective

A single installable Android launcher/APK, with feature ownership cleanly divided so Android UI changes do **not** rebuild unchanged Mesa/PanVK sources. Source-file isolation is a first step toward Gradle modules, **not** one APK per screen.

## Ownership map

| Source | Responsibility |
|---|---|
| `MainActivity.java` | Android lifecycle, navigation, shared state, intent dispatch, controller routing, feature delegates |
| `WelcomeExperience.java` | Single-owner cinematic boot animation |
| `HomeScreen.java` | Home hero, horizontal games rail, focus, artwork, game hub, visual transitions |
| `LibraryScreen.java` | Installed game gallery, search/filter, add-app picker |
| `CinemaScreen.java` | Internal media capability, URI folders, thumbnails, player |
| `SystemScreen.java` | Preferences, diagnostics, system panels, media sources |
| `HomeArtworkView.java`, `HomeGlass.java` | Adaptive cinematic atmosphere |
| `HomeAudio.java` | Original low-volume UI sound and ambient audio |
| `GlassMotionView.java` | Shared glass surface renderer |
| `data/dao`, `data/entity` | Persistent domain records and queries |
| `app/src/main/cpp` | Native Vulkan/PanVK surface integration |
| `src/`, `include/`, `meson.build` | Independent Mesa/PanVK driver sources |

All four screen renderers own their layout and related actions. The Activity still contains temporary compatibility delegators; this preserves entry points and avoids breaking saved data, controller callbacks, and previously installed APKs.

## Navigation contract

- **HOME / LIBRARY / SYSTEM** are the only console top-level tabs.
- **CINEMA** is an internal media screen, not a fourth tab.
- Controller and keyboard navigation remain in `MainActivity` until a dedicated input engine can be introduced without behavior changes.
- Do not fabricate trophies, achievements, availability, artwork, or device capabilities.

## Editing rules

1. Change only the owning screen for UI work. For example, a home-card change belongs in `HomeScreen.java`, not `SystemScreen.java`.
2. Shared visuals belong in `HomeArtworkView`, `HomeGlass`, or the shared glass renderer.
3. Sound synthesis and ambience belong in `HomeAudio`; the Activity should invoke cues, not construct sound waveforms.
4. Stable logo `P` silhouette and existing welcome experience must not be silently replaced.
5. Maintain installed-app discovery, persisted selected packages, artwork URI permissions, and game launch intents.
6. Keep GPU diagnostic code and PanVK native toolchain separate from console appearance.
7. Build must pass the architecture guard and Android Gradle compilation before merge.

## Build behavior

GitHub Actions verifies source boundaries in a short independent job, then uses cached PanVK for unchanged Mesa sources and Gradle's incremental build cache to package the Android APK. A change to one Java file still requires **APK repackaging**, but should not recompile native PanVK if the validated driver cache matches. Native changes invalidate the relevant driver cache.

## Next hardening pass

The renderer classes currently use package-visible `MainActivity` state through an explicit `host` parameter, preserving compatibility while moving the large screen bodies out of the monolith. The next non-breaking architectural boundary is a narrow `ConsoleHost` interface and/or dedicated screen state/view-model types. Separate Gradle feature modules are only advisable after state and interaction contracts are independent, not merely to create more folders.
