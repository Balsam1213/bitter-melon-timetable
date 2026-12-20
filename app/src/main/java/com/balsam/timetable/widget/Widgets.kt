package com.balsam.timetable.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.balsam.timetable.Graph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicLong

/** 系统添加、周期刷新或调整大小时，Glance 可能复用已有会话，也可能重建进程。 */
abstract class TimetableWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Widgets.invalidate(context)
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        Widgets.invalidate(context)
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Widgets.invalidate(context)
    }
}

object Widgets {
    private val mutex = Mutex()
    private val revision = AtomicLong()
    private var loaded = -1L
    private val current = MutableStateFlow(WidgetViews())
    internal val views = current.asStateFlow()

    internal fun invalidate(context: Context) {
        revision.incrementAndGet()
        Graph.appScope.launch { safely { ensureLoaded(context.applicationContext) } }
    }

    internal suspend fun ensureLoaded(context: Context) = refresh(context, updateIds = false)

    suspend fun updateAll(context: Context) = refresh(context, updateIds = true)

    private suspend fun refresh(context: Context, updateIds: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val requested = revision.get()
            if (!updateIds && loaded == requested) return@withLock
            val manager = AppWidgetManager.getInstance(context)
            fun ids(receiver: Class<out GlanceAppWidgetReceiver>) =
                manager.getAppWidgetIds(ComponentName(context, receiver))
            val installed = mapOf(
                WidgetKind.TODAY to ids(TodayWidgetReceiver::class.java),
                WidgetKind.WEEK to ids(WeekWidgetReceiver::class.java),
                WidgetKind.NEXT to ids(NextClassWidgetReceiver::class.java),
            ).filterValues { it.isNotEmpty() }

            // 活跃会话直接观察 StateFlow；尚未启动的会话从同一批结果取初值。
            val result = safely {
                widgetBatch(installed.keys) {
                    val table = Graph.repository.currentTimetable()
                    val (settings, holidays) = Graph.settingsRepository.settingsWithHolidays()
                    WidgetSnapshot(LocalDateTime.now(), table, settings, holidays)
                }
            }
            current.value = result ?: WidgetViews()
            loaded = requested
            if (result != null || WidgetKind.NEXT !in installed) {
                safely { WidgetRefreshScheduler.schedule(context, result?.next?.flipAt) }
            }
            if (updateIds && installed.isNotEmpty()) notifyInstances(context, installed)
        }
    }

    private suspend fun notifyInstances(context: Context, installed: Map<WidgetKind, IntArray>) {
        val manager = GlanceAppWidgetManager(context)
        for ((kind, ids) in installed) {
            val widget: GlanceAppWidget = when (kind) {
                WidgetKind.TODAY -> TodayWidget()
                WidgetKind.WEEK -> WeekWidget()
                WidgetKind.NEXT -> NextClassWidget()
            }
            for (id in ids) safely { widget.update(context, manager.getGlanceIdBy(id)) }
        }
    }

    private inline fun <T> safely(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Timetable", "小组件刷新失败（${e.javaClass.simpleName}）")
        null
    }
}
