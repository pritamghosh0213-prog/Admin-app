package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

private data class BatchRowState(
    val idKey: Int,
    val batchId: String,
    val monthlyFee: String,
    val teacherAmount: String,
    val admissionFee: String,
    val admissionFeePaid: Boolean,
    val startMonth: String,
    val paidDate: String,
    val method: String,
    val reference: String,
)

@Composable
fun AdmissionScreen(
    snapshot: InstituteSnapshot,
    defaultMonth: String,
    onSubmit: (
        name: String, father: String, mother: String, mobile: String, wa: String,
        waSame: Boolean, classLevel: String, school: String, address: String,
        dob: String, subjectsWanted: String, admissionDate: String,
        drafts: List<AdmissionBatchDraft>,
    ) -> Unit,
    onBack: () -> Unit,
    onOpenBatches: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val activeBatches = remember(snapshot.batches) {
        snapshot.batches.filter { !it.deleted }.sortedBy { it.name.lowercase() }
    }
    val teacherMap = remember(snapshot.teachers) { snapshot.teachers.associateBy { it.id } }

    var studentName by remember { mutableStateOf("") }
    var fatherName by remember { mutableStateOf("") }
    var motherName by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf("") }
    var waSame by remember { mutableStateOf(true) }
    var classLevel by remember { mutableStateOf("") }
    var schoolOrCollege by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var subjectsWanted by remember { mutableStateOf("") }
    var admissionDate by remember { mutableStateOf(FormatUtils.todayDate()) }
    var formError by remember { mutableStateOf<String?>(null) }

    var nextKey by remember { mutableIntStateOf(1) }
    var batchRows by remember {
        mutableStateOf(
            if (activeBatches.isNotEmpty()) {
                val b = activeBatches.first()
                listOf(
                    BatchRowState(
                        idKey = 0,
                        batchId = b.id,
                        monthlyFee = b.defaultFee.toString(),
                        teacherAmount = b.defaultTeacherAmount.toString(),
                        admissionFee = b.defaultAdmissionFee.toString(),
                        admissionFeePaid = false,
                        startMonth = defaultMonth,
                        paidDate = FormatUtils.todayDate(),
                        method = PAYMENT_METHODS.first(),
                        reference = "",
                    )
                )
            } else emptyList()
        )
    }

    // Live Totals
    val totalMonthlyFee = batchRows.sumOf { it.monthlyFee.toIntOrNull() ?: 0 }
    val totalTeacherAmt = batchRows.sumOf { row ->
        val b = activeBatches.firstOrNull { it.id == row.batchId }
        val isFixed = b != null && AccountingEngine.teacherHistoryForMonth(b, row.startMonth)?.payType == PAY_TYPE_FIXED
        if (isFixed) 0 else (row.teacherAmount.toIntOrNull() ?: 0)
    }
    val totalInstituteAmt = totalMonthlyFee - totalTeacherAmt
    val totalAdmissionFee = batchRows.sumOf { it.admissionFee.toIntOrNull() ?: 0 }

    Scaffold(
        topBar = {
            GyanTopBar(title = "New admission", subtitle = "Student & batch enrolment", onBack = onBack)
        },
        containerColor = SurfaceSoft,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (activeBatches.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Add,
                    title = "Create a batch first",
                    subtitle = "Add at least one teacher and batch before admitting a student.",
                    actionLabel = "Go to Batches",
                    onAction = onOpenBatches,
                )
            } else {
                SectionCard {
                    Text("Student Details", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = studentName,
                            onValueChange = { studentName = it },
                            label = { Text("Student's name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("adm_name_input"),
                        )
                        OutlinedTextField(
                            value = fatherName,
                            onValueChange = { fatherName = it },
                            label = { Text("Father's name (at least one parent *)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = motherName,
                            onValueChange = { motherName = it },
                            label = { Text("Mother's name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = mobile,
                            onValueChange = { mobile = it.filter(Char::isDigit).take(10) },
                            label = { Text("Mobile number (10 digits) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("adm_mobile_input"),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(checked = waSame, onCheckedChange = { waSame = it })
                            Text("WhatsApp same as mobile", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!waSame) {
                            OutlinedTextField(
                                value = whatsapp,
                                onValueChange = { whatsapp = it.filter(Char::isDigit).take(10) },
                                label = { Text("WhatsApp number (10 digits)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = classLevel,
                                onValueChange = { classLevel = it },
                                label = { Text("Class") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = dob,
                                onValueChange = { dob = it },
                                label = { Text("DOB (YYYY-MM-DD)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = schoolOrCollege,
                            onValueChange = { schoolOrCollege = it },
                            label = { Text("School / College / University") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = subjectsWanted,
                            onValueChange = { subjectsWanted = it },
                            label = { Text("Subjects wanted") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Address") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = admissionDate,
                            onValueChange = { admissionDate = it },
                            label = { Text("Admission date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Batches section
                Text("Batches & Fees", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)

                batchRows.forEachIndexed { idx, row ->
                    val selectedBatch = activeBatches.firstOrNull { it.id == row.batchId }
                    val otherSelectedIds = batchRows.filter { it.idKey != row.idKey }.map { it.batchId }.toSet()
                    val availableOptions = activeBatches.filter { it.id == row.batchId || it.id !in otherSelectedIds }
                    val bHist = selectedBatch?.let { AccountingEngine.teacherHistoryForMonth(it, row.startMonth) }
                    val isFixed = bHist?.payType == PAY_TYPE_FIXED
                    val feeVal = row.monthlyFee.toIntOrNull() ?: 0
                    val teacherAmtVal = if (isFixed) 0 else (row.teacherAmount.toIntOrNull() ?: 0)
                    val instVal = feeVal - teacherAmtVal

                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Batch #${idx + 1}", style = MaterialTheme.typography.titleSmall, color = MaroonPrimary)
                            if (batchRows.size > 1) {
                                IconButton(
                                    onClick = { batchRows = batchRows.filterNot { it.idKey == row.idKey } },
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove batch", tint = DueRed)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))

                        SimpleDropdownField(
                            label = "Choose batch *",
                            selectedText = selectedBatch?.let { "${it.name} (${it.subject})" } ?: "Select batch",
                            options = availableOptions.map { "${it.name} (${it.subject})" },
                            onSelect = { optIdx ->
                                val picked = availableOptions[optIdx]
                                val pickedFixed = AccountingEngine.teacherHistoryForMonth(picked, row.startMonth)?.payType == PAY_TYPE_FIXED
                                batchRows = batchRows.map {
                                    if (it.idKey == row.idKey) it.copy(
                                        batchId = picked.id,
                                        monthlyFee = picked.defaultFee.toString(),
                                        teacherAmount = if (pickedFixed) "0" else picked.defaultTeacherAmount.toString(),
                                        admissionFee = picked.defaultAdmissionFee.toString(),
                                    ) else it
                                }
                            },
                        )

                        if (selectedBatch != null && bHist != null) {
                            val tName = teacherMap[bHist.teacherId]?.name ?: "Teacher"
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isFixed)
                                    "Teacher: $tName (Fixed salary ${FormatUtils.formatRupees(bHist.fixedSalary)}/mo)"
                                else
                                    "Teacher: $tName (Share per student)",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = row.monthlyFee,
                                onValueChange = { v ->
                                    batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(monthlyFee = v.filter(Char::isDigit)) else it }
                                },
                                label = { Text("Monthly fee (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = if (isFixed) "0" else row.teacherAmount,
                                onValueChange = { v ->
                                    if (!isFixed) {
                                        batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(teacherAmount = v.filter(Char::isDigit)) else it }
                                    }
                                },
                                enabled = !isFixed,
                                label = { Text("Teacher's amt (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                isError = !isFixed && teacherAmtVal > feeVal,
                            )
                        }

                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = if (instVal >= 0) MaroonContainer else DueRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (teacherAmtVal > feeVal)
                                    "Teacher's amount cannot be more than the fee!"
                                else
                                    "Institute's amount: ${FormatUtils.formatRupees(instVal)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (teacherAmtVal > feeVal) DueRed else OnMaroonContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = row.admissionFee,
                                onValueChange = { v ->
                                    batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(admissionFee = v.filter(Char::isDigit)) else it }
                                },
                                label = { Text("Admission fee (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Charging starts from", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        YearMonthPickerRow(
                            selectedMonth = row.startMonth,
                            onMonthSelected = { newM ->
                                batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(startMonth = newM) else it }
                            },
                        )

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Admission fee paid?", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = row.admissionFeePaid,
                                    onClick = {
                                        batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(admissionFeePaid = true) else it }
                                    },
                                    label = { Text("Yes") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                                FilterChip(
                                    selected = !row.admissionFeePaid,
                                    onClick = {
                                        batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(admissionFeePaid = false) else it }
                                    },
                                    label = { Text("No") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                        if (row.admissionFeePaid && (row.admissionFee.toIntOrNull() ?: 0) > 0) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = row.paidDate,
                                    onValueChange = { d ->
                                        batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(paidDate = d) else it }
                                    },
                                    label = { Text("Paid date") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                SimpleDropdownField(
                                    label = "Method",
                                    selectedText = row.method,
                                    options = PAYMENT_METHODS,
                                    onSelect = { mIdx ->
                                        batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(method = PAYMENT_METHODS[mIdx]) else it }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = row.reference,
                                onValueChange = { ref ->
                                    batchRows = batchRows.map { if (it.idKey == row.idKey) it.copy(reference = ref) else it }
                                },
                                label = { Text("Reference / Receipt (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                val unusedBatches = activeBatches.filter { b -> batchRows.none { it.batchId == b.id } }
                if (unusedBatches.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val b = unusedBatches.first()
                            val isFixed = AccountingEngine.teacherHistoryForMonth(b, defaultMonth)?.payType == PAY_TYPE_FIXED
                            batchRows = batchRows + BatchRowState(
                                idKey = nextKey,
                                batchId = b.id,
                                monthlyFee = b.defaultFee.toString(),
                                teacherAmount = if (isFixed) "0" else b.defaultTeacherAmount.toString(),
                                admissionFee = b.defaultAdmissionFee.toString(),
                                admissionFeePaid = false,
                                startMonth = defaultMonth,
                                paidDate = FormatUtils.todayDate(),
                                method = PAYMENT_METHODS.first(),
                                reference = "",
                            )
                            nextKey++
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("adm_add_batch_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add another batch")
                    }
                }

                // Live Summary Card
                Surface(
                    color = MaroonPrimary,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Live Admission Totals", style = MaterialTheme.typography.titleSmall, color = GoldAccent)
                        SummaryLine("Monthly fees total", FormatUtils.formatRupees(totalMonthlyFee), Color.White)
                        SummaryLine("Teachers' amounts", FormatUtils.formatRupees(totalTeacherAmt), Color.White)
                        SummaryLine("Institute's amount", FormatUtils.formatRupees(totalInstituteAmt), GoldAccent)
                        SummaryLine("Admission fees", FormatUtils.formatRupees(totalAdmissionFee), Color.White)
                    }
                }

                if (!formError.isNullOrBlank()) {
                    Surface(color = DueRedContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(formError!!, color = DueRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }

                Button(
                    onClick = {
                        val drafts = batchRows.map { r ->
                            val b = activeBatches.firstOrNull { it.id == r.batchId }
                            val isFixed = b != null && AccountingEngine.teacherHistoryForMonth(b, r.startMonth)?.payType == PAY_TYPE_FIXED
                            AdmissionBatchDraft(
                                batchId = r.batchId,
                                monthlyFee = r.monthlyFee.toIntOrNull() ?: -1,
                                teacherAmount = if (isFixed) 0 else (r.teacherAmount.toIntOrNull() ?: -1),
                                admissionFee = r.admissionFee.toIntOrNull() ?: -1,
                                admissionFeePaid = r.admissionFeePaid,
                                startMonth = r.startMonth,
                                admissionPaidDate = r.paidDate,
                                admissionMethod = r.method,
                                admissionReference = r.reference,
                            )
                        }
                        when {
                            studentName.isBlank() -> formError = "Student's name is required."
                            fatherName.isBlank() && motherName.isBlank() -> formError = "Enter father's name or mother's name."
                            !FormatUtils.isValidPhone10(mobile) -> formError = "Enter a valid 10-digit mobile number."
                            drafts.any { it.monthlyFee < 0 || it.teacherAmount < 0 || it.admissionFee < 0 } ->
                                formError = "Fees must be whole non-negative rupees."
                            drafts.any { it.teacherAmount > it.monthlyFee } ->
                                formError = "Teacher's amount cannot be more than the monthly fee."
                            else -> {
                                formError = null
                                onSubmit(
                                    studentName, fatherName, motherName, mobile, whatsapp, waSame,
                                    classLevel, schoolOrCollege, address, dob, subjectsWanted, admissionDate, drafts
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("adm_save_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Admission", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}
