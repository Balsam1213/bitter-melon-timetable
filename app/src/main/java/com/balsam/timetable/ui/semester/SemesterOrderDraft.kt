package com.balsam.timetable.ui.semester

import com.balsam.timetable.data.db.Semester

internal fun rankCustomSemesters(rows: List<Semester>, order: List<Long>): List<Semester> {
    val rank = order.withIndex().associate { it.value to it.index }
    return rows.sortedWith(compareBy<Semester> { it.isArchived }
        .thenBy { rank[it.id] ?: Int.MAX_VALUE }.thenBy { it.id })
}

/** Pure, transient snapshot: open/drag/cancel never writes a preference. */
internal data class SemesterOrderDraft(private val entries: List<Item>) {
    internal data class Item(val id: Long, val archived: Boolean)

    fun ordered(rows: List<Semester>): List<Semester> {
        val rank = entries.withIndex().associate { it.value to it.index }
        return rows.sortedWith(compareBy<Semester> { it.isArchived }
            .thenBy { rank[Item(it.id, it.isArchived)] ?: Int.MAX_VALUE }.thenBy { it.id })
    }

    fun move(rows: List<Semester>, id: Long, direction: Int): SemesterOrderDraft? {
        val items = ordered(rows).toMutableList()
        val from = items.indexOfFirst { it.id == id }
        val to = from + direction
        if (from < 0 || to !in items.indices || items[from].isArchived != items[to].isArchived) return null
        items.add(to, items.removeAt(from))
        return begin(items)
    }

    companion object {
        fun begin(rows: List<Semester>, savedOrder: List<Long> = emptyList()): SemesterOrderDraft {
            val initial = if (savedOrder.isEmpty()) rows.sortedBy { it.isArchived } else rankCustomSemesters(rows, savedOrder)
            return SemesterOrderDraft(initial.map { Item(it.id, it.isArchived) })
        }
    }
}
