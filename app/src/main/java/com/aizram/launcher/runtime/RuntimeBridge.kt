package com.aizram.launcher.runtime

import com.aizram.launcher.model.LauncherProfile
import com.aizram.launcher.model.MinecraftAccount
import com.aizram.launcher.storage.ProfileStore
import java.io.File

data class LaunchCheckResult(
    val ready: Boolean,
    val commandPreview: List<String>,
    val missingItems: List<String>
)

/**
 * Prepares the JVM & LWJGL launch environment for Minecraft: Java Edition on Android.
 * Requires an ARM64 OpenJDK runtime and GL4ES/LWJGL3 native libraries placed in filesDir/aizram/runtime/.
 */
class RuntimeBridge(private val store: ProfileStore) {

    fun prepareLaunch(
        profile: LauncherProfile,
        account: MinecraftAccount?
    ): LaunchCheckResult {
        val missing = mutableListOf<String>()

        if (account == null || !account.ownsGame) {
            missing.add("Signed-in Microsoft account owning Minecraft: Java Edition")
        }

        val clientJar = File(store.versionsDir, "${profile.versionId}/${profile.versionId}.jar")
        if (!clientJar.exists()) {
            missing.add("Version ${profile.versionId} client.jar (download from Versions tab)")
        }

        val javaBin = File(store.runtimeDir, "jre17/bin/java")
        if (!javaBin.exists()) {
            missing.add("ARM64 OpenJDK 17 runtime in ${store.runtimeDir.name}/jre17/bin/java")
        }

        val glShim = File(store.runtimeDir, "libgl4es_114.so")
        if (!glShim.exists()) {
            missing.add("OpenGL-to-GLES shim (e.g. libgl4es_114.so) in ${store.runtimeDir.name}/")
        }

        val cmd = listOf(
            javaBin.absolutePath,
            "-Xms256M",
            "-Xmx${profile.maxRamMb}M",
            profile.jvmArgs,
            "-Dorg.lwjgl.opengl.libname=${profile.renderer.envValue}",
            "-Djava.library.path=${store.runtimeDir.absolutePath}",
            "-cp",
            clientJar.absolutePath,
            "net.minecraft.client.main.Main",
            "--username", account?.username ?: "Unauthenticated",
            "--version", profile.versionId,
            "--gameDir", store.gameDir.absolutePath,
            "--assetsDir", store.assetsDir.absolutePath,
            "--uuid", account?.uuid ?: "00000000-0000-0000-0000-000000000000",
            "--accessToken", if (account != null) "<redacted>" else "<none>"
        )

        return LaunchCheckResult(
            ready = missing.isEmpty(),
            commandPreview = cmd,
            missingItems = missing
        )
    }
}
