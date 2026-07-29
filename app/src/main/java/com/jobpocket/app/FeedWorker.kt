package com.jobpocket.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class FeedWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = LocalStore(applicationContext)
        val state = store.load()
        val search = state.searches.firstOrNull() ?: return Result.success()
        val jobs = JobAggregator().search(search, state.sources)
        val known = state.feed.map { it.externalId }.toSet()
        val now = System.currentTimeMillis()
        val newEntries = jobs
            .filterNot { it.externalId in known }
            .map {
                FeedEntry(
                    id = "${it.sourceId}:${it.externalId}",
                    sourceId = it.sourceId,
                    externalId = it.externalId,
                    title = it.title,
                    company = it.company,
                    location = it.location,
                    postedAt = it.postedAt,
                    discoveredAt = now,
                    listingUrl = it.listingUrl,
                    applyUrl = it.applyUrl
                )
            }

        store.save(
            state.copy(
                feed = (newEntries + state.feed).distinctBy { it.id }.take(500),
                lastFeedRefreshAt = now
            )
        )

        if (newEntries.isNotEmpty()) notifyNewJobs(newEntries.size)
        return Result.success()
    }

    private fun notifyNewJobs(count: Int) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val channelId = "new_jobs"
        manager.createNotificationChannel(
            NotificationChannel(channelId, "New jobs", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("JobPocket found new jobs")
            .setContentText("$count new listing${if (count == 1) "" else "s"} matched your saved search.")
            .setAutoCancel(true)
            .build()
        manager.notify(1001, notification)
    }

    companion object {
        private const val WORK_NAME = "jobpocket_feed_refresh"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<FeedWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
