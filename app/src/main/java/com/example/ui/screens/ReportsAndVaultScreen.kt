package com.example.ui.screens

import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UpiPlatform
import com.example.data.model.UpiTransaction
import com.example.ui.auth.BiometricLockHelper
import com.example.ui.auth.LocalAccountStore
import com.example.ui.components.formatExactDateTime
import com.example.ui.components.formatInr
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCardSurface
import com.example.ui.theme.JarvisCoral
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisInnerSurface
import com.example.ui.theme.JarvisMint
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary
import com.example.ui.theme.JarvisViolet
import com.example.ui.viewmodel.DashboardTelemetryState
import java.io.File
import kotlin.math.roundToInt

private fun buildMonthlyTransactionsCsv(transactions: List<UpiTransaction>): String {
    val sb = StringBuilder()
    sb.appendLine("Date & Time,Title,Category,UPI Platform,Type,Amount (INR),Reference ID,Auto-Synced")
    transactions.forEach { tx ->
        val safeDate = formatExactDateTime(tx.occurredAtMillis).replace(",", " ")
        val safeTitle = "\"${tx.title.replace("\"", "\"\"")}\""
        val safeCategory = "\"${tx.category.replace("\"", "\"\"")}\""
        val safeApp = "\"${tx.upiApp.replace("\"", "\"\"")}\""
        val safeRef = "\"${tx.referenceId.replace("\"", "\"\"")}\""
        sb.appendLine("$safeDate,$safeTitle,$safeCategory,$safeApp,${tx.type},${tx.amount},$safeRef,${tx.isAutoSynced}")
    }
    return sb.toString()
}

