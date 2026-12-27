package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun HomeScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    admin: AdminEntity,
    onNewAdmission: () -> Unit,
    onOpenStudent: (String) -> Unit,
    onOpenBatch: (String) -> Unit,
    onOpenReceiveFees: () -> Unit,
    onOpenRoutine: () -> Unit,
    onOpenPayTeachers: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val report = remember(snapshot, selectedMonth) {
        AccountingEngine.computeMonthlyReport(
            selectedMonth,
            snapshot.students,
            snapshot.teachers,
            snapshot.batches,
            snapshot.enrolments,
            snapshot.payments,
            snapshot.teacherPayments,
            snapshot.expenses,
        )
    }

    val todayDay = remember { FormatUtils.todayShortDay() }
    val todayClasses = remember(snapshot, todayDay, selectedMonth) {
        val teacherMap = snapshot.teachers.associateBy { it.id }
        snapshot.batches
            .filter { !it.deleted && (it.endMonth == null || it.endMonth > selectedMonth) }
            .flatMap { batch ->
                val tName = teacherMap[AccountingEngine.teacherHistoryForMonth(batch, selectedMonth)?.teacherId]?.name ?: "Unassigned"
                batch.classSlots()
                    .filter { it.day.equals(todayDay, ignoreCase = true) }
                    .map { slot -> Triple(batch, slot, tName) }
            }
            .sortedBy { it.second.startTime }
    }

    val studentsWithDue = remember(snapshot, selectedMonth) {
        snapshot.students
            .filter { !it.deleted }
            .map { s ->
                val due = AccountingEngine.computeStudentTotalDue(
                    s, selectedMonth, snapshot.batches, snapshot.teachers, snapshot.enrolments, snapshot.payments
                )
                s to due
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
    }

    val conflicts = remember(snapshot, selectedMonth) {
        AccountingEngine.detectScheduleConflicts(snapshot.batches, snapshot.teachers, selectedMonth)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceSoft),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            LocalModeNoticeBanner(onOpenSetup = onOpenSettings)
        }

        // Hero Maroon Card: Institute Earnings + New Admission CTA
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 3.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(MaroonPrimary, MaroonPrimaryDark)))
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column {
                                Text(
                                    text = FormatUtils.formatMonthLabel(selectedMonth),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldAccent,
                                )
                                Text(
                                    text = "Institute Earned",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                                Text(
                                    text = FormatUtils.formatRupees(report.instituteEarned),
                                    style = MaterialTheme.typography.displaySmall,
                                    color = Color.White,
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = if (admin.role == ROLE_MAIN) "Main Admin" else "Admin",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onNewAdmission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldAccent,
                                    contentColor = OnGoldContainer,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("home_new_admission_button"),
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New admission", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenReceiveFees,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("home_receive_fees_button"),
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Fees")
                            }
                        }
                    }
                }
            }
        }

        // KPI Grid (2x2 clean cards)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMiniCard(
                        title = "Students (month)",
                        value = report.activeStudentCount.toString(),
                        accent = MaroonPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMiniCard(
                        title = "Teachers' earnings",
                        value = FormatUtils.formatRupees(report.teachersEarned),
                        accent = GoldAccentDark,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenPayTeachers,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMiniCard(
                        title = "Fees received",
                        value = FormatUtils.formatRupees(report.feesReceived),
                        accent = PaidGreen,
                        badgeText = "Paid",
                        badgePositive = true,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenReceiveFees,
                    )
                    KpiMiniCard(
                        title = "Fees due",
                        value = FormatUtils.formatRupees(report.feesDue),
                        accent = DueRed,
                        badgeText = if (report.feesDue > 0) "Due" else "Clear",
                        badgePositive = report.feesDue == 0,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenReceiveFees,
                    )
                }
            }
        }

        if (conflicts.isNotEmpty()) {
            item {
                WarningBanner(
                    text = "${conflicts.size} schedule overlap warning(s) detected across running batches. Open Routine or Batches to review."
                )
            }
        }

        // Quick Shortcut Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickActionChip("Routine", Icons.Filled.CalendarViewWeek, onOpenRoutine, Modifier.weight(1f))
                QuickActionChip("Pay Teachers", Icons.Filled.AccountBalanceWallet, onOpenPayTeachers, Modifier.weight(1f))
                QuickActionChip("Expenses", Icons.Filled.ReceiptLong, onOpenExpenses, Modifier.weight(1f))
            }
        }

        // Today's Classes
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Today's Classes ($todayDay)",
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                )
                TextButton(onClick = onOpenRoutine, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Full Routine")
                }
            }
        }

        if (todayClasses.isEmpty()) {
            item {
                SectionCard {
                    Text(
                        text = "No classes scheduled for $todayDay yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                    )
                }
            }
        } else {
            items(todayClasses) { (batch, slot, teacherName) ->
                SectionCard(onClick = { onOpenBatch(batch.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(batch.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text(
                                "${batch.subject} • $teacherName" + if (slot.room.isNotBlank()) " • ${slot.room}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                        Surface(color = GoldContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "${FormatUtils.formatTime12Hour(slot.startTime)}–${FormatUtils.formatTime12Hour(slot.endTime)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnGoldContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // Students with money due
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Students With Money Due (${studentsWithDue.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                )
                if (studentsWithDue.isNotEmpty()) {
                    TextButton(onClick = onOpenReceiveFees, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Receive")
                    }
                }
            }
        }

        if (studentsWithDue.isEmpty()) {
            item {
                SectionCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = PaidGreen, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (snapshot.students.none { !it.deleted })
                                "No students admitted yet. Tap New admission above to start."
                            else
                                "No unpaid dues up to ${FormatUtils.formatMonthLabel(selectedMonth)}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                        )
                    }
                }
            }
        } else {
            items(studentsWithDue.take(15), key = { it.first.id }) { (student, due) ->
                SectionCard(onClick = { onOpenStudent(student.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(student.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text(
                                "${student.classLevel.ifBlank { "Student" }} • ${student.mobile}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                FormatUtils.formatRupees(due),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = DueRed,
                            )
                            StatusPill(text = "Due", isPositive = false)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun KpiMiniCard(
    title: String,
    value: String,
    accent: Color,
    badgeText: String? = null,
    badgePositive: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick) else Modifier),
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OutlineSoft),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (badgePositive) PaidGreen else DueRed,
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, OutlineSoft),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = MaroonPrimary, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkPrimary, maxLines = 1)
        }
    }
}
