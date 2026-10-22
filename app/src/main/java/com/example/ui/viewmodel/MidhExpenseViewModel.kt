package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ExpenseGroup
import com.example.data.model.FriendBalanceSummary
import com.example.data.model.FriendLedgerEntry
import com.example.data.model.GroupExpenseItem
import com.example.data.model.RecurringBill
import com.example.data.model.UpiTransaction
import com.example.data.model.UserProfile
import com.example.data.repository.MidhExpenseRepository
import com.example.receiver.LocalSmsSyncStore
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DashboardTelemetryState(
    val profile: UserProfile = UserProfile(),
    val transactions: List<UpiTransaction> = emptyList(),
    val friendEntries: List<FriendLedgerEntry> = emptyList(),
    val friendSummaries: List<FriendBalanceSummary> = emptyList(),
    val groups: List<ExpenseGroup> = emptyList(),
    val groupExpenses: List<GroupExpenseItem> = emptyList(),
    val bills: List<RecurringBill> = emptyList(),
    val totalMonthlySpent: Double = 0.0,
    val totalExtraIncome: Double = 0.0,
    val totalFriendsOweMeNet: Double = 0.0,
    val totalGrossOwedToMe: Double = 0.0,
    val totalSubtractedFromOwed: Double = 0.0,
    val unpaidBillsTotal: Double = 0.0,
    val remainingSalary: Double = 15000.0,
    val safeDailySpend: Double = 500.0,
    val daysRemainingInMonth: Int = 15,
    val selectedUpiFilter: String = "ALL",
    val statusBannerMessage: String? = null
)

