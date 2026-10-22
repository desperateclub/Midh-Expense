package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import com.example.data.model.FriendBalanceSummary
import com.example.data.model.FriendLedgerEntry
import com.example.ui.components.CrossMarkSubtractedBadge
import com.example.ui.components.UpiPlatformBadge
import com.example.ui.components.formatExactDateTime
import com.example.ui.components.formatInr
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCardSurface
import com.example.ui.theme.JarvisCoral
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisMint
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.DashboardTelemetryState

private val UPI_ID_REGEX = Regex("^[\\w.-]+@[\\w.-]+$")

private data class UpiIdPromptRequest(
    val summary: FriendBalanceSummary,
    val launchSettleAfterSave: Boolean
)

@Composable
fun FriendLedgerScreen(
    state: DashboardTelemetryState,
    onAddFriendLedgerEntry: (
        friendName: String,
        friendPhone: String,
        title: String,
        amount: Double,
        entryType: String,
        upiApp: String,
        alsoLogInUpi: Boolean
    ) -> Unit,
    onToggleCrossMark: (entryId: String, crossedOut: Boolean) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onUpdateFriendUpiId: (friendName: String, upiId: String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var dialogInitialFriendName by remember { mutableStateOf("") }
    var dialogInitialPhone by remember { mutableStateOf("") }
    var dialogInitialType by remember { mutableStateOf("OWED_TO_ME") }
    var showEntryDialog by remember { mutableStateOf(false) }
    var settleUpiConfirmationSummary by remember { mutableStateOf<Pair<FriendBalanceSummary, String>?>(null) }
    var upiIdPromptRequest by remember { mutableStateOf<UpiIdPromptRequest?>(null) }

    fun launchNativeUpiIntent(summary: FriendBalanceSummary, targetUpiId: String) {
        val absBalance = abs(summary.netBalance).takeIf { it > 0.0 } ?: 1.0
        val formattedAmount = String.format(Locale.US, "%.2f", absBalance)
        val upiUri = Uri.parse(
            "upi://pay?pa=${Uri.encode(targetUpiId)}&pn=${Uri.encode(summary.name)}&am=$formattedAmount&cu=INR"
        )
        val upiIntent = Intent(Intent.ACTION_VIEW, upiUri)
        try {
            context.startActivity(upiIntent)
        } catch (_: ActivityNotFoundException) {
            // No external UPI app installed on emulator; show confirmation dialog below
        } catch (_: Exception) {
        }
        settleUpiConfirmationSummary = summary.copy(upiId = targetUpiId, friendPhone = targetUpiId) to upiUri.toString()
    }

    val formattedGrossOwed by remember(state.totalGrossOwedToMe) {
        derivedStateOf { "+${formatInr(state.totalGrossOwedToMe)}" }
    }
    val formattedSubtracted by remember(state.totalSubtractedFromOwed) {
        derivedStateOf { formatInr(state.totalSubtractedFromOwed) }
    }
    val formattedNetOwed by remember(state.totalFriendsOweMeNet) {
        derivedStateOf { formatInr(state.totalFriendsOweMeNet, showPlus = true) }
    }
    val existingFriendNames by remember(state.friendSummaries) {
        derivedStateOf { state.friendSummaries.map { it.friendName } }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("friend_ledger_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Master Mathematical Equation Container (Flat single-layer layout)
        item(key = "master_equation_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(JarvisCardSurface)
                    .border(1.dp, JarvisBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Friend Owed & Repayment Summary",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTextSecondary
                )
                Text(
                    text = "Real-Time Addition & Cross-Mark Subtraction",
                    style = MaterialTheme.typography.titleLarge,
                    color = JarvisTextPrimary
                )

                // Visual Equation Box: [ + Owed ]  -  [ ✕ Subtracted ]  =  [ Net Balance ]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E1420))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "I SPENT (+ADD)",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = JarvisTextSecondary
                        )
                        Text(
                            text = formattedGrossOwed,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = JarvisCyan
                            )
                        )
                    }

                    Text(
                        text = "−",
                        style = MaterialTheme.typography.headlineMedium,
                        color = JarvisCoral
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "✕ SUBTRACTED",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = JarvisCoral
                        )
                        Text(
                            text = formattedSubtracted,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = JarvisCoral,
                                textDecoration = TextDecoration.LineThrough
                            )
                        )
                    }

                    Text(
                        text = "=",
                        style = MaterialTheme.typography.headlineMedium,
                        color = JarvisMint
                    )

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "NET OWED TO ME",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = JarvisMint
                        )
                        Text(
                            text = formattedNetOwed,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (state.totalFriendsOweMeNet >= 0) JarvisMint else JarvisCoral
                            )
                        )
                    }
                }

                // Primary Action Buttons (+ Add Owed vs ✕ Subtract Repaid/Spent for Me)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            dialogInitialFriendName = ""
                            dialogInitialPhone = ""
                            dialogInitialType = "OWED_TO_ME"
                            showEntryDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_owed_to_me_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisMint,
                            contentColor = Color(0xFF002419)
                        )
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+ They Owe Me", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            dialogInitialFriendName = ""
                            dialogInitialPhone = ""
                            dialogInitialType = "PAID_OR_SPENT_FOR_ME"
                            showEntryDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("subtract_friend_paid_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, JarvisCoral.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = JarvisCoral)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("✕ Subtract / Paid", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        // 2. Per-Friend Detailed Cards with Timeline & Cross-Mark Deductions
        if (state.friendSummaries.isEmpty()) {
            item(key = "empty_friends_placeholder") {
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
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = "No Friends Logged",
                        tint = JarvisCyan,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No Friend Balances Yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisTextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap '+ They Owe Me' whenever you spend for a friend, and '✕ Subtract / Paid' when they pay you back or spend for you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextSecondary
                    )
                }
            }
        } else {
            items(state.friendSummaries, key = { it.friendName }) { summary ->
                FriendLedgerSummaryCard(
                    summary = summary,
                    onQuickAddOwed = {
                        dialogInitialFriendName = summary.friendName
                        dialogInitialPhone = summary.upiId ?: summary.friendPhone
                        dialogInitialType = "OWED_TO_ME"
                        showEntryDialog = true
                    },
                    onQuickSubtractPaid = {
                        dialogInitialFriendName = summary.friendName
                        dialogInitialPhone = summary.upiId ?: summary.friendPhone
                        dialogInitialType = "PAID_OR_SPENT_FOR_ME"
                        showEntryDialog = true
                    },
                    onSettleViaUpi = {
                        val existingUpiId = summary.upiId?.trim()
                        if (!existingUpiId.isNullOrBlank() && UPI_ID_REGEX.matches(existingUpiId)) {
                            // Saved UPI ID exists -> immediately launch native upi://pay intent
                            launchNativeUpiIntent(summary, existingUpiId)
                        } else {
                            // Missing UPI ID -> show lightweight autofill dialog, save, then launch intent
                            upiIdPromptRequest = UpiIdPromptRequest(
                                summary = summary,
                                launchSettleAfterSave = true
                            )
                        }
                    },
                    onEditUpiId = {
                        upiIdPromptRequest = UpiIdPromptRequest(
                            summary = summary,
                            launchSettleAfterSave = false
                        )
                    },
                    onToggleCrossMark = onToggleCrossMark,
                    onDeleteEntry = onDeleteEntry
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    // Lightweight UPI ID Autofill / Inline Edit Dialog
    upiIdPromptRequest?.let { request ->
        UpiIdAutofillDialog(
            friendName = request.summary.friendName,
            initialUpiId = request.summary.upiId.orEmpty(),
            launchSettleAfterSave = request.launchSettleAfterSave,
            netBalance = request.summary.netBalance,
            onDismiss = { upiIdPromptRequest = null },
            onSaveUpiId = { enteredUpiId ->
                val cleanUpiId = enteredUpiId.trim()
                onUpdateFriendUpiId(request.summary.friendName, cleanUpiId)
                val targetSummary = request.summary.copy(upiId = cleanUpiId, friendPhone = cleanUpiId)
                val shouldLaunch = request.launchSettleAfterSave
                upiIdPromptRequest = null
                if (shouldLaunch && cleanUpiId.isNotBlank()) {
                    launchNativeUpiIntent(targetSummary, cleanUpiId)
                }
            }
        )
    }

    settleUpiConfirmationSummary?.let { (summary, upiDeepLink) ->
        val absAmt = abs(summary.netBalance)
        AlertDialog(
            onDismissRequest = { settleUpiConfirmationSummary = null },
            title = {
                Text("Settle via UPI • ${summary.friendName}", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Launched Android UPI payment intent for ${summary.friendName} (${formatInr(absAmt)}).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextPrimary
                    )
                    Text(
                        text = upiDeepLink,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = JarvisCyan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0E1420))
                            .border(1.dp, JarvisBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    )
                    if (absAmt > 0.0) {
                        Text(
                            text = "Once payment is completed in GPay / PhonePe, tap below to automatically log the ✕ Subtracted settlement in your ledger:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisTextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                if (absAmt > 0.0) {
                    Button(
                        onClick = {
                            onAddFriendLedgerEntry(
                                summary.friendName,
                                summary.upiId ?: summary.friendPhone,
                                "Settled via UPI Deep-Link",
                                absAmt,
                                if (summary.netBalance > 0) "PAID_OR_SPENT_FOR_ME" else "OWED_TO_ME",
                                "GPay",
                                false
                            )
                            settleUpiConfirmationSummary = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisMint,
                            contentColor = Color(0xFF05241A)
                        ),
                        modifier = Modifier.testTag("confirm_upi_settle_record_button")
                    ) {
                        Text("Mark Settled in Ledger")
                    }
                } else {
                    TextButton(onClick = { settleUpiConfirmationSummary = null }) {
                        Text("Done")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { settleUpiConfirmationSummary = null }) {
                    Text("Close")
                }
            }
        )
    }

    if (showEntryDialog) {
        AddFriendLedgerDialog(
            initialFriendName = dialogInitialFriendName,
            initialPhone = dialogInitialPhone,
            initialEntryType = dialogInitialType,
            existingFriends = existingFriendNames,
            onDismiss = { showEntryDialog = false },
            onConfirm = { friendName, phone, title, amount, entryType, upiApp, alsoLog ->
                onAddFriendLedgerEntry(friendName, phone, title, amount, entryType, upiApp, alsoLog)
                showEntryDialog = false
            }
        )
    }
}

@Composable
private fun FriendLedgerSummaryCard(
    summary: FriendBalanceSummary,
    onQuickAddOwed: () -> Unit,
    onQuickSubtractPaid: () -> Unit,
    onSettleViaUpi: () -> Unit,
    onEditUpiId: () -> Unit,
    onToggleCrossMark: (entryId: String, crossedOut: Boolean) -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    val netColor by remember(summary.netBalance) {
        derivedStateOf {
            when {
                summary.netBalance > 0.0 -> JarvisMint
                summary.netBalance < 0.0 -> JarvisCoral
                else -> JarvisCyan
            }
        }
    }
    val formattedNetBalance by remember(summary.netBalance) {
        derivedStateOf { formatInr(summary.netBalance, showPlus = true) }
    }
    val formattedAbsBalance by remember(summary.netBalance) {
        derivedStateOf { formatInr(abs(summary.netBalance)) }
    }
    val hasSavedUpiId by remember(summary.upiId) {
        derivedStateOf { !summary.upiId.isNullOrBlank() }
    }

    // Flat single-layer container to avoid nested Card/Surface layouts for 60/120fps scrolling
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(JarvisCardSurface)
            .border(1.dp, JarvisBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("friend_card_${summary.friendName}"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Friend Header, Inline Editable UPI ID, Net Balance & Compact Settle via UPI Icon Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(JarvisCyan.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = summary.friendName.take(2).uppercase(),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = JarvisCyan
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = summary.friendName,
                        style = MaterialTheme.typography.titleLarge,
                        color = JarvisTextPrimary
                    )
                    // Inline Tappable / Editable UPI ID Pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (hasSavedUpiId) JarvisCyan.copy(alpha = 0.12f)
                                else Color(0xFF0E1420)
                            )
                            .border(
                                1.dp,
                                if (hasSavedUpiId) JarvisCyan.copy(alpha = 0.35f) else JarvisBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable(onClick = onEditUpiId)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                            .testTag("edit_friend_upi_id_${summary.friendName}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (hasSavedUpiId) "UPI: ${summary.upiId}" else "+ Set UPI ID",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            color = if (hasSavedUpiId) JarvisCyan else JarvisTextSecondary
                        )
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit UPI ID for ${summary.friendName}",
                            tint = if (hasSavedUpiId) JarvisCyan else JarvisTextSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = when {
                            summary.netBalance > 0 -> "OWES ME"
                            summary.netBalance < 0 -> "I OWE"
                            else -> "SETTLED"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = netColor
                    )
                    Text(
                        text = formattedNetBalance,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = netColor
                        )
                    )
                }

                // Compact 'Settle via UPI' IconButton directly in the friend header
                IconButton(
                    onClick = onSettleViaUpi,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(JarvisCyan.copy(alpha = 0.16f))
                        .border(1.dp, JarvisCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .testTag("settle_via_upi_icon_${summary.friendName}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Settle via UPI",
                        tint = JarvisCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Equation Bar for this Friend: Total Given - Subtracted = Net (flat Row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF091322))
                .border(1.dp, JarvisBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Added: +${formatInr(summary.totalOwedToMe)}",
                style = MaterialTheme.typography.labelSmall,
                color = JarvisCyan
            )
            Text(
                text = "✕ Subtracted: −${formatInr(summary.totalPaidOrSpentForMe)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    textDecoration = if (summary.totalPaidOrSpentForMe > 0) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = JarvisCoral
            )
            Text(
                text = "= $formattedNetBalance",
                style = MaterialTheme.typography.labelLarge,
                color = netColor
            )
        }

        // Per-Friend Quick Action Buttons (+ Add, ✕ Subtract, and Settle via UPI)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onQuickAddOwed,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 8.dp)
            ) {
                Text(
                    text = "+ Add Spend",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisCyan
                )
            }
            OutlinedButton(
                onClick = onQuickSubtractPaid,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, JarvisCoral.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 8.dp)
            ) {
                Text(
                    text = "✕ Subtract",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisCoral
                )
            }
            OutlinedButton(
                onClick = onSettleViaUpi,
                modifier = Modifier
                    .weight(1.15f)
                    .testTag("settle_via_upi_${summary.friendName}"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Settle via UPI",
                    tint = JarvisCyan,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "UPI ($formattedAbsBalance)",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisCyan
                )
            }
        }

        HorizontalDivider(color = JarvisBorder.copy(alpha = 0.6f))

        // Chronological Timestamped Entries List
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            summary.entries.forEach { entry ->
                FriendLedgerTimelineRow(
                    entry = entry,
                    onToggleCrossMark = { onToggleCrossMark(entry.id, !entry.isCrossedOut) },
                    onDelete = { onDeleteEntry(entry.id) }
                )
            }
        }
    }
}

