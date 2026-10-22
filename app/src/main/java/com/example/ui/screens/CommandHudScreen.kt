package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.UpiPlatform
import com.example.data.model.UpiTransaction
import com.example.receiver.LocalSmsSyncStore
import com.example.receiver.UpiSmsBroadcastReceiver
import com.example.ui.components.JarvisSalaryArcGauge
import com.example.ui.components.UpiPlatformBadge
import com.example.ui.components.formatExactDateTime
import com.example.ui.components.formatInr
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCardElevated
import com.example.ui.theme.JarvisCardSurface
import com.example.ui.theme.JarvisCoral
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisMint
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary
import com.example.ui.viewmodel.DashboardTelemetryState

@Composable
fun CommandHudScreen(
    state: DashboardTelemetryState,
    onSelectUpiFilter: (String) -> Unit,
    onAddTransaction: (title: String, amount: Double, type: String, category: String, upiApp: String, refId: String) -> Unit,
    onParseUpiSms: (String) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onSeedDemoData: () -> Unit,
    onNavigateToFriends: () -> Unit,
    autoOpenQuickSpend: Boolean = false,
    onConsumedQuickSpend: () -> Unit = {}
) {
    val context = LocalContext.current
    var showAddTxDialog by remember { mutableStateOf(false) }
    var showSmsParserPanel by remember { mutableStateOf(false) }
    var activeSuitProtocol by remember { mutableStateOf("EDITH") } // EDITH, INSTANT_KILL, NEIGHBORHOOD, PIZZA_TIME
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("ALL") }
    var smsText by remember {
        mutableStateOf("Paid Rs. 240.00 to Delmar's Sub & Pickles via GPay UPI Ref SPIDEY616")
    }
    var smsPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        smsPermissionGranted = granted
    }

    LaunchedEffect(Unit) {
        LocalSmsSyncStore.loadLocalTransactions(context)
    }

    LaunchedEffect(autoOpenQuickSpend) {
        if (autoOpenQuickSpend) {
            showAddTxDialog = true
            onConsumedQuickSpend()
        }
    }

    val filteredTransactions by remember(
        state.transactions,
        state.selectedUpiFilter,
        selectedCategoryFilter,
        searchQuery,
        activeSuitProtocol
    ) {
        derivedStateOf {
            val trimmedQuery = searchQuery.trim().lowercase()
            val base = state.transactions.filter { tx ->
                val matchesPlatform = state.selectedUpiFilter == "ALL" ||
                    tx.upiApp.equals(state.selectedUpiFilter, ignoreCase = true)
                val matchesCategory = selectedCategoryFilter == "ALL" ||
                    tx.category.equals(selectedCategoryFilter, ignoreCase = true)
                val matchesQuery = if (trimmedQuery.isEmpty()) {
                    true
                } else {
                    tx.title.lowercase().contains(trimmedQuery) ||
                        tx.category.lowercase().contains(trimmedQuery) ||
                        tx.upiApp.lowercase().contains(trimmedQuery) ||
                        tx.amount.toInt().toString().contains(trimmedQuery) ||
                        tx.amount.toString().contains(trimmedQuery) ||
                        tx.referenceId.lowercase().contains(trimmedQuery)
                }
                matchesPlatform && matchesCategory && matchesQuery
            }
            when (activeSuitProtocol) {
                "INSTANT_KILL" -> base.sortedByDescending { it.amount }
                "PIZZA_TIME" -> base.filter {
                    it.category.contains("Food", ignoreCase = true) ||
                        it.title.contains("Pizza", ignoreCase = true) ||
                        it.title.contains("Delmar", ignoreCase = true) ||
                        it.title.contains("Shawarma", ignoreCase = true)
                }.ifEmpty { base }
                else -> base
            }
        }
    }

    // Peter Tingle (Spider-Sense) Budget Diagnostics using derivedStateOf
    val peterTinglePair by remember(
        state.remainingSalary,
        state.unpaidBillsTotal,
        state.totalMonthlySpent,
        state.profile.monthlySalary,
        state.safeDailySpend
    ) {
        derivedStateOf {
            when {
                state.remainingSalary < state.unpaidBillsTotal ->
                    "Spider-Sense Alert • Unpaid bills exceed remaining balance" to JarvisCoral
                state.totalMonthlySpent > state.profile.monthlySalary * 0.7 ->
                    "Peter Tingle • Over 70% of monthly budget used" to JarvisAmber
                else ->
                    "Spider-Sense Clear • Safe daily spend: ${formatInr(state.safeDailySpend)}/day" to JarvisMint
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("command_hud_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Clean Hero Salary & Telemetry Arc Gauge
        item(key = "hero_gauge") {
            JarvisSalaryArcGauge(
                monthlySalary = state.profile.monthlySalary,
                remainingSalary = state.remainingSalary,
                totalSpent = state.totalMonthlySpent,
                safeDailySpend = state.safeDailySpend,
                netFriendsOweMe = state.totalFriendsOweMeNet,
                unpaidBillsReserve = state.unpaidBillsTotal,
                savingsGoal = state.profile.savingsGoal,
                daysLeft = state.daysRemainingInMonth
            )
        }

        // 2. Flat Single-Layer Spider-Sense Status + Suit Protocol Switcher
        item(key = "protocol_bar") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(JarvisCardSurface)
                    .border(1.dp, JarvisBorder, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Radar,
                        contentDescription = "Spider-Sense",
                        tint = peterTinglePair.second,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = peterTinglePair.first,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = JarvisTextPrimary
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val protocols = remember {
                        listOf(
                            "EDITH" to "E.D.I.T.H. Core",
                            "INSTANT_KILL" to "Instant Kill (Top Spends)",
                            "PIZZA_TIME" to "Pizza Time (Food)",
                            "NEIGHBORHOOD" to "Web of Friends"
                        )
                    }
                    protocols.forEach { (key, label) ->
                        val isSelected = activeSuitProtocol == key
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = if (isSelected) JarvisCyan else JarvisTextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) JarvisCyan.copy(alpha = 0.16f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isSelected) JarvisCyan.copy(alpha = 0.55f) else JarvisBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    if (key == "NEIGHBORHOOD") {
                                        onNavigateToFriends()
                                    } else {
                                        activeSuitProtocol = key
                                    }
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 3. Quick Command Action Strip
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showAddTxDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("log_upi_spend_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JarvisCyan,
                        contentColor = Color(0xFF061926)
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Log Spend", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log UPI Spend", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
                }

                OutlinedButton(
                    onClick = { showSmsParserPanel = !showSmsParserPanel },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("toggle_upi_sync_parser_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, JarvisBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = JarvisTextPrimary)
                ) {
                    Icon(
                        Icons.Default.Sync,
                        contentDescription = "Auto-Sync UPI",
                        tint = JarvisCyan,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("E.D.I.T.H. Sync", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
                }
            }
        }

        // 4. Expandable Zero-Overhead SMS_RECEIVED Listener & Regex Parser
        item(key = "sms_parser_panel") {
            AnimatedVisibility(visible = showSmsParserPanel) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(JarvisCardElevated)
                        .border(1.dp, JarvisBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = "E.D.I.T.H. UPI Telemetry Sync",
                                tint = JarvisCyan,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Zero-Overhead SMS Listener",
                                style = MaterialTheme.typography.titleMedium,
                                color = JarvisTextPrimary
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (!smsPermissionGranted) {
                                    smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                                }
                            },
                            modifier = Modifier.testTag("sms_permission_button"),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (smsPermissionGranted) JarvisMint else JarvisCyan),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sms,
                                contentDescription = "SMS Listener Status",
                                tint = if (smsPermissionGranted) JarvisMint else JarvisCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (smsPermissionGranted) "SMS_RECEIVED Ready" else "Enable Auto-SMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (smsPermissionGranted) JarvisMint else JarvisCyan
                            )
                        }
                    }

                    Text(
                        text = "Listens for incoming SMS_RECEIVED events (debited, spent, paid, UPI) with zero background battery drain, or test instant extraction below:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextSecondary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val presets = remember {
                            listOf(
                                "Delmar's Sub ₹240" to "Paid Rs. 240.00 to Delmar's Sub & Pickles via GPay UPI Ref SPIDEY616",
                                "Shawarma Palace ₹450" to "Debited INR 450.00 to Avengers Shawarma Palace via PhonePe Ref STARK3000",
                                "Wong's Tuna Melt ₹120" to "Paid Rs. 120 to Sanctum Sanctorum Tea via Paytm UPI ID WONG177A",
                                "Web Fluid Lab ₹380" to "Sent Rs. 380.00 to Horizon Labs Web Cartridges on BHIM UPI Ref PARKER99"
                            )
                        }
                        presets.forEach { (label, sample) ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisCyan,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(JarvisCardSurface)
                                    .border(1.dp, JarvisBorder, RoundedCornerShape(8.dp))
                                    .clickable { smsText = sample }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = smsText,
                        onValueChange = { smsText = it },
                        label = { Text("UPI Notification / SMS Text") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_sms_input"),
                        minLines = 2
                    )

                    Button(
                        onClick = {
                            if (smsText.isNotBlank()) {
                                UpiSmsBroadcastReceiver.extractUpiTransactionFast(smsText, context)?.let { fastTx ->
                                    LocalSmsSyncStore.appendTransaction(context, fastTx)
                                }
                                onParseUpiSms(smsText)
                                showSmsParserPanel = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_upi_parse_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisCyan,
                            contentColor = Color(0xFF061926)
                        )
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Extract & Sync to Store", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 5. Flat Single-Layer Friend Owed Shortcut Banner
        item(key = "friend_shortcut") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(JarvisCardSurface)
                    .border(1.dp, JarvisBorder, RoundedCornerShape(16.dp))
                    .clickable { onNavigateToFriends() }
                    .padding(14.dp)
                    .testTag("friend_summary_shortcut_card"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Friend Split & Owed Ledger",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisTextPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Added: ${formatInr(state.totalGrossOwedToMe)}  •  ✕ Repaid: ${formatInr(state.totalSubtractedFromOwed)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatInr(state.totalFriendsOweMeNet, showPlus = true),
                        style = MaterialTheme.typography.titleLarge.copy(color = JarvisMint)
                    )
                    Text(
                        text = "View details →",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisCyan
                    )
                }
            }
        }

        // 6. Central UPI Feed Header: Slim Instant Search Bar, Platform Chips & Category Chips
        item(key = "upi_filter_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activeSuitProtocol == "INSTANT_KILL") "Instant Kill • Top Spends First"
                        else "UPI Transactions",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisTextPrimary
                    )
                    Text(
                        text = "${filteredTransactions.size} synced",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisTextSecondary
                    )
                }

                // Slim Minimalist In-Memory Search Bar (Merchant, Amount, or Category)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search merchant, ₹ amount, or category...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisTextSecondary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search UPI Transactions",
                            tint = JarvisCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear Search",
                                    tint = JarvisTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = JarvisCardSurface,
                        unfocusedContainerColor = JarvisCardSurface,
                        focusedBorderColor = JarvisCyan.copy(alpha = 0.6f),
                        unfocusedBorderColor = JarvisBorder,
                        focusedTextColor = JarvisTextPrimary,
                        unfocusedTextColor = JarvisTextPrimary,
                        cursorColor = JarvisCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upi_search_input")
                )

                // UPI Platform Chips
                val platforms = remember { listOf("ALL", "GPay", "PhonePe", "Paytm", "BHIM", "Amazon Pay", "CRED") }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    platforms.forEach { platform ->
                        val selected = state.selectedUpiFilter.equals(platform, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectUpiFilter(platform) },
                            label = {
                                Text(
                                    text = platform,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = JarvisCyan.copy(alpha = 0.16f),
                                selectedLabelColor = JarvisCyan
                            )
                        )
                    }
                }

                // Category Chips
                val categoryChips = remember {
                    listOf(
                        "ALL" to "All Categories",
                        "Food & Dining" to "Food & Dining",
                        "Groceries" to "Groceries",
                        "Transport" to "Transport",
                        "Bills & Utilities" to "Bills & Utilities",
                        "Shopping" to "Shopping",
                        "Friend Split" to "Friend Split"
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categoryChips.forEach { (catKey, catLabel) ->
                        val selected = selectedCategoryFilter.equals(catKey, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategoryFilter = catKey },
                            label = {
                                Text(
                                    text = catLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = JarvisMint.copy(alpha = 0.16f),
                                selectedLabelColor = JarvisMint
                            ),
                            modifier = Modifier.testTag("category_chip_${catKey.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }
        }

        // 7. Empty State or Flat Single-Layer Transaction Feed
        if (filteredTransactions.isEmpty()) {
            item(key = "empty_feed") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(JarvisCardSurface)
                        .border(1.dp, JarvisBorder, RoundedCornerShape(18.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Empty Feed",
                        tint = JarvisCyan,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "E.D.I.T.H. Ledger Ready",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisTextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Log a UPI spend, paste an SMS in E.D.I.T.H. Sync, or load starter MCU transactions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onSeedDemoData,
                        modifier = Modifier.testTag("seed_demo_data_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisCyan,
                            contentColor = Color(0xFF061926)
                        )
                    ) {
                        Text("Load Starter MCU & UPI Data", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            items(filteredTransactions, key = { it.id }) { tx ->
                UpiTransactionCard(
                    transaction = tx,
                    highlightInstantKill = activeSuitProtocol == "INSTANT_KILL",
                    onDelete = { onDeleteTransaction(tx.id) }
                )
            }
        }

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showAddTxDialog) {
        AddUpiTransactionDialog(
            onDismiss = { showAddTxDialog = false },
            onConfirm = { title, amount, type, category, upiApp, refId ->
                onAddTransaction(title, amount, type, category, upiApp, refId)
                showAddTxDialog = false
            }
        )
    }
}

@Composable
private fun UpiTransactionCard(
    transaction: UpiTransaction,
    highlightInstantKill: Boolean = false,
    onDelete: () -> Unit
) {
    val isIncome = transaction.type == "INCOME"
    val amountColor = if (isIncome) JarvisMint else JarvisTextPrimary
    val platform = remember(transaction.upiApp) { UpiPlatform.fromLabel(transaction.upiApp) }
    val platformColor = remember(platform) { Color(platform.badgeHex) }
    val formattedDate = remember(transaction.occurredAtMillis) { formatExactDateTime(transaction.occurredAtMillis) }
    val formattedAmount = remember(transaction.amount, isIncome) {
        if (isIncome) "+${formatInr(transaction.amount)}" else "−${formatInr(transaction.amount)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(JarvisCardSurface)
            .border(
                1.dp,
                if (highlightInstantKill) JarvisAmber.copy(alpha = 0.45f) else JarvisBorder,
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("transaction_card_${transaction.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(platformColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = platform.shortCode,
                style = MaterialTheme.typography.labelLarge,
                color = platformColor
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = transaction.title,
                style = MaterialTheme.typography.titleMedium,
                color = JarvisTextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UpiPlatformBadge(upiApp = transaction.upiApp)
                Text(
                    text = "• ${transaction.category}",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTextSecondary
                )
                if (transaction.isAutoSynced) {
                    Text(
                        text = "• Synced",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = JarvisCyan
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = JarvisTextSecondary.copy(alpha = 0.75f)
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formattedAmount,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = amountColor
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Transaction",
                    tint = JarvisTextSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun AddUpiTransactionDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, amount: Double, type: String, category: String, upiApp: String, refId: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("EXPENSE") }
    var selectedUpi by remember { mutableStateOf("GPay") }
    var selectedCategory by remember { mutableStateOf("Food & Dining") }
    var refId by remember { mutableStateOf("") }

    val upiApps = remember { listOf("GPay", "PhonePe", "Paytm", "BHIM", "Amazon Pay", "CRED", "Cash/Bank") }
    val categories = remember { listOf("Food & Dining", "Groceries", "Transport", "Bills & Utilities", "Shopping", "Friend Split", "Salary") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Log UPI Transaction", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("EXPENSE" to "Expense (−)", "INCOME" to "Income (+)").forEach { (typeKey, label) ->
                        FilterChip(
                            selected = selectedType == typeKey,
                            onClick = { selectedType = typeKey },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Merchant / Description (e.g. Delmar's Deli)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_title_input")
                )

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount in ₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_amount_input")
                )

                Text("UPI Platform", style = MaterialTheme.typography.labelSmall, color = JarvisTextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    upiApps.forEach { app ->
                        FilterChip(
                            selected = selectedUpi == app,
                            onClick = { selectedUpi = app },
                            label = { Text(app, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Text("Category", style = MaterialTheme.typography.labelSmall, color = JarvisTextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = refId,
                    onValueChange = { refId = it },
                    label = { Text("UPI Ref / Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        onConfirm(
                            title.ifBlank { "UPI Spend" },
                            amt,
                            selectedType,
                            selectedCategory,
                            selectedUpi,
                            refId
                        )
                    }
                },
                modifier = Modifier.testTag("confirm_save_tx_button")
            ) {
                Text("Save Transaction")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
