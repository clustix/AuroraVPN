package dev.clustix.aurora.data

internal class SubscriptionDownloadException(val status: Int, message: String) : IllegalStateException(message)

internal object SubscriptionHttpError {
    fun describe(status: Int, body: String): String {
        val reason = body.take(4096).lowercase().replace(Regex("[_-]"), " ")
        val identity = reason.contains("hwid") || reason.contains("installid") || reason.contains("install id") || reason.contains("device id") || reason.contains("device identifier")
        val limit = reason.contains("device limit") || reason.contains("devices limit") || reason.contains("too many devices") || reason.contains("maximum devices") || reason.contains("лимит устройств")
        val negatedLimit = Regex("device[s]? limit (?:reached|exceeded)[\\\"']?\\s*:\\s*(?:false|0)").containsMatchIn(reason) ||
            listOf("not reached", "not exceeded", "not been reached", "not been exceeded", "не достигнут", "не превышен").any(reason::contains)
        val explicitLimit = limit && !negatedLimit && (Regex("device[s]? limit (?:has been |is )?(?:reached|exceeded)\\b").containsMatchIn(reason) ||
            reason.contains("too many devices") || Regex("лимит устройств (?:достигнут|превышен)").containsMatchIn(reason))
        val detail = when {
            explicitLimit -> "Сервер сообщает, что лимит устройств превышен."
            identity && (reason.contains("missing") || reason.contains("required") || reason.contains("not provided") || reason.contains("empty")) -> "Сервер требует идентификатор устройства или установки. Это не означает превышения лимита. Нужна поддерживаемая сервером регистрация клиента."
            identity && (reason.contains("invalid") || reason.contains("mismatch") || reason.contains("not allowed")) -> "Сервер отклонил идентификатор устройства или установки. Это не означает превышения лимита."
            identity -> "Сервер упоминает идентификатор устройства или установки. Причина отказа не уточнена; превышение лимита не подтверждено."
            limit -> "Ответ сервера упоминает лимит устройств, но не подтверждает его превышение."
            reason.contains("user agent") || reason.contains("unsupported client") || reason.contains("invalid client") -> "Ответ сервера указывает на требования к клиенту."
            reason.contains("expired") || reason.contains("expiration") -> "Сервер сообщает об истечении срока действия."
            reason.contains("invalid token") || reason.contains("unauthorized") || status == 401 || status == 403 -> "Сервер не подтвердил авторизацию."
            reason.contains("missing parameter") || reason.contains("required parameter") -> "Сервер сообщает об отсутствующем параметре запроса."
            reason.contains("invalid url") || reason.contains("invalid link") -> "Сервер сообщает о недопустимой ссылке."
            status == 406 || reason.contains("not acceptable") || reason.contains("unsupported format") -> "Сервер не поддерживает запрошенный формат представления."
            status == 429 -> "Слишком много запросов. Повторите позднее."
            else -> "Сервер не сообщил распознаваемую причину отказа."
        }
        return "HTTP $status при загрузке подписки. Ссылка прошла проверку формата. $detail"
    }
}
