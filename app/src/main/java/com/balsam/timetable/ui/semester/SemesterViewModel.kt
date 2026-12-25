package com.balsam.timetable.ui.semester

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.balsam.timetable.Graph
import com.balsam.timetable.data.db.Semester
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SemesterViewModel : ViewModel() {
    private val repo = Graph.repository

    private val settings = Graph.settingsRepository
    private val orderWrite = Mutex()
    data class Listing(val mode: String, val order: List<Long>, val items: List<Semester>)

    val listing: StateFlow<Listing?> = combine(repo.semesters(), settings.semesterOrder) { rows, (mode, order) ->
        val ranked = when (mode) {
            "开学日期从新到旧" -> rows.sortedByDescending { it.startDate }
            "开学日期从旧到新" -> rows.sortedBy { it.startDate }
            "自定义" -> rankCustomSemesters(rows, order)
            else -> rows
        }
        Listing(mode.ifBlank { "最近创建" }, order, ranked.sortedBy { it.isArchived })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun sort(mode: String) {
        require(mode != "自定义") { "自定义排序必须通过确认操作保存" }
        viewModelScope.launch {
            orderWrite.withLock {
                val (_, ids) = settings.semesterOrder.first()
                settings.saveSemesterOrder(mode, ids)
            }
        }
    }

    internal fun confirmOrder(draft: SemesterOrderDraft, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                orderWrite.withLock {
                    // Commit against current rows, never stale Semester objects or deleted IDs.
                    val ids = draft.ordered(repo.semesters().first()).map { it.id }
                    settings.saveSemesterOrder("自定义", ids)
                    // Avoid briefly reverting to the previous displayed order while DataStore emits.
                    withTimeoutOrNull(1_000L) { listing.first { it?.mode == "自定义" && it.order == ids } }
                }
                onComplete(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onComplete(false)
            }
        }
    }

    fun create(name: String, startDate: String, totalWeeks: Int, copySlotsFrom: Long?, onCreated: () -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createSemester(
                name = name.trim(),
                startDate = startDate,
                totalWeeks = totalWeeks.coerceIn(1, 40),
                copySlotsFrom = copySlotsFrom,
                setCurrent = true,
            )
            onCreated()
        }
    }

    fun update(s: Semester, name: String, startDate: String, totalWeeks: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.updateSemester(
                s.copy(name = name.trim(), startDate = startDate, totalWeeks = totalWeeks.coerceIn(1, 40))
            )
        }
    }

    fun setCurrent(id: Long) = viewModelScope.launch { repo.setCurrentSemester(id) }
    fun setArchived(id: Long, archived: Boolean) = viewModelScope.launch {
        orderWrite.withLock {
            val (mode, order) = settings.semesterOrder.first()
            repo.setArchived(id, archived)
            if (order.isNotEmpty()) {
                val ids = repo.semesters().first().sortedBy { it.id }.map { it.id }
                val retained = order.filter { it in ids }.filterNot { it == id }
                val complete = retained + ids.filterNot { it == id || it in retained }
                // A group transfer appends the moved item to the new group's end.
                settings.saveSemesterOrder(mode, complete + id)
            }
        }
    }
    fun delete(id: Long) = viewModelScope.launch { repo.deleteSemester(id) }
}
