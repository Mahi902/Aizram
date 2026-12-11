package com.aizram.launcher.mojang

import com.aizram.launcher.storage.ProfileStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A fully resolved version: merged with its parent (inheritsFrom), ready to build a launch command. */
data class ResolvedVersion(
    val id: String,
    val mainClass: String,
    val clientJar: File,
    val libraries: List<File>,
    val assetIndexId: String,
    val versionType: String,
    val javaMajor: Int,
    val gameArgs: List<String>,
    val jvmArgs: List<String>
)

/**
 * Reads version JSONs from disk and resolves them the way the official launcher does:
 * inheritsFrom merging (Fabric/Quilt/Forge profiles), OS rules, library paths, and arguments.
 * Android is treated as "linux" for rule matching, since that is what the Android JVM ports emulate.
 */
class VersionResolver(private val store: ProfileStore) {

    fun versionJson(id: String): JSONObject {
        val f = File(store.versionsDir, "$id/$id.json")
        require(f.exists()) { "Version $id is not installed" }
        return JSONObject(f.readText())
    }

    /** Merge a child version over its parent chain. Child values win; libraries and arguments concatenate. */
    fun merged(id: String): JSONObject {
        val child = versionJson(id)
        val parentId = child.optString("inheritsFrom", "")
        if (parentId.isEmpty()) return child
        val parent = merged(parentId)
        val out = JSONObject(parent.toString())
        for (key in child.keys()) {
            when (key) {
                "libraries" -> {
                    val libs = JSONArray()
                    val c = child.getJSONArray("libraries")
                    for (i in 0 until c.length()) libs.put(c.get(i))          // child first: overrides parent copies
                    val p = parent.optJSONArray("libraries") ?: JSONArray()
                    for (i in 0 until p.length()) libs.put(p.get(i))
                    out.put("libraries", libs)
                }
                "arguments" -> {
                    val args = JSONObject()
                    val pa = parent.optJSONObject("arguments") ?: JSONObject()
                    val ca = child.getJSONObject("arguments")
                    for (kind in listOf("game", "jvm")) {
                        val arr = JSONArray()
                        pa.optJSONArray(kind)?.let { for (i in 0 until it.length()) arr.put(it.get(i)) }
                        ca.optJSONArray(kind)?.let { for (i in 0 until it.length()) arr.put(it.get(i)) }
                        args.put(kind, arr)
                    }
                    out.put("arguments", args)
                }
                "inheritsFrom" -> {}
                else -> out.put(key, child.get(key))
            }
        }
        out.put("id", id)
        out.put("jar", child.optString("jar", parent.optString("jar", parentId)))
        return out
    }

    fun resolve(id: String): ResolvedVersion {
        val v = merged(id)
        val jarId = v.optString("jar", "").ifEmpty { id }

        // Libraries: rule-filtered, de-duplicated by group:artifact (first wins), natives excluded
        // (desktop natives are replaced by the Android LWJGL build).
        val seen = HashSet<String>()
        val libs = ArrayList<File>()
        val arr = v.optJSONArray("libraries") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val lib = arr.getJSONObject(i)
            if (!rulesAllow(lib.optJSONArray("rules"))) continue
            val name = lib.optString("name")
            val parts = name.split(":")
            if (parts.size >= 4 && parts[3].startsWith("natives")) continue
            val key = if (parts.size >= 2) parts[0] + ":" + parts[1] + (if (parts.size >= 4) ":" + parts[3] else "") else name
            if (!seen.add(key)) continue
            val path = lib.optJSONObject("downloads")?.optJSONObject("artifact")?.optString("path")
                ?.takeIf { it.isNotEmpty() } ?: mavenPath(name) ?: continue
            libs.add(File(store.librariesDir, path))
        }

        val gameArgs = ArrayList<String>()
        val jvmArgs = ArrayList<String>()
        val arguments = v.optJSONObject("arguments")
        if (arguments != null) {
            collectArgs(arguments.optJSONArray("game"), gameArgs)
            collectArgs(arguments.optJSONArray("jvm"), jvmArgs)
        } else {
            // Pre-1.13 format
            v.optString("minecraftArguments", "").split(" ").filter { it.isNotBlank() }.forEach { gameArgs.add(it) }
            jvmArgs.addAll(listOf("-Djava.library.path=\${natives_directory}", "-cp", "\${classpath}"))
        }

        return ResolvedVersion(
            id = id,
            mainClass = v.getString("mainClass"),
            clientJar = File(store.versionsDir, "$jarId/$jarId.jar"),
            libraries = libs,
            assetIndexId = v.optJSONObject("assetIndex")?.optString("id") ?: v.optString("assets", "legacy"),
            versionType = v.optString("type", "release"),
            javaMajor = v.optJSONObject("javaVersion")?.optInt("majorVersion", 8) ?: 8,
            gameArgs = gameArgs,
            jvmArgs = jvmArgs
        )
    }

    private fun collectArgs(arr: JSONArray?, into: MutableList<String>) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            when (val item = arr.get(i)) {
                is String -> into.add(item)
                is JSONObject -> {
                    if (!rulesAllow(item.optJSONArray("rules"))) continue
                    when (val value = item.get("value")) {
                        is String -> into.add(value)
                        is JSONArray -> for (j in 0 until value.length()) into.add(value.getString(j))
                    }
                }
            }
        }
    }

    companion object {
        /** Official rule semantics: no rules = allowed; otherwise last matching rule decides. Features are all off. */
        fun rulesAllow(rules: JSONArray?): Boolean {
            if (rules == null || rules.length() == 0) return true
            var allowed = false
            for (i in 0 until rules.length()) {
                val r = rules.getJSONObject(i)
                if (r.has("features")) continue
                val os = r.optJSONObject("os")
                val matches = os == null || (
                    (!os.has("name") || os.getString("name") == "linux") &&
                    (!os.has("arch") || os.getString("arch") != "x86"))
                if (matches) allowed = r.optString("action") == "allow"
            }
            return allowed
        }

        /** group:artifact:version[:classifier] -> group/path/artifact/version/artifact-version[-classifier].jar */
        fun mavenPath(name: String): String? {
            val p = name.split(":")
            if (p.size < 3) return null
            val classifier = if (p.size >= 4) "-" + p[3] else ""
            return "${p[0].replace('.', '/')}/${p[1]}/${p[2]}/${p[1]}-${p[2]}$classifier.jar"
        }

        /** Replace every ${key} placeholder; unknown keys are left as-is so problems stay visible. */
        fun substitute(args: List<String>, values: Map<String, String>): List<String> =
            args.map { a -> Regex("\\$\\{([a-zA-Z_]+)}").replace(a) { m -> values[m.groupValues[1]] ?: m.value } }
    }
}
