package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlin.math.abs

@Composable
fun PayTeachersScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    onMonthChange: (String) -> Unit,
    onRecordPayment: (teacherId: String, month: String, amount: Int, date: String, method: String, ref: String) -> Unit,
    onCancelPayments: (teacherId: String, month: String) -> Unit,
    onOpenTeacher: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var payTarget by remember { mutableStateOf<TeacherMonthlySummary?>(null) }
    var cancelTarget by remember { mutableStateOf<TeacherMonthlySummary?>(null) }

    val summaries = remember(snapshot, selectedMonth) {
        AccountingEngine.computeTeacherSummariesForMonth(
            selectedMonth, snapshot.teachers, snapshot.batches, snapshot.students,
            snapshot.enrolments, snapshot.payments, snapshot.teacherPayments
        )
    }

    Scaffold(
        topBar = {
            GyanTopBar(title = "Pay teachers", subtitle = "Records payments only (does not send money)", onBack = onBack)
        },
        containerColor = SurfaceSoft,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                YearMonthPickerRow(selectedMonth = selectedMonth, onMonthSelected = onMonthChange)
            }
            item {
                WarningBanner("This app only records payments made to teachers. It does not transfer or send money.")
            }

            if (summaries.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Filled.AccountBalanceWallet,
                        title = "No teachers for this month",
                        subtitle = "Add teachers and batches to see monthly earnings and payouts.",
                    )
                }
            } else {
                items(summaries, key = { it.teacher.id }) { sum ->
                    val bal = sum.balance
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { onOpenTeacher(sum.teacher.id) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(sum.teacher.name, style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                            }
                            when {
                                bal == 0 && sum.totalEarned > 0 -> StatusPill("Paid", isPositive = true)
                                bal < 0 -> StatusPill("${FormatUtils.formatRupees(abs(bal))} paid too much", isPositive = false)
                                bal > 0 -> StatusPill("Due", isPositive = false)
                                else -> StatusPill("₹0", isPositive = true)
                            }
                        }

                        // Per-batch breakdown
                        if (sum.batchEarnings.isNotEmpty()) {
                            HorizontalDivider(color = OutlineSoft, modifier = Modifier.padding(vertical = 4.dp))
                            sum.batchEarnings.forEach { be ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(
                                        "${be.batch.name} (${be.batch.subject})" + if (be.payType == PAY_TYPE_FIXED) " • Fixed salary" else " • Share",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                    )
                                    Text(
                                        "${be.studentCount} student(s) • Fees received ${FormatUtils.formatRupees(be.feesReceived)} • Earned ${FormatUtils.formatRupees(be.earnedAmount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = OutlineSoft, modifier = Modifier.padding(vertical = 6.dp))
                        KeyValueRow("Total earned", FormatUtils.formatRupees(sum.totalEarned), bold = true)
                        KeyValueRow("Already paid", FormatUtils.formatRupees(sum.alreadyPaid))
                        KeyValueRow(
                            label = if (bal < 0) "Balance" else "Still to pay",
                            value = if (bal < 0) "${FormatUtils.formatRupees(abs(bal))} paid too much" else FormatUtils.formatRupees(bal),
                            valueColor = if (bal == 0) PaidGreen else DueRed,
                            bold = true,
                        )

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Payment done:", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            Spacer(Modifier.width(8.dp))
                            if (bal > 0) {
                                Button(
                                    onClick = { payTarget = sum },
                                    colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Yes (${FormatUtils.formatRupees(bal)})")
                                }
                            }
                            if (sum.alreadyPaid > 0) {
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { cancelTarget = sum },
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
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    payTarget?.let { sum ->
        val amountToPay = sum.balance
        PaymentEntryDialog(
            title = "Record Teacher Payment",
            amountLabel = "${sum.teacher.name} • ${FormatUtils.formatRupees(amountToPay)}",
            noteText = "For ${FormatUtils.formatMonthLabel(selectedMonth)}. Only records the payment; does not send money.",
            onConfirm = { date, method, ref ->
                onRecordPayment(sum.teacher.id, selectedMonth, amountToPay, date, method, ref)
                payTarget = null
            },
            onDismiss = { payTarget = null },
        )
    }

    cancelTarget?.let { sum ->
        ConfirmActionDialog(
            title = "Cancel teacher payment?",
            message = "Cancel all recorded payments (${FormatUtils.formatRupees(sum.alreadyPaid)}) for ${sum.teacher.name} in ${FormatUtils.formatMonthLabel(selectedMonth)}?",
            confirmLabel = "Cancel payment",
            isDestructive = true,
            onConfirm = {
                onCancelPayments(sum.teacher.id, selectedMonth)
                cancelTarget = null
            },
            onDismiss = { cancelTarget = null },
        )
    }
}
