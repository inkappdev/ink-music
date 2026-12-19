// Standalone JVM experiment, outside all Ink Music source sets. See mornye-compatibility.md.
import app.ink.music.FlacDownload
import com.mornye.backend.ExtensionManager
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import org.json.JSONObject

fun main() {
    val root = createTempDirectory("ink-mornye-").toFile()
    try {
        val id = "ink.probe"
        val archive = root.resolve("probe.sflx")
        val manifest = """{"name":"ink.probe","displayName":"Ink probe","version":"1.0.0",
            "description":"One second of silence","type":["download_provider"],"permissions":{"file":true}}"""
        // One second of 8 kHz mono silence encoded by libFLAC. No network or account.
        val script = """registerExtension({
            download(id, quality, path) {
                if (id !== "silence" || quality !== "FLAC") return {success:false};
                file.writeBytes(path, "ZkxhQwAAACIQABAAAAALAAANAfQA8AAAH0Ae4Bk2cWCcfWPP6JuSCtMThAAAKCAAAAByZWZlcmVuY2UgbGliRkxBQyAxLjUuMCAyMDI1MDIxMQAAAAD/+MQIAAQAAAD4VP/4dAgBDz+AAAAASPM=");
                return {success:true, file_path:path, actual_extension:".flac"};
            }
        });"""
        ZipOutputStream(archive.outputStream()).use { zip ->
            for ((path, body) in mapOf("manifest.json" to manifest, "index.js" to script)) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
        }
        val key = Base64.getEncoder().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val output = root.resolve("output").apply { mkdir() }
        val audio = output.resolve("silence.flac")
        ExtensionManager(root.resolve("sources").path, root.resolve("data").path, key, "1.0.0", 5000uL).use { manager ->
            manager.environment().use { it.setAllowedDownloadDirectories(listOf(output.path)) }
            manager.install(archive.path)
            val request = JSONObject().put("track_id", "silence").put("quality", "FLAC")
                .put("output_path", audio.path).put("item_id", "one").toString()
            check(JSONObject(manager.download(id, request, 5000uL)).getBoolean("success"))
            val finished = CountDownLatch(1)
            val saved = root.resolve("verified.flac")
            FlacDownload.start(saved.name, 1000L, root, listOf({ audio.toURI().toString() }), { message ->
                if (message != "Downloading FLAC") finished.countDown()
            }) { file ->
                file.copyTo(saved)
                true
            }
            check(finished.await(10, TimeUnit.SECONDS) && saved.length() == 110L)
            check(ProcessBuilder("flac", "-st", saved.path).inheritIO().start().waitFor() == 0)
            manager.setEnabled(id, false)
            check(runCatching { manager.download(id, request, 5000uL) }.isFailure)
            manager.shutdown()
            println("PASS: Kotlin → Mornye → synthetic FLAC → Ink validation → libFLAC. Disabled provider rejected.")
        }
    } finally {
        root.deleteRecursively()
    }
}
