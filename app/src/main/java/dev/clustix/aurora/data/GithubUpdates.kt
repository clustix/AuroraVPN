package dev.clustix.aurora.data

import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

fun normalizeGithubRepo(input: String): String? {
    val cleaned = input.trim().removePrefix("https://github.com/").trimEnd('/').removeSuffix(".git")
    return cleaned.takeIf { Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}").matches(it) && !it.endsWith("/.") && !it.endsWith("/..") }
}

fun compareReleaseVersions(a: String, b: String): Int? {
    fun parts(value: String): List<Long>? {
        val match = Regex("[vV]?(\\d+)\\.(\\d+)(?:\\.(\\d+))?").matchEntire(value) ?: return null
        return match.groupValues.drop(1).map { if (it.isEmpty()) 0L else it.toLongOrNull() ?: return null }
    }
    val x = parts(a) ?: return null; val y = parts(b) ?: return null
    return x.zip(y).firstOrNull { it.first != it.second }?.let { it.first.compareTo(it.second) } ?: 0
}

data class ReleaseInfo(val tag: String, val newer: Boolean, val page: String)
object GithubUpdates {
    const val currentVersion = "1.1"
    const val repository = "clustix/AuroraVPN"
    const val repositoryUrl = "https://github.com/$repository"
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).followRedirects(false).build()
    suspend fun check(): ReleaseInfo = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.github.com/repos/$repository/releases/latest").header("Accept", "application/vnd.github+json").header("User-Agent", "AuroraVPN-update-check").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "GitHub: HTTP ${response.code}" }
            val body = requireNotNull(response.body); val source = body.source(); require(!source.request(1_000_001)) { "Ответ слишком большой" }
            val tag = Json.parseToJsonElement(source.readUtf8()).jsonObject["tag_name"]?.jsonPrimitive?.contentOrNull ?: error("Не найдена версия релиза")
            val comparison = requireNotNull(compareReleaseVersions(tag, currentVersion)) { "Неподдерживаемый номер версии" }
            ReleaseInfo(tag, comparison > 0, "$repositoryUrl/releases/latest")
        }
    }
}
