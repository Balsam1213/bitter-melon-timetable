package com.balsam.timetable.ui.importflow

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.balsam.timetable.data.importer.RowMapper
import com.balsam.timetable.ui.components.DropdownPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@Composable
internal fun Templates() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var examples by rememberSaveable { mutableStateOf(true) }
    var pendingAsset by rememberSaveable { mutableStateOf("") }
    fun filename(ext: String) = (if (grid) "grid" else "list") + (if (examples) "-sample" else "") + "." + ext
    fun displayName(ext: String) = (if (grid) "周课表" else "选课清单") + (if (examples) "（示例）" else "（空白）") + "." + ext
    fun save(uri: Uri?, asset: String) {
        if (uri == null) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open("templates/$asset").use { input ->
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { input.copyTo(it) }
                    }
                }
            }
            Toast.makeText(context, if (result.isSuccess) "模板已保存" else "保存失败，请更换目录", Toast.LENGTH_SHORT).show()
        }
    }
    val csv = rememberLauncherForActivityResult(CreateDocument("text/csv")) { save(it, pendingAsset) }
    val xlsx = rememberLauncherForActivityResult(CreateDocument(XLSX)) { save(it, pendingAsset) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("预览与保存导入模板") }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("导入模板") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DropdownPicker(if (grid) "周课表" else "选课清单", listOf("选课清单", "周课表")) { grid = it == 1 }
                Text(if (grid) "按节次填入课名，可在同一格换行填写教师、地点和周次。" else "每行填写一条上课记录，周次留空时使用目标学期。")
                val sampleRows by androidx.compose.runtime.produceState<List<List<String>>>(emptyList(), grid) {
                    value = withContext(Dispatchers.IO) {
                        val asset = if (grid) "grid-sample.xlsx" else "list-sample.xlsx"
                        context.assets.open("templates/$asset").use {
                            com.balsam.timetable.data.importer.XlsxParser.parse(it.readBytes())
                        }
                    }
                }
                Column(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    sampleRows.forEachIndexed { index, cells ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            cells.forEachIndexed { col, value ->
                                Text(value, Modifier.width(if (grid && col > 0) 112.dp else 84.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        androidx.compose.material3.HorizontalDivider()
                    }
                }
                Text("左右滑动可查看所有列。示例涵盖每周、单双周和分段开课。", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(examples, { examples = it })
                    Text("下载时包含示例课程")
                }
                Button(onClick = { pendingAsset = filename("xlsx"); xlsx.launch(displayName("xlsx")) }) { Text("保存 XLSX") }
                if (!grid) OutlinedButton(onClick = { pendingAsset = filename("csv"); csv.launch(displayName("csv")) }) { Text("保存 CSV") }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("关闭") } },
    )
}

@Composable
internal fun ColumnMapping(table: ImportViewModel.Table, vm: ImportViewModel, dismiss: () -> Unit) {
    val rows = table.rows
    val detected = remember(table) { RowMapper.detect(rows) }
    var first by remember(table) { mutableStateOf((detected?.first ?: 0).coerceAtMost(rows.lastIndex)) }
    var columns by remember(table) { mutableStateOf(detected?.columns ?: RowMapper.labels.map { -1 }) }
    val samples = remember(table) { rows.take(50).mapIndexed { i, row -> "${i + 1} · " + row.joinToString(" ").take(26) } }
    val options = remember(first) {
        listOf("不使用") + List(rows.maxOf { it.size }) { i ->
            "第${i + 1}列 · " + rows[first].getOrNull(i).orEmpty().take(12)
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("对应清单列") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("从哪一行开始导入？")
                DropdownPicker(samples.getOrNull(first) ?: "第 ${first + 1} 行", samples) { first = it }
                RowMapper.labels.forEachIndexed { i, label ->
                    Text(label)
                    DropdownPicker(options[columns[i] + 1], options) { index ->
                        columns = columns.toMutableList().apply { set(i, index - 1) }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = columns[2] >= 0, onClick = {
                vm.selectSheet(table, RowMapper.Mapping(first, columns))
                dismiss()
            }) { Text("重新预览") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
}

@Composable
internal fun PageSelection(pdf: ImportViewModel.Pdf, vm: ImportViewModel) {
    var selected by remember(pdf) { mutableStateOf(setOf(0)) }
    Text("选择要识别的课表页 · 共 ${pdf.pages} 页")
    Button(enabled = selected.isNotEmpty(), onClick = { vm.selectPages(pdf, selected) }) { Text("识别所选 ${selected.size} 页") }
    for (index in 0 until pdf.pages) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(index in selected, { selected = if (it) selected + index else selected - index })
            Text("第 ${index + 1} 页")
        }
    }
}
