package top.jursin.hyperschedule.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import top.jursin.hyperschedule.HyperScheduleApp
import java.time.LocalDate

/** 进程启动时常驻监听小部件依赖的数据 */
@OptIn(ExperimentalCoroutinesApi::class)
internal object WidgetDataObserver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    private val systemReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                WidgetRefresh.request(context.applicationContext)
            }
        }

    fun start(app: HyperScheduleApp) {
        if (started) return
        started = true
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            app.registerReceiver(systemReceiver, filter)
        }
        val settings = snapshotFlow { app.graph.settings.state }
        val tableData =
            settings
                .map { it.currentTableId }
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    if (id == null) {
                        flowOf(Unit)
                    } else {
                        combine(
                            app.graph.schedule.configOf(id),
                            app.graph.schedule.coursesWithWeeksOfTable(id),
                            app.graph.schedule.timeSlotsOf(id),
                        ) { _, _, _ -> Unit }
                    }
                }
        val holidays = app.graph.holiday.observe(LocalDate.now().year)
        combine(settings, tableData, holidays) { _, _, _ -> }
            .onEach { WidgetRefresh.request(app) }
            .launchIn(scope)
    }
}
