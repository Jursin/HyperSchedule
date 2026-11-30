package top.jursin.hyperschedule.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import top.jursin.hyperschedule.data.local.AppLog

internal object WidgetProviders {
    internal fun ids(context: Context): List<Int> {
        val manager = AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(ComponentName(context, CourseWidgetProvider::class.java)).toList()
    }

    internal fun hasAny(context: Context): Boolean = ids(context).isNotEmpty()
}

class CourseWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        AppLog.iForce(WIDGET_LOG_TAG, "onUpdate ids=${appWidgetIds.joinToString()}")
        WidgetRefresh.request(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle?,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        AppLog.dForce(WIDGET_LOG_TAG, "尺寸变化 id=$appWidgetId")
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
        AppLog.iForce(WIDGET_LOG_TAG, "首个小部件已添加，注册周期刷新")
        WidgetRefresh.schedulePeriodic(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        AppLog.iForce(WIDGET_LOG_TAG, "小部件已全部移除")
        if (!WidgetProviders.hasAny(context)) WidgetRefresh.cancelPeriodic(context)
    }
}
