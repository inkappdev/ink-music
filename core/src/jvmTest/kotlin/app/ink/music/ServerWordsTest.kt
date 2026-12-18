package app.ink.music

import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** The server's words as lrc (ServerWords): as before where the server gives lines, word by word where it times words. */
class ServerWordsTest {
    private fun answer(vararg entries: String) = JSONObject("""{"lyricsList":{"structuredLyrics":[${entries.joinToString(",")}]}}""")

    @Test fun linesAsBefore() {
        val a = answer("""{"lang":"xxx","synced":true,"offset":100,"line":[{"start":1100,"value":"first"},{"start":62500,"value":"second"}]}""")
        assertEquals("[00:01.00]first\n[01:02.40]second", ServerWords.lrc(a))
    }

    @Test fun untimed() {
        val a = answer("""{"lang":"xxx","synced":false,"line":[{"value":"one"},{"value":"two"}]}""")
        assertEquals("one\ntwo", ServerWords.lrc(a))
    }

    @Test fun noneOrNothing() {
        assertEquals("", ServerWords.lrc(null))
        assertEquals("", ServerWords.lrc(answer()))
        assertEquals("", ServerWords.lrc(JSONObject("{}")))
    }

    @Test fun syncedPreferredOverPlain() {
        val a = answer("""{"lang":"xxx","synced":false,"line":[{"value":"plain"}]}""", """{"lang":"xxx","synced":true,"line":[{"start":0,"value":"timed"}]}""")
        assertEquals("[00:00.00]timed", ServerWords.lrc(a))
    }

    @Test fun wordByWord() {
        val a = answer("""{"kind":"main","lang":"xxx","synced":true,"offset":0,
            "line":[{"start":2000,"value":"hello there"},{"start":5000,"value":"no words timed"}],
            "cueLine":[{"index":0,"start":2000,"end":4000,"value":"hello there","cue":[
                {"start":2000,"end":2500,"value":"hello ","byteStart":0,"byteEnd":5},
                {"start":2500,"end":4000,"value":"there","byteStart":6,"byteEnd":10}]}]}""")
        assertEquals("[00:02.00]<00:02.00>hello <00:02.50>there\n[00:05.00]no words timed", ServerWords.lrc(a))
    }

    @Test fun spacesAsTheirOwnCues() {
        val a = answer("""{"lang":"ko","synced":true,"line":[{"start":0,"value":"ab cd"}],
            "cueLine":[{"index":0,"value":"ab cd","cue":[{"start":0,"value":"ab","byteStart":0,"byteEnd":1},{"start":300,"value":" ","byteStart":2,"byteEnd":2},{"start":400,"value":"cd","byteStart":3,"byteEnd":4}]}]}""")
        assertEquals("[00:00.00]<00:00.00>ab<00:00.30> <00:00.40>cd", ServerWords.lrc(a))
    }

    @Test fun backingVocalsInBrackets() {
        val a = answer("""{"lang":"xxx","synced":true,"agents":[{"id":"lead","role":"main"},{"id":"back","role":"bg"}],
            "line":[{"start":1000,"value":"lead words back words"}],
            "cueLine":[
              {"index":0,"agentId":"lead","value":"lead words","cue":[{"start":1000,"value":"lead ","byteStart":0,"byteEnd":4},{"start":1500,"value":"words","byteStart":5,"byteEnd":9}]},
              {"index":0,"agentId":"back","value":"back words","cue":[{"start":1200,"value":"back ","byteStart":0,"byteEnd":4},{"start":1700,"value":"words","byteStart":5,"byteEnd":9}]}]}""")
        assertEquals("[00:01.00]<00:01.00>lead <00:01.50>words<00:01.20> (back <00:01.70>words)", ServerWords.lrc(a))
    }

    @Test fun aSecondSingerOnTheirOwnLine() {
        val a = answer("""{"lang":"xxx","synced":true,"agents":[{"id":"lead","role":"main"},{"id":"guest","role":"voice","name":"Guest"}],
            "line":[{"start":0,"value":"mine"},{"start":1000,"value":"theirs"}],
            "cueLine":[
              {"index":0,"agentId":"lead","value":"mine","cue":[{"start":0,"value":"mine","byteStart":0,"byteEnd":3}]},
              {"index":1,"agentId":"guest","value":"theirs","cue":[{"start":1000,"value":"theirs","byteStart":0,"byteEnd":5}]}]}""")
        assertEquals("[00:00.00]<00:00.00>mine\n[00:01.00]<00:01.00>theirs", ServerWords.lrc(a))
    }

    @Test fun translationsLeftOut() {
        val a = answer("""{"kind":"translation","lang":"eng","synced":true,"line":[{"start":0,"value":"translated"}]}""",
            """{"kind":"main","lang":"ko","synced":true,"line":[{"start":0,"value":"original"}]}""")
        assertEquals("[00:00.00]original", ServerWords.lrc(a))
    }

    @Test fun anglesAndBreaksCantBreakTheLine() {
        val a = answer("""{"lang":"xxx","synced":true,"line":[{"start":0,"value":"a <b>\nc"}]}""")
        assertEquals("[00:00.00]a ‹b> c", ServerWords.lrc(a))
    }
}
