package top.jursin.hyperschedule.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.data.local.SettingsStore
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds

/** 小部件统一日志 tag */
internal const val WIDGET_LOG_TAG = "Widget"

/** 小部件刷新入口 */
internal object WidgetRefresh {
    private const val WORK_NAME = "widget_course_refresh"
    private const val DEBOUNCE_MILLIS = 120L
    private const val SCROLL_DELAY_MILLIS = 500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var pending: Job? = null
    private var followUp: Job? = null
    private var lastPalette = ""

    fun request(context: Context) {
        pending?.cancel()
        pending =
            scope.launch {
                delay(DEBOUNCE_MILLIS.milliseconds)
                refreshNow(context.applicationContext)
            }
    }

    suspend fun refreshNow(
        context: Context,
        scheduleFollowUp: Boolean = true,
        log: Boolean = true,
    ) {
        lock.withLock {
            val manager = AppWidgetManager.getInstance(context)
            val ids = WidgetProviders.ids(context)
            if (ids.isEmpty()) return
            val palette = WidgetColors.palette(context, SettingsStore.get(context).state)
                val data =
                    try {
                        WidgetDataLoader.load(context, palette)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        AppLog.e(WIDGET_LOG_TAG, "Failed to load course data", error)
                        return
                    }
            if (log) {
                if (palette.signature != lastPalette) {
                    lastPalette = palette.signature
                    AppLog.d(WIDGET_LOG_TAG, "Widget palette changed palette=${palette.signature}")
                }
                AppLog.d(WIDGET_LOG_TAG, "Refreshing widgets ids=$ids, ${data.courses.size} courses")
            }
            ids.forEach { id ->
                val views =
                    runCatching { WidgetRenderer.build(context, id, data, palette) }
                        .onFailure { AppLog.e(WIDGET_LOG_TAG, "Failed to build widget $id view", it) }
                        .getOrNull() ?: return@forEach
                publish(manager, id, views)
            }

            if (scheduleFollowUp) {
                followUp?.cancel()
                followUp =
                    scope.launch {
                        delay(SCROLL_DELAY_MILLIS.milliseconds)
                        refreshNow(context.applicationContext, scheduleFollowUp = false, log = false)
                    }
            }
        }
    }

    private fun publish(
        manager: AppWidgetManager,
        id: Int,
        views: RemoteViews,
    ) {
        runCatching { manager.updateAppWidget(id, views) }
            .onFailure { AppLog.e(WIDGET_LOG_TAG, "Failed to update widget $id", it) }
        notifyIfLegacy(manager, id)
    }

    /** API 31+ 用 RemoteCollectionItems 整份下发，无需通知；低版本 factory 回退需要触发 onDataSetChanged */
    private fun notifyIfLegacy(manager: AppWidgetManager, id: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(id, R.id.widget_course_list)
        }
    }

    fun cancelPeriodic(context: Context) {
        pending?.cancel()
        followUp?.cancel()
        WidgetTickScheduler.cancel(context)
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }

    fun schedulePeriodic(context: Context) {
        WidgetTickScheduler.ensure(context)
        val request =
            PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.NOT_REQUIRED).build(),
                ).build()
        WorkManager
            .getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
