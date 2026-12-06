package dev.clustix.aurora.data

import android.content.Context
import androidx.work.*
import dev.clustix.aurora.AuroraApp
import java.util.concurrent.TimeUnit

class SubscriptionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if ((applicationContext as AuroraApp).repository.refreshAll()) Result.success() else Result.retry()
    companion object {
        fun schedule(context: Context, hours: Int) {
            if (hours == 0) { WorkManager.getInstance(context).cancelUniqueWork("subscriptions"); return }
            val request = PeriodicWorkRequestBuilder<SubscriptionWorker>(hours.toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("subscriptions", ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
