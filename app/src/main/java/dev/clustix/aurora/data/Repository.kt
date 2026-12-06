package dev.clustix.aurora.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dev.clustix.aurora.crypto.HappDecryptor
import dev.clustix.aurora.crypto.authorizedSubscriptionUrl
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Url
import retrofit2.http.HeaderMap
import retrofit2.http.Streaming
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.storage by preferencesDataStore("aurora")
interface SubscriptionApi {
    @Streaming @GET suspend fun download(@Url url: String, @HeaderMap registration: Map<String, String>): Response<ResponseBody>
}
class Repository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val crypto = HappDecryptor()
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false).followRedirects(true)
        .addInterceptor { chain ->
            val request = chain.request()
            val builder = request.newBuilder().header("User-Agent", "AuroraVPN/0.9.5 Android").header("Accept", "*/*")
            if (DeviceRegistration.carriesRegistration(request.headers)) builder.tag(RegistrationOrigin::class.java, RegistrationOrigin.of(request.url))
            chain.proceed(builder.build())
        }.addNetworkInterceptor { chain ->
            val request = chain.request()
            if (DeviceRegistration.carriesRegistration(request.headers) && request.tag(RegistrationOrigin::class.java) != RegistrationOrigin.of(request.url)) {
                throw java.io.IOException("Переадресация HWID на другой адрес запрещена")
            }
            chain.proceed(request)
        }.build()
    private val api = Retrofit.Builder().baseUrl("https://example.org/").client(client).build().create(SubscriptionApi::class.java)
    private val subsKey = stringPreferencesKey("subscriptions")
    private val prefsKey = stringPreferencesKey("preferences")
    private val usageKey = stringPreferencesKey("usage_statistics")
    val subscriptions = context.storage.data.map { json.decodeFromString<List<Subscription>>(it[subsKey] ?: "[]") }
    val preferences = context.storage.data.map { json.decodeFromString<Preferences>(it[prefsKey] ?: "{}") }
    val usage = context.storage.data.map { json.decodeFromString<UsageStatistics>(it[usageKey] ?: "{}") }.distinctUntilChanged()
    suspend fun recordUsage(sample: UsageCheckpoint, day: String) {
        context.storage.edit { p ->
            val old = json.decodeFromString<UsageStatistics>(p[usageKey] ?: "{}")
            val updated = old.record(sample, day)
            if (updated != old) p[usageKey] = json.encodeToString(updated)
        }
    }
    suspend fun markAchievementsSeen(ids: Set<String>) {
        context.storage.edit { p ->
            val old = json.decodeFromString<UsageStatistics>(p[usageKey] ?: "{}")
            val allowed = achievements.filter { it.id in ids && it.unlocked(old) }.map { it.id }
            p[usageKey] = json.encodeToString(old.copy(seenAchievements = old.seenAchievements + allowed))
        }
    }
    suspend fun recordMascotGreeting() {
        context.storage.edit { p ->
            val old = json.decodeFromString<UsageStatistics>(p[usageKey] ?: "{}")
            p[usageKey] = json.encodeToString(old.greetMascot())
        }
    }
    suspend fun claimDailyMission(id: String) {
        context.storage.edit { p ->
            val old = json.decodeFromString<UsageStatistics>(p[usageKey] ?: "{}")
            p[usageKey] = json.encodeToString(old.claimMission(java.time.LocalDate.now().toString(), id))
        }
    }
    suspend fun selectCostume(id: String) {
        context.storage.edit { p ->
            val stats = json.decodeFromString<UsageStatistics>(p[usageKey] ?: "{}")
            if (auroraCostumes.any { it.id == id && it.unlocked(stats) }) {
                val old = json.decodeFromString<Preferences>(p[prefsKey] ?: "{}")
                p[prefsKey] = json.encodeToString(old.copy(costume = id))
            }
        }
    }
    suspend fun preferences(change: (Preferences) -> Preferences) {
        context.storage.edit { p -> p[prefsKey] = json.encodeToString(change(json.decodeFromString(p[prefsKey] ?: "{}"))) }
    }
    suspend fun restoreBackup(backup: AuroraBackup): Preferences {
        val result = context.storage.edit { p ->
            val current = json.decodeFromString<Preferences>(p[prefsKey] ?: "{}")
            val stats = json.decodeFromString<UsageStatistics>(p[usageKey] ?: "{}")
            val merged = backup.progress?.let { BackupCodec.merge(stats, it) } ?: stats
            if (backup.progress != null) p[usageKey] = json.encodeToString(merged)
            val incoming = backup.settings?.copy(selected = current.selected, wallpaper = current.wallpaper) ?: current
            val costume = backup.costume ?: incoming.costume
            val allowed = auroraCostumes.any { it.id == costume && it.unlocked(merged) }
            p[prefsKey] = json.encodeToString(incoming.copy(costume = if (allowed) costume else current.costume))
        }
        return json.decodeFromString(result[prefsKey] ?: "{}")
    }
    suspend fun import(input: String, title: String = "Моя подписка") = mutex.withLock {
        val raw = input.trim()
        val direct = DeviceRegistration.permittedDirectUrl(raw)
        val id = UUID.randomUUID().toString()
        val remote = raw.startsWith("happ://", true) || raw.startsWith("v2raytun://", true) ||
            (raw.startsWith("https://", true) && !raw.contains('\n') && raw.toHttpUrl().username.isEmpty())
        if (remote) {
            val url = try { crypto.resolve(raw) } catch (e: Exception) {
                if (e is CancellationException) throw e
                throw IllegalArgumentException("Расшифровка ссылки: " + dev.clustix.aurora.vpn.DiagnosticText.safe(e))
            }
            save(fetch(url, id, title, direct))
        } else {
            val servers = withContext(Dispatchers.Default) { SubscriptionParser.parse(raw) }
            save(Subscription(id, "Локальные профили", "local:$id", servers, System.currentTimeMillis()))
        }
    }
    suspend fun refreshAll(): Boolean = mutex.withLock {
        var success = true
        subscriptions.first().filterNot { it.url.startsWith("local:") }.forEach { sub ->
            try { save(fetch(sub.url, sub.id, sub.title, sub.directHttps)) }
            catch (e: CancellationException) { throw e }
            catch (e: SubscriptionDownloadException) { success = false; dev.clustix.aurora.vpn.TunnelRuntime.log("Обновление подписки: ${e.message}", true) }
            catch (_: Exception) { success = false }
        }
        success
    }
    suspend fun refreshOne(id: String) = mutex.withLock {
        val sub = subscriptions.first().firstOrNull { it.id == id && !it.url.startsWith("local:") } ?: error("Подписка недоступна для обновления")
        save(fetch(sub.url, sub.id, sub.title, sub.directHttps))
    }
    suspend fun remove(id: String) = mutex.withLock {
        context.storage.edit { p -> p[subsKey] = json.encodeToString(json.decodeFromString<List<Subscription>>(p[subsKey] ?: "[]").filterNot { it.id == id }) }
    }
    private suspend fun save(sub: Subscription) {
        context.storage.edit { p ->
            val current = json.decodeFromString<List<Subscription>>(p[subsKey] ?: "[]")
            val existing = current.firstOrNull { it.id == sub.id || it.url == sub.url }
            p[subsKey] = json.encodeToString(if (existing == null) current + sub else current.map { if (it.id == existing.id) sub.copy(id = existing.id) else it })
        }
    }
    private suspend fun fetch(url: String, id: String, title: String, directHttps: Boolean): Subscription {
        val validated = authorizedSubscriptionUrl(url)
        val deviceRegistration = DeviceRegistration.automaticFor(validated, directHttps)
        val hwid = if (deviceRegistration) DeviceRegistration.identifier(Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID), validated) else null
        val registration = DeviceRegistration.headers(hwid, Build.VERSION.RELEASE, Build.MODEL)
        val response = try { api.download(validated, registration) } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw java.io.IOException("Загрузка подписки: " + dev.clustix.aurora.vpn.DiagnosticText.safe(e))
        }
        DeviceRegistration.rejection(response.headers(), hwidSent = hwid != null, sentMetadata = registration.keys)?.let { reason ->
            response.body()?.close()
            response.errorBody()?.close()
            throw SubscriptionDownloadException(response.code(), "HTTP ${response.code()}: $reason")
        }
        if (!response.isSuccessful) {
            val detail = withContext(Dispatchers.IO) {
                response.errorBody()?.use { body ->
                    val source = body.source()
                    runCatching { source.request(4096); source.readUtf8(minOf(4096L, source.buffer.size)) }.getOrDefault("")
                }.orEmpty()
            }
            throw SubscriptionDownloadException(response.code(), SubscriptionHttpError.describe(response.code(), detail))
        }
        val body = requireNotNull(response.body()) { "Пустой ответ" }
        val bytes = withContext(Dispatchers.IO) { body.use { it.byteStream().use { stream -> val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                require(output.size() + count <= 8 * 1024 * 1024) { "Подписка слишком большая" }
                output.write(buffer, 0, count)
            }
            output.toByteArray() } } }
        val text = try { crypto.body(url, bytes, response.headers()["Encrypt-Tag"]) } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw IllegalArgumentException("Расшифровка ответа: " + dev.clustix.aurora.vpn.DiagnosticText.safe(e))
        }
        val servers = try { withContext(Dispatchers.Default) { SubscriptionParser.parse(text) } } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw IllegalArgumentException("Разбор профилей: " + dev.clustix.aurora.vpn.DiagnosticText.safe(e))
        }
        return Subscription(id, SubscriptionTitle.resolve(response.headers()["profile-title"], url, title), url, servers, System.currentTimeMillis(), SubscriptionQuota.parse(response.headers()["subscription-userinfo"]), deviceRegistration, directHttps)
    }
}
