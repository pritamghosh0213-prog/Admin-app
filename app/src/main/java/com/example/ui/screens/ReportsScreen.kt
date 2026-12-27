package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun ReportsScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    selectedYear: Int,
    onMonthChange: (String) -> Unit,
    buildCsv: (Int) -> String,
    onFeedback: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val monthReport = remember(snapshot, selectedMonth) {
        AccountingEngine.computeMonthlyReport(
            selectedMonth, snapshot.students, snapshot.teachers, snapshot.batches,
            snapshot.enrolments, snapshot.payments, snapshot.teacherPayments, snapshot.expenses
        )
    }

    val yearlyReports = remember(snapshot, selectedYear) {
        FormatUtils.monthsInYear(selectedYear).map { m ->
            AccountingEngine.computeMonthlyReport(
                m, snapshot.students, snapshot.teachers, snapshot.batches,
                snapshot.enrolments, snapshot.payments, snapshot.teacherPayments, snapshot.expenses
            )
        }
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val csv = buildCsv(selectedYear)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open file.")
        }.onSuccess {
            onFeedback("Report CSV saved for $selectedYear.", false)
        }.onFailure { err ->
            onFeedback(err.message ?: "Failed to save CSV.", true)
        }
    }

    val yFees = yearlyReports.sumOf { it.feesReceived }
    val yDue = yearlyReports.sumOf { it.feesDue }
    val yAdm = yearlyReports.sumOf { it.admissionFeesReceived }
    val yTEarn = yearlyReports.sumOf { it.teachersEarned }
    val yTPaid = yearlyReports.sumOf { it.teachersPaid }
    val yExp = yearlyReports.sumOf { it.totalExpenses }
    val yInst = yearlyReports.sumOf { it.instituteEarned }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(SurfaceSoft),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            YearMonthPickerRow(selectedMonth = selectedMonth, onMonthSelected = onMonthChange)
        }

        // Selected Month Breakdown Card
        item {
            Surface(
                color = MaroonPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(FormatUtils.formatMonthLabel(selectedMonth), style = MaterialTheme.typography.labelMedium, color = GoldAccent)
                    Text("Institute Earned", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                    Text(
                        FormatUtils.formatRupees(monthReport.instituteEarned),
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                    )
                    Text(
                        "Fees + Admission − Teachers' Earnings − Expenses",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        }

        item {
            SectionCard {
                Text("Monthly Summary", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                Spacer(Modifier.height(6.dp))
                KeyValueRow("Active students", monthReport.activeStudentCount.toString())
                KeyValueRow("Fees received", FormatUtils.formatRupees(monthReport.feesReceived), valueColor = PaidGreen)
                KeyValueRow("Admission fees received", FormatUtils.formatRupees(monthReport.admissionFeesReceived), valueColor = PaidGreen)
                KeyValueRow("Fees still due", FormatUtils.formatRupees(monthReport.feesDue), valueColor = if (monthReport.feesDue > 0) DueRed else InkPrimary)
                HorizontalDivider(color = OutlineSoft, modifier = Modifier.padding(vertical = 6.dp))
                KeyValueRow("Teachers' earnings", FormatUtils.formatRupees(monthReport.teachersEarned))
                KeyValueRow("Paid to teachers", FormatUtils.formatRupees(monthReport.teachersPaid))
                KeyValueRow(
                    if (monthReport.teachersStillToPay < 0) "Teachers paid too much" else "Still to pay teachers",
                    FormatUtils.formatRupees(kotlin.math.abs(monthReport.teachersStillToPay)),
                    valueColor = if (monthReport.teachersStillToPay != 0) DueRed else PaidGreen,
                )
                HorizontalDivider(color = OutlineSoft, modifier = Modifier.padding(vertical = 6.dp))
                Text("Expenses by type", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                if (monthReport.expensesByType.isEmpty()) {
                    KeyValueRow("No expenses recorded", "₹0")
                } else {
                    monthReport.expensesByType.forEach { (type, amt) ->
                        KeyValueRow(type, FormatUtils.formatRupees(amt))
                    }
                }
                KeyValueRow("Total expenses", FormatUtils.formatRupees(monthReport.totalExpenses), bold = true)
            }
        }

        // Full Year Header + CSV Download
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("All Months of $selectedYear", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Button(
                    onClick = { createCsvLauncher.launch("gyan_mukut_report_$selectedYear.csv") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("download_report_csv_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CSV")
                }
            }
        }

        // Year Totals Card
        item {
            SectionCard {
                Text("$selectedYear Totals", style = MaterialTheme.typography.titleSmall, color = MaroonPrimary)
                Spacer(Modifier.height(4.dp))
                KeyValueRow("Fees received", FormatUtils.formatRupees(yFees), valueColor = PaidGreen)
                KeyValueRow("Admission fees", FormatUtils.formatRupees(yAdm), valueColor = PaidGreen)
                KeyValueRow("Fees due", FormatUtils.formatRupees(yDue), valueColor = if (yDue > 0) DueRed else InkPrimary)
                KeyValueRow("Teachers earned", FormatUtils.formatRupees(yTEarn))
                KeyValueRow("Teachers paid", FormatUtils.formatRupees(yTPaid))
                KeyValueRow("Total expenses", FormatUtils.formatRupees(yExp))
                HorizontalDivider(color = OutlineSoft, modifier = Modifier.padding(vertical = 4.dp))
                KeyValueRow(
                    "Institute earned",
                    FormatUtils.formatRupees(yInst),
                    valueColor = if (yInst >= 0) PaidGreen else DueRed,
                    bold = true,
                )
            }
        }

        items(yearlyReports, key = { it.month }) { r ->
            SectionCard(onClick = { onMonthChange(r.month) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(FormatUtils.formatMonthLabel(r.month), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        Text(
                            "Fees ${FormatUtils.formatRupees(r.feesReceived)} • Adm ${FormatUtils.formatRupees(r.admissionFeesReceived)} • Exp ${FormatUtils.formatRupees(r.totalExpenses)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            FormatUtils.formatRupees(r.instituteEarned),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (r.instituteEarned >= 0) PaidGreen else DueRed,
                        )
                        if (r.feesDue > 0) {
                            Text("Due ${FormatUtils.formatRupees(r.feesDue)}", style = MaterialTheme.typography.labelSmall, color = DueRed)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
