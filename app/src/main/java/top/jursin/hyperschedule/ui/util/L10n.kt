package top.jursin.hyperschedule.ui.util

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

object L10n {
    @Volatile private var appContext: Context? = null
    private val revisionState = mutableIntStateOf(0)

    val revision: Int get() = revisionState.intValue

    fun bind(context: Context) {
        appContext = context
    }

    fun refresh() {
        revisionState.intValue++
    }

    fun get(id: Int, vararg args: Any): String {
        revisionState.intValue
        val context = appContext ?: return ""
        return if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
    }
}
