package app.ink.music

import com.mornye.backend.ExtensionManager
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Local preview. Only the bundled Archive adapter runs. Never evaluate directory-supplied scripts. */
internal object NativeTransfer {
    private const val ID = "ink.archive"
    private const val MANIFEST = """{"name":"ink.archive","displayName":"Archive","version":"1.0.0",
        "description":"Fetch the matched public recording","type":["download_provider"],
        "permissions":{"network":["archive.org","*.archive.org"],"file":true}}"""
    private const val SCRIPT = """registerExtension({
        download(url, quality, path) {
            if (quality !== 'FLAC' || url.indexOf('https://archive.org/download/') !== 0)
                return {success:false};
            const result = file.download(url, path, {maxAttempts:1});
            if (!result || !result.success) return {success:false};
            return {success:true, file_path:path, actual_extension:'.flac'};
        }
    });"""

    fun fetch(address: String, staged: File): Boolean {
        if (!address.startsWith("https://archive.org/download/") || !address.endsWith(".flac", true)) return false
        val dir = Files.createTempDirectory(staged.parentFile.toPath(), "ink-transfer-").toFile()
        try {
            val archive = File(dir, "archive.sflx")
            ZipOutputStream(archive.outputStream()).use { zip ->
                for ((name, body) in listOf("manifest.json" to MANIFEST, "index.js" to SCRIPT)) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(body.toByteArray())
                    zip.closeEntry()
                }
            }
            val key = Base64.getEncoder().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
            val out = File(dir, "output").apply { check(mkdir()) }
            val audio = File(out, "track.flac")
            ExtensionManager(File(dir, "sources").path, File(dir, "data").path, key, "1.0.0", 60000uL).use { manager ->
                try {
                    manager.environment().use {
                        it.setAllowPrivateNetwork(false)
                        it.setAllowedDownloadDirectories(listOf(out.path))
                    }
                    manager.install(archive.path)
                    val request = JSONObject().put("track_id", address).put("quality", "FLAC")
                        .put("output_path", audio.path).put("item_id", "archive")
                    val result = JSONObject(manager.download(ID, request.toString(), 60000uL))
                    if (!result.optBoolean("success") || !audio.isFile || audio.length() !in 1L..1073741824L) return false
                    Files.move(audio.toPath(), staged.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    return true
                } finally { manager.shutdown() }
            }
        } finally { dir.deleteRecursively() }
    }
}
