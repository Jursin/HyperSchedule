package top.jursin.hyperschedule.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import kotlinx.coroutines.runBlocking
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.data.local.SettingsStore
import java.time.LocalDateTime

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
        private var cached: WidgetListDataStore.Snapshot? = null

        private fun snapshot(): WidgetListDataStore.Snapshot? = cached ?: WidgetListDataStore.get(appWidgetId)

        override fun onCreate() = Unit

        // 进程重启后内存快照会丢，这里按需从数据源重建
        override fun onDataSetChanged() {
            cached = WidgetListDataStore.get(appWidgetId) ?: loadSnapshot()
        }

        override fun onDestroy() = Unit

        private fun loadSnapshot(): WidgetListDataStore.Snapshot {
            val palette = WidgetColors.palette(context, SettingsStore.get(context).state)
            val data =
                runCatching { runBlocking { WidgetDataLoader.load(context, palette) } }
                    .onFailure { AppLog.e(WIDGET_LOG_TAG, "Fallback list rebuild failed id=$appWidgetId", it) }
                    .getOrNull() ?: return WidgetListDataStore.Snapshot(emptyList(), palette, false)
            val now = LocalDateTime.now()
            val allEnded = data.courses.isNotEmpty() && data.courses.all { course -> course.end?.let { now >= it } == true }
            AppLog.i(WIDGET_LOG_TAG, "Fallback list rebuilt id=$appWidgetId, ${data.courses.size} courses")
            return WidgetListDataStore
                .Snapshot(data.courses, palette, allEnded)
                .also { WidgetListDataStore.put(appWidgetId, it.courses, it.palette, it.showFinished) }
        }

        override fun getCount(): Int =
            snapshot()?.let { it.courses.size + if (it.showFinished) 1 else 0 } ?: 0

        override fun getViewAt(position: Int): RemoteViews? {
            val current = snapshot() ?: return null
            if (current.showFinished && position == current.courses.size) {
                return WidgetItemRenderer.finishedItem(context, current.palette)
            }
            val course = current.courses.getOrNull(position) ?: return null
            return WidgetItemRenderer.courseItem(context, course, current.palette, appWidgetId)
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount(): Int = 2
        override fun getItemId(position: Int): Long {
            val snapshot = snapshot() ?: return position.toLong()
            if (snapshot.showFinished && position == snapshot.courses.size) return WidgetRenderer.FINISHED_ITEM_ID
            return snapshot.courses.getOrNull(position)?.id ?: position.toLong()
        }
        override fun hasStableIds(): Boolean = true
    }
}
