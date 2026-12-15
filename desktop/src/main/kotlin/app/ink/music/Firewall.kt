package app.ink.music

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The computer's firewall and ink music: Windows' (by the program) and, since 2026-12-15, Linux's (ufw or firewalld, by
 * the one port, [Door]'s 47823). Linux: ufw shuts every port by default where it's on (Omarchy turns it on; so do many
 * who install it), and the phone found nothing to pair with. Read without asking anything (ufw's own rules files, which
 * anyone may read; firewalld's own reading, which any user may ask for); LET IT IN asks for the password once, in the
 * desktop's own prompt (pkexec), and opens that one port: no more, as LocalSend's is opened. A Mac asks by itself.
 *
 * Windows (as before): A new app's ports stay shut until someone allows it, so the phone
 * finds the computer on the wifi and then can't get in (a PC, 2026-10-29: pairing timed out); a speaker
 * can't reach Serve either. Windows also starts every new network as public, where an allowed app stays shut. Looked
 * at without asking anything (PowerShell's firewall reading); LET IT IN then asks Windows once, as an administrator:
 * any block Windows put on ink music goes, it's let in on private networks, and this wifi is made private if it's
 * public. Never let in on public networks: Serve hands out the music folder to whoever asks.
 */
object Firewall {
    enum class State { UNKNOWN, OPEN, SHUT, PUBLIC }

    private val _state = MutableStateFlow(State.UNKNOWN)
    val state: StateFlow<State> = _state
    /** What the last LET IT IN came to, said under it; null before one. */
    val said = MutableStateFlow<String?>(null)

    private const val RULE = "ink music, your phone"

    /** The program the rule is for: ink music.exe (jpackage's launcher runs Java inside itself). */
    private fun program(): String? = ProcessHandle.current().info().command().orElse(null)

    /** Looked at again, off the main thread (a second or two: PowerShell starting). */
    fun check() {
        if (Home.linux) { thread(isDaemon = true, name = "firewall") { _state.value = Linux.state() }; return }
        if (!Home.windows) return
        val p = program() ?: return
        val ip = Serve.address() ?: return
        thread(isDaemon = true, name = "firewall") {
            val out = powershell("""
                ${'$'}p = ${quote(p)}
                ${'$'}c = [string](Get-NetConnectionProfile -InterfaceIndex (Get-NetIPAddress -IPAddress ${quote(ip)}).InterfaceIndex -EA SilentlyContinue).NetworkCategory
                if (${'$'}c -eq 'DomainAuthenticated') { ${'$'}c = 'Domain' }
                ${'$'}r = @(Get-NetFirewallApplicationFilter -Program ${'$'}p -EA SilentlyContinue | Get-NetFirewallRule -EA SilentlyContinue |
                    Where-Object { ${'$'}_.Enabled -eq 'True' -and ${'$'}_.Direction -eq 'Inbound' -and (${'$'}_.Profile.ToString() -eq 'Any' -or ${'$'}_.Profile.ToString() -match ${'$'}c) })
                ${'$'}open = (@(${'$'}r | Where-Object Action -eq 'Allow').Count -gt 0) -and (@(${'$'}r | Where-Object Action -eq 'Block').Count -eq 0)
                "${'$'}c ${'$'}open"
            """) ?: return@thread
            val (category, open) = out.trim().split(" ").let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) == "True") }
            _state.value = when {
                category == "Public" -> State.PUBLIC
                category.isEmpty() -> State.UNKNOWN
                open -> State.OPEN
                else -> State.SHUT
            }
        }
    }

    /** LET IT IN: Windows asks once (its administrator prompt); then looked at again. */
    fun letIn() {
        if (Home.linux) {
            said.value = "asking for your password"
            thread(isDaemon = true, name = "firewall") { said.value = Linux.letIn(); _state.value = Linux.state() }
            return
        }
        if (!Home.windows) return
        val p = program() ?: return
        val ip = Serve.address()
        said.value = "windows is asking"
        thread(isDaemon = true, name = "firewall") {
            val inner = """
                ${'$'}p = ${quote(p)}
                Get-NetFirewallApplicationFilter -Program ${'$'}p -EA SilentlyContinue | Get-NetFirewallRule -EA SilentlyContinue | Where-Object Action -eq 'Block' | Remove-NetFirewallRule
                Remove-NetFirewallRule -DisplayName ${quote(RULE)} -EA SilentlyContinue
                New-NetFirewallRule -DisplayName ${quote(RULE)} -Direction Inbound -Program ${'$'}p -Action Allow -Profile Private,Domain | Out-Null
                ${ip?.let { "Get-NetConnectionProfile -InterfaceIndex (Get-NetIPAddress -IPAddress ${quote(it)}).InterfaceIndex -EA SilentlyContinue | Where-Object NetworkCategory -eq 'Public' | Set-NetConnectionProfile -NetworkCategory Private" } ?: ""}
            """
            // the administrator's PowerShell started by this one; declined, Start-Process fails and so does this
            val ok = powershell("Start-Process powershell -Verb RunAs -Wait -WindowStyle Hidden -ErrorAction Stop " +
                "-ArgumentList '-NoProfile','-EncodedCommand','${encoded(inner)}'; 'ok'")?.trim() == "ok"
            said.value = if (ok) null else "not let in: windows asked, and it wasn't allowed"
            check()
        }
    }

    private fun quote(s: String) = "'" + s.replace("'", "''") + "'"

    /** PowerShell's -EncodedCommand: the script as UTF-16LE in base64, so nothing in it needs quoting. */
    private fun encoded(script: String) = java.util.Base64.getEncoder().encodeToString(script.trimIndent().toByteArray(Charsets.UTF_16LE))

    /**
     * The script's last line out, or null when it failed. Its progress kept quiet and its errors left out: PowerShell 5.1
     * with its output taken writes "preparing modules for first use" to the error stream as XML (#< CLIXML), which
     * mixed in made a LET IT IN that worked read "not let in", and the firewall's reading say shut (2026-11-12).
     */
    private fun powershell(script: String): String? = runCatching {
        val proc = ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand",
            encoded("\$ProgressPreference = 'SilentlyContinue'\n" + script.trimIndent()))
            .redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val out = proc.inputStream.bufferedReader().readText()
        if (proc.waitFor() == 0) out.lines().lastOrNull { it.isNotBlank() } else null
    }.getOrNull()

    /**
     * Linux's: ufw (Omarchy, Ubuntu's, Mint's, Arch's) or firewalld (Fedora's, openSUSE's). Fedora Workstation's zone
     * already lets in every port over 1024, so most never see the button; neither running, nothing to do.
     */
    private object Linux {
        private val port = Sync.PORT
        /** Let in here before: its rules unreadable (a distribution that keeps them from users), this is trusted. */
        private val letInBefore = File(Home.dir, "firewall-let-in")
        /** firewalld's zone for this wifi, as read: where LET IT IN opens the port. */
        private var zone: String? = null
        private var which: String? = null

        fun state(): State {
            ufw()?.let { which = "ufw"; return it }
            firewalld()?.let { which = "firewalld"; return it }
            which = null
            return State.OPEN
        }

        /** ufw on (its own setting, and running), its rules read: a rule letting the port in from here, or the door open by default. */
        private fun ufw(): State? {
            val on = File("/etc/ufw/ufw.conf").takeIf { it.canRead() }?.readLines()?.any { it.trim() == "ENABLED=yes" } ?: return null
            if (!on || run("systemctl", "is-active", "ufw")?.trim()?.let { it != "active" } == true) return null
            val policy = File("/etc/default/ufw").takeIf { it.canRead() }?.readLines()
                ?.firstOrNull { it.startsWith("DEFAULT_INPUT_POLICY=") }?.substringAfter('=')?.trim('"', ' ')
            if (policy == "ACCEPT") return State.OPEN
            val rules = listOf(File("/etc/ufw/user.rules"), File("/etc/ufw/user6.rules")).filter { it.canRead() }
            if (rules.isEmpty()) return if (letInBefore.exists()) State.OPEN else State.SHUT
            // "### tuple ### allow tcp 47823 0.0.0.0/0 any 0.0.0.0/0 in comment=...": action, proto, its port, to, from's port, from, ...
            val me = Serve.address()
            val open = rules.flatMap { it.readLines() }.filter { it.startsWith("### tuple ### ") }.map { it.removePrefix("### tuple ### ").split(" ") }.any { t ->
                t.size >= 7 && t[0] in setOf("allow", "limit") && t[1] in setOf("tcp", "any") && covers(t[2]) && from(t[5], me) &&
                    t.lastOrNull { !it.startsWith("comment=") }.orEmpty().startsWith("in")
            }
            return if (open) State.OPEN else State.SHUT
        }

        /** firewalld running: this wifi's zone, and whether it takes everything or lists the port (or a range over it). */
        private fun firewalld(): State? {
            if (run("firewall-cmd", "--state")?.trim() != "running") return null
            val nic = Serve.address()?.let { a -> runCatching { java.net.NetworkInterface.getByInetAddress(java.net.InetAddress.getByName(a))?.name }.getOrNull() }
            val z = (nic?.let { run("firewall-cmd", "--get-zone-of-interface=$it") } ?: run("firewall-cmd", "--get-default-zone"))
                ?.trim()?.takeIf { it.matches(Regex("[A-Za-z0-9_-]+")) } ?: return State.UNKNOWN
            zone = z
            val all = run("firewall-cmd", "--zone=$z", "--list-all") ?: return State.UNKNOWN
            fun field(name: String) = all.lines().firstOrNull { it.trim().startsWith("$name:") }?.substringAfter(':')?.trim().orEmpty()
            if (field("target").uppercase() == "ACCEPT") return State.OPEN
            val open = field("ports").split(' ').filter { it.endsWith("/tcp") }.any { covers(it.removeSuffix("/tcp").replace('-', ':')) }
            return if (open) State.OPEN else State.SHUT
        }

        /** A rule's port: any, one, a list, or ranges ("1025:65535"). */
        private fun covers(ports: String): Boolean = ports == "any" || ports.split(',').any { p ->
            val (a, b) = p.split(':').let { it[0].toIntOrNull() to (it.getOrNull(1) ?: it[0]).toIntOrNull() }
            a != null && b != null && port in a..b
        }

        /** A rule's from: anywhere, or a network this computer's address is on (the phone is too). */
        private fun from(src: String, me: String?): Boolean {
            if (src == "0.0.0.0/0" || src == "::/0" || src == "any") return true
            if (me == null || ':' in src) return false
            return runCatching {
                val (net, bits) = src.split('/').let { it[0] to (it.getOrNull(1)?.toInt() ?: 32) }
                fun int(ip: String) = ip.split('.').fold(0L) { acc, o -> (acc shl 8) or o.toLong() }
                val mask = if (bits == 0) 0L else (0xFFFFFFFFL shl (32 - bits)) and 0xFFFFFFFFL
                (int(net) and mask) == (int(me) and mask)
            }.getOrDefault(false)
        }

        /** The port let in, the password asked for once: null when it's done, else what came of it. */
        fun letIn(): String? {
            val pkexec = listOf("/usr/bin/pkexec", "/bin/pkexec").firstOrNull { File(it).canExecute() }
            val cmd = when (which) {
                "ufw" -> listOf("ufw", "allow", "$port/tcp", "comment", "ink music")
                "firewalld" -> zone?.let { z -> listOf("sh", "-c", "firewall-cmd --zone=$z --add-port=$port/tcp && firewall-cmd --permanent --zone=$z --add-port=$port/tcp") }
                else -> return null
            } ?: return "not let in: couldn't tell which zone this wifi is in"
            val byHand = if (which == "ufw") "sudo ufw allow $port/tcp" else "sudo firewall-cmd --permanent --add-port=$port/tcp; sudo firewall-cmd --reload"
            if (pkexec == null) return "not let in: run $byHand"
            val bin = listOf("/usr/bin/", "/usr/sbin/", "/bin/", "/sbin/").map { it + cmd[0] }.firstOrNull { File(it).canExecute() } ?: return "not let in: run $byHand"
            val code = runCatching {
                val p = ProcessBuilder(listOf(pkexec, bin) + cmd.drop(1)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
                if (p.waitFor(5, TimeUnit.MINUTES)) p.exitValue() else { p.destroy(); -1 }
            }.getOrDefault(-1)
            return when (code) {
                0 -> { runCatching { letInBefore.writeText("$which $port\n") }; null }
                126 -> "not let in: the password was turned down"
                127 -> "not let in: the password wasn't taken. or run $byHand"
                else -> "not let in. run $byHand"
            }
        }

        /** A command's output, or null if it failed or isn't there (a few seconds at most). */
        private fun run(vararg cmd: String): String? = runCatching {
            val p = ProcessBuilder(*cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val out = p.inputStream.bufferedReader().readText()
            if (p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0) out else null
        }.getOrNull()
    }
}

/**
 * Under every pairing code (2026-12-15): the computer's firewall keeping the phone out, said where it's being paired,
 * and the way in. Nothing at all when it's open: most never see it. Looked at as the code shows.
 */
@Composable
fun LetIn() {
    LaunchedEffect(Unit) { Firewall.check() }
    val wall by Firewall.state.collectAsState()
    val said by Firewall.said.collectAsState()
    if (wall != Firewall.State.SHUT && wall != Firewall.State.PUBLIC && said == null) return
    Column(Modifier.padding(top = 14.dp)) {
        if (wall == Firewall.State.SHUT || wall == Firewall.State.PUBLIC) {
            BasicText(when {
                !Home.windows -> "this computer's firewall keeps your phone out. let it in: ink music's port opened (it asks for your password)"
                wall == Firewall.State.PUBLIC -> "windows has this wifi as public, so its firewall keeps your phone out. let it in: " +
                    "this wifi made private, and ink music allowed on private networks (windows asks you first)"
                else -> "windows' firewall keeps your phone out. let it in: ink music allowed on private networks (windows asks you first)"
            }, style = pixel(12.sp, Ink.mid))
            Spacer(Modifier.height(8.dp))
            Pill("LET IT IN", filled = true) { Firewall.letIn() }
        }
        said?.let { BasicText(it, style = pixel(12.sp, Ink.mid), modifier = Modifier.padding(top = 6.dp)) }
    }
}
