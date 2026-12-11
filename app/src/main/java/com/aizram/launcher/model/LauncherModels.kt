package com.aizram.launcher.model

enum class RendererBackend(val displayName: String, val envValue: String) {
    GL4ES("GL4ES (OpenGL 2.1 -> GLES)", "opengles2"),
    ANGLE("ANGLE (OpenGL -> Vulkan/GLES3)", "opengles3_angle"),
    ZINK("Zink (OpenGL -> Vulkan)", "vulkan_zink")
}

data class LauncherProfile(
    val id: String,
    val name: String,
    val versionId: String,
    val maxRamMb: Int = 1024,
    val javaRuntime: String = "Java 17 (ARM64)",
    val jvmArgs: String = "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions",
    val renderer: RendererBackend = RendererBackend.GL4ES,
    val resolutionScale: Int = 100
)

data class MinecraftAccount(
    val username: String,
    val uuid: String,
    val accessToken: String,
    val ownsGame: Boolean,
    val expiresAtMs: Long
) {
    val isExpired: Boolean get() = System.currentTimeMillis() >= expiresAtMs
}

data class McVersionInfo(
    val id: String,
    val type: String,
    val url: String,
    val releaseTime: String
)
