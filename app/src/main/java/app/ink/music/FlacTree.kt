package app.ink.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract as Docs
import android.provider.DocumentsContract.Document as Doc
import java.io.File

/** Android's folder picker also supports writable network document providers. */
internal class FlacTree(private val context: Context, val uri: Uri, val label: String) {
    private val resolver get() = context.contentResolver
    private val id get() = Docs.getTreeDocumentId(uri)
    private val root get() = Docs.buildDocumentUriUsingTree(uri, id)

    private fun inspect(): String {
        return checkNotNull(resolver.query(root, arrayOf(Doc.COLUMN_DISPLAY_NAME, Doc.COLUMN_FLAGS),
            null, null, null)).use {
            check(it.moveToFirst() && it.getInt(1) and Doc.FLAG_DIR_SUPPORTS_CREATE != 0)
            it.getString(0) ?: "selected folder"
        }
    }

    fun available(name: String): Boolean {
        val children = Docs.buildChildDocumentsUriUsingTree(uri, id)
        return checkNotNull(resolver.query(children, arrayOf(Doc.COLUMN_DISPLAY_NAME), null, null, null)).use {
            check(!it.extras.getBoolean(Docs.EXTRA_LOADING) && !it.extras.containsKey(Docs.EXTRA_ERROR))
            while (it.moveToNext()) if (name.equals(it.getString(0), true)) return false
            true
        }
    }

    fun publish(name: String, staged: File): Boolean {
        if (!available(name)) return false
        val created = checkNotNull(Docs.createDocument(resolver, root, "audio/flac", name))
        try {
            checkNotNull(resolver.openOutputStream(created, "w")).use { out ->
                check(staged.inputStream().use { it.copyTo(out) } == staged.length())
            }
            return true
        } catch (e: Exception) {
            runCatching { Docs.deleteDocument(resolver, created) }
            throw e
        }
    }

    companion object {
        private const val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        private fun prefs(c: Context) = c.getSharedPreferences("flac-destination", Context.MODE_PRIVATE)

        fun load(c: Context): FlacTree? {
            val pref = prefs(c)
            val uri = pref.getString("tree", null) ?: return null
            return FlacTree(c.applicationContext, Uri.parse(uri), pref.getString("label", null) ?: "selected folder")
        }

        @Synchronized fun choose(c: Context, uri: Uri?): FlacTree? {
            val old = load(c)
            val next = uri?.let {
                val label = FlacTree(c, it, "").inspect()
                c.contentResolver.takePersistableUriPermission(it, flags)
                FlacTree(c.applicationContext, it, label)
            }
            check(prefs(c).edit().putString("tree", uri?.toString()).putString("label", next?.label).commit())
            if (old != null && old.uri != uri) runCatching {
                c.contentResolver.releasePersistableUriPermission(old.uri, flags)
            }
            return next
        }
    }
}
