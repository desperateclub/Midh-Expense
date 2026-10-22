package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ExpenseGroup
import com.example.data.model.GroupExpenseItem
import com.example.data.model.RecurringBill
import com.example.ui.components.UpiPlatformBadge
import com.example.ui.components.formatExactDateTime
import com.example.ui.components.formatInr
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCardElevated
import com.example.ui.theme.JarvisCardSurface
import com.example.ui.theme.JarvisCoral
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisMint
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.DashboardTelemetryState

@Composable
fun GroupsAndBillsScreen(
    state: DashboardTelemetryState,
    onCreateGroup: (groupName: String, membersCsv: String) -> Unit,
    onAddGroupExpense: (group: ExpenseGroup, title: String, amount: Double, paidBy: String, upiApp: String) -> Unit,
    onToggleGroupExpenseSettled: (GroupExpenseItem, Boolean) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onAddRecurringBill: (title: String, amount: Double, frequency: String, dueDay: Long, category: String, upiApp: String) -> Unit,
    onToggleBillPaid: (RecurringBill, Boolean) -> Unit,
    onDeleteBill: (String) -> Unit
) {
    var selectedSubTab by remember { mutableStateOf("GROUPS") } // GROUPS or BILLS
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var activeGroupForExpense by remember { mutableStateOf<ExpenseGroup?>(null) }
    var showAddBillDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("groups_and_bills_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Sub-Tab Switcher (Shared Groups vs Weekly/Monthly Payable Bills)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(JarvisCardSurface)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { selectedSubTab = "GROUPS" },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("subtab_groups_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedSubTab == "GROUPS") JarvisCyan else Color.Transparent,
                        contentColor = if (selectedSubTab == "GROUPS") Color(0xFF001E28) else JarvisTextSecondary
                    )
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shared Groups (${state.groups.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = { selectedSubTab = "BILLS" },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("subtab_bills_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedSubTab == "BILLS") JarvisAmber else Color.Transparent,
                        contentColor = if (selectedSubTab == "BILLS") Color(0xFF231500) else JarvisTextSecondary
                    )
                ) {
                    Icon(Icons.Default.EventRepeat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Recurring Bills (${state.bills.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        if (selectedSubTab == "GROUPS") {
            // Groups Header Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                    border = BorderStroke(1.dp, JarvisBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shared Expense Groups",
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisTextSecondary
                            )
                            Text(
                                text = "Split Room, Trip & Mess Spends",
                                style = MaterialTheme.typography.titleLarge,
                                color = JarvisTextPrimary
                            )
                            Text(
                                text = "Create groups, add members & track real-time per-head shares.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = { showCreateGroupDialog = true },
                            modifier = Modifier.testTag("create_group_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JarvisCyan,
                                contentColor = Color(0xFF061926)
                            )
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Group", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (state.groups.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                        border = BorderStroke(1.dp, JarvisBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No Shared Expense Groups Yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Tap 'New Group' above to create a group with your friends or flatmates.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisTextSecondary
                            )
                        }
                    }
                }
            } else {
                items(state.groups, key = { it.id }) { group ->
                    val expensesForGroup = state.groupExpenses.filter { it.groupId == group.id }
                    GroupDetailCard(
                        group = group,
                        expenses = expensesForGroup,
                        onAddExpenseClick = { activeGroupForExpense = group },
                        onToggleSettled = onToggleGroupExpenseSettled,
                        onDeleteGroup = { onDeleteGroup(group.id) }
                    )
                }
            }
        } else {
            // Bills Header Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                    border = BorderStroke(1.dp, JarvisBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WEEKLY & MONTHLY PAYABLE BILLS",
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisAmber
                            )
                            Text(
                                text = "Unpaid Cycle Reserve: ${formatInr(state.unpaidBillsTotal)}",
                                style = MaterialTheme.typography.titleLarge,
                                color = JarvisTextPrimary
                            )
                            Text(
                                text = "Automatically reserved from your ₹15K salary so you never miss rent, mess, or recharge bills.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = { showAddBillDialog = true },
                            modifier = Modifier.testTag("add_recurring_bill_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JarvisAmber,
                                contentColor = Color(0xFF241600)
                            )
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Bill", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (state.bills.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                        border = BorderStroke(1.dp, JarvisBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No Weekly or Monthly Bills Scheduled", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Tap 'Add Bill' to schedule recurring weekly mess bills or monthly rent & utility bills.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisTextSecondary
                            )
                        }
                    }
                }
            } else {
                items(state.bills, key = { it.id }) { bill ->
                    RecurringBillCard(
                        bill = bill,
                        onTogglePaid = { onToggleBillPaid(bill, !bill.isPaidThisCycle) },
                        onDelete = { onDeleteBill(bill.id) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onConfirm = { name, membersCsv ->
                onCreateGroup(name, membersCsv)
                showCreateGroupDialog = false
            }
        )
    }

    activeGroupForExpense?.let { group ->
        AddGroupExpenseDialog(
            group = group,
            onDismiss = { activeGroupForExpense = null },
            onConfirm = { title, amount, paidBy, upiApp ->
                onAddGroupExpense(group, title, amount, paidBy, upiApp)
                activeGroupForExpense = null
            }
        )
    }

    if (showAddBillDialog) {
        AddRecurringBillDialog(
            onDismiss = { showAddBillDialog = false },
            onConfirm = { title, amount, frequency, dueDay, category, upiApp ->
                onAddRecurringBill(title, amount, frequency, dueDay, category, upiApp)
                showAddBillDialog = false
            }
        )
    }
}

@Composable
private fun GroupDetailCard(
    group: ExpenseGroup,
    expenses: List<GroupExpenseItem>,
    onAddExpenseClick: () -> Unit,
    onToggleSettled: (GroupExpenseItem, Boolean) -> Unit,
    onDeleteGroup: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
        border = BorderStroke(1.dp, JarvisBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.groupName,
                        style = MaterialTheme.typography.titleLarge,
                        color = JarvisTextPrimary
                    )
                    Text(
                        text = "Members (${group.members.size}): ${group.members.joinToString(", ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisTextSecondary
                    )
                }
                IconButton(onClick = onDeleteGroup) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete Group",
                        tint = JarvisTextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF091322))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("TOTAL GROUP SPEND", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = JarvisTextSecondary)
                    Text(formatInr(group.totalSpend), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("MY NET GROUP SHARE", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = JarvisMint)
                    Text(
                        text = formatInr(group.myNetShareOwed, showPlus = true),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (group.myNetShareOwed >= 0) JarvisMint else JarvisCoral
                        )
                    )
                }
            }

            OutlinedButton(
                onClick = onAddExpenseClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.6f))
            ) {
                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp), tint = JarvisCyan)
                Spacer(modifier = Modifier.width(6.dp))
                Text("+ Split New Expense in ${group.groupName}", color = JarvisCyan)
            }

            if (expenses.isNotEmpty()) {
                HorizontalDivider(color = JarvisBorder.copy(alpha = 0.5f))
                expenses.forEach { item ->
                    val perHead = item.amount / item.splitCount.coerceAtLeast(1L).toDouble()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A1424))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.isSettled,
                            onCheckedChange = { onToggleSettled(item, it) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = if (item.isSettled) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (item.isSettled) JarvisTextSecondary else JarvisTextPrimary
                            )
                            Text(
                                text = "Paid by ${item.paidBy} • ${formatInr(perHead)}/member • ${formatExactDateTime(item.occurredAtMillis)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = JarvisTextSecondary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatInr(item.amount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    textDecoration = if (item.isSettled) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (item.isSettled) JarvisTextSecondary else JarvisCyan
                            )
                            UpiPlatformBadge(upiApp = item.upiApp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringBillCard(
    bill: RecurringBill,
    onTogglePaid: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = if (bill.isPaidThisCycle) JarvisEmerald else JarvisAmber

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = bill.frequency,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    UpiPlatformBadge(upiApp = bill.upiApp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = bill.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (bill.isPaidThisCycle) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = JarvisTextPrimary
                )
                Text(
                    text = if (bill.frequency == "WEEKLY") "Due every week (Day ${bill.dueDay})"
                    else "Due on Day ${bill.dueDay} of every month",
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisTextSecondary
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatInr(bill.amount),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = statusColor
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onTogglePaid,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (bill.isPaidThisCycle) JarvisEmerald.copy(alpha = 0.25f) else JarvisAmber,
                            contentColor = if (bill.isPaidThisCycle) JarvisEmerald else Color(0xFF241600)
                        )
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (bill.isPaidThisCycle) "Paid ✓" else "Pay via UPI",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete Bill",
                            tint = JarvisTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onConfirm: (groupName: String, membersCsv: String) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var membersCsv by remember { mutableStateOf("Rahul, Arun, Vishnu") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Shared Expense Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Group Name (e.g. Flatmates, Wayanad Trip)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = membersCsv,
                    onValueChange = { membersCsv = it },
                    label = { Text("Members (comma separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (groupName.isNotBlank()) {
                        onConfirm(groupName, membersCsv)
                    }
                }
            ) {
                Text("Create Group")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddGroupExpenseDialog(
    group: ExpenseGroup,
    onDismiss: () -> Unit,
    onConfirm: (title: String, amount: Double, paidBy: String, upiApp: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var paidBy by remember { mutableStateOf(group.members.firstOrNull() ?: "Me (Midhun)") }
    var selectedUpi by remember { mutableStateOf("GPay") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split Expense in ${group.groupName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What was it for? (e.g. Groceries, Dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Total Amount (₹) to split by ${group.members.size}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Paid By:", style = MaterialTheme.typography.labelSmall, color = JarvisCyan)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    group.members.forEach { member ->
                        FilterChip(
                            selected = paidBy == member,
                            onClick = { paidBy = member },
                            label = { Text(member, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        onConfirm(title.ifBlank { "Shared Spend" }, amt, paidBy, selectedUpi)
                    }
                }
            ) {
                Text("Split Equally")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddRecurringBillDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, amount: Double, frequency: String, dueDay: Long, category: String, upiApp: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("MONTHLY") }
    var dueDayStr by remember { mutableStateOf("5") }
    var upiApp by remember { mutableStateOf("GPay") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Weekly / Monthly Bill") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = frequency == "MONTHLY",
                        onClick = { frequency = "MONTHLY" },
                        label = { Text("Monthly Bill") }
                    )
                    FilterChip(
                        selected = frequency == "WEEKLY",
                        onClick = { frequency = "WEEKLY" },
                        label = { Text("Weekly Bill") }
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Bill Name (e.g. Room Rent, Mess Bill, Wi-Fi)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount in ₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueDayStr,
                    onValueChange = { dueDayStr = it },
                    label = { Text(if (frequency == "WEEKLY") "Day of Week (1-7)" else "Due Day of Month (1-31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    val day = dueDayStr.toLongOrNull() ?: 5L
                    if (title.isNotBlank() && amt > 0.0) {
                        onConfirm(title, amt, frequency, day, "Bills & Utilities", upiApp)
                    }
                }
            ) {
                Text("Save Bill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