@Composable
fun ReportsAndVaultScreen(
    state: DashboardTelemetryState,
    onUpdateSalaryConfig: (displayName: String, salary: Double, savingsGoal: Double, salaryDay: Long, autoSync: Boolean) -> Unit,
    onSeedDemoData: () -> Unit,
    onWipeAllCloudData: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showEditConfigDialog by remember { mutableStateOf(false) }
    var showConfirmWipeDialog by remember { mutableStateOf(false) }
    var biometricEnabled by remember { mutableStateOf(LocalAccountStore.isBiometricEnabled(context)) }
    var localActionFeedback by remember { mutableStateOf<String?>(null) }

    val csvDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csvText = buildMonthlyTransactionsCsv(state.transactions)
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(csvText.toByteArray(Charsets.UTF_8))
                }
                localActionFeedback = "Exported ${state.transactions.size} transactions to selected CSV file."
            }.onFailure { err ->
                localActionFeedback = "CSV save error: ${err.localizedMessage ?: "Unable to write file"}"
            }
        }
    }

    val expenses = remember(state.transactions) {
        state.transactions.filter { it.type == "EXPENSE" }
    }
    val totalExpense = expenses.sumOf { it.amount }.coerceAtLeast(1.0)

    val categoryBreakdown = remember(expenses) {
        expenses.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
    }

    val upiBreakdown = remember(expenses) {
        expenses.groupBy { it.upiApp }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
    }

    val chartColors = listOf(JarvisCyan, JarvisMint, JarvisAmber, JarvisCoral, JarvisViolet, JarvisEmerald)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reports_and_vault_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Optional feedback banner for CSV Export or Biometric toggle
        item {
            AnimatedVisibility(visible = localActionFeedback != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = JarvisCardSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = localActionFeedback ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { localActionFeedback = null }) {
                            Text("OK", color = JarvisCyan)
                        }
                    }
                }
            }
        }

        // 1. Monthly Spending Habits Donut Chart Card + Export CSV Button
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                border = BorderStroke(1.dp, JarvisBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PieChart, contentDescription = null, tint = JarvisCyan, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Monthly Spending Breakdown",
                                style = MaterialTheme.typography.titleMedium,
                                color = JarvisTextPrimary
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val csvContent = buildMonthlyTransactionsCsv(state.transactions)
                                val docsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                                val localFile = File(docsDir, "MidhExpense_Monthly_Log.csv")
                                runCatching {
                                    localFile.writeText(csvContent, Charsets.UTF_8)
                                }
                                localActionFeedback = "Saved ${state.transactions.size} records to ${localFile.name}"
                                runCatching {
                                    csvDocumentLauncher.launch("MidhExpense_Monthly_Log.csv")
                                }
                            },
                            modifier = Modifier.testTag("export_csv_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Export CSV",
                                tint = JarvisCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Export CSV",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = JarvisCyan
                            )
                        }
                    }

                    if (expenses.isEmpty()) {
                        Text(
                            text = "Log or sync UPI transactions to visualize your monthly category breakdown.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisTextSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(130.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stroke = 18.dp.toPx()
                                    val pad = stroke / 2f + 4.dp.toPx()
                                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                                    var startAngle = -90f
                                    categoryBreakdown.forEachIndexed { idx, entry ->
                                        val sweep = ((entry.value / totalExpense) * 360.0).toFloat()
                                        drawArc(
                                            color = chartColors[idx % chartColors.size],
                                            startAngle = startAngle,
                                            sweepAngle = (sweep - 3f).coerceAtLeast(2f),
                                            useCenter = false,
                                            topLeft = Offset(pad, pad),
                                            size = arcSize,
                                            style = Stroke(width = stroke, cap = StrokeCap.Butt)
                                        )
                                        startAngle += sweep
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("SPENT", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = JarvisTextSecondary)
                                    Text(
                                        text = formatInr(state.totalMonthlySpent),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = JarvisTextPrimary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(18.dp))

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categoryBreakdown.forEachIndexed { idx, entry ->
                                    val pct = ((entry.value / totalExpense) * 100).roundToInt()
                                    val color = chartColors[idx % chartColors.size]
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = entry.key,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = JarvisTextPrimary
                                            )
                                        }
                                        Text(
                                            text = "${formatInr(entry.value)} ($pct%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = color
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Multi-UPI Platform Spend Distribution
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                border = BorderStroke(1.dp, JarvisBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "UPI Platform Distribution",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisTextPrimary
                    )
                    if (upiBreakdown.isEmpty()) {
                        Text(
                            text = "No UPI platform activity recorded this cycle.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisTextSecondary
                        )
                    } else {
                        upiBreakdown.forEach { (app, amt) ->
                            val ratio = (amt / totalExpense).toFloat().coerceIn(0f, 1f)
                            val color = Color(UpiPlatform.fromLabel(app).badgeHex)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = app, style = MaterialTheme.typography.titleMedium, color = JarvisTextPrimary)
                                    Text(
                                        text = "${formatInr(amt)} (${(ratio * 100).roundToInt()}%)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = color
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = color,
                                    trackColor = JarvisBorder
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Security, Salary & Cloud Vault Control Center
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                border = BorderStroke(1.dp, JarvisBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = JarvisMint, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Security, Salary & Cloud Vault",
                                style = MaterialTheme.typography.titleMedium,
                                color = JarvisTextPrimary
                            )
                        }
                        TextButton(
                            onClick = { showEditConfigDialog = true },
                            modifier = Modifier.testTag("edit_salary_config_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Configure Salary")
                        }
                    }

                    // Biometric (Fingerprint) App Lock Toggle Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(JarvisInnerSurface)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Biometric Lock",
                                tint = JarvisCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Biometric (Fingerprint) App Lock",
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                    color = JarvisTextPrimary
                                )
                                Text(
                                    text = "Secure Midh-Expense with fingerprint when reopening",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisTextSecondary
                                )
                            }
                        }

                        Switch(
                            checked = biometricEnabled,
                            onCheckedChange = { enabled ->
                                biometricEnabled = enabled
                                LocalAccountStore.setBiometricEnabled(context, enabled)
                                if (enabled) {
                                    BiometricLockHelper.showBiometricPrompt(
                                        context = context,
                                        title = "Confirm Biometric Lock",
                                        subtitle = "Verify fingerprint to enable E.D.I.T.H. Biometric Lock",
                                        onSuccess = {
                                            localActionFeedback = "Biometric (Fingerprint) lock enabled for app reopening."
                                        },
                                        onErrorOrUnavailable = { msg ->
                                            localActionFeedback = "Biometric lock preference saved ($msg)."
                                        }
                                    )
                                } else {
                                    localActionFeedback = "Biometric lock disabled."
                                }
                            },
                            modifier = Modifier.testTag("biometric_lock_switch")
                        )
                    }

                    HorizontalDivider(color = JarvisBorder)

                    Text(
                        text = "Owner: ${state.profile.displayName} • Base Salary: ${formatInr(state.profile.monthlySalary)} • Savings Target: ${formatInr(state.profile.savingsGoal)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextPrimary
                    )
                    Text(
                        text = "All your UPI logs, friend owed/subtracted ledgers, shared groups, and recurring bills are stored in your Cloud Firestore vault until you clear them.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSeedDemoData,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.6f))
                        ) {
                            Text("Assemble MCU Data", color = JarvisCyan, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { showConfirmWipeDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("wipe_cloud_vault_button"),
                            border = BorderStroke(1.dp, JarvisCoral.copy(alpha = 0.7f))
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = JarvisCoral, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("The Blip (Clear)", color = JarvisCoral, fontSize = 12.sp)
                        }
                    }

                    Button(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1E293B),
                            contentColor = JarvisTextPrimary
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out (${state.profile.displayName})")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showEditConfigDialog) {
        EditSalaryConfigDialog(
            initialName = state.profile.displayName,
            initialSalary = state.profile.monthlySalary,
            initialSavings = state.profile.savingsGoal,
            initialDay = state.profile.salaryDay,
            initialAutoSync = state.profile.autoSyncEnabled,
            onDismiss = { showEditConfigDialog = false },
            onConfirm = { name, salary, savings, day, autoSync ->
                onUpdateSalaryConfig(name, salary, savings, day, autoSync)
                showEditConfigDialog = false
            }
        )
    }

    if (showConfirmWipeDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmWipeDialog = false },
            title = { Text("Initiate 'The Blip' // Wipe Cloud Vault?") },
            text = {
                Text("\"I am Inevitable.\" Snapping your fingers will permanently clear all synced UPI transactions, friend ledger entries, groups, and recurring bills from your Stark Cloud Vault.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onWipeAllCloudData()
                        showConfirmWipeDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisCoral)
                ) {
                    Text("Snap & Clear Cloud Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmWipeDialog = false }) {
                    Text("Avengers Assemble (Cancel)")
                }
            }
        )
    }
}

