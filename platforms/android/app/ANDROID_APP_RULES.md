# Android developer shell rules
- This is a developer harness with `com.postlain.launcher.dev`, not an upgrade to the earlier installed app and not the chosen production release ID.
- GLSurfaceView is the actual native GLES2 surface; route controller and touch input onto the GL thread to avoid Launcher state races.
- Icon resource is copied from approved branding at build time. Do not substitute a generic icon or modify the original image.
- This shell has no Home role, game scanner, settings persistence, title font, final UX, production permissions or user-data access. Do not claim completed user experience.
