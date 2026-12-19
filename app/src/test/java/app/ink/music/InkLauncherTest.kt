package app.ink.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkLauncherTest {
    @Test fun waitsTwoDaysAndHonorsPriorDisplayAndInstallation() {
        val start = 12345L
        val due = start + 172800000L
        assertFalse(InkLauncher.eligible(start, due - 1, false, false))
        assertTrue(InkLauncher.eligible(start, due, false, false))
        assertFalse(InkLauncher.eligible(start, due, true, false))
        assertFalse(InkLauncher.eligible(start, due, false, true))
    }
}
