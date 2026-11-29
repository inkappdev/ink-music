package app.ink.music

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class TagWordsTest {
    private fun be(n: Int) = byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())
    private fun le(n: Int) = byteArrayOf(n.toByte(), (n ushr 8).toByte(), (n ushr 16).toByte(), (n ushr 24).toByte())
    private fun safe(n: Int) = byteArrayOf((n shr 21 and 0x7f).toByte(), (n shr 14 and 0x7f).toByte(), (n shr 7 and 0x7f).toByte(), (n and 0x7f).toByte())

    @Test fun id3Uslt() {
        val words = "[00:01.00]hello\n[00:02.50]there"
        val other = byteArrayOf(3) + "a title".toByteArray()
        val uslt = byteArrayOf(3) + "eng".toByteArray() + "desc".toByteArray() + 0 + words.toByteArray()
        val frames = ByteArrayOutputStream().apply {
            write("TIT2".toByteArray()); write(be(other.size)); write(byteArrayOf(0, 0)); write(other)
            write("USLT".toByteArray()); write(be(uslt.size)); write(byteArrayOf(0, 0)); write(uslt)
            write(ByteArray(20))
        }.toByteArray()
        val file = "ID3".toByteArray() + byteArrayOf(3, 0, 0) + safe(frames.size) + frames + ByteArray(100)
        assertEquals(words, TagWords.read(file.inputStream()))
    }

    @Test fun flacLyrics() {
        val vendor = "ref".toByteArray()
        val c1 = "TITLE=x".toByteArray(); val c2 = "LYRICS=la la".toByteArray()
        val vc = le(vendor.size) + vendor + le(2) + le(c1.size) + c1 + le(c2.size) + c2
        val info = ByteArray(34)
        val file = "fLaC".toByteArray() + be(34) + info + be((0x80 or 4) shl 24 or vc.size) + vc
        assertEquals("la la", TagWords.read(file.inputStream()))
    }

    @Test fun noneInAnythingElse() = assertEquals("", TagWords.read("OggS....".toByteArray().inputStream()))
}
