package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun StudentProfileScreen(
    studentId: String,
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    isMainAdmin: Boolean,
    onBack: () -> Unit,
    onUpdateProfile: (
        name: String, father: String, mother: String, mobile: String, wa: String,
        waSame: Boolean, classLevel: String, school: String, address: String,
        dob: String, subjectsWanted: String, onDone: () -> Unit,
    ) -> Unit,
    onAddToBatch: (draft: AdmissionBatchDraft, onDone: () -> Unit) -> Unit,
    onEditPayment: (enrolmentId: String, fromMonth: String, fee: Int, teacherAmt: Int, onDone: () -> Unit) -> Unit,
    onLeaveBatch: (enrolmentId: String, leaveMonth: String, onDone: () -> Unit) -> Unit,
    onDeleteStudent: (leaveMonth: String, onDone: () -> Unit) -> Unit,
    onRestoreStudent: () -> Unit,
    onOpenBatch: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    val student = snapshot.students.firstOrNull { it.id == studentId }
    if (student == null) {
        Scaffold(topBar = { GyanTopBar(title = "Student", onBack = onBack) }) { p ->
            Box(Modifier.padding(p).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Student not found.")
            }
        }
        return
    }

    val batchMap = remember(snapshot.batches) { snapshot.batches.associateBy { it.id } }
    val teacherMap = remember(snapshot.teachers) { snapshot.teachers.associateBy { it.id } }
    val enrolments = remember(snapshot.enrolments, studentId) {
        snapshot.enrolments.filter { it.studentId == studentId }.sortedByDescending { it.startMonth }
    }
    val totalDue = remember(snapshot, student, selectedMonth) {
        AccountingEngine.computeStudentTotalDue(
            student, selectedMonth, snapshot.batches, snapshot.teachers, snapshot.enrolments, snapshot.payments
        )
    }

    // Routine from all active batches
    val weeklySlots = remember(enrolments, batchMap, selectedMonth) {
        enrolments
            .filter { it.endMonth == null || it.endMonth > selectedMonth }
            .flatMap { enr ->
                val b = batchMap[enr.batchId] ?: return@flatMap emptyList()
                b.classSlots().map { slot -> b to slot }
            }
            .sortedWith(compareBy({ WEEK_DAYS.indexOf(it.second.day) }, { it.second.startTime }))
    }

    // Month-by-month fee record
    val feeHistoryRows = remember(enrolments, snapshot.payments, batchMap, selectedMonth) {
        val paymentMap = snapshot.payments.filter { it.studentId == studentId }.associateBy { it.id }
        buildList {
            for (enr in enrolments) {
                val b = batchMap[enr.batchId] ?: continue
                val endInc = listOfNotNull(
                    enr.endMonth?.let { FormatUtils.prevMonth(it) },
                    b.endMonth?.let { FormatUtils.prevMonth(it) },
                    selectedMonth,
                ).minOrNull() ?: selectedMonth
                for (m in FormatUtils.monthsRangeInclusive(enr.startMonth, endInc)) {
                    val p = paymentMap[paymentDocId(enr.id, m)]
                    if (p?.paid == true) {
                        add(Triple(m, b.name, p.amount to true))
                    } else if (AccountingEngine.isEnrolmentActiveInMonth(enr, b, m)) {
                        val fh = AccountingEngine.feeHistoryForMonth(enr, m)
                        add(Triple(m, b.name, (fh?.fee ?: b.defaultFee) to false))
                    }
                }
            }
        }.sortedWith(compareByDescending<Triple<String, String, Pair<Int, Boolean>>> { it.first }.thenBy { it.second })
    }

    var showEditProfile by remember { mutableStateOf(false) }
    var showAddBatch by remember { mutableStateOf(false) }
    var editFeeTarget by remember { mutableStateOf<EnrolmentEntity?>(null) }
    var leaveBatchTarget by remember { mutableStateOf<EnrolmentEntity?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            GyanTopBar(
                title = student.name,
                subtitle = if (student.deleted) "Archived Student" else student.classLevel.ifBlank { "Student Profile" },
                onBack = onBack,
                actions = {
                    if (!student.deleted) {
                        IconButton(onClick = { showEditProfile = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit profile")
                        }
                        if (isMainAdmin) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete student")
                            }
                        }
                    } else if (isMainAdmin) {
                        TextButton(onClick = onRestoreStudent) {
                            Text("Restore", color = GoldAccent)
                        }
                    }
                },
            )
        },
        containerColor = SurfaceSoft,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Summary Due Banner
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Total Due (up to ${FormatUtils.formatMonthLabel(selectedMonth)})", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            Text(
                                FormatUtils.formatRupees(totalDue),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (totalDue > 0) DueRed else PaidGreen,
                            )
                        }
                        StatusPill(text = if (totalDue > 0) "Due" else "Paid", isPositive = totalDue == 0)
                    }
                }
            }

            // Personal Details
            item {
                SectionCard {
                    Text("Personal Details", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("Mobile", student.mobile)
                    if (student.whatsapp.isNotBlank()) KeyValueRow("WhatsApp", student.whatsapp)
                    if (student.fatherName.isNotBlank()) KeyValueRow("Father", student.fatherName)
                    if (student.motherName.isNotBlank()) KeyValueRow("Mother", student.motherName)
                    if (student.classLevel.isNotBlank()) KeyValueRow("Class", student.classLevel)
                    if (student.schoolOrCollege.isNotBlank()) KeyValueRow("School/College", student.schoolOrCollege)
                    if (student.dob.isNotBlank()) KeyValueRow("DOB", student.dob)
                    if (student.subjectsWanted.isNotBlank()) KeyValueRow("Subjects wanted", student.subjectsWanted)
                    if (student.address.isNotBlank()) KeyValueRow("Address", student.address)
                    KeyValueRow("Admission date", student.admissionDate)
                }
            }

            // Batches Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Batches (${enrolments.size})", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    if (!student.deleted) {
                        OutlinedButton(
                            onClick = { showAddBatch = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add to batch")
                        }
                    }
                }
            }

            items(enrolments, key = { it.id }) { enr ->
                val batch = batchMap[enr.batchId]
                val isEnded = enr.endMonth != null && enr.endMonth <= selectedMonth
                val fh = AccountingEngine.feeHistoryForMonth(enr, selectedMonth) ?: enr.feeHistory().lastOrNull()
                val bh = batch?.let { AccountingEngine.teacherHistoryForMonth(it, selectedMonth) }
                val teacherName = teacherMap[bh?.teacherId]?.name ?: "Teacher"

                SectionCard(onClick = { batch?.let { onOpenBatch(it.id) } }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(batch?.name ?: "Batch", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text("${batch?.subject ?: ""} • $teacherName", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            Text(
                                "From ${FormatUtils.formatMonthLabel(enr.startMonth)}" +
                                    (enr.endMonth?.let { " • Ends ${FormatUtils.formatMonthLabel(it)}" } ?: " • Present"),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isEnded) InkMuted else MaroonPrimary,
                            )
                        }
                        Surface(
                            color = if (isEnded) SurfaceVariantSoft else PaidGreenContainer,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                if (isEnded) "Earlier" else "Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isEnded) InkSecondary else PaidGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (fh != null) {
                        Spacer(Modifier.height(6.dp))
                        KeyValueRow("Monthly fee", FormatUtils.formatRupees(fh.fee))
                        KeyValueRow("Teacher share", if (bh?.payType == PAY_TYPE_FIXED) "Fixed salary batch" else FormatUtils.formatRupees(fh.teacherAmount))
                    }
                    if (enr.admissionFee > 0) {
                        KeyValueRow(
                            "Admission fee",
                            "${FormatUtils.formatRupees(enr.admissionFee)} (${if (enr.admissionFeePaid) "Paid" else "Due"})",
                            valueColor = if (enr.admissionFeePaid) PaidGreen else DueRed,
                        )
                    }
                    if (!student.deleted) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { editFeeTarget = enr },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("Edit payment")
                            }
                            if (enr.endMonth == null) {
                                OutlinedButton(
                                    onClick = { leaveBatchTarget = enr },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DueRed),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                ) {
                                    Text("Leave batch")
                                }
                            }
                        }
                    }
                }
            }

            // Weekly Class Days
            if (weeklySlots.isNotEmpty()) {
                item {
                    SectionCard {
                        Text("Weekly Class Days", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                        Spacer(Modifier.height(6.dp))
                        weeklySlots.forEach { (b, slot) ->
                            KeyValueRow(
                                label = "${slot.day} • ${b.name}",
                                value = "${FormatUtils.formatTime12Hour(slot.startTime)}–${FormatUtils.formatTime12Hour(slot.endTime)}" +
                                    if (slot.room.isNotBlank()) " (${slot.room})" else "",
                            )
                        }
                    }
                }
            }

            // Month-by-month fee record
            item {
                Text("Month-by-Month Fee Record", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            }
            if (feeHistoryRows.isEmpty()) {
                item {
                    SectionCard {
                        Text("No monthly fees charged yet.", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    }
                }
            } else {
                items(feeHistoryRows) { (m, bName, amtPaid) ->
                    val (amt, isPaid) = amtPaid
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(FormatUtils.formatMonthLabel(m), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                Text(bName, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    FormatUtils.formatRupees(amt),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPaid) PaidGreen else DueRed,
                                )
                                StatusPill(text = if (isPaid) "Paid" else "Due", isPositive = isPaid)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showEditProfile) {
        EditStudentDialog(
            student = student,
            onSave = { n, f, m, mob, wa, same, cls, sch, addr, dob, subj ->
                onUpdateProfile(n, f, m, mob, wa, same, cls, sch, addr, dob, subj) { showEditProfile = false }
            },
            onDismiss = { showEditProfile = false },
        )
    }

    if (showAddBatch) {
        val activeEnrolledIds = enrolments.filter { it.endMonth == null }.map { it.batchId }.toSet()
        val available = snapshot.batches.filter { !it.deleted && it.id !in activeEnrolledIds }
        AddStudentToBatchDialog(
            batches = available,
            defaultMonth = selectedMonth,
            onSave = { draft -> onAddToBatch(draft) { showAddBatch = false } },
            onDismiss = { showAddBatch = false },
        )
    }

    editFeeTarget?.let { enr ->
        val latest = enr.feeHistory().lastOrNull()
        EditEnrolmentFeeDialog(
            batchName = batchMap[enr.batchId]?.name ?: "Batch",
            initialFee = latest?.fee ?: 0,
            initialTeacherAmt = latest?.teacherAmount ?: 0,
            initialMonth = selectedMonth,
            onSave = { fromM, fee, tAmt ->
                onEditPayment(enr.id, fromM, fee, tAmt) { editFeeTarget = null }
            },
            onDismiss = { editFeeTarget = null },
        )
    }

    leaveBatchTarget?.let { enr ->
        MonthActionDialog(
            title = "Leave ${batchMap[enr.batchId]?.name ?: "batch"}?",
            description = "Choose the first month the student is NOT charged. Earlier unpaid months stay due.",
            initialMonth = FormatUtils.nextMonth(selectedMonth),
            confirmLabel = "Leave batch",
            isDestructive = true,
            onConfirm = { m -> onLeaveBatch(enr.id, m) { leaveBatchTarget = null } },
            onDismiss = { leaveBatchTarget = null },
        )
    }

    if (showDeleteDialog) {
        MonthActionDialog(
            title = "Delete ${student.name}?",
            description = "Hides the student from lists and ends all active batches from the chosen month. Past payments stay in accounts. Main admin can restore later.",
            initialMonth = selectedMonth,
            confirmLabel = "Delete student",
            isDestructive = true,
            onConfirm = { m -> onDeleteStudent(m) { showDeleteDialog = false; onBack() } },
            onDismiss = { showDeleteDialog = false },
        )
    }
}

@Composable
private fun EditStudentDialog(
    student: StudentEntity,
    onSave: (String, String, String, String, String, Boolean, String, String, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(student.name) }
    var father by remember { mutableStateOf(student.fatherName) }
    var mother by remember { mutableStateOf(student.motherName) }
    var mobile by remember { mutableStateOf(student.mobile) }
    var wa by remember { mutableStateOf(student.whatsapp) }
    var same by remember { mutableStateOf(student.whatsappSameAsMobile) }
    var cls by remember { mutableStateOf(student.classLevel) }
    var sch by remember { mutableStateOf(student.schoolOrCollege) }
    var addr by remember { mutableStateOf(student.address) }
    var dob by remember { mutableStateOf(student.dob) }
    var subj by remember { mutableStateOf(student.subjectsWanted) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name *") }, singleLine = true)
                OutlinedTextField(father, { father = it }, label = { Text("Father's name") }, singleLine = true)
                OutlinedTextField(mother, { mother = it }, label = { Text("Mother's name") }, singleLine = true)
                OutlinedTextField(mobile, { mobile = it.filter(Char::isDigit).take(10) }, label = { Text("Mobile *") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(same, { same = it })
                    Text("WhatsApp same as mobile", style = MaterialTheme.typography.bodySmall)
                }
                if (!same) OutlinedTextField(wa, { wa = it.filter(Char::isDigit).take(10) }, label = { Text("WhatsApp") }, singleLine = true)
                OutlinedTextField(cls, { cls = it }, label = { Text("Class") }, singleLine = true)
                OutlinedTextField(sch, { sch = it }, label = { Text("School / College") }, singleLine = true)
                OutlinedTextField(dob, { dob = it }, label = { Text("DOB") }, singleLine = true)
                OutlinedTextField(subj, { subj = it }, label = { Text("Subjects wanted") }, singleLine = true)
                OutlinedTextField(addr, { addr = it }, label = { Text("Address") })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, father, mother, mobile, wa, same, cls, sch, addr, dob, subj) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } },
    )
}

@Composable
private fun AddStudentToBatchDialog(
    batches: List<BatchEntity>,
    defaultMonth: String,
    onSave: (AdmissionBatchDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    if (batches.isEmpty()) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("No batches available") },
            text = { Text("This student is already enrolled in every running batch.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        )
        return
    }
    var selected by remember { mutableStateOf(batches.first()) }
    var fee by remember { mutableStateOf(selected.defaultFee.toString()) }
    var tAmt by remember { mutableStateOf(selected.defaultTeacherAmount.toString()) }
    var admFee by remember { mutableStateOf(selected.defaultAdmissionFee.toString()) }
    var admPaid by remember { mutableStateOf(false) }
    var startMonth by remember { mutableStateOf(defaultMonth) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to a Batch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SimpleDropdownField(
                    label = "Batch",
                    selectedText = "${selected.name} (${selected.subject})",
                    options = batches.map { "${it.name} (${it.subject})" },
                    onSelect = { idx ->
                        val b = batches[idx]
                        selected = b
                        fee = b.defaultFee.toString()
                        tAmt = b.defaultTeacherAmount.toString()
                        admFee = b.defaultAdmissionFee.toString()
                    },
                )
                OutlinedTextField(fee, { fee = it.filter(Char::isDigit) }, label = { Text("Monthly fee (₹)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(tAmt, { tAmt = it.filter(Char::isDigit) }, label = { Text("Teacher's amount (₹)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(admFee, { admFee = it.filter(Char::isDigit) }, label = { Text("Admission fee (₹)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(admPaid, { admPaid = it })
                    Text("Admission fee paid now", style = MaterialTheme.typography.bodySmall)
                }
                YearMonthPickerRow(selectedMonth = startMonth, onMonthSelected = { startMonth = it })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        AdmissionBatchDraft(
                            batchId = selected.id,
                            monthlyFee = fee.toIntOrNull() ?: 0,
                            teacherAmount = tAmt.toIntOrNull() ?: 0,
                            admissionFee = admFee.toIntOrNull() ?: 0,
                            admissionFeePaid = admPaid,
                            startMonth = startMonth,
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } },
    )
}

@Composable
private fun EditEnrolmentFeeDialog(
    batchName: String,
    initialFee: Int,
    initialTeacherAmt: Int,
    initialMonth: String,
    onSave: (String, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var fee by remember { mutableStateOf(initialFee.toString()) }
    var tAmt by remember { mutableStateOf(initialTeacherAmt.toString()) }
    var fromMonth by remember { mutableStateOf(initialMonth) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Payment • $batchName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Earlier months and paid snapshots will not change.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                YearMonthPickerRow(selectedMonth = fromMonth, onMonthSelected = { fromMonth = it })
                OutlinedTextField(fee, { fee = it.filter(Char::isDigit) }, label = { Text("Monthly fee (₹)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(tAmt, { tAmt = it.filter(Char::isDigit) }, label = { Text("Teacher's amount (₹)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                val inst = (fee.toIntOrNull() ?: 0) - (tAmt.toIntOrNull() ?: 0)
                Text("Institute's amount: ${FormatUtils.formatRupees(inst)}", style = MaterialTheme.typography.labelMedium, color = if (inst < 0) DueRed else MaroonPrimary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(fromMonth, fee.toIntOrNull() ?: 0, tAmt.toIntOrNull() ?: 0) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } },
    )
}

@Composable
fun MonthActionDialog(
    title: String,
    description: String,
    initialMonth: String,
    confirmLabel: String,
    isDestructive: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosenMonth by remember { mutableStateOf(initialMonth) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                YearMonthPickerRow(selectedMonth = chosenMonth, onMonthSelected = { chosenMonth = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(chosenMonth) },
                colors = ButtonDefaults.buttonColors(containerColor = if (isDestructive) DueRed else MaroonPrimary),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } },
    )
}
