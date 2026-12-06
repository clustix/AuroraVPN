package dev.clustix.aurora

import dev.clustix.aurora.data.SubscriptionTitle
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class SubscriptionTitleTest {
    @Test fun decodesPlainAndBase64Names() {
        val url = "https://example.org/private-token"
        assertEquals("Private DNS", SubscriptionTitle.resolve("Private DNS", url, "Моя подписка"))
        val name = "Северная сеть"
        assertEquals(name, SubscriptionTitle.resolve("base64:" + Base64.getEncoder().encodeToString(name.toByteArray()), url, "Моя подписка"))
    }
    @Test fun missingOrInvalidNamesNeverDisplaySubscriptionToken() {
        val url = "https://example.org/private-token?secret=value"
        assertEquals("example.org", SubscriptionTitle.resolve(null, url, "Моя подписка"))
        assertEquals("example.org", SubscriptionTitle.resolve("base64:???", url, "Моя подписка"))
        assertEquals("Existing", SubscriptionTitle.resolve(null, url, "Existing"))
    }
}
