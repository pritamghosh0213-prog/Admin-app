package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun BatchesListScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    isMainAdmin: Boolean,
    onAddBatch: () -> Unit,
    onOpenBatch: (String) -> Unit,
    onRestoreBatch: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var showArchived by remember { mutableStateOf(false) }

    val teacherMap = remember(snapshot.teachers) { snapshot.teachers.associateBy { it.id } }
    val batches = remember(snapshot.batches, showArchived) {
        snapshot.batches.filter { if (showArchived) it.deleted else !it.deleted }
            .sortedBy { it.name.lowercase() }
    }
    val conflicts = remember(snapshot.batches, snapshot.teachers, selectedMonth) {
        AccountingEngine.detectScheduleConflicts(snapshot.batches, snapshot.teachers, selectedMonth)
    }

    Scaffold(
        topBar = {
            GyanTopBar(title = "Batches", subtitle = "${batches.size} shown", onBack = onBack)
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddBatch,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add batch") },
                containerColor = MaroonPrimary,
                contentColor = SurfaceWhite,
                modifier = Modifier.testTag("add_batch_fab"),
            )
        },
        containerColor = SurfaceSoft,
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isMainAdmin) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showArchived,
                        onClick = { showArchived = false },
                        label = { Text("Active (${snapshot.batches.count { !it.deleted }})") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = showArchived,
                        onClick = { showArchived = true },
                        label = { Text("Archived (${snapshot.batches.count { it.deleted }})") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }

            if (conflicts.isNotEmpty() && !showArchived) {
                WarningBanner("Overlap warning: ${conflicts.first().type} \"${conflicts.first().label}\" clashes on ${conflicts.first().day} (${conflicts.first().batchAName} & ${conflicts.first().batchBName}).")
            }

            if (batches.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Groups,
                    title = if (showArchived) "No archived batches" else "No batches yet",
                    subtitle = if (showArchived) "Ended batches stay here and past payments remain safe." else "Create a batch with one subject, one teacher, and fee rules.",
                    actionLabel = if (!showArchived) "Add batch" else null,
                    onAction = if (!showArchived) onAddBatch else null,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    items(batches, key = { it.id }) { b ->
                        val hist = AccountingEngine.teacherHistoryForMonth(b, selectedMonth)
                        val tName = teacherMap[hist?.teacherId]?.name ?: "Unassigned"
                        val studentCount = snapshot.enrolments.count {
                            it.batchId == b.id && AccountingEngine.isEnrolmentActiveInMonth(it, b, selectedMonth)
                        }
                        SectionCard(onClick = { onOpenBatch(b.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(b.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                    Text("${b.subject} • Class ${b.classLevel.ifBlank { "All" }} • $tName", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                    Text(
                                        if (hist?.payType == PAY_TYPE_FIXED)
                                            "Fee ${FormatUtils.formatRupees(b.defaultFee)} • Fixed salary ${FormatUtils.formatRupees(hist.fixedSalary)}"
                                        else
                                            "Fee ${FormatUtils.formatRupees(b.defaultFee)} • Teacher ${FormatUtils.formatRupees(b.defaultTeacherAmount)} • Adm ${FormatUtils.formatRupees(b.defaultAdmissionFee)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaroonPrimary,
                                    )
                                    if (b.deleted && b.endMonth != null) {
                                        Text("Ended from ${FormatUtils.formatMonthLabel(b.endMonth)}", style = MaterialTheme.typography.labelSmall, color = DueRed)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (b.deleted && isMainAdmin) {
                                        TextButton(onClick = { onRestoreBatch(b.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                            Text("Restore")
                                        }
                                    } else {
                                        Text("$studentCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaroonPrimary)
                                        Text("students", style = MaterialTheme.typography.labelSmall, color = InkMuted)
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

@Composable
fun BatchFormScreen(
    existing: BatchEntity?,
    snapshot: InstituteSnapshot,
    defaultMonth: String,
    onSaveNew: (
        name: String, classLevel: String, subject: String, startMonth: String,
        teacherId: String, fee: Int, payType: String, teacherShare: Int,
        fixedSalary: Int, admFee: Int, slots: List<ClassSlot>,
    ) -> Unit,
    onUpdate: (
        batchId: String, name: String, classLevel: String, subject: String,
        teacherId: String, fee: Int, payType: String, teacherShare: Int,
        fixedSalary: Int, admFee: Int, slots: List<ClassSlot>,
        effectiveFrom: String, applyFeeToPresent: Boolean,
    ) -> Unit,
    onOpenTeachers: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val activeTeachers = remember(snapshot.teachers) {
        snapshot.teachers.filter { !it.deleted }.sortedBy { it.name.lowercase() }
    }
    val curHist = existing?.let { AccountingEngine.teacherHistoryForMonth(it, defaultMonth) ?: it.teacherHistory().lastOrNull() }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var classLevel by remember { mutableStateOf(existing?.classLevel ?: "") }
    var subject by remember { mutableStateOf(existing?.subject ?: "") }
    var startMonth by remember { mutableStateOf(existing?.startMonth ?: defaultMonth) }
    var effectiveMonth by remember { mutableStateOf(defaultMonth) }
    var teacherId by remember { mutableStateOf(curHist?.teacherId ?: activeTeachers.firstOrNull()?.id ?: "") }
    var defaultFee by remember { mutableStateOf(existing?.defaultFee?.toString() ?: "") }
    var admissionFee by remember { mutableStateOf(existing?.defaultAdmissionFee?.toString() ?: "0") }
    var payType by remember { mutableStateOf(curHist?.payType ?: PAY_TYPE_SHARE) }
    var teacherShare by remember { mutableStateOf(existing?.defaultTeacherAmount?.toString() ?: "") }
    var shareManuallyEdited by remember { mutableStateOf(existing != null) }
    var fixedSalary by remember { mutableStateOf(curHist?.fixedSalary?.toString() ?: "0") }
    var applyFeeToPresent by remember { mutableStateOf(false) }
    var slots by remember { mutableStateOf(existing?.classSlots() ?: emptyList()) }
    var formError by remember { mutableStateOf<String?>(null) }

    val feeInt = defaultFee.toIntOrNull() ?: 0
    val shareInt = if (payType == PAY_TYPE_FIXED) 0 else (teacherShare.toIntOrNull() ?: 0)
    val instituteInt = feeInt - shareInt

    // Live conflict check preview
    val draftConflicts = remember(slots, teacherId, snapshot.batches, snapshot.teachers, defaultMonth) {
        val tempBatch = BatchEntity(
            id = existing?.id ?: "__draft__",
            name = name.ifBlank { "This batch" },
            subject = subject,
            startMonth = startMonth,
            defaultFee = feeInt,
            defaultTeacherAmount = shareInt,
            classDaysJson = JsonCoders.encodeSlots(slots),
            teacherHistoryJson = JsonCoders.encodeTeacherHistory(
                listOf(BatchTeacherHistory(defaultMonth, teacherId, payType, fixedSalary.toIntOrNull() ?: 0))
            ),
        )
        val others = snapshot.batches.filter { it.id != existing?.id }
        AccountingEngine.detectScheduleConflicts(others + tempBatch, snapshot.teachers, defaultMonth)
            .filter { it.batchAName == tempBatch.name || it.batchBName == tempBatch.name }
    }

    Scaffold(
        topBar = {
            GyanTopBar(title = if (existing == null) "Add batch" else "Edit batch", onBack = onBack)
        },
        containerColor = SurfaceSoft,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activeTeachers.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Person,
                    title = "Add a teacher first",
                    subtitle = "Each batch needs exactly one teacher.",
                    actionLabel = "Go to Teachers",
                    onAction = onOpenTeachers,
                )
            } else {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(name, { name = it }, label = { Text("Batch name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("batch_name_input"))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(subject, { subject = it }, label = { Text("Subject (one) *") }, singleLine = true, modifier = Modifier.weight(1f).testTag("batch_subject_input"))
                            OutlinedTextField(classLevel, { classLevel = it }, label = { Text("Class") }, singleLine = true, modifier = Modifier.weight(0.7f))
                        }
                        val teacherNames = activeTeachers.map { it.name }
                        val selTeacher = activeTeachers.firstOrNull { it.id == teacherId }?.name ?: "Select teacher"
                        SimpleDropdownField(
                            label = "Teacher *",
                            selectedText = selTeacher,
                            options = teacherNames,
                            onSelect = { idx -> teacherId = activeTeachers[idx].id },
                        )

                        if (existing == null) {
                            Text("Starting month", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            YearMonthPickerRow(selectedMonth = startMonth, onMonthSelected = { startMonth = it })
                        } else {
                            Text("Apply teacher / pay changes from month", style = MaterialTheme.typography.labelSmall, color = MaroonPrimary)
                            YearMonthPickerRow(selectedMonth = effectiveMonth, onMonthSelected = { effectiveMonth = it })
                        }
                    }
                }

                SectionCard {
                    Text("Fees & Teacher Pay", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = defaultFee,
                            onValueChange = { v ->
                                val d = v.filter(Char::isDigit)
                                defaultFee = d
                                if (!shareManuallyEdited && payType == PAY_TYPE_SHARE) {
                                    val fi = d.toIntOrNull() ?: 0
                                    teacherShare = FormatUtils.suggestTeacherShare(fi).toString()
                                }
                            },
                            label = { Text("Monthly fee (₹) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("batch_fee_input"),
                        )
                        OutlinedTextField(
                            value = admissionFee,
                            onValueChange = { admissionFee = it.filter(Char::isDigit) },
                            label = { Text("Admission fee (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = payType == PAY_TYPE_SHARE,
                            onClick = { payType = PAY_TYPE_SHARE },
                            label = { Text("Share of fee (default)") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = payType == PAY_TYPE_FIXED,
                            onClick = { payType = PAY_TYPE_FIXED },
                            label = { Text("Fixed salary") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    if (payType == PAY_TYPE_SHARE) {
                        OutlinedTextField(
                            value = teacherShare,
                            onValueChange = { v ->
                                shareManuallyEdited = true
                                teacherShare = v.filter(Char::isDigit)
                            },
                            label = { Text("Teacher's amount per student (60% suggested)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = shareInt > feeInt,
                            modifier = Modifier.fillMaxWidth().testTag("batch_share_input"),
                        )
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = if (shareInt > feeInt) DueRedContainer else MaroonContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (shareInt > feeInt) "Teacher's amount cannot exceed monthly fee!"
                                else "Institute's amount per student: ${FormatUtils.formatRupees(instituteInt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (shareInt > feeInt) DueRed else OnMaroonContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = fixedSalary,
                            onValueChange = { fixedSalary = it.filter(Char::isDigit) },
                            label = { Text("Fixed monthly salary (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Counts in full each month this batch has at least one student. No per-student share is added.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    if (existing != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(applyFeeToPresent, { applyFeeToPresent = it })
                            Text(
                                "Apply new fee to present students from ${FormatUtils.formatMonthLabel(effectiveMonth)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                // Class Days Editor
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Class Days (${slots.size})", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                        TextButton(
                            onClick = { slots = slots + ClassSlot("Mon", "17:00", "18:30", "Room 1") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add day")
                        }
                    }
                    slots.forEachIndexed { idx, slot ->
                        if (idx > 0) HorizontalDivider(color = OutlineSoft, modifier = Modifier.padding(vertical = 8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SimpleDropdownField(
                                    label = "Day",
                                    selectedText = slot.day,
                                    options = WEEK_DAYS,
                                    onSelect = { dIdx ->
                                        slots = slots.toMutableList().apply { set(idx, slot.copy(day = WEEK_DAYS[dIdx])) }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { slots = slots.toMutableList().apply { removeAt(idx) } },
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove day", tint = DueRed)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = slot.startTime,
                                    onValueChange = { v ->
                                        slots = slots.toMutableList().apply { set(idx, slot.copy(startTime = v)) }
                                    },
                                    label = { Text("Start (HH:mm)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = slot.endTime,
                                    onValueChange = { v ->
                                        slots = slots.toMutableList().apply { set(idx, slot.copy(endTime = v)) }
                                    },
                                    label = { Text("End (HH:mm)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            OutlinedTextField(
                                value = slot.room,
                                onValueChange = { v ->
                                    slots = slots.toMutableList().apply { set(idx, slot.copy(room = v)) }
                                },
                                label = { Text("Room") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (draftConflicts.isNotEmpty()) {
                    draftConflicts.forEach { c ->
                        WarningBanner("${c.type} overlap warning: ${c.label} on ${c.day} (${c.timeRange}) clashes with ${if (c.batchAName == name) c.batchBName else c.batchAName}. You can still save.")
                    }
                }

                if (!formError.isNullOrBlank()) {
                    Text(formError!!, color = DueRed, style = MaterialTheme.typography.bodySmall)
                }

                Button(
                    onClick = {
                        val normalizedSlots = slots.mapNotNull { s ->
                            val st = FormatUtils.normalizeTime(s.startTime) ?: return@mapNotNull null
                            val en = FormatUtils.normalizeTime(s.endTime) ?: return@mapNotNull null
                            ClassSlot(s.day, st, en, s.room.trim())
                        }
                        when {
                            name.isBlank() -> formError = "Batch name is required."
                            subject.isBlank() -> formError = "Subject is required."
                            teacherId.isBlank() -> formError = "Please select a teacher."
                            payType == PAY_TYPE_SHARE && shareInt > feeInt -> formError = "Teacher's amount cannot be more than the fee."
                            else -> {
                                formError = null
                                if (existing == null) {
                                    onSaveNew(
                                        name, classLevel, subject, startMonth, teacherId, feeInt,
                                        payType, shareInt, fixedSalary.toIntOrNull() ?: 0,
                                        admissionFee.toIntOrNull() ?: 0, normalizedSlots
                                    )
                                } else {
                                    onUpdate(
                                        existing.id, name, classLevel, subject, teacherId, feeInt,
                                        payType, shareInt, fixedSalary.toIntOrNull() ?: 0,
                                        admissionFee.toIntOrNull() ?: 0, normalizedSlots,
                                        effectiveMonth, applyFeeToPresent
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("batch_save_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Batch")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun BatchDetailScreen(
    batchId: String,
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    isMainAdmin: Boolean,
    onEdit: () -> Unit,
    onDeleteFromMonth: (String) -> Unit,
    onOpenStudent: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val batch = snapshot.batches.firstOrNull { it.id == batchId }
    if (batch == null) {
        Scaffold(topBar = { GyanTopBar(title = "Batch", onBack = onBack) }) { p ->
            Box(Modifier.padding(p).fillMaxSize(), contentAlignment = Alignment.Center) { Text("Batch not found.") }
        }
        return
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    val teacherMap = remember(snapshot.teachers) { snapshot.teachers.associateBy { it.id } }
    val curHist = AccountingEngine.teacherHistoryForMonth(batch, selectedMonth)
    val teacherName = teacherMap[curHist?.teacherId]?.name ?: "Unassigned"
    val slots = batch.classSlots()
    val conflicts = remember(snapshot.batches, snapshot.teachers, selectedMonth, batch.name) {
        AccountingEngine.detectScheduleConflicts(snapshot.batches, snapshot.teachers, selectedMonth)
            .filter { it.batchAName == batch.name || it.batchBName == batch.name }
    }
    val presentStudents = remember(snapshot, batch, selectedMonth) {
        val sMap = snapshot.students.associateBy { it.id }
        snapshot.enrolments
            .filter { it.batchId == batch.id && AccountingEngine.isEnrolmentActiveInMonth(it, batch, selectedMonth) }
            .mapNotNull { sMap[it.studentId] }
            .sortedBy { it.name.lowercase() }
    }

    Scaffold(
        topBar = {
            GyanTopBar(
                title = batch.name,
                subtitle = "${batch.subject} • $teacherName",
                onBack = onBack,
                actions = {
                    if (!batch.deleted) {
                        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit batch") }
                        if (isMainAdmin) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete batch")
                            }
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
            if (conflicts.isNotEmpty()) {
                items(conflicts) { c ->
                    WarningBanner("${c.type} overlap: ${c.label} on ${c.day} (${c.timeRange}) with ${if (c.batchAName == batch.name) c.batchBName else c.batchAName}")
                }
            }
            item {
                SectionCard {
                    Text("Batch Rules", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("Subject", batch.subject)
                    KeyValueRow("Class", batch.classLevel.ifBlank { "—" })
                    KeyValueRow("Teacher (${FormatUtils.formatMonthLabel(selectedMonth)})", teacherName)
                    KeyValueRow("Monthly fee (default)", FormatUtils.formatRupees(batch.defaultFee))
                    KeyValueRow("Admission fee (default)", FormatUtils.formatRupees(batch.defaultAdmissionFee))
                    if (curHist?.payType == PAY_TYPE_FIXED) {
                        KeyValueRow("Teacher pay", "Fixed ${FormatUtils.formatRupees(curHist.fixedSalary)}/mo")
                    } else {
                        KeyValueRow("Teacher share (default)", FormatUtils.formatRupees(batch.defaultTeacherAmount))
                        KeyValueRow("Institute amount", FormatUtils.formatRupees(batch.defaultFee - batch.defaultTeacherAmount))
                    }
                    KeyValueRow("Start month", FormatUtils.formatMonthLabel(batch.startMonth))
                    batch.endMonth?.let { KeyValueRow("Ended from", FormatUtils.formatMonthLabel(it), valueColor = DueRed) }
                }
            }

            item {
                SectionCard {
                    Text("Class Days", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(6.dp))
                    if (slots.isEmpty()) {
                        Text("No class days added yet.", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    } else {
                        slots.forEach { s ->
                            KeyValueRow(s.day, "${FormatUtils.formatTime12Hour(s.startTime)}–${FormatUtils.formatTime12Hour(s.endTime)}" + if (s.room.isNotBlank()) " • ${s.room}" else "")
                        }
                    }
                }
            }

            item { Text("Present Students (${presentStudents.size})", style = MaterialTheme.typography.titleMedium, color = InkPrimary) }
            if (presentStudents.isEmpty()) {
                item {
                    SectionCard { Text("No students in this batch for ${FormatUtils.formatMonthLabel(selectedMonth)}.", style = MaterialTheme.typography.bodyMedium, color = InkSecondary) }
                }
            } else {
                items(presentStudents, key = { it.id }) { s ->
                    SectionCard(onClick = { onOpenStudent(s.id) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(s.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                Text(s.mobile, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                            Text(s.classLevel, style = MaterialTheme.typography.bodySmall, color = MaroonPrimary)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        MonthActionDialog(
            title = "Delete ${batch.name}?",
            description = "Ends this batch for ALL students from the chosen month. Future fees stop immediately and earlier payments remain in reports.",
            initialMonth = FormatUtils.nextMonth(selectedMonth),
            confirmLabel = "End & Delete batch",
            isDestructive = true,
            onConfirm = { m ->
                showDeleteDialog = false
                onDeleteFromMonth(m)
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
}
