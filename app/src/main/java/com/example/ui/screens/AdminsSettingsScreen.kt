package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AdminsSettingsScreen(
    admin: AdminEntity,
    snapshot: InstituteSnapshot,
    onAssignTeacherAdmin: (TeacherEntity, String, () -> Unit) -> Unit,
    onRemoveAdmin: (String) -> Unit,
    onUpdatePin: (String?, () -> Unit) -> Unit,
    onExportBackupJson: suspend () -> Result<String>,
    onRestoreBackupJson: (String) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isMain = admin.role == ROLE_MAIN

    var showAssignDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<AdminEntity?>(null) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }

    val activeAdmins = remember(snapshot.admins) {
        snapshot.admins.filter { it.active }.sortedBy { if (it.role == ROLE_MAIN) 0 else 1 }
    }
    val eligibleTeachers = remember(snapshot.teachers, activeAdmins) {
        val takenPhones = activeAdmins.map { it.phone }.toSet()
        snapshot.teachers.filter { !it.deleted && FormatUtils.cleanPhone10(it.mobile) !in takenPhones }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            onExportBackupJson().onSuccess { json ->
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not write file.")
                }.onSuccess {
                    onFeedback("Backup JSON saved.", false)
                }.onFailure { err ->
                    onFeedback(err.message ?: "Failed to save backup.", true)
                }
            }.onFailure { err ->
                onFeedback(err.message ?: "Backup failed.", true)
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("Could not read backup file.")
        }.onSuccess { json ->
            pendingRestoreJson = json
        }.onFailure { err ->
            onFeedback(err.message ?: "Failed to read backup file.", true)
        }
    }

    Scaffold(
        topBar = {
            GyanTopBar(title = "Admins & Settings", subtitle = admin.phone, onBack = onBack)
        },
        containerColor = SurfaceSoft,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                LocalModeNoticeBanner(onOpenSetup = { showRulesDialog = true })
            }

            // My Security
            item {
                SectionCard {
                    Text("Your Account", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("Name", admin.name)
                    KeyValueRow("Login Phone ID", admin.phone)
                    if (admin.email.isNotBlank()) KeyValueRow("Linked Email", admin.email)
                    KeyValueRow("Role", if (isMain) "Main Admin (full access)" else "Secondary Admin")
                    KeyValueRow("4-digit PIN", if (admin.pinHash.isNullOrBlank()) "Not set" else "Enabled")
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showPinDialog = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (admin.pinHash.isNullOrBlank()) "Set PIN" else "Change PIN")
                        }
                        OutlinedButton(
                            onClick = onLogout,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DueRed),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign out")
                        }
                    }
                }
            }

            // Admins Management
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Admins (${activeAdmins.size})", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    if (isMain) {
                        Button(
                            onClick = { showAssignDialog = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Assign teacher")
                        }
                    }
                }
            }

            items(activeAdmins, key = { it.phone }) { a ->
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text("Phone ID: ${a.phone}", style = MaterialTheme.typography.bodySmall, color = MaroonPrimary)
                            if (a.email.isNotBlank()) {
                                Text("Email: ${a.email}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                            Text(
                                if (a.role == ROLE_MAIN) "Main Admin • Can delete, restore, backup & manage admins" else "Secondary Admin • Assigned teacher",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                        if (isMain && a.role != ROLE_MAIN) {
                            TextButton(
                                onClick = { removeTarget = a },
                                colors = ButtonDefaults.textButtonColors(contentColor = DueRed),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }

            // Backup & Restore (Main Admin only)
            if (isMain) {
                item {
                    SectionCard {
                        Text("Backup & Restore (Main Admin)", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Download a complete JSON snapshot of all students, teachers, batches, fees, teacher payments, expenses, and admins.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { exportBackupLauncher.launch("gyan_mukut_backup_${FormatUtils.todayDate()}.json") },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download")
                            }
                            OutlinedButton(
                                onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
            }

            // Firebase Setup Guide & Security Rules
            item {
                SectionCard(onClick = { showRulesDialog = true }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Firebase Setup & Security Rules", style = MaterialTheme.typography.titleMedium, color = MaroonPrimary)
                            Text("Tap to view short setup steps and Firestore rules file included in this project.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                        Icon(Icons.Filled.Security, contentDescription = null, tint = MaroonPrimary)
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAssignDialog) {
        AssignTeacherAdminDialog(
            teachers = eligibleTeachers,
            onAssign = { t, email ->
                onAssignTeacherAdmin(t, email) { showAssignDialog = false }
            },
            onDismiss = { showAssignDialog = false },
        )
    }

    if (showPinDialog) {
        PinSetupDialog(
            hasExistingPin = !admin.pinHash.isNullOrBlank(),
            onSave = { newPin -> onUpdatePin(newPin) { showPinDialog = false } },
            onDismiss = { showPinDialog = false },
        )
    }

    removeTarget?.let { target ->
        ConfirmActionDialog(
            title = "Remove admin access?",
            message = "${target.name} (${target.phone}) will no longer be able to sign in as an admin. Their teacher profile stays intact.",
            confirmLabel = "Remove",
            onConfirm = {
                onRemoveAdmin(target.phone)
                removeTarget = null
            },
            onDismiss = { removeTarget = null },
        )
    }

    pendingRestoreJson?.let { json ->
        ConfirmActionDialog(
            title = "Restore backup?",
            message = "This replaces current device data with the contents of the selected backup JSON file.",
            confirmLabel = "Restore now",
            isDestructive = true,
            onConfirm = {
                onRestoreBackupJson(json)
                pendingRestoreJson = null
            },
            onDismiss = { pendingRestoreJson = null },
        )
    }

    if (showRulesDialog) {
        AlertDialog(
            onDismissRequest = { showRulesDialog = false },
            title = { Text("Firestore Rules & Setup Steps") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Short setup steps to connect live multi-admin sync later:\n" +
                            "1. Create a Firebase project and enable Cloud Firestore + Authentication (Google Sign-In).\n" +
                            "2. Add this Android app (package com.aistudio.gyanmukut.gmwbxa) with your SHA-1/SHA-256 and place google-services.json inside app/.\n" +
                            "3. Deploy the included /firestore.rules file from the project root.\n" +
                            "4. Create /admins/{lowercaseEmail} documents for each secondary admin with active: true.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkPrimary,
                    )
                    Surface(color = SurfaceVariantSoft, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Key rule enforced in /firestore.rules:\n" +
                                "• Requires verified email (email_verified == true).\n" +
                                "• Only Main Admin (pritamghosh0213@gmail.com) can delete/restore or manage /admins.\n" +
                                "• Payment IDs must equal enrolmentId + '_' + month.\n" +
                                "• Soft-delete only (hard delete disabled).\n" +
                                "• All other users denied read & write.",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = InkPrimary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRulesDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun AssignTeacherAdminDialog(
    teachers: List<TeacherEntity>,
    onAssign: (TeacherEntity, String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (teachers.isEmpty()) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("No eligible teachers") },
            text = { Text("Add a teacher first (with a 10-digit mobile number not already assigned as an admin).") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        )
        return
    }
    var selected by remember { mutableStateOf(teachers.first()) }
    var email by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Secondary Admin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "The selected teacher will sign in using their 10-digit mobile number as their Login ID.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                )
                SimpleDropdownField(
                    label = "Choose teacher",
                    selectedText = "${selected.name} (${selected.mobile})",
                    options = teachers.map { "${it.name} (${it.mobile})" },
                    onSelect = { selected = teachers[it] },
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Google email (optional, for Firestore)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onAssign(selected, email) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Assign")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        },
    )
}

@Composable
private fun PinSetupDialog(
    hasExistingPin: Boolean,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (hasExistingPin) "Change 4-Digit PIN" else "Set Optional 4-Digit PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(4) },
                    label = { Text("4-digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!error.isNullOrBlank()) Text(error!!, color = DueRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length != 4) error = "Enter exactly 4 digits."
                    else onSave(pin)
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Save PIN") }
        },
        dismissButton = {
            Row {
                if (hasExistingPin) {
                    TextButton(onClick = { onSave(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Remove", color = DueRed)
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        },
    )
}
