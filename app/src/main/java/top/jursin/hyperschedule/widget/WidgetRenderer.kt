package top.jursin.hyperschedule.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import top.jursin.hyperschedule.MainActivity
import top.jursin.hyperschedule.R
import java.time.LocalDateTime

/** ListView + 固定高度 item */
internal object WidgetRenderer {
    internal const val FINISHED_ITEM_ID = Long.MAX_VALUE

    private const val DATE_SIZE_DP = 14f
    private const val WEEK_SIZE_DP = 14f
    internal const val EMPTY_SIZE_DP = 13f
    private const val TEMPLATE_REQUEST_CODE_OFFSET = 100_000

    private val CLICK_IDS =
        intArrayOf(
            android.R.id.background,
            R.id.widget_header,
            R.id.widget_empty,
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
                            addItem(course.id, WidgetItemRenderer.courseItem(context, course, palette, appWidgetId))
                        }
                        if (allEnded) {
                            addItem(FINISHED_ITEM_ID, WidgetItemRenderer.finishedItem(context, palette))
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

    internal fun setBackground(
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
