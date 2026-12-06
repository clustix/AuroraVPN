package dev.clustix.aurora

import dev.clustix.aurora.data.SubscriptionHttpError
import org.junit.Assert.*
import org.junit.Test

class SubscriptionHttpErrorTest {
    @Test fun missingParameterWithoutLeakingResponse() {
        val message = SubscriptionHttpError.describe(400, "{\"error\":\"missing parameter\",\"token\":\"secret-value\"}")
        assertTrue(message.contains("отсутствующем параметре"))
        assertFalse(message.contains("secret-value"))
    }

    @Test fun unspecifiedBadRequestDoesNotAssumeDeviceBinding() {
        val message = SubscriptionHttpError.describe(400, "Bad Request")
        assertTrue(message.contains("HTTP 400"))
        assertTrue(message.contains("не сообщил"))
        assertFalse(message.contains("устройств"))
    }

    @Test fun bindingMentionIsReportedWithoutEchoingValue() {
        val message = SubscriptionHttpError.describe(400, "HWID=private-value")
        assertTrue(message.contains("устройств"))
        assertFalse(message.contains("private-value"))
    }

    @Test fun missingHwidDoesNotMeanLimitReached() {
        val message = SubscriptionHttpError.describe(400, "{\"error\":\"HWID_REQUIRED\"}")
        assertTrue(message.contains("требует идентификатор"))
        assertTrue(message.contains("не означает превышения лимита"))
    }

    @Test fun explicitLimitExceededIsRecognized() {
        val message = SubscriptionHttpError.describe(403, "DEVICE_LIMIT_EXCEEDED")
        assertTrue(message.contains("лимит устройств превышен"))
    }

    @Test fun limitNotReachedIsNotReportedAsExceeded() {
        val message = SubscriptionHttpError.describe(400, "device limit not reached; missing hwid")
        assertTrue(message.contains("требует идентификатор"))
        assertFalse(message.contains("лимит устройств превышен"))
    }

    @Test fun falseLimitFlagDoesNotMeanLimitReached() {
        val message = SubscriptionHttpError.describe(400, "{\"device_limit_reached\":false,\"error\":\"missing hwid\"}")
        assertTrue(message.contains("требует идентификатор"))
        assertFalse(message.contains("лимит устройств превышен"))
    }
    @Test fun unrelatedReachedWordDoesNotConfirmDeviceLimit() {
        val message = SubscriptionHttpError.describe(400, "device limit: 5; reached end of request; missing hwid")
        assertTrue(message.contains("требует идентификатор"))
        assertFalse(message.contains("лимит устройств превышен"))
    }
}
