package top.jursin.hyperschedule.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import top.jursin.hyperschedule.MainActivity
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.ReminderSettings
import top.jursin.hyperschedule.data.local.SettingsStore
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.ceil

/** ListView + 固定高度 item */
internal object WidgetRenderer {
    internal const val FINISHED_ITEM_ID = Long.MAX_VALUE

    private const val DATE_SIZE_DP = 14f
    private const val WEEK_SIZE_DP = 14f
    private const val TIME_SIZE_DP = 12f
    private const val NAME_SIZE_DP = 14f
    private const val INFO_SIZE_SP = 12f
    private const val NOW_SIZE_DP = 12f
    private const val EMPTY_SIZE_DP = 13f
    private const val ENDED_ALPHA = 0.45f
    private const val TEMPLATE_REQUEST_CODE_OFFSET = 100_000

    private val CLICK_IDS =
        intArrayOf(
            android.R.id.background,
            R.id.widget_header,
            R.id.widget_empty,
        )

    private const val STATUS_NOT_STARTED = "未开始"
    private const val STATUS_UPCOMING = "即将上课"
    private const val STATUS_ONGOING = "正在上课"
    private const val STATUS_ENDED = "已结束"

    private val INFO_ROW_IDS = intArrayOf(R.id.widget_info_row0, R.id.widget_info_row1, R.id.widget_info_row2)
    private val INFO_ICON_IDS =
        arrayOf(
            intArrayOf(R.id.widget_info_icon0, R.id.widget_info_icon1, R.id.widget_info_icon2),
            intArrayOf(R.id.widget_info_icon3, R.id.widget_info_icon4, R.id.widget_info_icon5),
            intArrayOf(R.id.widget_info_icon6, R.id.widget_info_icon7, R.id.widget_info_icon8),
        )
    private val INFO_TEXT_IDS =
        arrayOf(
            intArrayOf(R.id.widget_info_text0, R.id.widget_info_text1, R.id.widget_info_text2),
            intArrayOf(R.id.widget_info_text3, R.id.widget_info_text4, R.id.widget_info_text5),
            intArrayOf(R.id.widget_info_text6, R.id.widget_info_text7, R.id.widget_info_text8),
        )

