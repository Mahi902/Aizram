# Aizram (AZ Launcher)

> ⚠️ **Status: not functional yet.** This is a launcher shell that cannot start Minecraft. See [MISSING.md](MISSING.md) for everything that still needs to be built.

**Aizram** (**AZ Launcher**) is an independent, open-source Android launcher shell for **Minecraft: Java Edition**, written in Kotlin (`minSdk 24`, `targetSdk 34`, JVM 17).

> **Legal Notice:** NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
> *Minecraft* is a registered trademark of Mojang Synergies AB / Microsoft Corporation. Aizram does not bundle or redistribute any copyrighted game files, assets, or libraries. A legitimate paid Microsoft/Mojang account that owns Minecraft: Java Edition is required.

## Architecture

- **`auth/MicrosoftAuthManager.kt`**: Official Microsoft OAuth 2.0 Device Code flow (`login.microsoftonline.com`) → Xbox Live (`user.auth.xboxlive.com`) → XSTS (`xsts.auth.xboxlive.com`) → Minecraft Services (`api.minecraftservices.com`) with ownership (`entitlements/mcstore`) and profile verification.
- **`mojang/VersionManifestClient.kt`**: Fetches `piston-meta.mojang.com/mc/game/version_manifest_v2.json`, parses releases/snapshots, and downloads official version JSONs, `client.jar`, and libraries with SHA-1 verification to app-private storage.
- **`model/LauncherProfile.kt` & `storage/ProfileStore.kt`**: Persists launcher profiles (version, RAM allocation, JVM flags, renderer `GL4ES`/`Vulkan-Zink`/`ANGLE`, resolution scale) in `filesDir/aizram/profiles.json`.
- **`runtime/RuntimeBridge.kt`**: Validates installed ARM64 OpenJDK + LWJGL natives in `filesDir/aizram/runtime/`, builds standard Java launch arguments, and hands off to the native/JVM execution layer.
- **`ui/ControlsOverlayView.kt` & `MainActivity.kt`**: Tabbed launcher UI (**Play**, **Versions**, **Controls**, **Legal & Rights**) with live download/launch logs and an on-screen touch control overlay.

## Building & Installing

Push to GitHub to run `.github/workflows/build.yml` and download `Aizram-debug-apk`, or build locally with JDK 17 + Android SDK:

```bash
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
