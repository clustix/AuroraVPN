package dev.clustix.aurora

import dev.clustix.aurora.crypto.authorizedSubscriptionUrl
import org.junit.Assert.*
import org.junit.Test

class SubscriptionUrlTest {
    @Test fun normalSubscriptionKeepsEncodedQuery() {
        val url = "https://example.org/sub?token=test%2Babc&key=key01"
        assertEquals(url, authorizedSubscriptionUrl(url))
    }

    @Test fun bindingToAnotherClientIsNotSilentlyRemoved() {
        assertTrue(runCatching { authorizedSubscriptionUrl("https://example.org/sub?InstallID=test") }.isFailure)
        assertTrue(runCatching { authorizedSubscriptionUrl("https://example.org/sub#?HWID=test") }.isFailure)
    }
}
