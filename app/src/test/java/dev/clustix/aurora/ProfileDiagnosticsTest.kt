package dev.clustix.aurora

import dev.clustix.aurora.data.SubscriptionParser
import org.junit.Assert.*
import org.junit.Test

class ProfileDiagnosticsTest {
    @Test fun textErrorDoesNotEchoProfile() {
        val secret = "not-a-valid-uuid-secret"
        val message = runCatching { SubscriptionParser.parse("vless://$secret@example.org:443") }.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("запись 1 из 1"))
        assertTrue(message.contains("протокол: vless"))
        assertFalse(message.contains(secret))
        assertFalse(message.contains("example.org"))
    }
    @Test fun jsonErrorDoesNotEchoProfile() {
        val message = runCatching { SubscriptionParser.parse("""["vless://invalid@example.org:443"]""") }.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("JSON-список"))
        assertTrue(message.contains("запись 1 из 1"))
        assertFalse(message.contains("example.org"))
    }
}
