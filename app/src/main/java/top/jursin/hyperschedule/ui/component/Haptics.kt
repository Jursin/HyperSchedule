package top.jursin.hyperschedule.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** 按动作语义统一触发震动，内部统一映射到 HapticFeedbackType */
@Stable
class Haptics(private val feedback: HapticFeedback) {
    /** 危险操作、提交成功、强确认 */
    fun confirm() = feedback.performHapticFeedback(HapticFeedbackType.Confirm)

    /** 普通即时操作 */
    fun click() = feedback.performHapticFeedback(HapticFeedbackType.ContextClick)

    /** 长按触发或进入模式 */
    fun longPress() = feedback.performHapticFeedback(HapticFeedbackType.LongPress)

    /** 连续拖动、滚动、刻度 */
    fun tick() = feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    /** 开关、复选、单选切换 */
    fun toggle(on: Boolean) =
        feedback.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    /** 虚拟键盘按键 */
    fun key() = feedback.performHapticFeedback(HapticFeedbackType.VirtualKey)
}

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { Haptics(feedback) }
}
