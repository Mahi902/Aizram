package com.aizram.launcher.storage

import android.content.Context
import com.aizram.launcher.model.LauncherProfile
import com.aizram.launcher.model.MinecraftAccount
import com.aizram.launcher.model.RendererBackend
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ProfileStore(context: Context) {
    val rootDir: File = File(context.filesDir, "aizram").apply { if (!exists()) mkdirs() }
    val versionsDir: File = File(rootDir, "versions").apply { if (!exists()) mkdirs() }
    val librariesDir: File = File(rootDir, "libraries").apply { if (!exists()) mkdirs() }
    val assetsDir: File = File(rootDir, "assets").apply { if (!exists()) mkdirs() }
    val gameDir: File = File(rootDir, "gamedir").apply { if (!exists()) mkdirs() }
    val runtimeDir: File = File(rootDir, "runtime").apply { if (!exists()) mkdirs() }

    private val profilesFile = File(rootDir, "profiles.json")
    private val accountFile = File(rootDir, "account.json")

    fun loadProfiles(): MutableList<LauncherProfile> {
        if (!profilesFile.exists()) {
            return mutableListOf(
                LauncherProfile(
                    id = "default",
                    name = "AZ Default (1.20.4)",
                    versionId = "1.20.4",
                    maxRamMb = 1024
                )
            )
        }
        return try {
            val arr = JSONArray(profilesFile.readText())
            val list = mutableListOf<LauncherProfile>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val rendererName = o.optString("renderer", RendererBackend.GL4ES.name)
                val renderer = RendererBackend.values().firstOrNull { it.name == rendererName }
                    ?: RendererBackend.GL4ES
                list.add(
                    LauncherProfile(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        versionId = o.getString("versionId"),
                        maxRamMb = o.optInt("maxRamMb", 1024),
                        javaRuntime = o.optString("javaRuntime", "Java 17 (ARM64)"),
                        jvmArgs = o.optString("jvmArgs", "-XX:+UseG1GC"),
                        renderer = renderer,
                        resolutionScale = o.optInt("resolutionScale", 100)
                    )
                )
            }
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveProfiles(profiles: List<LauncherProfile>) {
        val arr = JSONArray()
        for (p in profiles) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("versionId", p.versionId)
                    put("maxRamMb", p.maxRamMb)
                    put("javaRuntime", p.javaRuntime)
                    put("jvmArgs", p.jvmArgs)
                    put("renderer", p.renderer.name)
                    put("resolutionScale", p.resolutionScale)
                }
            )
        }
        profilesFile.writeText(arr.toString(2))
    }

    fun loadAccount(): MinecraftAccount? {
        if (!accountFile.exists()) return null
        return try {
            val o = JSONObject(accountFile.readText())
            MinecraftAccount(
                username = o.getString("username"),
                uuid = o.getString("uuid"),
                accessToken = o.getString("accessToken"),
                ownsGame = o.optBoolean("ownsGame", false),
                expiresAtMs = o.optLong("expiresAtMs", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveAccount(account: MinecraftAccount?) {
        if (account == null) {
            if (accountFile.exists()) accountFile.delete()
            return
        }
        val o = JSONObject().apply {
            put("username", account.username)
            put("uuid", account.uuid)
            put("accessToken", account.accessToken)
            put("ownsGame", account.ownsGame)
            put("expiresAtMs", account.expiresAtMs)
        }
        accountFile.writeText(o.toString(2))
    }
}
