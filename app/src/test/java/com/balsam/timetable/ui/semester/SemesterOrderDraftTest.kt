package com.balsam.timetable.ui.semester

import com.balsam.timetable.data.db.Semester
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SemesterOrderDraftTest {
    private fun semester(id: Long, archived: Boolean = false) =
        Semester(id, "学期$id", "2026-09-07", 16, isArchived = archived)

    @Test
    fun draftMovesOnlyInsideGroupsAndCanBeAbandoned() {
        val rows = listOf(semester(3), semester(2), semester(1, true))
        val original = SemesterOrderDraft.begin(rows)
        val edited = checkNotNull(original.move(rows, 3, 1))
        assertEquals(listOf(2L, 3L, 1L), edited.ordered(rows).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), original.ordered(rows).map { it.id })
        assertNull(edited.move(rows, 3, 1))
        assertNull(edited.move(rows, 1, -1))
    }

    @Test
    fun reconcileDropsDeletedItemsAndAppendsNewOrTransferredRowsInsideGroups() {
        val rows = listOf(semester(3), semester(2), semester(1, true), semester(4, true))
        val draft = SemesterOrderDraft.begin(rows)
        val latest = listOf(semester(5), semester(4), semester(2), semester(1, true))
        assertEquals(listOf(2L, 4L, 5L, 1L), draft.ordered(latest).map { it.id })
    }

    @Test
    fun previouslyConfirmedCustomOrderIsRestoredWhenEditingAgain() {
        val rows = listOf(semester(5), semester(3), semester(2), semester(1, true))
        val draft = SemesterOrderDraft.begin(rows, listOf(2L, 3L, 1L))
        assertEquals(listOf(2L, 3L, 5L, 1L), draft.ordered(rows).map { it.id })
    }
}
