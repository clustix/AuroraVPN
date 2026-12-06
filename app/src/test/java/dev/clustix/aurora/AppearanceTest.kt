package dev.clustix.aurora

import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.ui.countryCode
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun oldPreferencesKeepMaterialAndSystemDefaults() {
        val prefs = Json.decodeFromString<Preferences>("""{"accent":"mint","costume":"cozy"}""")
        assertEquals("material", prefs.uiStyle)
        assertEquals("system", prefs.themeMode)
        assertEquals("classic", prefs.launcherIcon)
        assertNull(prefs.wallpaper)
        assertEquals("cozy", prefs.costume)
    }
    @Test fun countriesComeFromLabelsNotGuesses() {
        assertEquals("DE", countryCode("🇩🇪 Frankfurt 1"))
        assertEquals("JP", countryCode("Япония Premium"))
        assertEquals("FR", countryCode("France #2"))
        assertNull(countryCode("Server 01"))
        assertNull(countryCode("AmsterdamProxy"))
    }
}