    fun build(
        context: Context,
        appWidgetId: Int,
        data: WidgetData,
        palette: WidgetPalette,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_course_4x2)
        val now = LocalDateTime.now()
        setBackground(views, android.R.id.background, palette, dark = R.drawable.widget_surface_dark, light = R.drawable.widget_surface)
        setBackground(views, R.id.widget_container, palette, dark = R.drawable.widget_surface_dark, light = R.drawable.widget_surface)
        views.setTextViewText(R.id.widget_date, data.dateLabel)
        views.setTextViewText(R.id.widget_week, data.weekLabel)
        views.setTextColor(R.id.widget_date, palette.title)
        views.setTextColor(R.id.widget_week, palette.title)
        views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_DIP, DATE_SIZE_DP)
        views.setTextViewTextSize(R.id.widget_week, TypedValue.COMPLEX_UNIT_DIP, WEEK_SIZE_DP)

        val pending = launchPending(context, appWidgetId)
        CLICK_IDS.forEach { views.setOnClickPendingIntent(it, pending) }
        views.setPendingIntentTemplate(R.id.widget_course_list, collectionPending(context, appWidgetId))

        val allEnded = data.courses.isNotEmpty() && data.courses.all { it.end?.let { end -> now >= end } == true }
        val empty = data.courses.isEmpty()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // API 31+ 整份下发当前配色的集合，不受桌面 factory 缓存影响，主题切换立即生效
            val items =
                RemoteViews.RemoteCollectionItems
                    .Builder()
                    .setHasStableIds(true)
                    .setViewTypeCount(2)
                    .apply {
                        data.courses.forEach { course ->
                            addItem(course.id, courseItem(context, course, palette, appWidgetId))
                        }
                        if (allEnded) {
                            addItem(FINISHED_ITEM_ID, finishedItem(context, palette))
                        }
                    }.build()
            views.setRemoteAdapter(R.id.widget_course_list, items)
        } else {
            // API 26~30 回退到 factory；Uri 带配色签名，取色变化时重建 adapter
            WidgetListDataStore.put(appWidgetId, data.courses, palette, allEnded)
            val service =
                Intent(context, WidgetListService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    setData("hyperschedule://widget/$appWidgetId/palette/${palette.signature}".toUri())
                }
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.widget_course_list, service)
        }

        views.setViewVisibility(R.id.widget_course_list, if (empty) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.widget_empty, if (empty) View.VISIBLE else View.GONE)
        if (empty) {
            views.setTextViewText(R.id.widget_empty_text, context.getString(R.string.widget_course_empty))
            views.setTextColor(R.id.widget_empty_text, palette.secondary)
            views.setTextViewTextSize(R.id.widget_empty_text, TypedValue.COMPLEX_UNIT_DIP, EMPTY_SIZE_DP)
        }

        // 自动定位到当前/下一节课
        if (!empty && data.focusIndex > 0) {
            views.setScrollPosition(R.id.widget_course_list, data.focusIndex)
        }
        return views
    }

    internal fun courseItem(
        context: Context,
        course: WidgetCourse,
        palette: WidgetPalette,
        appWidgetId: Int,
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_course_item).also {
            fillItem(context, it, course, palette, appWidgetId)
            it.setOnClickFillInIntent(R.id.widget_course_item, Intent())
        }

    internal fun finishedItem(
        context: Context,
        palette: WidgetPalette,
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_course_finished).also {
            fillFinished(it, palette)
            it.setOnClickFillInIntent(R.id.widget_finished_text, Intent())
        }

    private fun launchIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    private fun launchPending(
        context: Context,
        appWidgetId: Int,
    ): PendingIntent =
        PendingIntent.getActivity(
            context,
            appWidgetId,
            launchIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    // 集合模板必须可变，item 才能通过 fillInIntent 填充
    private fun collectionPending(
        context: Context,
        appWidgetId: Int,
    ): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getActivity(
            context,
            appWidgetId + TEMPLATE_REQUEST_CODE_OFFSET,
            launchIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
    }

    internal fun fillItem(
        context: Context,
        views: RemoteViews,
        course: WidgetCourse,
        palette: WidgetPalette,
        appWidgetId: Int,
    ) {
        val now = LocalDateTime.now()
        val ended = course.end?.let { now >= it } == true
        val ongoingEnd = course.end?.takeIf { now >= course.start && now < it }
        val titleColor = if (ended) dim(palette.title) else palette.title
        val secondaryColor = if (ended) dim(palette.secondary) else palette.secondary

        setBackground(views, R.id.widget_course_card, palette, dark = R.drawable.widget_card_dark, light = R.drawable.widget_card)
        views.setTextViewText(R.id.widget_time_start, course.startText)
        views.setTextViewText(R.id.widget_time_end, course.endText)
        views.setTextColor(R.id.widget_time_start, titleColor)
        views.setTextColor(R.id.widget_time_end, secondaryColor)
        views.setTextViewTextSize(R.id.widget_time_start, TypedValue.COMPLEX_UNIT_DIP, TIME_SIZE_DP)
        views.setTextViewTextSize(R.id.widget_time_end, TypedValue.COMPLEX_UNIT_DIP, TIME_SIZE_DP)

        views.setImageViewBitmap(R.id.widget_color, colorBarBitmap(context, if (ended) dim(course.color) else course.color))
        views.setTextViewText(R.id.widget_name, course.name)
        views.setTextColor(R.id.widget_name, titleColor)
        views.setTextViewTextSize(R.id.widget_name, TypedValue.COMPLEX_UNIT_DIP, NAME_SIZE_DP)

        val reminder = SettingsStore.get(context).state.reminder
        val preClassMinutes = if (reminder.enabled) reminder.preMinutes else ReminderSettings.Default.preMinutes
        val label: String
        val timeLabel: String?
        val highlighted: Boolean
        when {
            ended -> {
                label = STATUS_ENDED
                timeLabel = null
                highlighted = false
            }
            ongoingEnd != null -> {
                label = STATUS_ONGOING
                timeLabel = widgetRemainingLabel(Duration.between(now, ongoingEnd))
                highlighted = true
            }
            else -> {
                val from = course.start.minusMinutes(preClassMinutes.toLong())
                if (preClassMinutes > 0 && !now.isBefore(from) && now.isBefore(course.start)) {
                    label = STATUS_UPCOMING
                    timeLabel = widgetRemainingLabel(Duration.between(now, course.start))
                    highlighted = true
                } else {
                    label = STATUS_NOT_STARTED
                    timeLabel = null
                    highlighted = false
                }
            }
        }
        views.setViewVisibility(R.id.widget_card_highlight, if (highlighted) View.VISIBLE else View.GONE)
        if (highlighted) {
            views.setInt(R.id.widget_card_highlight, "setColorFilter", course.color)
        }

        val statusColor = if (highlighted) palette.accent else secondaryColor
        views.setTextViewText(R.id.widget_now, label)
        views.setTextColor(R.id.widget_now, statusColor)
        views.setTextViewTextSize(R.id.widget_now, TypedValue.COMPLEX_UNIT_DIP, NOW_SIZE_DP)
        views.setViewVisibility(R.id.widget_now, View.VISIBLE)
        if (timeLabel == null) {
            views.setViewVisibility(R.id.widget_now_time, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_now_time, View.VISIBLE)
            views.setTextViewText(R.id.widget_now_time, timeLabel)
            views.setTextColor(R.id.widget_now_time, statusColor)
            views.setTextViewTextSize(R.id.widget_now_time, TypedValue.COMPLEX_UNIT_DIP, NOW_SIZE_DP)
        }

        fillInfo(context, views, course, label, timeLabel, secondaryColor, appWidgetId)
    }

    private fun fillInfo(
        context: Context,
        views: RemoteViews,
        course: WidgetCourse,
        label: String,
        timeLabel: String?,
        color: Int,
        appWidgetId: Int,
    ) {
        views.setViewVisibility(R.id.widget_info, if (course.info.isEmpty()) View.GONE else View.VISIBLE)
        for (row in INFO_ROW_IDS.indices) {
            views.setViewVisibility(INFO_ROW_IDS[row], View.GONE)
            for (slot in 0 until 3) {
                views.setViewVisibility(INFO_ICON_IDS[row][slot], View.GONE)
                views.setViewVisibility(INFO_TEXT_IDS[row][slot], View.GONE)
            }
        }
        if (course.info.isEmpty()) return

        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val gapPx = 3f * density
        val endGapPx = 6f * density

        val infoPaint =
            Paint().apply {
                typeface = Typeface.DEFAULT
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, INFO_SIZE_SP, metrics)
            }
        val statusPaint =
            Paint().apply {
                typeface = Typeface.DEFAULT
                textSize = NOW_SIZE_DP * density
            }
        val timePaint =
            Paint().apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textSize = TIME_SIZE_DP * density
            }

        val widgetWidthDp =
            AppWidgetManager
                .getInstance(context)
                .getAppWidgetOptions(appWidgetId)
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val cardWidthPx = (widgetWidthDp - 11f - 11f) * density
        val timeWidth = maxOf(timePaint.measureText(course.startText), timePaint.measureText(course.endText))
        val statusWidth = maxOf(statusPaint.measureText(label), timeLabel?.let(statusPaint::measureText) ?: 0f)
        val fixedPx = (12f + 12f + 4f + 10f + 10f + 4f) * density
        val available = (cardWidthPx - fixedPx - timeWidth - statusWidth).coerceAtLeast(24f * density)
        val measuredScale = 1.08f

        var row = 0
        var slot = 0
        var used = 0f
        course.info.forEachIndexed { index, field ->
            val iconPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, field.iconSizeSp, metrics)
            val trailing = if (index == course.info.lastIndex) 0f else endGapPx
            val measured = infoPaint.measureText(field.text) * measuredScale
            val need = iconPx + gapPx + measured + trailing
            if (slot > 0 && used + need > available && row < INFO_ROW_IDS.lastIndex) {
                row++
                slot = 0
                used = 0f
            }
            val maxText = (available - used - iconPx - gapPx - trailing).toInt().coerceAtLeast(16)
            val iconId = INFO_ICON_IDS[row][slot]
            val textId = INFO_TEXT_IDS[row][slot]
            views.setViewVisibility(INFO_ROW_IDS[row], View.VISIBLE)
            views.setViewVisibility(iconId, View.VISIBLE)
            views.setViewVisibility(textId, View.VISIBLE)
            views.setImageViewBitmap(iconId, infoIcon(context, field.iconRes, field.iconSizeSp, color))
            views.setTextViewText(textId, field.text)
            views.setTextColor(textId, color)
            views.setTextViewTextSize(textId, TypedValue.COMPLEX_UNIT_SP, INFO_SIZE_SP)
            views.setInt(textId, "setMaxWidth", maxText)
            used += iconPx + gapPx + minOf(measured, maxText.toFloat()) + trailing
            slot++
        }
    }

    /** 小部件倒计时 */
    private fun widgetRemainingLabel(left: Duration): String {
        val minutes = ceil(left.seconds / 60.0).toInt().coerceAtLeast(1)
        val hours = minutes / 60
        return if (hours == 0) "还剩${minutes}分钟" else "剩${hours}小时${minutes % 60}分钟"
    }

    internal fun fillFinished(
        views: RemoteViews,
        palette: WidgetPalette,
    ) {
        views.setTextColor(R.id.widget_finished_text, palette.secondary)
        views.setTextViewTextSize(R.id.widget_finished_text, TypedValue.COMPLEX_UNIT_DIP, EMPTY_SIZE_DP)
    }

    private fun dim(color: Int): Int =
        Color.argb(
            (Color.alpha(color) * ENDED_ALPHA).toInt(),
            Color.red(color),
            Color.green(color),
            Color.blue(color),
        )

    private fun colorBarBitmap(
        context: Context,
        color: Int,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val width = (4 * density).toInt().coerceAtLeast(1)
        val height = (28 * density).toInt().coerceAtLeast(1)
        val bitmap = createBitmap(width, height)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
            }
        val radius = width / 2f
        Canvas(bitmap).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        return bitmap
    }

    /** vector drawable 跨进程不稳定，转成带色 bitmap 传给 RemoteViews */
    private fun infoIcon(
        context: Context,
        resId: Int,
        sizeSp: Float,
        color: Int,
    ): Bitmap {
        val size =
            TypedValue
                .applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
                .toInt()
                .coerceAtLeast(1)
        val drawable = ContextCompat.getDrawable(context, resId)!!.mutate()
        drawable.setTint(color)
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    private fun setBackground(
        views: RemoteViews,
        id: Int,
        palette: WidgetPalette,
        dark: Int,
        light: Int,
    ) {
        views.setInt(id, "setBackgroundResource", if (palette.isDark) dark else light)
        val isSurface = id == R.id.widget_container || id == android.R.id.background
        tint(views, id, if (isSurface) palette.surface else palette.card)
    }

    private fun tint(
        views: RemoteViews,
        id: Int,
        color: Int,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(color))
        }
    }
}
