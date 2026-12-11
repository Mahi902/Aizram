# What Aizram is missing

Aizram today is a launcher **shell**: UI, profiles, and version downloads exist, but it **cannot start Minecraft**. This file lists every missing piece, in the order it needs to be built.

Status key: ❌ missing · ⚠️ partial / broken

## 1. Java runtime for Android ❌
Minecraft Java Edition runs on the JVM. Android has no desktop JVM.
- Need an OpenJDK 8, 17 and 21 build for Android (arm64, plus armv7/x86_64 ideally). Java 21 is required for Minecraft 1.20.5+.
- Must be packaged in the APK (or downloaded on first run) and unpacked to app storage.
- Existing source to study or reuse: `android-openjdk-build-multiarch` (used by PojavLauncher/Amethyst).

## 2. Starting the JVM ❌
`RuntimeBridge.kt` only builds a command *preview* and never runs it.
- Android 10+ blocks executing binaries from app storage, so `ProcessBuilder("java")` will not work.
- The JVM must be loaded **in-process** from native code: `dlopen` `libjli.so` / `libjvm.so` and call `JLI_Launch` (or `JNI_CreateJavaVM`) from a JNI library.
- Needs an NDK/CMake module in the app (none exists yet).

## 3. Graphics translation ❌
Minecraft uses desktop OpenGL; phones have OpenGL ES / Vulkan.
- Need a translation layer: gl4es (older versions), MobileGlues / LTW (modern versions), or Zink over Vulkan.
- The `.so` files must ship in the APK; the app currently only checks for a file nothing provides.

## 4. LWJGL for Android ❌
Minecraft talks to the screen through LWJGL 3 + GLFW. Stock LWJGL has no Android support.
- Need an Android build of LWJGL 3 natives.
- Need a **GLFW stub** (Java side) that replaces windowing calls.
- Older versions (≤1.12.2) use LWJGL 2 and need their own compatibility layer.

## 5. Surface and EGL bridge ❌
- Native code that creates an EGL context on an Android `Surface`/`TextureView` and hands it to the GL layer.
- Handles resize, pause/resume, and screen rotation.

## 6. Input bridge ❌
- `ControlsOverlayView.kt` draws buttons but nothing reaches the game.
- Need native/JNI code that feeds key, mouse-move, mouse-button and scroll events into the GLFW stub's callbacks.
- Mouse grab mode (camera look) vs. cursor mode (menus) must switch correctly.
- Physical keyboard, mouse and gamepad support.

## 7. Complete launch arguments ✅ done
`VersionResolver.kt` + `RuntimeBridge.kt` now build the full command.
`RuntimeBridge.kt` puts only `client.jar` on the classpath.
- Parse the version JSON fully: every library, with `rules` (OS filtering), into `-cp`.
- Substitute `${...}` placeholders in `arguments.game` / `arguments.jvm` (or legacy `minecraftArguments`).
- Pass `--assetIndex`, `--accessToken` (real token), `--userType msa`, `--versionType`.
- Handle `inheritsFrom` for Fabric/Forge/Quilt versions.

## 8. Assets ✅ done
`AssetDownloader.kt`: parallel, retried, SHA-1 verified, legacy mapping.
- Download the asset index and every object from `resources.download.minecraft.net` into `assets/objects/`, with SHA-1 checks.
- Legacy versions need `virtual/legacy` or `resources/` mapping.

## 9. Microsoft login ⚠️ (code ready, needs your Azure app)
Client ID now comes from `AZURE_CLIENT_ID` (gradle property or GitHub secret). Remaining steps are outside code:
- `MicrosoftAuthManager.kt` borrows client ID `00000000402b5328`, which is unlikely to work with this device-code flow.
- Register your own Azure app (public client, device-code or redirect flow), then request Minecraft API access from Mojang for that app ID — without approval, `api.minecraftservices.com` rejects the token.
- Store refresh tokens securely (Android Keystore) and refresh silently.

## 10. Mod loaders ❌
- Fabric / Quilt: fetch loader profile JSON, merge with base version.
- Forge / NeoForge: run the installer headlessly (needs the working JVM from §2).

## 11. Game process lifecycle ❌
- A dedicated `GameActivity` hosting the surface, separate from the launcher UI.
- Capture `latestlog` / stdout into the log view; show crash reports.
- Memory: warn when `-Xmx` exceeds what the device can give.

## 12. Smaller gaps
- ✅ Java version auto-selection per Minecraft version (done in `RuntimeBridge.runtimeFor`).
- ⚠️ Downloads: retries + parallelism done for assets; resume and progress bar still missing.
- Instance folders (separate mods/saves per profile), import/export.
- On-screen control layout editor.
- 32-bit device support (optional).

## Realistic path
Items 1–6 are the hard core: years of work in the PojavLauncher/Amethyst lineage. Every current Android Java launcher (Amethyst, MojoLauncher, FoldCraftLauncher, Zalith) reuses those components rather than rewriting them. Items 7–12 are normal app code and can be written directly in this repo.
