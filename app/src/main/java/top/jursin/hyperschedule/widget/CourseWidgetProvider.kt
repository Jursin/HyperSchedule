package top.jursin.hyperschedule.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import top.jursin.hyperschedule.data.local.AppLog

internal object WidgetProviders {
    private val providerClasses =
        listOf(CourseWidgetProvider::class.java, CourseWidget2x1Provider::class.java)

    internal fun ids(context: Context): List<Int> {
        val manager = AppWidgetManager.getInstance(context)
        return providerClasses.flatMap { manager.getAppWidgetIds(ComponentName(context, it)).toList() }
    }

    internal fun hasAny(context: Context): Boolean = ids(context).isNotEmpty()
}

abstract class CourseWidgetProviderBase : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        AppLog.i(WIDGET_LOG_TAG, "onUpdate ids=${appWidgetIds.joinToString()}")
        WidgetRefresh.request(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle?,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        AppLog.d(WIDGET_LOG_TAG, "Size changed id=$appWidgetId")
        WidgetRefresh.request(context)
    }

    override fun onDeleted(
        context: Context,
        appWidgetIds: IntArray,
    ) {
        super.onDeleted(context, appWidgetIds)
        AppLog.iForce(WIDGET_LOG_TAG, "onDeleted ids=${appWidgetIds.joinToString()}")
        WidgetListDataStore.remove(appWidgetIds)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        AppLog.iForce(WIDGET_LOG_TAG, "First widget added, registering periodic refresh")
        WidgetRefresh.schedulePeriodic(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        AppLog.iForce(WIDGET_LOG_TAG, "All widgets removed")
        if (!WidgetProviders.hasAny(context)) WidgetRefresh.cancelPeriodic(context)
    }
}

class CourseWidgetProvider : CourseWidgetProviderBase()

class CourseWidget2x1Provider : CourseWidgetProviderBase()
