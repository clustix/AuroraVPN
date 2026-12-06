package dev.clustix.aurora.vpn

object DiagnosticText {
    fun safe(error: Throwable): String = "${error.javaClass.simpleName}: ${redact(error.message.orEmpty())}"
    fun redact(message: String): String = message
        .replace(Regex("""(?:\u001B)?\[[0-9;]*m"""), "")
        .replace(Regex("""(?i)[a-z][a-z0-9+.-]*://[^\s"'<>]+"""), "[ссылка скрыта]")
        .replace(Regex("""(?i)\b[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\b"""), "[UUID]")
        .replace(Regex("""(?i)(password|private_key|token|secret|auth_str|public_key)\s*[:=]\s*[^\s,}]+"""), "$1=[скрыто]")
        .replace(Regex("""[A-Za-z0-9_+/=-]{32,}"""), "[значение скрыто]")
        .take(300)
}
