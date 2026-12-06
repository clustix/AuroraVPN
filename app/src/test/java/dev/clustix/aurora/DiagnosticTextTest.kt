package dev.clustix.aurora

import dev.clustix.aurora.vpn.DiagnosticText
import org.junit.Assert.*
import org.junit.Test

class DiagnosticTextTest {
    @Test fun removesTerminalColorCodes() {
        assertEquals("ERROR reality verification failed", DiagnosticText.redact("\u001B[31mERROR\u001B[0m reality verification failed"))
        assertEquals("ERROR", DiagnosticText.redact("[31mERROR [0m").trim())
    }
    @Test fun keepsErrorReasonWithoutSubscriptionUrlOrToken() {
        val message = DiagnosticText.redact("HTTP 403: https://example.org/sub?token=abc; password=secret123")
        assertTrue(message.contains("HTTP 403"))
        assertFalse(message.contains("example.org"))
        assertFalse(message.contains("secret123"))
    }
}
