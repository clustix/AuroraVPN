package dev.clustix.aurora

import dev.clustix.aurora.data.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SubscriptionQuotaTest {
    @Test fun parsesProviderCountersAndRemainingQuota() {
        val q = requireNotNull(SubscriptionQuota.parse("upload=100; download=200; total=800; expire=1800000000"))
        assertEquals(300L, q.used)
        assertEquals(500L, q.remaining)
        assertEquals(.375f, q.fraction!!, .001f)
        assertEquals(2L, q.remainingDays(1800000000L - 86401L))
        assertEquals(0L, q.remainingDays(1800000000L + 1L))
    }
    @Test fun distinguishesUnlimitedFromMissingAndInvalidFields() {
        val unlimited = requireNotNull(SubscriptionQuota.parse("TOTAL=0; EXPIRE=0; download=123; upload=0"))
        assertEquals(0L, unlimited.total)
        assertEquals(123L, unlimited.used)
        assertNull(unlimited.remainingDays(1L))
        val partial = requireNotNull(SubscriptionQuota.parse("upload=-1; download=30; total=100; expire=9999999999999"))
        assertFalse(partial.completeUsage)
        assertNull(partial.remaining)
        assertNull(partial.expire)
        assertNull(SubscriptionQuota.parse("unknown=4; total=invalid"))
    }
    @Test fun exhaustedQuotaAndOverflowAreSafe() {
        val q = requireNotNull(SubscriptionQuota.parse("upload=9223372036854775807; download=1; total=100"))
        assertEquals(Long.MAX_VALUE, q.used)
        assertEquals(0L, q.remaining)
        assertEquals(1f, q.fraction!!, 0f)
    }
    @Test fun oldSubscriptionDataDefaultsToUnknownQuotaAndNoConsent() {
        val sub = Json.decodeFromString<Subscription>("""{"id":"one","title":"Old","url":"https://example.org/sub","servers":[],"updatedAt":1}""")
        assertNull(sub.quota)
        assertFalse(sub.deviceRegistration)
        assertFalse(sub.directHttps)
    }
}
