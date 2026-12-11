package com.aizram.launcher.mojang

import com.aizram.launcher.storage.ProfileStore
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

/** Downloads an asset index and all its objects, verified by SHA-1, with parallelism and retries. */
class AssetDownloader(private val store: ProfileStore) {

    fun downloadAssets(versionJson: JSONObject, onLog: (String) -> Unit) {
        val idx = versionJson.optJSONObject("assetIndex") ?: run { onLog("No asset index; skipping assets."); return }
        val indexId = idx.getString("id")
        val indexFile = File(store.assetsDir, "indexes/$indexId.json")
        fetch(idx.getString("url"), indexFile, idx.getString("sha1"))
        val index = JSONObject(indexFile.readText())
        val objects = index.getJSONObject("objects")
        val virtual = index.optBoolean("virtual", false)
        val mapToResources = index.optBoolean("map_to_resources", false)

        val names = objects.keys().asSequence().toList()
        val done = AtomicInteger(0)
        val fetched = AtomicInteger(0)
        val pool = Executors.newFixedThreadPool(8)
        val jobs = ArrayList<Future<*>>(names.size)
        onLog("Assets $indexId: ${names.size} objects")
        for (name in names) {
            val o = objects.getJSONObject(name)
            val hash = o.getString("hash")
            jobs.add(pool.submit {
                val obj = File(store.assetsDir, "objects/${hash.substring(0, 2)}/$hash")
                if (!(obj.exists() && obj.length() == o.getLong("size"))) {
                    fetch("$RESOURCES/${hash.substring(0, 2)}/$hash", obj, hash)
                    fetched.incrementAndGet()
                }
                if (virtual) copyIfMissing(obj, File(store.assetsDir, "virtual/legacy/$name"))
                if (mapToResources) copyIfMissing(obj, File(store.gameDir, "resources/$name"))
                val n = done.incrementAndGet()
                if (n % 250 == 0) onLog("Assets: $n / ${names.size}")
            })
        }
        try { jobs.forEach { it.get() } } finally { pool.shutdown() }
        onLog("Assets ready (${fetched.get()} downloaded).")
    }

    private fun copyIfMissing(src: File, dst: File) {
        if (dst.exists()) return
        dst.parentFile?.mkdirs()
        src.copyTo(dst, overwrite = true)
    }

    private fun fetch(url: String, target: File, sha1: String) {
        if (target.exists() && sha1Of(target).equals(sha1, true)) return
        target.parentFile?.mkdirs()
        var last: Exception? = null
        repeat(3) {
            try {
                val tmp = File(target.path + ".part")
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000; readTimeout = 30000
                }
                conn.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                if (!sha1Of(tmp).equals(sha1, true)) { tmp.delete(); throw IllegalStateException("SHA-1 mismatch: $url") }
                tmp.renameTo(target)
                return
            } catch (e: Exception) { last = e }
        }
        throw last ?: IllegalStateException("Download failed: $url")
    }

    private fun sha1Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        f.inputStream().use { i -> val b = ByteArray(8192); while (true) { val r = i.read(b); if (r <= 0) break; md.update(b, 0, r) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object { private const val RESOURCES = "https://resources.download.minecraft.net" }
}
