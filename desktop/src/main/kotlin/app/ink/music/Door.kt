package app.ink.music

import java.io.BufferedInputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * The one port ink music listens on (2026-12-15): [Sync.PORT], 47823. Pairing, sync and the songs a speaker fetches all
 * come in here, so a firewall needs one rule, and it can be made ahead of time ([Firewall]). Before, the pairing and
 * Serve each took a free port of their own, a new one each time, and no rule could be written for them.
 * Each request is read up to its first line and handed on by its path: the pairing's ([TubeAccount]) while a phone's
 * awaited, Serve's (its random token first), and the rest [SyncHub]'s. Open while any of them wants it, shut once none
 * does. A port somebody else has (another copy of ink music running): a free one, as SyncHub took before; each says
 * the port it's on (the QR code, the sync port told the phone as it pairs, a speaker's links), so they still reach it.
 */
object Door {
    private var socket: ServerSocket? = null
    private val wanted = mutableSetOf<String>()
    // a thread each: sync's /wait holds its caller up to 25 s, and a speaker reads a whole song
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "door").apply { isDaemon = true } }

    /** The port it's on, while open. */
    val port: Int? get() = socket?.localPort

    /** Opened (or kept open) for `who`: the port, or null if no port could be had. */
    @Synchronized fun want(who: String): Int? {
        wanted += who
        socket?.let { return it.localPort }
        val s = runCatching { ServerSocket(Sync.PORT) }.getOrNull() ?: runCatching { ServerSocket(0) }.getOrNull() ?: return null
        if (s.localPort != Sync.PORT) Log.d("door: ${Sync.PORT} taken, on ${s.localPort}")
        socket = s
        Thread({
            while (!s.isClosed) {
                val k = runCatching { s.accept() }.getOrNull() ?: break
                pool.execute { runCatching { route(k) }.onFailure { Log.d("door: $it") }; runCatching { k.close() } }
            }
        }, "door").apply { isDaemon = true }.start()
        return s.localPort
    }

    /** `who` done with it: shut when nobody else wants it. */
    @Synchronized fun done(who: String) {
        wanted -= who
        if (wanted.isEmpty()) { runCatching { socket?.close() }; socket = null }
    }

    private val pairing = setOf("/hello", "/pair", "/hand")

    private fun route(k: Socket) {
        k.soTimeout = 30_000
        val input = BufferedInputStream(k.getInputStream())
        val path = peekPath(input)
        when {
            path in pairing -> TubeAccount.answer(k, input)
            Serve.mine(path) -> Serve.answer(k, input)
            else -> SyncHub.answer(k, input)
        }
    }

    /** The request's path, read off its first line and given back, so its own handler reads the request whole. */
    private fun peekPath(input: BufferedInputStream): String {
        input.mark(16384)
        val b = StringBuilder()
        while (b.length < 8192) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()) }
        input.reset()
        return b.split(" ").getOrNull(1).orEmpty().substringBefore('?')
    }
}
