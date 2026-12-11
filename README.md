# Aizram (AZ Launcher)

Aizram is a Minecraft: Java Edition launcher for Android.

It is built on **[Angel Aura Amethyst](https://github.com/AngelAuraMC/Amethyst-Android)** (successor of PojavLauncher and Boardwalk), which provides the Java runtime, JVM loader, OpenGL translation, LWJGL port, and the surface/input bridges. The original Amethyst README is kept in [README.amethyst.md](README.amethyst.md).

> NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT. A Microsoft account that owns Minecraft: Java Edition is required.

## License
Licensed under **GNU LGPLv3**, same as Amethyst (see [LICENSE](LICENSE)). All upstream credits and third-party licenses listed in README.amethyst.md apply.

## Building
Push to GitHub; the `Android CI` workflow downloads the prebuilt JRE, builds the app, and uploads `Aizram-debug-apk`.

The earlier Kotlin launcher shell is preserved on the `aizram-shell` branch.
