# POSTLAIN source ownership

One repository, one development branch, one APK workflow. Java source files are physically grouped by feature while retaining the existing Java package for Android/JNI compatibility. This is source organization, not independent Gradle modules.

- `main/`: MainActivity
- `background/`: MainBackground, HomeArtworkView, HomeGlass
- `home/`: HomeScreen
- `cinema/`: CinemaScreen
- `library/`: LibraryScreen
- `system/`: SystemScreen
- `boot/`: WelcomeExperience
- `audio/`: HomeAudio
- `core/`: GlassMotionView
- `gpu/`: DisplayCapability
- data/: Room database, DAO and entities.

MAIN owns the persistent shared background and four tabs HOME, CINEMA, LIBRARY, SYSTEM. Tab changes replace only stage content. Native PanVK remains in its existing native source tree. Keep shared state contracts stable; extract smaller components when they have distinct responsibilities. Use cached native driver and Gradle build cache; APK packaging remains unified.
