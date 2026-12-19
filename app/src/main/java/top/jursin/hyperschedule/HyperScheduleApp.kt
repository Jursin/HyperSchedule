package top.jursin.hyperschedule

import android.app.Application
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.ui.util.L10n
import top.jursin.hyperschedule.widget.WidgetDataObserver

class HyperScheduleApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        L10n.bind(this)
        AppLog.init(this, SettingsStore.get(this))
        graph = AppGraph(this)
        WidgetDataObserver.start(this)
    }
}

/** 后台组件（提醒、更新）投递提示，界面侧统一消费；界面不在时最多缓存 64 条 */
object AppMessages {
    private val channel = Channel<String>(Channel.BUFFERED)

    val messages: Flow<String> = channel.receiveAsFlow()

    fun post(text: String) {
        channel.trySend(text)
    }
}
