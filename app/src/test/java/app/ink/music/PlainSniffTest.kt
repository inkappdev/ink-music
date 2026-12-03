package app.ink.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a lossless file from an extension is said to be, from its head (Plain.sniff). */
class PlainSniffTest {
    private fun flac(b18: Int, b19: Int, b20: Int, b21: Int) = ByteArray(34).also {
        "fLaC".forEachIndexed { i, ch -> it[i] = ch.code.toByte() }
        it[18] = b18.toByte(); it[19] = b19.toByte(); it[20] = b20.toByte(); it[21] = b21.toByte()
    }

    @Test fun flacSaysItsBitsAndRate() {
        assertEquals("audio/flac" to "flac 24/96", Plain.sniff(flac(0x17, 0x70, 0x03, 0x70)))
        assertEquals("audio/flac" to "flac 16/44.1", Plain.sniff(flac(0x0A, 0xC4, 0x42, 0xF0)))
    }

    @Test fun wavAndAlacAreLossless() {
        val wav = "RIFF".toByteArray() + ByteArray(4) + "WAVE".toByteArray()
        assertEquals("audio/wav" to "wav", Plain.sniff(wav))
        val alac = ByteArray(4) + "ftypM4A ".toByteArray() + ByteArray(40) + "alac".toByteArray()
        assertEquals("audio/mp4" to "alac", Plain.sniff(alac))
    }

    @Test fun lossyOrUnknownIsNot() {
        assertNull(Plain.sniff("ID3".toByteArray() + ByteArray(20)))
        assertNull(Plain.sniff(ByteArray(4) + "ftypmp42".toByteArray() + ByteArray(40)))
        assertNull(Plain.sniff(ByteArray(0)))
    }
}
