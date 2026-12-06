package dev.clustix.aurora

import dev.clustix.aurora.data.Preferences
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ConnectionPreferencesTest {
    @Test fun olderPreferencesKeepDefaultRoutingAndSelection() {
        val p = Json.decodeFromString<Preferences>("""{"selected":"server-1","accent":"rose"}""")
        assertEquals("server-1", p.selected)
        assertFalse(p.smartConnect)
        assertEquals("all", p.splitMode)
        assertTrue(p.splitApps.isEmpty())
        assertTrue(p.autoApps.isEmpty())
    }
}
