package com.aizram.launcher.runtime

import com.aizram.launcher.model.LauncherProfile
import com.aizram.launcher.model.MinecraftAccount
import com.aizram.launcher.mojang.VersionResolver
import com.aizram.launcher.storage.ProfileStore
import java.io.File

data class LaunchCheckResult(
    val ready: Boolean,
    val commandPreview: List<String>,
    val missingItems: List<String>
)

/**
 * Builds the complete, real launch command for a version (full classpath, resolved arguments,
 * correct Java version) and reports exactly what is still missing on this device.
 * Executing it requires the in-process JVM loader described in MISSING.md (§1–§6).
 */
class RuntimeBridge(private val store: ProfileStore) {

    private val resolver = VersionResolver(store)

    fun prepareLaunch(profile: LauncherProfile, account: MinecraftAccount?): LaunchCheckResult {
        val missing = mutableListOf<String>()
        if (account == null || !account.ownsGame) missing.add("Signed-in Microsoft account owning Minecraft: Java Edition")
        else if (account.isExpired) missing.add("Session expired: sign in again")

        val v = try { resolver.resolve(profile.versionId) } catch (e: Exception) {
            missing.add("Version ${profile.versionId} not installed (download from Versions tab)")
            return LaunchCheckResult(false, emptyList(), missing)
        }

        if (!v.clientJar.exists()) missing.add("client.jar for ${v.id}")
        val absent = v.libraries.filter { !it.exists() }
        if (absent.isNotEmpty()) missing.add("${absent.size} libraries (re-download version), e.g. ${absent.first().name}")
        if (!File(store.assetsDir, "indexes/${v.assetIndexId}.json").exists()) missing.add("Assets for index ${v.assetIndexId}")

        val runtime = runtimeFor(v.javaMajor)
        val javaHome = File(store.runtimeDir, runtime)
        if (!File(javaHome, "lib/server/libjvm.so").exists() && !File(javaHome, "lib/aarch64/server/libjvm.so").exists())
            missing.add("Java ${v.javaMajor} runtime for Android in runtime/$runtime (MISSING.md §1)")
        if (!File(store.runtimeDir, "libgl4es_114.so").exists())
            missing.add("OpenGL translation library (MISSING.md §3)")
        missing.add("In-process JVM loader, LWJGL Android build, EGL + input bridge (MISSING.md §2, §4–§6)")

        val natives = File(store.runtimeDir, "natives")
        val classpath = (v.libraries + v.clientJar).joinToString(":") { it.absolutePath }
        val values = mapOf(
            "auth_player_name" to (account?.username ?: "Player"),
            "auth_uuid" to (account?.uuid ?: "00000000-0000-0000-0000-000000000000"),
            "auth_access_token" to (account?.accessToken ?: "0"),
            "auth_session" to (account?.accessToken ?: "0"),
            "auth_xuid" to "0",
            "clientid" to "0",
            "user_type" to "msa",
            "user_properties" to "{}",
            "version_name" to v.id,
            "version_type" to v.versionType,
            "game_directory" to store.gameDir.absolutePath,
            "assets_root" to store.assetsDir.absolutePath,
            "game_assets" to File(store.assetsDir, "virtual/legacy").absolutePath,
            "assets_index_name" to v.assetIndexId,
            "natives_directory" to natives.absolutePath,
            "library_directory" to store.librariesDir.absolutePath,
            "classpath_separator" to ":",
            "launcher_name" to "Aizram",
            "launcher_version" to "1.0.0",
            "classpath" to classpath
        )

        val cmd = ArrayList<String>()
        cmd.add(File(javaHome, "bin/java").absolutePath)
        cmd.add("-Xms256M"); cmd.add("-Xmx${profile.maxRamMb}M")
        cmd.addAll(profile.jvmArgs.split(" ").filter { it.isNotBlank() })
        cmd.add("-Dorg.lwjgl.opengl.libname=${profile.renderer.envValue}")
        cmd.addAll(VersionResolver.substitute(v.jvmArgs, values))
        cmd.add(v.mainClass)
        cmd.addAll(VersionResolver.substitute(v.gameArgs, values))

        // Never show the real token in the UI log.
        val preview = cmd.map { if (account != null && it == account.accessToken) "<token>" else it }
        return LaunchCheckResult(missing.isEmpty(), preview, missing)
    }

    /** Minecraft 1.20.5+ needs Java 21, 1.17–1.20.4 Java 17, older versions Java 8. */
    fun runtimeFor(javaMajor: Int): String = when {
        javaMajor >= 21 -> "jre21"
        javaMajor >= 17 -> "jre17"
        else -> "jre8"
    }
}