class MidhExpenseViewModel(
    private val repository: MidhExpenseRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedUpiFilter = MutableStateFlow("ALL")
    val selectedUpiFilter: StateFlow<String> = _selectedUpiFilter.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _friendUpiIdOverrides = MutableStateFlow<Map<String, String?>>(emptyMap())

    private val profileFlow = repository.observeUserProfile(currentUserId)
        .map { it ?: UserProfile(userId = currentUserId, displayName = "Midhun", monthlySalary = 15000.0, savingsGoal = 3000.0) }
        .catch { e ->
            Log.w(TAG, "Error observing profile", e)
            emit(UserProfile(userId = currentUserId, displayName = "Midhun", monthlySalary = 15000.0, savingsGoal = 3000.0))
        }

    private val transactionsFlow = combine(
        repository.observeTransactions(currentUserId).catch { e ->
            Log.w(TAG, "Error observing transactions", e)
            _statusBanner.value = e.localizedMessage ?: "Failed to sync transactions"
            emit(emptyList())
        },
        LocalSmsSyncStore.liveSmsTransactions
    ) { cloudList, localSmsList ->
        if (localSmsList.isEmpty()) {
            cloudList
        } else {
            val cloudRefs = cloudList.mapNotNull { it.referenceId.takeIf { ref -> ref.isNotBlank() } }.toSet()
            val unsyncedLocal = localSmsList.filter { local ->
                local.referenceId.isBlank() || local.referenceId !in cloudRefs
            }
            (unsyncedLocal + cloudList).sortedByDescending { it.occurredAtMillis }
        }
    }

    private val friendLedgersFlow = repository.observeFriendLedgers(currentUserId)
        .catch { e ->
            Log.w(TAG, "Error observing friend ledgers", e)
            _statusBanner.value = e.localizedMessage ?: "Failed to sync friend ledger"
            emit(emptyList())
        }

    private val groupsFlow = repository.observeGroups(currentUserId)
        .catch { e ->
            Log.w(TAG, "Error observing groups", e)
            emit(emptyList())
        }

    private val groupExpensesFlow = repository.observeGroupExpenses(currentUserId)
        .catch { e ->
            Log.w(TAG, "Error observing group expenses", e)
            emit(emptyList())
        }

    private val billsFlow = repository.observeBills(currentUserId)
        .catch { e ->
            Log.w(TAG, "Error observing bills", e)
            emit(emptyList())
        }

    val uiState: StateFlow<UiState<DashboardTelemetryState>> = combine(
        profileFlow,
        transactionsFlow,
        friendLedgersFlow,
        groupsFlow,
        groupExpensesFlow,
        billsFlow,
        _selectedUpiFilter,
        _statusBanner,
        _friendUpiIdOverrides
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profile = values[0] as UserProfile
        @Suppress("UNCHECKED_CAST")
        val transactions = values[1] as List<UpiTransaction>
        @Suppress("UNCHECKED_CAST")
        val friendEntries = values[2] as List<FriendLedgerEntry>
        @Suppress("UNCHECKED_CAST")
        val groups = values[3] as List<ExpenseGroup>
        @Suppress("UNCHECKED_CAST")
        val groupExpenses = values[4] as List<GroupExpenseItem>
        @Suppress("UNCHECKED_CAST")
        val bills = values[5] as List<RecurringBill>
        val upiFilter = values[6] as String
        val banner = values[7] as String?
        @Suppress("UNCHECKED_CAST")
        val upiOverrides = values[8] as Map<String, String?>

        // Build Friend Balance Summaries with exact + Owed, - Subtracted math, and saved upiId
        val groupedByFriend = friendEntries.groupBy { it.friendName.trim().lowercase() }
        val friendSummaries = groupedByFriend.entries.map { (friendKey, entries) ->
            val displayFriendName = entries.first().friendName
            val phone = entries.firstOrNull { it.friendPhone.isNotBlank() }?.friendPhone ?: ""
            val resolvedUpiId = if (upiOverrides.containsKey(friendKey)) {
                upiOverrides[friendKey]?.takeIf { it.isNotBlank() }
            } else {
                entries.firstNotNullOfOrNull { it.upiId?.trim()?.takeIf { id -> id.isNotBlank() } }
                    ?: entries.firstOrNull { it.friendPhone.contains("@") }?.friendPhone?.trim()
            }
            val totalOwed = entries
                .filter { it.entryType == "OWED_TO_ME" }
                .sumOf { it.amount }
            val totalPaidOrSpentForMe = entries
                .filter { it.entryType == "PAID_OR_SPENT_FOR_ME" }
                .sumOf { it.amount }
            val net = totalOwed - totalPaidOrSpentForMe
            FriendBalanceSummary(
                friendName = displayFriendName,
                friendPhone = resolvedUpiId ?: phone,
                upiId = resolvedUpiId,
                totalOwedToMe = totalOwed,
                totalPaidOrSpentForMe = totalPaidOrSpentForMe,
                netBalance = net,
                entries = entries.sortedByDescending { it.occurredAtMillis },
                lastUpdatedMillis = entries.maxOfOrNull { it.occurredAtMillis } ?: 0L
            )
        }.sortedByDescending { it.netBalance }

        val totalMonthlySpent = transactions.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val totalExtraIncome = transactions.filter { it.type == "INCOME" }.sumOf { it.amount }

        val totalGrossOwedToMe = friendSummaries.sumOf { it.totalOwedToMe }
        val totalSubtractedFromOwed = friendSummaries.sumOf { it.totalPaidOrSpentForMe }
        val totalFriendsOweMeNet = friendSummaries.sumOf { it.netBalance }

        val unpaidBillsTotal = bills.filter { !it.isPaidThisCycle }.sumOf {
            if (it.frequency == "WEEKLY") it.amount * 4.0 else it.amount
        }

        val remainingSalary = profile.monthlySalary + totalExtraIncome - totalMonthlySpent
        val cal = Calendar.getInstance()
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val daysLeft = (maxDay - currentDay + 1).coerceAtLeast(1)
        val spendableAfterSavingsAndBills = (remainingSalary - profile.savingsGoal - unpaidBillsTotal).coerceAtLeast(0.0)
        val safeDaily = spendableAfterSavingsAndBills / daysLeft.toDouble()

        val state = DashboardTelemetryState(
            profile = profile,
            transactions = transactions,
            friendEntries = friendEntries,
            friendSummaries = friendSummaries,
            groups = groups,
            groupExpenses = groupExpenses,
            bills = bills,
            totalMonthlySpent = totalMonthlySpent,
            totalExtraIncome = totalExtraIncome,
            totalFriendsOweMeNet = totalFriendsOweMeNet,
            totalGrossOwedToMe = totalGrossOwedToMe,
            totalSubtractedFromOwed = totalSubtractedFromOwed,
            unpaidBillsTotal = unpaidBillsTotal,
            remainingSalary = remainingSalary,
            safeDailySpend = safeDaily,
            daysRemainingInMonth = daysLeft,
            selectedUpiFilter = upiFilter,
            statusBannerMessage = banner
        )
        UiState.Success(state) as UiState<DashboardTelemetryState>
    }.catch { error ->
        Log.w(TAG, "Error building dashboard telemetry state", error)
        emit(UiState.Error(error.message ?: "Failed to load financial telemetry"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    init {
        viewModelScope.launch {
            repository.ensureOrSaveUserProfile()
        }
    }

    fun setUpiFilter(platform: String) {
        _selectedUpiFilter.value = platform
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun updateSalaryConfig(
        displayName: String,
        monthlySalary: Double,
        savingsGoal: Double,
        salaryDay: Long,
        autoSyncEnabled: Boolean
    ) {
        viewModelScope.launch {
            val res = repository.ensureOrSaveUserProfile(
                displayName = displayName,
                monthlySalary = monthlySalary,
                savingsGoal = savingsGoal,
                salaryDay = salaryDay,
                autoSyncEnabled = autoSyncEnabled
            )
            if (res.isSuccess) {
                _statusBanner.value = "Salary & Jarvis HUD parameters updated in Cloud."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update settings"
            }
        }
    }

    fun addUpiTransaction(
        title: String,
        amount: Double,
        type: String,
        category: String,
        upiApp: String,
        referenceId: String
    ) {
        viewModelScope.launch {
            val res = repository.addTransaction(
                title = title,
                amount = amount,
                type = type,
                category = category,
                upiApp = upiApp,
                referenceId = referenceId,
                isAutoSynced = false,
                occurredAtMillis = System.currentTimeMillis()
            )
            if (res.isSuccess) {
                _statusBanner.value = "Logged ₹${amount.toInt()} on $upiApp to Cloud Vault."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to log transaction"
            }
        }
    }

    fun parseUpiSmsAndSync(rawSms: String) {
        viewModelScope.launch {
            val res = repository.parseAndSyncUpiMessage(rawSms)
            if (res.isSuccess) {
                _statusBanner.value = "UPI Alert Auto-Parsed & Synced to Central Dashboard!"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to parse UPI message"
            }
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(txId)
        }
    }

    fun addFriendLedgerEntry(
        friendName: String,
        friendPhone: String,
        title: String,
        amount: Double,
        entryType: String,
        upiApp: String,
        alsoLogInUpiTransactions: Boolean
    ) {
        viewModelScope.launch {
            val friendKey = friendName.trim().lowercase()
            val savedUpiId = _friendUpiIdOverrides.value[friendKey]
                ?: friendPhone.trim().takeIf { it.contains("@") }
            val res = repository.addFriendLedgerEntry(
                friendName = friendName,
                friendPhone = savedUpiId ?: friendPhone,
                title = title,
                amount = amount,
                entryType = entryType,
                upiApp = upiApp,
                occurredAtMillis = System.currentTimeMillis(),
                alsoLogInUpiTransactions = alsoLogInUpiTransactions,
                upiId = savedUpiId
            )
            if (res.isSuccess) {
                val actionText = if (entryType == "OWED_TO_ME") {
                    "+₹${amount.toInt()} added to $friendName's owed balance"
                } else {
                    "✕ −₹${amount.toInt()} subtracted from $friendName's balance"
                }
                _statusBanner.value = actionText
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to record friend entry"
            }
        }
    }

    fun updateFriendUpiId(friendName: String, upiId: String) {
        val cleanName = friendName.trim()
        val cleanUpiId = upiId.trim()
        val friendKey = cleanName.lowercase()
        _friendUpiIdOverrides.value = _friendUpiIdOverrides.value + (friendKey to cleanUpiId.ifBlank { null })
        viewModelScope.launch {
            val res = repository.updateFriendUpiId(cleanName, cleanUpiId)
            if (res.isSuccess) {
                _statusBanner.value = if (cleanUpiId.isNotBlank()) {
                    "Saved UPI ID ($cleanUpiId) for $cleanName"
                } else {
                    "Cleared saved UPI ID for $cleanName"
                }
            }
        }
    }

    fun toggleFriendEntryCrossMark(entryId: String, crossedOut: Boolean) {
        viewModelScope.launch {
            repository.toggleFriendEntryCrossedOut(entryId, crossedOut)
        }
    }

    fun deleteFriendLedgerEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteFriendLedgerEntry(entryId)
        }
    }

    fun createGroup(groupName: String, membersCsv: String) {
        viewModelScope.launch {
            val memberList = membersCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val res = repository.createGroup(groupName, memberList)
            if (res.isSuccess) {
                _statusBanner.value = "Group '$groupName' created in Cloud."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to create group"
            }
        }
    }

    fun addGroupExpense(
        group: ExpenseGroup,
        title: String,
        amount: Double,
        paidBy: String,
        upiApp: String
    ) {
        viewModelScope.launch {
            val res = repository.addGroupExpense(
                group = group,
                title = title,
                amount = amount,
                paidBy = paidBy,
                upiApp = upiApp
            )
            if (res.isSuccess) {
                _statusBanner.value = "Split ₹${amount.toInt()} across ${group.members.size} members in ${group.groupName}."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add group split"
            }
        }
    }

    fun toggleGroupExpenseSettled(expense: GroupExpenseItem, settled: Boolean) {
        viewModelScope.launch {
            repository.toggleGroupExpenseSettled(expense, settled)
        }
    }

    fun deleteGroup(groupId: String) {
        viewModelScope.launch {
            repository.deleteGroup(groupId)
        }
    }

    fun addRecurringBill(
        title: String,
        amount: Double,
        frequency: String,
        dueDay: Long,
        category: String,
        upiApp: String
    ) {
        viewModelScope.launch {
            val res = repository.addRecurringBill(
                title = title,
                amount = amount,
                frequency = frequency,
                dueDay = dueDay,
                category = category,
                upiApp = upiApp
            )
            if (res.isSuccess) {
                _statusBanner.value = "Recurring $frequency bill '$title' scheduled."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add recurring bill"
            }
        }
    }

    fun toggleBillPaid(bill: RecurringBill, paid: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleBillPaidStatus(bill, paid)
            if (res.isSuccess && paid) {
                _statusBanner.value = "Marked '${bill.title}' paid via ${bill.upiApp} & synced to expenses!"
            }
        }
    }

    fun deleteBill(billId: String) {
        viewModelScope.launch {
            repository.deleteBill(billId)
        }
    }

    fun seedDemoTelemetryData() {
        viewModelScope.launch {
            val res = repository.seedStarterTelemetryData()
            if (res.isSuccess) {
                _statusBanner.value = "Loaded ₹15K Salaried Telemetry, Multi-UPI Sync & Friend Splits!"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to load starter data"
            }
        }
    }

    fun wipeAllCloudData() {
        viewModelScope.launch {
            val res = repository.clearAllUserCloudData()
            if (res.isSuccess) {
                _statusBanner.value = "Cloud Vault purged. All transactions, splits, and bills cleared."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to purge cloud vault"
            }
        }
    }

    private companion object {
        const val TAG = "MidhExpenseVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
