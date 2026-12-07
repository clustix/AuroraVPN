package dev.clustix.aurora

import dev.clustix.aurora.data.BackupCodec
import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.data.normalizeSite
import org.junit.Assert.*
import org.junit.Test

class SavedSitesTest {
    @Test fun normalizesDomainsWithoutStoringPathsOrTokens() {
        assertEquals("example.org", normalizeSite(" Example.ORG "))
        assertEquals("example.org", normalizeSite("https://example.org/path?token=example#fragment"))
        assertEquals("sub.example.org", normalizeSite("sub.example.org"))
    }
    @Test fun rejectsUnsupportedSchemesAndCredentials() {
        for (input in listOf("http://example.org", "javascript:alert(1)", "https://user:pass@example.org", "https://example.org:8443", "example .org", "localhost")) assertNull(normalizeSite(input))
    }
    @Test fun backupPreservesValidDomainsAndRejectsInvalidOnes() {
        val sites = setOf("example.org", "sub.example.org")
        assertEquals(sites, BackupCodec.decode(BackupCodec.settings(Preferences(autoSites = sites))).settings?.autoSites)
        assertTrue(runCatching { BackupCodec.decode(BackupCodec.settings(Preferences(autoSites = setOf("https://example.org/path")))) }.isFailure)
    }
}