@Composable
private fun EditSalaryConfigDialog(
    initialName: String,
    initialSalary: Double,
    initialSavings: Double,
    initialDay: Long,
    initialAutoSync: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, salary: Double, savings: Double, day: Long, autoSync: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var salaryStr by remember { mutableStateOf(initialSalary.roundToInt().toString()) }
    var savingsStr by remember { mutableStateOf(initialSavings.roundToInt().toString()) }
    var dayStr by remember { mutableStateOf(initialDay.toString()) }
    var autoSync by remember { mutableStateOf(initialAutoSync) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Salary & HUD") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Commander Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = salaryStr,
                    onValueChange = { salaryStr = it },
                    label = { Text("Monthly Salary in ₹ (Default 15000)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = savingsStr,
                    onValueChange = { savingsStr = it },
                    label = { Text("Monthly Savings Target in ₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dayStr,
                    onValueChange = { dayStr = it },
                    label = { Text("Salary Credit Day (1-31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Multi-UPI Auto-Sync", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoSync, onCheckedChange = { autoSync = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sal = salaryStr.toDoubleOrNull() ?: 15000.0
                    val sav = savingsStr.toDoubleOrNull() ?: 3000.0
                    val day = (dayStr.toLongOrNull() ?: 1L).coerceIn(1L, 31L)
                    onConfirm(name.ifBlank { "Midhun" }, sal, sav, day, autoSync)
                }
            ) {
                Text("Update HUD")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