@Composable
private fun UpiIdAutofillDialog(
    friendName: String,
    initialUpiId: String,
    launchSettleAfterSave: Boolean,
    netBalance: Double,
    onDismiss: () -> Unit,
    onSaveUpiId: (String) -> Unit
) {
    var upiIdInput by remember(friendName, initialUpiId) { mutableStateOf(initialUpiId) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val handleSuggestions = remember { listOf("@okaxis", "@oksbi", "@ybl", "@paytm", "@ibl") }

    val isFormatValid by remember(upiIdInput) {
        derivedStateOf {
            UPI_ID_REGEX.matches(upiIdInput.trim())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (launchSettleAfterSave) {
                    "Set UPI ID for $friendName"
                } else {
                    "Edit $friendName's UPI ID"
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (launchSettleAfterSave) {
                        "Enter $friendName's UPI ID once. It will be auto-saved to their ledger card and used to launch UPI settlement (${formatInr(abs(netBalance))}) immediately."
                    } else {
                        "Update the saved UPI ID for $friendName so future 'Settle via UPI' taps launch immediately."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisTextSecondary
                )

                OutlinedTextField(
                    value = upiIdInput,
                    onValueChange = {
                        upiIdInput = it
                        validationError = null
                    },
                    label = { Text("UPI ID (e.g. rahul@okaxis)") },
                    placeholder = {
                        val slug = friendName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "friend" }
                        Text("$slug@okaxis")
                    },
                    singleLine = true,
                    isError = validationError != null,
                    supportingText = {
                        if (validationError != null) {
                            Text(
                                text = validationError ?: "",
                                color = JarvisCoral,
                                style = MaterialTheme.typography.labelSmall
                            )
                        } else {
                            Text(
                                text = "Format: username@bankhandle (e.g. name@okaxis, phone@ybl)",
                                color = if (isFormatValid) JarvisMint else JarvisTextSecondary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("friend_upi_id_input")
                )

                // Quick UPI handle completion chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val basePrefix = upiIdInput.substringBefore("@").trim().ifBlank {
                        friendName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "friend" }
                    }
                    handleSuggestions.forEach { handle ->
                        FilterChip(
                            selected = upiIdInput.trim().endsWith(handle, ignoreCase = true),
                            onClick = {
                                upiIdInput = "$basePrefix$handle"
                                validationError = null
                            },
                            label = {
                                Text(
                                    text = handle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = upiIdInput.trim()
                    if (!UPI_ID_REGEX.matches(trimmed)) {
                        validationError = "Enter a valid UPI ID matching [\\w.-]+@[\\w.-]+ (e.g. name@okaxis)"
                    } else {
                        onSaveUpiId(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = JarvisCyan,
                    contentColor = Color(0xFF041E2B)
                ),
                modifier = Modifier.testTag("save_friend_upi_id_button")
            ) {
                Text(
                    text = if (launchSettleAfterSave) "Save & Settle via UPI" else "Save UPI ID",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun FriendLedgerTimelineRow(
    entry: FriendLedgerEntry,
    onToggleCrossMark: () -> Unit,
    onDelete: () -> Unit
) {
    val isSubtraction = entry.entryType == "PAID_OR_SPENT_FOR_ME"
    val rowBg = if (isSubtraction) {
        JarvisCoral.copy(alpha = 0.08f)
    } else {
        Color(0xFF0B1628)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = entry.isCrossedOut,
            onCheckedChange = { onToggleCrossMark() },
            modifier = Modifier.size(32.dp)
        )

        Spacer(modifier = Modifier.width(6.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (entry.isCrossedOut) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (entry.isCrossedOut) JarvisTextSecondary else JarvisTextPrimary
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Spend Timestamp",
                    tint = JarvisCyan,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = formatExactDateTime(entry.occurredAtMillis),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = JarvisTextSecondary
                )
                UpiPlatformBadge(upiApp = entry.upiApp)
            }

            if (isSubtraction || entry.isCrossedOut) {
                Spacer(modifier = Modifier.height(4.dp))
                CrossMarkSubtractedBadge(amount = entry.amount)
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (isSubtraction) "✕ −${formatInr(entry.amount)}" else "+${formatInr(entry.amount)}",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (isSubtraction || entry.isCrossedOut) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = if (isSubtraction) JarvisCoral else JarvisMint
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Entry",
                    tint = JarvisTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AddFriendLedgerDialog(
    initialFriendName: String,
    initialPhone: String,
    initialEntryType: String,
    existingFriends: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (
        friendName: String,
        phone: String,
        title: String,
        amount: Double,
        entryType: String,
        upiApp: String,
        alsoLogInUpi: Boolean
    ) -> Unit
) {
    var friendName by remember { mutableStateOf(initialFriendName) }
    var friendPhone by remember { mutableStateOf(initialPhone) }
    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var entryType by remember { mutableStateOf(initialEntryType) }
    var selectedUpi by remember { mutableStateOf("GPay") }
    var alsoLogInUpi by remember { mutableStateOf(true) }

    val upiApps = listOf("GPay", "PhonePe", "Paytm", "BHIM", "Amazon Pay", "Cash/Bank")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (entryType == "OWED_TO_ME") "+ Add Money Owed to Me" else "✕ Subtract Money (Paid / Spent for Me)",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = entryType == "OWED_TO_ME",
                        onClick = { entryType = "OWED_TO_ME" },
                        label = { Text("+ I Spent (Owed)") }
                    )
                    FilterChip(
                        selected = entryType == "PAID_OR_SPENT_FOR_ME",
                        onClick = { entryType = "PAID_OR_SPENT_FOR_ME" },
                        label = { Text("✕ Paid / Spent for Me") }
                    )
                }

                if (existingFriends.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingFriends.forEach { existing ->
                            FilterChip(
                                selected = friendName.equals(existing, ignoreCase = true),
                                onClick = { friendName = existing },
                                label = { Text(existing, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = friendName,
                    onValueChange = { friendName = it },
                    label = { Text("Friend Name (e.g. Rahul, Arun)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("friend_name_input")
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text(
                            if (entryType == "OWED_TO_ME") "What did you spend for? (e.g. Dinner, Ticket)"
                            else "How did they pay/spend for you? (e.g. GPay payback)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("friend_reason_input")
                )

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount in ₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("friend_amount_input")
                )

                Text("Payment Platform:", style = MaterialTheme.typography.labelSmall, color = JarvisCyan)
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    if (friendName.isNotBlank() && amt > 0.0) {
                        onConfirm(
                            friendName.trim(),
                            friendPhone.trim(),
                            title.ifBlank {
                                if (entryType == "OWED_TO_ME") "Spent for $friendName" else "Paid back / Spent for me"
                            },
                            amt,
                            entryType,
                            selectedUpi,
                            alsoLogInUpi
                        )
                    }
                },
                modifier = Modifier.testTag("confirm_friend_entry_button")
            ) {
                Text(if (entryType == "OWED_TO_ME") "+ Add to Owed" else "✕ Subtract Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
