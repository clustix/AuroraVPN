package dev.clustix.aurora

import dev.clustix.aurora.data.DeviceRegistration
import dev.clustix.aurora.data.RegistrationOrigin
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Headers
import org.junit.Assert.*
import org.junit.Test

class DeviceRegistrationTest {
    @Test fun directHttpsOnlyAndExplicitExistingBindingsRemainRestricted() {
        assertTrue(DeviceRegistration.permittedDirectUrl("https://example.org/sub"))
        assertFalse(DeviceRegistration.permittedDirectUrl("https://example.org/sub?hwid=existing"))
        assertFalse(DeviceRegistration.permittedDirectUrl("https://example.org/sub#?InstallID=existing"))
        assertFalse(DeviceRegistration.permittedDirectUrl("happ://crypt5/example"))
        assertFalse(DeviceRegistration.permittedDirectUrl("http://example.org/sub"))
        assertFalse(DeviceRegistration.permittedDirectUrl("vless://example.org"))
    }
    @Test fun ownIdentityIsStableAndScopedToProviderOrigin() {
        val first = DeviceRegistration.identifier("own-example-id", "https://example.org/a")
        assertTrue(first.matches(Regex("[a-f0-9]{64}")))
        assertEquals(first, DeviceRegistration.identifier("own-example-id", "https://example.org/b"))
        assertNotEquals(first, DeviceRegistration.identifier("own-example-id", "https://other.example.org/a"))
        assertNotEquals(first, DeviceRegistration.identifier("other-device-id", "https://example.org/a"))
        assertTrue(runCatching { DeviceRegistration.identifier(null, "https://example.org/a") }.isFailure)
    }
    @Test fun providerRejectionsAreHonoredEvenWhenBodyMayBeAProfile() {
        assertTrue(DeviceRegistration.rejection(Headers.Builder().add("x-hwid-not-supported", "true").build())!!.contains("регистрацию"))
        assertTrue(DeviceRegistration.rejection(Headers.Builder().add("x-hwid-max-devices-reached", "true").build())!!.contains("лимит"))
        assertNull(DeviceRegistration.rejection(Headers.Builder().add("x-hwid-active", "true").add("x-hwid-limit", "false").build()))
    }
    @Test fun originCheckIncludesSchemeHostAndPort() {
        val a = RegistrationOrigin.of("https://example.org/a".toHttpUrl())
        assertEquals(a, RegistrationOrigin.of("https://example.org/b".toHttpUrl()))
        assertNotEquals(a, RegistrationOrigin.of("https://other.example.org/a".toHttpUrl()))
        assertNotEquals(a, RegistrationOrigin.of("https://example.org:8443/a".toHttpUrl()))
    }
    @Test fun automaticRegistrationAppliesToProvenDirectSubscriptionsOnly() {
        assertTrue(DeviceRegistration.automaticFor("https://example.org/sub", directHttps = true))
        assertFalse(DeviceRegistration.automaticFor("https://example.org/sub", directHttps = false))
        assertFalse(DeviceRegistration.automaticFor("happ://crypt5/example", directHttps = true))
        assertFalse(DeviceRegistration.automaticFor("https://example.org/sub?hwid=existing", directHttps = true))
    }
    @Test fun conflictingFlagsAreReportedWithoutAssumingLimitOrIgnoringDenial() {
        val response = Headers.Builder().add("x-hwid-max-devices-reached", "false").add("x-hwid-limit", "true").build()
        val detail = requireNotNull(DeviceRegistration.rejection(response, hwidSent = true))
        assertTrue(detail.contains("противоречивые"))
        assertTrue(detail.contains("HWID Aurora отправлен"))
        assertTrue(detail.contains("x-hwid-limit=true"))
    }
    @Test fun rejectionReportsStatusWithoutEchoingUntrustedHeaders() {
        val response = Headers.Builder().add("x-hwid-max-devices-reached", "true").add("authorization", "secret").build()
        val detail = requireNotNull(DeviceRegistration.rejection(response, hwidSent = true))
        assertTrue(detail.contains("лимите устройств"))
        assertFalse(detail.contains("secret"))
    }
    @Test fun deviceMetadataIsOnlyAttachedToOwnRegistration() {
        val id = DeviceRegistration.identifier("test-android", "https://example.org/sub")
        val headers = DeviceRegistration.headers(id, "15", "Example phone")
        assertEquals(mapOf("x-hwid" to id, "x-device-os" to "Android", "x-ver-os" to "15", "x-device-model" to "Example phone"), headers)
        assertTrue(DeviceRegistration.headers(null, "15", "Example phone").isEmpty())
        assertTrue(DeviceRegistration.carriesRegistration(Headers.Builder().add("x-device-model", "Example phone").build()))
        assertFalse(DeviceRegistration.carriesRegistration(Headers.Builder().add("Accept", "*/*").build()))
    }
    @Test fun malformedOptionalMetadataIsNotSent() {
        val id = DeviceRegistration.identifier("test-android", "https://example.org/sub")
        val headers = DeviceRegistration.headers(id, "15\r\nInjected: test", "\u0000bad")
        assertEquals(setOf("x-hwid", "x-device-os"), headers.keys)
        assertTrue(runCatching { DeviceRegistration.headers("other-id", "15", "Example phone") }.isFailure)
    }
    @Test fun diagnosticsNamesOnlyActualMetadataFields() {
        val detail = requireNotNull(DeviceRegistration.rejection(Headers.Builder().add("x-hwid-not-supported", "true").build(), hwidSent = true, sentMetadata = setOf("x-device-os", "authorization")))
        assertTrue(detail.contains("x-device-os"))
        assertFalse(detail.contains("authorization"))
        assertFalse(detail.contains("x-device-model"))
    }
}
