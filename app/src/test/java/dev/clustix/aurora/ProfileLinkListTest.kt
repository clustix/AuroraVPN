package dev.clustix.aurora

import dev.clustix.aurora.data.SubscriptionParser
import org.junit.Assert.*
import org.junit.Test

class ProfileLinkListTest {
    @Test fun importsAJsonListOfExportedServerUris() {
        val links = """["trojan://example-secret@example.org:443#One","socks5://example.org:1080#Two"]"""
        val servers = SubscriptionParser.parse(links)
        assertEquals(2, servers.size)
        assertEquals("One", servers.first().name)
    }
    @Test fun rejectsUnsupportedOrNonProfileEntries() {
        assertTrue(runCatching { SubscriptionParser.parse("""["https://example.org/subscription","not-a-server"]""") }.isFailure)
    }
}
