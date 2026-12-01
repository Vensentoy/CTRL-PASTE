package com.revyu.app.work

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.revyu.app.widget.hub.HubController

/**
 * Re-renders the Revyu launcher widget (whichever page each one is on) from current Room data.
 * Runs on any schedule that touches the calendar: data change, daily tick, or manual refresh
 * from the Widgets tab. All rendering lives in [HubController].
 */
class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        HubController.refreshAll(applicationContext, AppWidgetManager.getInstance(applicationContext))
        return Result.success()
    }
}