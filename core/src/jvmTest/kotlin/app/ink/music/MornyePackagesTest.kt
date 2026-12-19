package app.ink.music

import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.*

/** Read-only compatibility probe. No network, extraction or script engine. Run against a local registry checkout. */
internal object MornyePackages {
    private const val MAX_PACKAGE = 4 * 1024 * 1024
    private const val MAX_MANIFEST = 64 * 1024

    data class Entry(val id: String, val version: String, val types: List<String>, val hosts: List<String>,
                     val permissions: List<String>, val qualities: List<String>, val required: List<String>, val calls: List<String>)
    fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    fun inspect(row: JSONObject, bytes: ByteArray): Entry {
        require(bytes.size <= MAX_PACKAGE && digest(bytes) == row.getString("sha256")) { "Package digest mismatch" }
        val names = mutableSetOf<String>()
        val manifest = ByteArrayOutputStream()
        val script = ByteArrayOutputStream()
        ZipInputStream(bytes.inputStream()).use { zip ->
            var total = 0
            val buf = ByteArray(8192)
            while (true) {
                val entry = zip.nextEntry ?: break
                require(names.size < 64 && names.add(entry.name))
                require('\\' !in entry.name && entry.name.split('/').none { it in setOf("", ".", "..") })
                while (true) {
                    val n = zip.read(buf)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_PACKAGE)
                    if (entry.name == "index.js") script.write(buf, 0, n)
                    if (entry.name == "manifest.json") {
                        require(manifest.size() + n <= MAX_MANIFEST)
                        manifest.write(buf, 0, n)
                    }
                }
            }
        }
        require("index.js" in names && "manifest.json" in names)
        val m = JSONObject(manifest.toString("UTF-8"))
        val id = m.getString("name")
        val version = m.getString("version")
        require(id == row.getString("id") && version == row.getString("version"))
        fun JSONArray.strings() = (0 until length()).map { getString(it) }
        fun objects(key: String): List<JSONObject> {
            val values = m.optJSONArray(key) ?: return emptyList()
            return (0 until values.length()).map { values.getJSONObject(it) }
        }
        val permissions = m.getJSONObject("permissions")
        // A hint only. Static matches can include comments or miss indirect calls.
        val calls = Regex("""\b(?:session|file|http|storage|ffmpeg)\.[a-zA-Z0-9_]+(?=\s*\()""")
            .findAll(script.toString("UTF-8")).map { it.value }.distinct().sorted().toList()
        return Entry(id, version, m.getJSONArray("type").strings(),
            permissions.getJSONArray("network").strings(),
            permissions.keys().asSequence().filter { it != "network" && permissions.opt(it) != false }.sorted().toList(),
            objects("qualityOptions").map { it.getString("id") },
            objects("settings").filter { it.optBoolean("required") }.map { it.getString("key") }, calls)
    }

    @JvmStatic fun main(args: Array<String>) {
        val dir = File(args.single())
        val registry = File(dir, "registry.json")
        require(registry.length() in 1L..1048576L)
        val rows = JSONObject(registry.readText()).getJSONArray("extensions")
        require(rows.length() <= 256)
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val name = row.getString("download_url").substringAfterLast('/')
            require(name.matches(Regex("[A-Za-z0-9_-]+[.]sflx")))
            val folder = File(dir, "extensions").canonicalFile
            val pkg = File(folder, name).canonicalFile
            require(pkg.parentFile == folder && pkg.length() in 1L..MAX_PACKAGE.toLong())
            val e = inspect(row, pkg.readBytes())
            println(JSONObject().put("id", e.id).put("version", e.version).put("types", JSONArray(e.types))
                .put("network", JSONArray(e.hosts)).put("permissions", JSONArray(e.permissions))
                .put("quality", JSONArray(e.qualities)).put("required", JSONArray(e.required)).put("calls", JSONArray(e.calls)))
        }
    }
}

class MornyePackagesTest {
    private fun pack(extra: String = "icon.png", padding: Int = 0): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun add(path: String, text: String) {
                z.putNextEntry(ZipEntry(path))
                z.write(text.toByteArray())
                z.closeEntry()
            }
            add("manifest.json", """{"name":"demo","version":"1","type":["download_provider"],
                "permissions":{"network":["*"],"file":true,"storage":false},
                "qualityOptions":[{"id":"ORIGINAL"}],"settings":[{"key":"server","required":true}]}""" + " ".repeat(padding))
            add("index.js", "throw Error('never run'); http.get()")
            add(extra, "")
        }
        return out.toByteArray()
    }

    private fun row(bytes: ByteArray) = JSONObject().put("id","demo").put("version","1")
        .put("sha256", MornyePackages.digest(bytes))

    @Test fun reportsDeclarationsWithoutEvaluatingCode() {
        val bytes = pack()
        val e = MornyePackages.inspect(row(bytes), bytes)
        assertEquals(listOf("http.get"), e.calls)
        assertEquals(listOf("*"), e.hosts)
        assertEquals(listOf("file"), e.permissions)
        assertEquals(listOf("server"), e.required)
        assertEquals(listOf("ORIGINAL"), e.qualities)
    }

    @Test fun checksDigestAndIdentity() {
        val bytes = pack()
        assertFails { MornyePackages.inspect(row(bytes).put("sha256","00"), bytes) }
        assertFails { MornyePackages.inspect(row(bytes).put("version","2"), bytes) }
        assertFails { MornyePackages.inspect(row(bytes).put("id","another"), bytes) }
    }

    @Test fun rejectsUnexpectedPathsAndExcessiveMetadata() {
        for (bytes in listOf(pack("../icon"), pack(padding = 65536))) {
            assertFails { MornyePackages.inspect(row(bytes), bytes) }
        }
    }
}
