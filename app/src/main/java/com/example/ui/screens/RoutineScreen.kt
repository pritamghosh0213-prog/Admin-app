package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun RoutineScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    onApplyImport: (List<RoutineBatchChange>, () -> Unit) -> Unit,
    onOpenBatch: (String) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var teacherFilterId by remember { mutableStateOf("ALL") }
    var importPreview by remember { mutableStateOf<RoutineImportPreview?>(null) }

    val teacherMap = remember(snapshot.teachers) { snapshot.teachers.associateBy { it.id } }
    val teacherOptions = remember(snapshot.teachers) {
        listOf("ALL" to "All teachers") + snapshot.teachers.filter { !it.deleted }.map { it.id to it.name }
    }

    val conflicts = remember(snapshot.batches, snapshot.teachers, selectedMonth) {
        AccountingEngine.detectScheduleConflicts(snapshot.batches, snapshot.teachers, selectedMonth)
    }

    val sampleCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(RoutineCsvParser.sampleCsv().toByteArray(Charsets.UTF_8))
            } ?: error("Could not create sample file.")
        }.onSuccess {
            onFeedback("Sample routine CSV saved.", false)
        }.onFailure { err ->
            onFeedback(err.message ?: "Failed to save sample CSV.", true)
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val name = uri.toString().lowercase()
            val isXlsx = mime.contains("spreadsheet") || name.endsWith(".xlsx")
            val stream = context.contentResolver.openInputStream(uri) ?: error("Could not open file.")
            stream.use { s ->
                if (isXlsx) {
                    RoutineCsvParser.parseXlsxStream(s, snapshot.batches)
                } else {
                    val text = s.readBytes().toString(Charsets.UTF_8)
                    RoutineCsvParser.parseCsvText(text, snapshot.batches)
                }
            }
        }.onSuccess { preview ->
            importPreview = preview
        }.onFailure { err ->
            onFeedback(err.message ?: "Could not read routine file.", true)
        }
    }

    val routineByDay = remember(snapshot.batches, teacherFilterId, selectedMonth) {
        val activeBatches = snapshot.batches.filter { b ->
            !b.deleted && (b.endMonth == null || b.endMonth > selectedMonth) &&
                (teacherFilterId == "ALL" || AccountingEngine.teacherHistoryForMonth(b, selectedMonth)?.teacherId == teacherFilterId)
        }
        WEEK_DAYS.associateWith { day ->
            activeBatches.flatMap { b ->
                val tName = teacherMap[AccountingEngine.teacherHistoryForMonth(b, selectedMonth)?.teacherId]?.name ?: "Unassigned"
                b.classSlots().filter { it.day.equals(day, ignoreCase = true) }.map { slot -> Triple(b, slot, tName) }
            }.sortedBy { it.second.startTime }
        }
    }

    Scaffold(
        topBar = {
            GyanTopBar(title = "Weekly Routine", subtitle = "Auto-syncs with batches, teachers & students", onBack = onBack)
        },
        containerColor = SurfaceSoft,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SimpleDropdownField(
                    label = "Filter by teacher",
                    selectedText = teacherOptions.firstOrNull { it.first == teacherFilterId }?.second ?: "All teachers",
                    options = teacherOptions.map { it.second },
                    onSelect = { idx -> teacherFilterId = teacherOptions[idx].first },
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            importFileLauncher.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "text/plain",
                                    "*/*",
                                )
                            )
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("upload_routine_button"),
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import CSV/Excel")
                    }
                    OutlinedButton(
                        onClick = { sampleCsvLauncher.launch("gyan_mukut_routine_sample.csv") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("download_sample_routine_button"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sample")
                    }
                }
            }

            item {
                Text(
                    "Columns: Batch, Day, Start, End, Room. Accepts 17:00 or 5:00 PM, Mon or Monday. Replaces class days only for batches in the file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                )
            }

            if (conflicts.isNotEmpty()) {
                item {
                    WarningBanner(
                        conflicts.joinToString("\n") {
                            "• ${it.type} \"${it.label}\" overlap on ${it.day} (${it.timeRange}): ${it.batchAName} & ${it.batchBName}"
                        }
                    )
                }
            }

            items(WEEK_DAYS) { day ->
                val dayItems = routineByDay[day].orEmpty()
                SectionCard {
                    Text(day, style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(6.dp))
                    if (dayItems.isEmpty()) {
                        Text("No classes", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    } else {
                        dayItems.forEachIndexed { idx, (batch, slot, tName) ->
                            if (idx > 0) HorizontalDivider(color = OutlineSoft.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    TextButton(
                                        onClick = { onOpenBatch(batch.id) },
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(batch.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                    }
                                    Text(
                                        "${batch.subject} • $tName" + if (slot.room.isNotBlank()) " • ${slot.room}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                    )
                                }
                                Surface(color = GoldContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        "${FormatUtils.formatTime12Hour(slot.startTime)}–${FormatUtils.formatTime12Hour(slot.endTime)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OnGoldContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Preview Import Dialog
    importPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { importPreview = null },
            title = { Text("Routine Import Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${preview.changes.size} batch(es) will be updated • ${preview.errors.size} skipped row(s).",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaroonPrimary,
                    )
                    preview.changes.forEach { ch ->
                        Surface(color = PaidGreenContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(8.dp)) {
                                Text(ch.batch.name, style = MaterialTheme.typography.labelMedium, color = PaidGreen)
                                Text(
                                    "Replaces ${ch.oldSlots.size} slot(s) with ${ch.newSlots.size}: " +
                                        ch.newSlots.joinToString("; ") { "${it.day} ${FormatUtils.formatTime12Hour(it.startTime)}–${FormatUtils.formatTime12Hour(it.endTime)}" + if (it.room.isNotBlank()) " (${it.room})" else "" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                )
                            }
                        }
                    }
                    if (preview.errors.isNotEmpty()) {
                        Text("Rows that cannot be used:", style = MaterialTheme.typography.labelMedium, color = DueRed)
                        preview.errors.take(10).forEach { err ->
                            Surface(color = DueRedContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "Row ${err.rowNumber}: ${err.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DueRed,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = preview.changes.isNotEmpty(),
                    onClick = {
                        onApplyImport(preview.changes) { importPreview = null }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Save Changes")
                }
            },
            dismissButton = {
                TextButton(onClick = { importPreview = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            },
        )
    }
}
