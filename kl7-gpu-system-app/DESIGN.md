# POSTLAIN LAUNCHER Design System

## Product
POSTLAIN LAUNCHER is a landscape-first Android gaming console shell for the TECNO KL7. The console has exactly three primary destinations: Home, Library, and System. A separate portrait phone-launcher mode is a later phase.

## Approved information architecture
- **Home:** a cinematic game exhibition. One selected game receives a large hero/poster treatment; the background and featured artwork follow the selected game. A restrained recent/favorite strip supports quick launching.
- **Library:** the complete collection of installed launchable games and apps. Use a grid gallery with simple category filters (All, Games, Apps). Selecting a tile launches that app.
- **System:** device settings and system/graphics diagnostics. Benchmark tooling belongs here, never on the Home landing screen.
- No Games tab, no Store tab, and no fourth primary destination.

## Navigation and input
- Three navigation items, centered in the top bar: Home / Library / System.
- The POSTLAIN emblem appears once, small, at the top-left. The approved master P silhouette must be reused unchanged; effects may vary, geometry may not.
- Keep the bottom controller guide visible: Cross Select, Circle Back, Triangle Options, Square Details. Touch must provide equivalent actions.
- Landscape fullscreen console experience. D-pad/keyboard focus and Bluetooth controller support are first-class; touch targets remain comfortable.
- Back from Library or System returns Home.

## Visual direction
A quiet, cinematic midnight environment with cold luminous blue and indigo-violet accents, glass-dark surfaces, restrained linework, and generous negative space. The Home hero is the signature surface: atmospheric depth and a large game-led composition. Library is a clean, legible gallery. System is deliberately utilitarian and calm.

## Tokens
- Void: #040810
- Deep navy: #0A1323
- Panel: #0B1423
- Elevated panel: #162B44
- Ice blue: #69BEFF
- Signal blue: #25679F
- Violet: #8E8BFF
- Primary text: #F4F8FF
- Secondary text: #91A4BE

## Typography
- Display: Android sans-serif with bold, compact headlines and deliberate tracking.
- Interface: sans-serif-medium for navigation and actions.
- Metadata: restrained sans-serif labels with increased tracking.

## Motion and startup
- Startup is a separate cinematic sequence, not a persistent console banner.
- Preserve the exact approved metallic silver P mark from the user's reference image. Do not invent a replacement mark or substitute the current approximate vector.
- Sequence: moving high-quality sci-fi environment; P alone at center; P moves left as “Welcome to POSTLAIN LAUNCHER” appears to its right, with the combined group centered; no divider; custom segmented circular loading animation below.
- Startup sound must be original and synchronized. No copied PlayStation/EA audio.
- Console transitions combine subtle crossfades with restrained camera/depth movement. Avoid excessive motion.

## Console experience contract
- Home is a full-bleed selected-game showcase, not a dashboard card. The selected title drives the ambient backdrop and hero focus; the action to launch is immediate and controller reachable.
- Library is an installed-app gallery. Focus, selected state, launch, and details must be distinct and consistent across touch and gamepad.
- System owns device, controller, display, Game Booster capability disclosure, and Vulkan diagnostics.
- Quick Access is an overlay above the current destination, never a fourth tab. It must be reachable with the controller Guide/Options mapping and must not be clipped by the content layout.
- Android status/navigation bars are hidden in Console mode. Focus states are visible, directional navigation is predictable, and returning from a game restores the previous launcher context where Android lifecycle permits.

## Brand asset integration
- `appicon/appicon.png` is the canonical repository-supplied POSTLAIN master mark for the Android launcher icon and welcome sequence. The build workflow copies it into `drawable-nodpi` as `postlain_master.png`; Java UI and manifest must reference that resource.
- The welcome sequence is mandatory: atmospheric opening; master mark alone centered; mark moves left; “Welcome to POSTLAIN LAUNCHER” appears to its right; the combined identity remains centered; segmented circular loader below; original synchronized sound. No divider, percentage, or horizontal progress bar.

## Current implementation boundary
The first functional shell establishes the three destinations, installed-app discovery/launching, a grid gallery, and moves GPU diagnostics into System. The approved master-logo source artwork and final cinematic startup/background media must be integrated from the exact user-provided assets before the startup sequence is considered complete. Do not approximate those brand assets.
