package top.jursin.hyperschedule.widget

import java.time.LocalDateTime

internal data class WidgetInfoField(
    val iconRes: Int,
    val text: String,
    val iconSizeSp: Float,
)

internal data class WidgetCourse(
    val id: Long,
    val name: String,
    val startText: String,
    val endText: String,
    val info: List<WidgetInfoField>,
    val color: Int,
    val start: LocalDateTime,
    val end: LocalDateTime?,
)

internal data class WidgetData(
    val dateLabel: String,
    val weekLabel: String,
    val courses: List<WidgetCourse>,
    val focusIndex: Int,
    val emptyText: String,
)
