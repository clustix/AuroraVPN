package dev.clustix.aurora.data

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class SubscriptionQuota(val upload: Long? = null, val download: Long? = null, val total: Long? = null, val expire: Long? = null) {
    val used: Long? get() = if (upload == null && download == null) null else safeAdd(upload ?: 0L, download ?: 0L)
    val completeUsage: Boolean get() = upload != null && download != null
    val remaining: Long? get() = if (total != null && total > 0 && used != null && completeUsage) (total - used!!).coerceAtLeast(0) else null
    val fraction: Float? get() = if (total != null && total > 0 && used != null && completeUsage) (used!!.toDouble() / total).coerceIn(0.0, 1.0).toFloat() else null

    fun remainingDays(nowSeconds: Long): Long? {
        val end = expire?.takeIf { it > 0 } ?: return null
        val seconds = (end - nowSeconds).coerceAtLeast(0L)
        return seconds / 86400 + if (seconds % 86400L != 0L) 1 else 0
    }

    companion object {
        fun parse(header: String?): SubscriptionQuota? {
            if (header.isNullOrBlank() || header.length > 8192) return null
            val pairs = header.split(';').mapNotNull { field ->
                val parts = field.split('=', limit = 2)
                if (parts.size != 2) null else parts[0].trim().lowercase(Locale.ROOT) to parts[1].trim().toLongOrNull()?.takeIf { it >= 0 }
            }.toMap()
            val quota = SubscriptionQuota(pairs["upload"], pairs["download"], pairs["total"], pairs["expire"]?.takeIf { it <= 253402300799L })
            return quota.takeIf { it.upload != null || it.download != null || it.total != null || it.expire != null }
        }
    }
}
