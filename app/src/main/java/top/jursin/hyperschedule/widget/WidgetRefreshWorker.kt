package top.jursin.hyperschedule.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** 系统定时与数据变更之外的兜底刷新，周期本身在 WidgetRefresh 里注册 */
class WidgetRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        try {
            WidgetTickScheduler.ensure(applicationContext)
            WidgetRefresh.refreshNow(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
}
