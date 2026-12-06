package dev.clustix.aurora.vpn

import android.os.SystemClock
import dev.clustix.aurora.data.Traffic
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import java.util.concurrent.TimeUnit

class CoreStats(private val port: Int, private val secret: String) {
    private val client = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()
    private suspend fun get(path: String): JsonObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("http://127.0.0.1:$port/$path").header("Authorization", "Bearer $secret").build()
        val call = client.newCall(request)
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: java.io.IOException) { if (continuation.isActive) continuation.resumeWith(Result.failure(e)) }
                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching { response.use { require(it.isSuccessful); Json.parseToJsonElement(requireNotNull(it.body).string()).jsonObject } }
                    if (continuation.isActive) continuation.resumeWith(result)
                }
            })
        }
    }
    suspend fun measureDelay(): Long? = try {
        get("proxies/proxy/delay?url=https%3A%2F%2Fwww.gstatic.com%2Fgenerate_204&timeout=5000")["delay"]?.jsonPrimitive?.longOrNull
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { null }
    suspend fun observe() = coroutineScope {
        var ping: Long? = null
        launch {
            while (isActive) {
                ping = measureDelay()
                delay(15000)
            }
        }
        var previousDown = 0L
        var previousUp = 0L
        var last = SystemClock.elapsedRealtime()
        while (isActive) {
            delay(1000)
            try {
                val result = get("connections")
                val down = maxOf(previousDown, requireNotNull(result["downloadTotal"]?.jsonPrimitive?.longOrNull))
                val up = maxOf(previousUp, requireNotNull(result["uploadTotal"]?.jsonPrimitive?.longOrNull))
                val now = SystemClock.elapsedRealtime()
                val elapsed = (now - last).coerceAtLeast(1)
                TunnelRuntime.traffic(Traffic((down - previousDown).coerceAtLeast(0) * 1000 / elapsed, (up - previousUp).coerceAtLeast(0) * 1000 / elapsed, down, up, ping))
                previousDown = down; previousUp = up; last = now
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { TunnelRuntime.traffic(TunnelRuntime.traffic.value.copy(down = 0, up = 0, ping = null)) }
        }
    }
}
