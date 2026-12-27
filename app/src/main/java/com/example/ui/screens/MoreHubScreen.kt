package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.AdminEntity
import com.example.data.ROLE_MAIN
import com.example.ui.components.SectionCard
import com.example.ui.theme.*

@Composable
fun MoreHubScreen(
    admin: AdminEntity,
    teacherCount: Int,
    batchCount: Int,
    onOpenTeachers: () -> Unit,
    onOpenBatches: () -> Unit,
    onOpenRoutine: () -> Unit,
    onOpenPayTeachers: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenAdminsSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(SurfaceSoft),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaroonPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = GoldAccent)
                    }
                    Column {
                        Text(admin.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text(
                            "${admin.phone} • ${if (admin.role == ROLE_MAIN) "Main Admin" else "Secondary Admin"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                }
            }
        }

        item { MoreItemRow("Teachers", "$teacherCount active teacher(s)", Icons.Filled.Person, onOpenTeachers) }
        item { MoreItemRow("Batches", "$batchCount active batch(es)", Icons.Filled.Groups, onOpenBatches) }
        item { MoreItemRow("Routine", "Weekly schedule & CSV/Excel import", Icons.Filled.CalendarViewWeek, onOpenRoutine) }
        item { MoreItemRow("Pay teachers", "Record monthly teacher payouts", Icons.Filled.AccountBalanceWallet, onOpenPayTeachers) }
        item { MoreItemRow("Expenses", "Rent, bills, stationery, salaries & more", Icons.Filled.ReceiptLong, onOpenExpenses) }
        item { MoreItemRow("Admins, Backup & Firebase Rules", "Manage access, JSON backup & setup guide", Icons.Filled.Security, onOpenAdminsSettings) }
    }
}

@Composable
private fun MoreItemRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    SectionCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaroonContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaroonPrimary, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = InkMuted)
        }
    }
}
