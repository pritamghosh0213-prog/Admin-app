package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
fun ReceiveFeesScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    onMonthChange: (String) -> Unit,
    onMarkFeesPaid: (enrolmentIds: List<String>, month: String, date: String, method: String, ref: String) -> Unit,
    onReverseFee: (enrolmentId: String, month: String) -> Unit,
    onMarkAdmissionPaid: (enrolmentId: String, date: String, method: String, ref: String) -> Unit,
    onReverseAdmission: (enrolmentId: String) -> Unit,
    onOpenStudent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var batchFilterId by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }

    var payTargetRows by remember { mutableStateOf<List<FeeChargeRow>?>(null) }
    var reverseTargetRow by remember { mutableStateOf<FeeChargeRow?>(null) }
    var payAdmissionTarget by remember { mutableStateOf<Triple<EnrolmentEntity, StudentEntity, BatchEntity>?>(null) }
    var reverseAdmissionTarget by remember { mutableStateOf<Triple<EnrolmentEntity, StudentEntity, BatchEntity>?>(null) }

    val allMonthRows = remember(snapshot, selectedMonth) {
        AccountingEngine.buildFeeRowsForMonth(
            selectedMonth, snapshot.students, snapshot.teachers,
            snapshot.batches, snapshot.enrolments, snapshot.payments
        )
    }

    val unpaidAdmissions = remember(snapshot, selectedMonth) {
        AccountingEngine.unpaidAdmissionsVisibleForMonth(
            selectedMonth, snapshot.students, snapshot.batches, snapshot.enrolments
        )
    }

    val paidAdmissionsThisMonth = remember(snapshot, selectedMonth) {
        val sMap = snapshot.students.associateBy { it.id }
        val bMap = snapshot.batches.associateBy { it.id }
        snapshot.enrolments
            .filter { it.admissionFee > 0 && it.admissionFeePaid && it.admissionFeePaidMonth == selectedMonth }
            .mapNotNull { enr ->
                val s = sMap[enr.studentId] ?: return@mapNotNull null
                val b = bMap[enr.batchId] ?: return@mapNotNull null
                Triple(enr, s, b)
            }
    }

    val totalReceived = allMonthRows.filter { it.paid }.sumOf { it.fee }
    val totalDue = allMonthRows.filter { !it.paid }.sumOf { it.fee }

    val batchOptions = remember(snapshot.batches) {
        listOf("ALL" to "All batches") + snapshot.batches.filter { !it.deleted }.map { it.id to it.name }
    }

    val filteredRows = remember(allMonthRows, batchFilterId, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allMonthRows.filter { row ->
            (batchFilterId == "ALL" || row.batch.id == batchFilterId) &&
                (q.isEmpty() || row.student.name.lowercase().contains(q) || row.student.mobile.contains(q) || row.batch.name.lowercase().contains(q))
        }
    }

    val groupedByStudent = remember(filteredRows) {
        filteredRows.groupBy { it.student.id }.values.toList()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(SurfaceSoft),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            YearMonthPickerRow(selectedMonth = selectedMonth, onMonthSelected = onMonthChange)
        }

        // Totals Card
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = PaidGreenContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Received", style = MaterialTheme.typography.labelSmall, color = PaidGreen)
                        Text(FormatUtils.formatRupees(totalReceived), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PaidGreen)
                    }
                }
                Surface(
                    color = DueRedContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Still due", style = MaterialTheme.typography.labelSmall, color = DueRed)
                        Text(FormatUtils.formatRupees(totalDue), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = DueRed)
                    }
                }
            }
        }

        // Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SimpleDropdownField(
                    label = "Filter by batch",
                    selectedText = batchOptions.firstOrNull { it.first == batchFilterId }?.second ?: "All batches",
                    options = batchOptions.map { it.second },
                    onSelect = { idx -> batchFilterId = batchOptions[idx].first },
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search student name or mobile") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fees_search_input"),
                )
            }
        }

        // Unpaid Admission Fees Section
        if (unpaidAdmissions.isNotEmpty() || paidAdmissionsThisMonth.isNotEmpty()) {
            item {
                Text("Admission Fees", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
            }
            items(unpaidAdmissions, key = { "adm_unpaid_${it.first.id}" }) { item ->
                val (enr, student, batch) = item
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${student.name} — Admission Fee", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text("${batch.name} • ${FormatUtils.formatRupees(enr.admissionFee)}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(text = "Due", isPositive = false)
                            Button(
                                onClick = { payAdmissionTarget = item },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Yes")
                            }
                        }
                    }
                }
            }
            items(paidAdmissionsThisMonth, key = { "adm_paid_${it.first.id}" }) { item ->
                val (enr, student, batch) = item
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${student.name} — Admission Fee", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(
                                "${batch.name} • ${FormatUtils.formatRupees(enr.admissionFee)} • ${enr.admissionFeePaidDate ?: ""} (${enr.admissionFeeMethod ?: ""})",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(text = "Paid", isPositive = true)
                            OutlinedButton(
                                onClick = { reverseAdmissionTarget = item },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DueRed),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("No")
                            }
                        }
                    }
                }
            }
        }

        // Monthly Fees
        item {
            Text(
                "Monthly Fees • ${FormatUtils.formatMonthLabel(selectedMonth)}",
                style = MaterialTheme.typography.titleMedium,
                color = InkPrimary,
            )
        }

        if (groupedByStudent.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Filled.Payments,
                    title = "No fees for this month",
                    subtitle = "No students are enrolled for ${FormatUtils.formatMonthLabel(selectedMonth)} matching your filter.",
                )
            }
        } else {
            items(groupedByStudent, key = { it.first().student.id }) { studentRows ->
                val student = studentRows.first().student
                val unpaidRows = studentRows.filter { !it.paid }

                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            TextButton(
                                onClick = { onOpenStudent(student.id) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(student.name, style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                            }
                            Text(student.mobile, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                        if (unpaidRows.size > 1) {
                            Button(
                                onClick = { payTargetRows = unpaidRows },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = OnGoldContainer),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pay all (${unpaidRows.size})")
                            }
                        }
                    }

                    HorizontalDivider(color = OutlineSoft, modifier = Modifier.padding(vertical = 6.dp))

                    studentRows.forEachIndexed { idx, row ->
                        if (idx > 0) HorizontalDivider(color = OutlineSoft.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.batch.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                    Text("Teacher: ${row.teacherName}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                }
                                StatusPill(text = if (row.paid) "Paid" else "Due", isPositive = row.paid)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Fee: ${FormatUtils.formatRupees(row.fee)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (row.isFixedSalaryBatch) "Teacher: Fixed" else "Teacher: ${FormatUtils.formatRupees(row.teacherAmount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary,
                                )
                                Text("Inst: ${FormatUtils.formatRupees(row.instituteAmount)}", style = MaterialTheme.typography.bodySmall, color = MaroonPrimary)
                            }
                            if (row.paid && !row.paidDate.isNullOrBlank()) {
                                Text(
                                    "Received ${row.paidDate} • ${row.method ?: "UPI"}" +
                                        if (!row.reference.isNullOrBlank()) " • Ref: ${row.reference}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PaidGreen,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Payment done:", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                Spacer(Modifier.width(8.dp))
                                if (!row.paid) {
                                    Button(
                                        onClick = { payTargetRows = listOf(row) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("fee_yes_${row.enrolment.id}"),
                                    ) { Text("Yes") }
                                } else {
                                    OutlinedButton(
                                        onClick = { reverseTargetRow = row },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DueRed),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("fee_no_${row.enrolment.id}"),
                                    ) { Text("No") }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    payTargetRows?.let { rows ->
        val total = rows.sumOf { it.fee }
        val desc = rows.joinToString(", ") { "${it.batch.name} (${FormatUtils.formatRupees(it.fee)})" }
        PaymentEntryDialog(
            title = if (rows.size == 1) "Mark Fee Paid" else "Mark ${rows.size} Fees Paid",
            amountLabel = "${rows.first().student.name} • Total ${FormatUtils.formatRupees(total)}",
            noteText = "For ${FormatUtils.formatMonthLabel(selectedMonth)}: $desc. A snapshot of fee, teacher, and teacher's amount is saved.",
            onConfirm = { date, method, ref ->
                onMarkFeesPaid(rows.map { it.enrolment.id }, selectedMonth, date, method, ref)
                payTargetRows = null
            },
            onDismiss = { payTargetRows = null },
        )
    }

    reverseTargetRow?.let { row ->
        ConfirmActionDialog(
            title = "Reverse payment?",
            message = "Mark ${row.student.name}'s ${FormatUtils.formatMonthLabel(selectedMonth)} fee for ${row.batch.name} (${FormatUtils.formatRupees(row.fee)}) as NOT paid?",
            confirmLabel = "Reverse to No",
            isDestructive = true,
            onConfirm = {
                onReverseFee(row.enrolment.id, selectedMonth)
                reverseTargetRow = null
            },
            onDismiss = { reverseTargetRow = null },
        )
    }

    payAdmissionTarget?.let { (enr, student, batch) ->
        PaymentEntryDialog(
            title = "Mark Admission Fee Paid",
            amountLabel = "${student.name} • ${batch.name} • ${FormatUtils.formatRupees(enr.admissionFee)}",
            noteText = "Admission fee belongs to the month it is received and goes 100% to the institute.",
            onConfirm = { date, method, ref ->
                onMarkAdmissionPaid(enr.id, date, method, ref)
                payAdmissionTarget = null
            },
            onDismiss = { payAdmissionTarget = null },
        )
    }

    reverseAdmissionTarget?.let { (enr, student, batch) ->
        ConfirmActionDialog(
            title = "Reverse admission fee?",
            message = "Mark ${student.name}'s admission fee for ${batch.name} (${FormatUtils.formatRupees(enr.admissionFee)}) as unpaid?",
            confirmLabel = "Reverse",
            isDestructive = true,
            onConfirm = {
                onReverseAdmission(enr.id)
                reverseAdmissionTarget = null
            },
            onDismiss = { reverseAdmissionTarget = null },
        )
    }
}
