package com.balsam.timetable.widget

import com.balsam.timetable.data.model.AppSettings
import com.balsam.timetable.data.model.ColorTheme
import com.balsam.timetable.data.model.Appearance
import com.balsam.timetable.data.model.HolidayCalendar
import com.balsam.timetable.data.repo.CurrentTimetable
import java.time.LocalDateTime

internal enum class WidgetKind { TODAY, WEEK, NEXT }

internal data class WidgetSnapshot(
    val now: LocalDateTime,
    val table: CurrentTimetable,
    val settings: AppSettings,
    val holidays: HolidayCalendar,
)

/** 进程只保留展示所需的数据，不长期持有全学期课程。 */
internal data class WidgetViews(
    val theme: ColorTheme = ColorTheme.PURPLE,
    val today: WidgetData? = null,
    val week: WeekData? = null,
    val next: NextClassData? = null,
    val appearance: Appearance = Appearance.SYSTEM,
)

internal inline fun widgetBatch(installed: Set<WidgetKind>, load: () -> WidgetSnapshot): WidgetViews {
    if (installed.isEmpty()) return WidgetViews()
    val snapshot = load()
    val table = snapshot.table
    return WidgetViews(
        snapshot.settings.colorTheme,
        if (WidgetKind.TODAY in installed) buildTodayData(snapshot) else null,
        if (WidgetKind.WEEK in installed) buildWeekData(snapshot) else null,
        if (WidgetKind.NEXT in installed) NextClassLogic.nextClassData(
            snapshot.now, table.semester, table.slots, table.courses, snapshot.holidays,
        ) else null,
        appearance = snapshot.settings.appearance,
    )
}
