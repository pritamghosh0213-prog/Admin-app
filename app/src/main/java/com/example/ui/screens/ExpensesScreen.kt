package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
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
fun ExpensesScreen(
    snapshot: InstituteSnapshot,
    selectedMonth: String,
    isMainAdmin: Boolean,
    onMonthChange: (String) -> Unit,
    onSaveExpense: (existingId: String?, type: String, amount: Int, month: String, datePaid: String, details: String, onDone: () -> Unit) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var showEditor by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ExpenseEntity?>(null) }

    val monthExpenses = remember(snapshot.expenses, selectedMonth) {
        snapshot.expenses.filter { !it.deleted && it.month == selectedMonth }
            .sortedByDescending { it.datePaid }
    }
    val total = monthExpenses.sumOf { it.amount }

    Scaffold(
        topBar = {
            GyanTopBar(title = "Expenses", subtitle = FormatUtils.formatMonthLabel(selectedMonth), onBack = onBack)
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editingExpense = null; showEditor = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add expense") },
                containerColor = MaroonPrimary,
                contentColor = SurfaceWhite,
                modifier = Modifier.testTag("add_expense_fab"),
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
                YearMonthPickerRow(selectedMonth = selectedMonth, onMonthSelected = onMonthChange)
            }
            item {
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Total Expenses", style = MaterialTheme.typography.titleMedium, color = InkSecondary)
                        Text(FormatUtils.formatRupees(total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaroonPrimary)
                    }
                }
            }
            if (monthExpenses.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Filled.ReceiptLong,
                        title = "No expenses for this month",
                        subtitle = "Record room rent, electricity, internet, printing, staff salary, publicity, repairs, or other costs.",
                    )
                }
            } else {
                items(monthExpenses, key = { it.id }) { ex ->
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ex.type, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                if (ex.details.isNotBlank()) {
                                    Text(ex.details, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                }
                                Text("Paid on ${ex.datePaid}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(FormatUtils.formatRupees(ex.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DueRed)
                                Row {
                                    IconButton(onClick = { editingExpense = ex; showEditor = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit expense", tint = MaroonPrimary, modifier = Modifier.size(20.dp))
                                    }
                                    if (isMainAdmin) {
                                        IconButton(onClick = { deleteTarget = ex }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete expense", tint = DueRed, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    if (showEditor) {
        ExpenseEditorDialog(
            existing = editingExpense,
            defaultMonth = selectedMonth,
            onSave = { type, amt, month, datePaid, details ->
                onSaveExpense(editingExpense?.id, type, amt, month, datePaid, details) {
                    showEditor = false
                    editingExpense = null
                }
            },
            onDismiss = { showEditor = false; editingExpense = null },
        )
    }

    deleteTarget?.let { ex ->
        ConfirmActionDialog(
            title = "Delete expense?",
            message = "Delete ${ex.type} of ${FormatUtils.formatRupees(ex.amount)} from ${FormatUtils.formatMonthLabel(ex.month)}?",
            confirmLabel = "Delete",
            onConfirm = {
                onDeleteExpense(ex.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun ExpenseEditorDialog(
    existing: ExpenseEntity?,
    defaultMonth: String,
    onSave: (String, Int, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var type by remember { mutableStateOf(existing?.type ?: EXPENSE_TYPES.first()) }
    var amount by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var month by remember { mutableStateOf(existing?.month ?: defaultMonth) }
    var datePaid by remember { mutableStateOf(existing?.datePaid ?: FormatUtils.todayDate()) }
    var details by remember { mutableStateOf(existing?.details ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Expense" else "Edit Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SimpleDropdownField(
                    label = "Expense type",
                    selectedText = type,
                    options = EXPENSE_TYPES,
                    onSelect = { type = EXPENSE_TYPES[it] },
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter(Char::isDigit) },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                YearMonthPickerRow(selectedMonth = month, onMonthSelected = { month = it })
                OutlinedTextField(
                    value = datePaid,
                    onValueChange = { datePaid = it },
                    label = { Text("Date paid (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Details (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!error.isNullOrBlank()) {
                    Text(error!!, color = DueRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amount.toIntOrNull() ?: 0
                    if (amt <= 0) {
                        error = "Enter an amount greater than ₹0."
                    } else {
                        onSave(type, amt, month, datePaid, details)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        },
    )
}
