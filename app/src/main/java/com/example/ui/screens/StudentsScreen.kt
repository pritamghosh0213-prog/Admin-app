package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun StudentsScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    isMainAdmin: Boolean,
    onNewAdmission: () -> Unit,
    onOpenStudent: (String) -> Unit,
    onRestoreStudent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("Active") } // Active, Due, Deleted
    var confirmRestore by remember { mutableStateOf<StudentEntity?>(null) }

    val batchMap = remember(snapshot.batches) { snapshot.batches.associateBy { it.id } }

    val studentItems = remember(snapshot, selectedMonth, searchQuery, filterMode) {
        snapshot.students
            .filter { s ->
                when (filterMode) {
                    "Deleted" -> s.deleted
                    else -> !s.deleted
                }
            }
            .map { s ->
                val due = AccountingEngine.computeStudentTotalDue(
                    s, selectedMonth, snapshot.batches, snapshot.teachers, snapshot.enrolments, snapshot.payments
                )
                val activeBatches = snapshot.enrolments
                    .filter { it.studentId == s.id && (it.endMonth == null || it.endMonth > selectedMonth) }
                    .mapNotNull { batchMap[it.batchId]?.name }
                Triple(s, due, activeBatches)
            }
            .filter { (s, due, batches) ->
                val matchesFilter = if (filterMode == "Due") due > 0 else true
                val q = searchQuery.trim().lowercase()
                val matchesSearch = q.isEmpty() ||
                    s.name.lowercase().contains(q) ||
                    s.mobile.contains(q) ||
                    s.classLevel.lowercase().contains(q) ||
                    batches.any { it.lowercase().contains(q) }
                matchesFilter && matchesSearch
            }
            .sortedBy { it.first.name.lowercase() }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SurfaceSoft,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewAdmission,
                icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                text = { Text("New admission") },
                containerColor = MaroonPrimary,
                contentColor = SurfaceWhite,
                modifier = Modifier.testTag("students_new_admission_fab"),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by student, mobile, class, or batch") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("students_search_input"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == "Active",
                    onClick = { filterMode = "Active" },
                    label = { Text("Active (${snapshot.students.count { !it.deleted }})") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = filterMode == "Due",
                    onClick = { filterMode = "Due" },
                    label = { Text("Due") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                if (isMainAdmin) {
                    FilterChip(
                        selected = filterMode == "Deleted",
                        onClick = { filterMode = "Deleted" },
                        label = { Text("Archived (${snapshot.students.count { it.deleted }})") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (studentItems.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.School,
                    title = when (filterMode) {
                        "Deleted" -> "No archived students"
                        "Due" -> "No students with dues"
                        else -> "No students yet"
                    },
                    subtitle = when (filterMode) {
                        "Deleted" -> "Deleted students stay here safely and can be restored by the main admin."
                        "Due" -> "Every active student is paid up to ${FormatUtils.formatMonthLabel(selectedMonth)}."
                        else -> "Tap New admission to add your first student."
                    },
                    actionLabel = if (filterMode == "Active") "New admission" else null,
                    onAction = if (filterMode == "Active") onNewAdmission else null,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    items(studentItems, key = { it.first.id }) { (student, due, batches) ->
                        SectionCard(onClick = { onOpenStudent(student.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(student.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                    Text(
                                        listOfNotNull(
                                            student.classLevel.takeIf { it.isNotBlank() },
                                            student.mobile,
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                    )
                                    if (batches.isNotEmpty()) {
                                        Text(
                                            batches.joinToString(", "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaroonPrimary,
                                        )
                                    } else if (student.deleted && student.deletedFromMonth != null) {
                                        Text(
                                            "Left from ${FormatUtils.formatMonthLabel(student.deletedFromMonth)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkMuted,
                                        )
                                    }
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (due > 0) {
                                        Text(
                                            FormatUtils.formatRupees(due),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = DueRed,
                                        )
                                        StatusPill(text = "Due", isPositive = false)
                                    } else if (!student.deleted) {
                                        StatusPill(text = "Paid", isPositive = true)
                                    }
                                    if (student.deleted && isMainAdmin) {
                                        TextButton(
                                            onClick = { confirmRestore = student },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text("Restore")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmRestore?.let { s ->
        ConfirmActionDialog(
            title = "Restore student?",
            message = "Restore ${s.name} to active student lists? Batches ended when archived will resume.",
            confirmLabel = "Restore",
            isDestructive = false,
            onConfirm = {
                onRestoreStudent(s.id)
                confirmRestore = null
            },
            onDismiss = { confirmRestore = null },
        )
    }
}
