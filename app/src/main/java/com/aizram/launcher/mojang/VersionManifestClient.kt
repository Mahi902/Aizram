package com.aizram.launcher.mojang

import com.aizram.launcher.model.McVersionInfo
import com.aizram.launcher.storage.ProfileStore
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class VersionManifestClient(private val store: ProfileStore) {

    fun fetchManifest(includeSnapshots: Boolean = false): List<McVersionInfo> {
        val jsonText = URL(MANIFEST_URL).openStream().bufferedReader().use { it.readText() }
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("versions")
        val list = ArrayList<McVersionInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.getJSONObject(i)
            val type = v.getString("type")
            if (!includeSnapshots && type != "release") continue
            list.add(
                McVersionInfo(
                    id = v.getString("id"),
                    type = type,
                    url = v.getString("url"),
                    releaseTime = v.optString("releaseTime", "")
                )
            )
        }
        return list
    }

    fun downloadVersion(
        version: McVersionInfo,
        onLog: (String) -> Unit
    ) {
        val verDir = File(store.versionsDir, version.id).apply { if (!exists()) mkdirs() }
        val verJsonFile = File(verDir, "${version.id}.json")
        onLog("Fetching metadata for ${version.id}...")
        val verJsonText = URL(version.url).openStream().bufferedReader().use { it.readText() }
        verJsonFile.writeText(verJsonText)

        val root = JSONObject(verJsonText)
        val downloads = root.getJSONObject("downloads")
        val clientObj = downloads.getJSONObject("client")
        val clientUrl = clientObj.getString("url")
        val clientSha1 = clientObj.getString("sha1")
        val clientJar = File(verDir, "${version.id}.jar")

        downloadVerified(clientUrl, clientJar, clientSha1, "client.jar (${version.id})", onLog)

        // Download Java libraries (skip platform-specific desktop natives)
        val libs = root.getJSONArray("libraries")
        var downloadedLibs = 0
        for (i in 0 until libs.length()) {
            val lib = libs.getJSONObject(i)
            if (!VersionResolver.rulesAllow(lib.optJSONArray("rules"))) continue
            val dls = lib.optJSONObject("downloads") ?: continue
            val artifact = dls.optJSONObject("artifact") ?: continue
            val path = artifact.getString("path")
            val url = artifact.getString("url")
            val sha1 = artifact.getString("sha1")
            val target = File(store.librariesDir, path)
            if (!target.exists() || sha1Of(target) != sha1) {
                target.parentFile?.mkdirs()
                downloadVerified(url, target, sha1, target.name, onLog)
                downloadedLibs++
            }
        }
        onLog("$downloadedLibs new libraries.")
        AssetDownloader(store).downloadAssets(root, onLog)
        onLog("Version ${version.id} ready.")
    }

    private fun downloadVerified(
        urlStr: String,
        target: File,
        expectedSha1: String,
        label: String,
        onLog: (String) -> Unit
    ) {
        if (target.exists() && sha1Of(target) == expectedSha1) {
            onLog("Verified cached $label")
            return
        }
        onLog("Downloading $label...")
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
        }
        conn.inputStream.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
        }
        val actual = sha1Of(target)
        if (!actual.equals(expectedSha1, ignoreCase = true)) {
            target.delete()
            throw IllegalStateException("SHA-1 mismatch for $label")
        }
    }

    private fun sha1Of(file: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MANIFEST_URL =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    }
}
