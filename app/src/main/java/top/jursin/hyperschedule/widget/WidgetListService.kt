package top.jursin.hyperschedule.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/** API 31 以下的列表回退实现 */
internal object WidgetListDataStore {
    internal data class Snapshot(
        val courses: List<WidgetCourse>,
        val palette: WidgetPalette,
        val showFinished: Boolean,
    )

    private val snapshots = mutableMapOf<Int, Snapshot>()

    @Synchronized
    internal fun put(appWidgetId: Int, courses: List<WidgetCourse>, palette: WidgetPalette, showFinished: Boolean) {
        snapshots[appWidgetId] = Snapshot(courses, palette, showFinished)
    }

    @Synchronized
    internal fun get(appWidgetId: Int): Snapshot? = snapshots[appWidgetId]

    @Synchronized
    internal fun remove(appWidgetIds: IntArray) {
        appWidgetIds.forEach(snapshots::remove)
    }
}

class WidgetListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext, intent)

    internal class Factory(
        private val context: Context,
        intent: Intent,
    ) : RemoteViewsFactory {
        private val appWidgetId =
            intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

        private fun snapshot(): WidgetListDataStore.Snapshot? = WidgetListDataStore.get(appWidgetId)

        override fun onCreate() = Unit
        override fun onDataSetChanged() = Unit
        override fun onDestroy() = Unit

        override fun getCount(): Int =
            snapshot()?.let { it.courses.size + if (it.showFinished) 1 else 0 } ?: 0

        override fun getViewAt(position: Int): RemoteViews? {
            val current = snapshot() ?: return null
            if (current.showFinished && position == current.courses.size) {
                return WidgetRenderer.finishedItem(context, current.palette)
            }
            val course = current.courses.getOrNull(position) ?: return null
            return WidgetRenderer.courseItem(context, course, current.palette, appWidgetId)
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount(): Int = 2
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds(): Boolean = true
    }
}
