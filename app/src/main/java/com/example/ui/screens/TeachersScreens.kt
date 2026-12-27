package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import kotlin.math.abs

@Composable
fun TeachersListScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    isMainAdmin: Boolean,
    onAddTeacher: () -> Unit,
    onOpenTeacher: (String) -> Unit,
    onRestoreTeacher: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var showArchived by remember { mutableStateOf(false) }

    val teachers = remember(snapshot.teachers, showArchived) {
        snapshot.teachers.filter { if (showArchived) it.deleted else !it.deleted }
            .sortedBy { it.name.lowercase() }
    }
    val summaries = remember(snapshot, selectedMonth) {
        AccountingEngine.computeTeacherSummariesForMonth(
            selectedMonth, snapshot.teachers, snapshot.batches, snapshot.students,
            snapshot.enrolments, snapshot.payments, snapshot.teacherPayments
        ).associateBy { it.teacher.id }
    }

    Scaffold(
        topBar = {
            GyanTopBar(title = "Teachers", subtitle = FormatUtils.formatMonthLabel(selectedMonth), onBack = onBack)
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddTeacher,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add teacher") },
                containerColor = MaroonPrimary,
                contentColor = SurfaceWhite,
                modifier = Modifier.testTag("add_teacher_fab"),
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
                        label = { Text("Active (${snapshot.teachers.count { !it.deleted }})") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = showArchived,
                        onClick = { showArchived = true },
                        label = { Text("Archived (${snapshot.teachers.count { it.deleted }})") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }

            if (teachers.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Person,
                    title = if (showArchived) "No archived teachers" else "No teachers yet",
                    subtitle = if (showArchived) "Deleted teachers can be restored here." else "Add your first teacher to create batches.",
                    actionLabel = if (!showArchived) "Add teacher" else null,
                    onAction = if (!showArchived) onAddTeacher else null,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    items(teachers, key = { it.id }) { t ->
                        val s = summaries[t.id]
                        SectionCard(onClick = { onOpenTeacher(t.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                    Text(t.subjectsCsv, style = MaterialTheme.typography.bodySmall, color = MaroonPrimary)
                                    Text("${t.mobile}" + if (t.classesTaught.isNotBlank()) " • Classes ${t.classesTaught}" else "", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                }
                                if (t.deleted && isMainAdmin) {
                                    TextButton(onClick = { onRestoreTeacher(t.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Restore")
                                    }
                                } else if (s != null) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(FormatUtils.formatRupees(s.totalEarned), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InkPrimary)
                                        Text("Earned", style = MaterialTheme.typography.labelSmall, color = InkMuted)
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
fun TeacherFormScreen(
    existing: TeacherEntity?,
    onSave: (
        name: String, subjects: String, classes: String, qualification: String,
        dob: String, mobile: String, wa: String, address: String, joiningDate: String,
    ) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var subjects by remember { mutableStateOf(existing?.subjectsCsv ?: "") }
    var classes by remember { mutableStateOf(existing?.classesTaught ?: "") }
    var qualification by remember { mutableStateOf(existing?.qualification ?: "") }
    var dob by remember { mutableStateOf(existing?.dob ?: "") }
    var mobile by remember { mutableStateOf(existing?.mobile ?: "") }
    var whatsapp by remember { mutableStateOf(existing?.whatsapp ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var joiningDate by remember { mutableStateOf(existing?.joiningDate ?: FormatUtils.todayDate()) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            GyanTopBar(title = if (existing == null) "Add teacher" else "Edit teacher", onBack = onBack)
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
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_name_input"))
                    OutlinedTextField(subjects, { subjects = it }, label = { Text("Subjects (comma-separated) *") }, placeholder = { Text("e.g. Physics, Mathematics") }, modifier = Modifier.fillMaxWidth().testTag("teacher_subjects_input"))
                    OutlinedTextField(classes, { classes = it }, label = { Text("Classes taught") }, placeholder = { Text("e.g. 9, 10, 11, 12") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(qualification, { qualification = it }, label = { Text("Highest qualification") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(mobile, { mobile = it.filter(Char::isDigit).take(10) }, label = { Text("Mobile (10 digits) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_mobile_input"))
                    OutlinedTextField(whatsapp, { whatsapp = it.filter(Char::isDigit).take(10) }, label = { Text("WhatsApp (optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(dob, { dob = it }, label = { Text("Date of birth (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(joiningDate, { joiningDate = it }, label = { Text("Joining date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                }
            }
            if (!error.isNullOrBlank()) {
                Text(error!!, color = DueRed, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    when {
                        name.isBlank() -> error = "Teacher name is required."
                        subjects.split(",").none { it.isNotBlank() } -> error = "Enter at least one subject."
                        !FormatUtils.isValidPhone10(mobile) -> error = "Enter a valid 10-digit mobile number."
                        else -> {
                            error = null
                            onSave(name, subjects, classes, qualification, dob, mobile, whatsapp, address, joiningDate)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("teacher_save_button"),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save Teacher")
            }
        }
    }
}

@Composable
fun TeacherProfileScreen(
    teacherId: String,
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    isMainAdmin: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenBatch: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val teacher = snapshot.teachers.firstOrNull { it.id == teacherId }
    if (teacher == null) {
        Scaffold(topBar = { GyanTopBar(title = "Teacher", onBack = onBack) }) { p ->
            Box(Modifier.padding(p).fillMaxSize(), contentAlignment = Alignment.Center) { Text("Teacher not found.") }
        }
        return
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }

    val summary = remember(snapshot, teacherId, selectedMonth) {
        AccountingEngine.computeTeacherSummariesForMonth(
            selectedMonth, snapshot.teachers, snapshot.batches, snapshot.students,
            snapshot.enrolments, snapshot.payments, snapshot.teacherPayments
        ).firstOrNull { it.teacher.id == teacherId }
    }

    val year = FormatUtils.parseYear(selectedMonth)
    val monthlyList = remember(snapshot, teacherId, year) {
        FormatUtils.monthsInYear(year).mapNotNull { m ->
            AccountingEngine.computeTeacherSummariesForMonth(
                m, listOf(teacher), snapshot.batches, snapshot.students,
                snapshot.enrolments, snapshot.payments, snapshot.teacherPayments
            ).firstOrNull()
        }.filter { it.totalEarned != 0 || it.alreadyPaid != 0 || it.totalExpected != 0 }
    }

    val assignedBatches = remember(snapshot.batches, teacherId, selectedMonth) {
        snapshot.batches.filter { b ->
            !b.deleted && AccountingEngine.teacherHistoryForMonth(b, selectedMonth)?.teacherId == teacherId
        }
    }

    val weeklySlots = remember(assignedBatches) {
        assignedBatches.flatMap { b -> b.classSlots().map { b to it } }
            .sortedWith(compareBy({ WEEK_DAYS.indexOf(it.second.day) }, { it.second.startTime }))
    }

    Scaffold(
        topBar = {
            GyanTopBar(
                title = teacher.name,
                subtitle = teacher.subjectsCsv,
                onBack = onBack,
                actions = {
                    if (!teacher.deleted) {
                        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit teacher") }
                        if (isMainAdmin) {
                            IconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete teacher")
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
            item {
                SectionCard {
                    Text("This Month (${FormatUtils.formatMonthLabel(selectedMonth)})", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("Amount earned", FormatUtils.formatRupees(summary?.totalEarned ?: 0), valueColor = PaidGreen, bold = true)
                    KeyValueRow("Expected if everyone pays", FormatUtils.formatRupees(summary?.totalExpected ?: 0))
                    KeyValueRow("Already paid", FormatUtils.formatRupees(summary?.alreadyPaid ?: 0))
                    val bal = summary?.balance ?: 0
                    KeyValueRow(
                        if (bal < 0) "Balance (paid too much)" else "Still to pay",
                        if (bal < 0) "${FormatUtils.formatRupees(abs(bal))} paid too much" else FormatUtils.formatRupees(bal),
                        valueColor = if (bal == 0) PaidGreen else DueRed,
                        bold = true,
                    )
                }
            }

            item {
                SectionCard {
                    Text("Profile Details", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("Subjects", teacher.subjectsCsv)
                    if (teacher.classesTaught.isNotBlank()) KeyValueRow("Classes", teacher.classesTaught)
                    if (teacher.qualification.isNotBlank()) KeyValueRow("Qualification", teacher.qualification)
                    KeyValueRow("Mobile (Admin ID)", teacher.mobile)
                    if (teacher.whatsapp.isNotBlank()) KeyValueRow("WhatsApp", teacher.whatsapp)
                    if (teacher.dob.isNotBlank()) KeyValueRow("DOB", teacher.dob)
                    if (teacher.joiningDate.isNotBlank()) KeyValueRow("Joining date", teacher.joiningDate)
                    if (teacher.address.isNotBlank()) KeyValueRow("Address", teacher.address)
                }
            }

            item { Text("Batches (${assignedBatches.size})", style = MaterialTheme.typography.titleMedium, color = InkPrimary) }
            items(assignedBatches, key = { it.id }) { b ->
                val hist = AccountingEngine.teacherHistoryForMonth(b, selectedMonth)
                SectionCard(onClick = { onOpenBatch(b.id) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(b.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text("${b.subject} • Class ${b.classLevel}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                        Text(
                            if (hist?.payType == PAY_TYPE_FIXED) "Fixed ${FormatUtils.formatRupees(hist.fixedSalary)}" else "Share",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaroonPrimary,
                        )
                    }
                }
            }

            if (weeklySlots.isNotEmpty()) {
                item {
                    SectionCard {
                        Text("Weekly Class Days", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                        Spacer(Modifier.height(6.dp))
                        weeklySlots.forEach { (b, slot) ->
                            KeyValueRow(
                                "${slot.day} • ${b.name}",
                                "${FormatUtils.formatTime12Hour(slot.startTime)}–${FormatUtils.formatTime12Hour(slot.endTime)}" +
                                    if (slot.room.isNotBlank()) " (${slot.room})" else "",
                            )
                        }
                    }
                }
            }

            item { Text("Month-by-Month ($year)", style = MaterialTheme.typography.titleMedium, color = InkPrimary) }
            if (monthlyList.isEmpty()) {
                item {
                    SectionCard { Text("No earnings or payouts recorded in $year.", style = MaterialTheme.typography.bodyMedium, color = InkSecondary) }
                }
            } else {
                items(monthlyList, key = { it.month }) { mSum ->
                    SectionCard {
                        Text(FormatUtils.formatMonthLabel(mSum.month), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        KeyValueRow("Earned", FormatUtils.formatRupees(mSum.totalEarned))
                        KeyValueRow("Paid", FormatUtils.formatRupees(mSum.alreadyPaid))
                        KeyValueRow(
                            if (mSum.balance < 0) "Balance (paid too much)" else "Balance",
                            if (mSum.balance < 0) "${FormatUtils.formatRupees(abs(mSum.balance))} paid too much" else FormatUtils.formatRupees(mSum.balance),
                            valueColor = if (mSum.balance == 0) PaidGreen else DueRed,
                            bold = true,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = "Delete ${teacher.name}?",
            message = "A teacher with any running batch cannot be deleted. Past payments stay in the accounts.",
            confirmLabel = "Delete teacher",
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
