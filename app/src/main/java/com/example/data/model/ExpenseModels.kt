package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Midhun",
    val monthlySalary: Double = 15000.0,
    val savingsGoal: Double = 3000.0,
    val salaryDay: Long = 1L,
    val autoSyncEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class UpiTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val type: String = "EXPENSE", // EXPENSE or INCOME
    val category: String = "Food & Dining",
    val upiApp: String = "GPay", // GPay, PhonePe, Paytm, BHIM, Amazon Pay, CRED, Cash/Bank
    val referenceId: String = "",
    val isAutoSynced: Boolean = false,
    val occurredAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FriendLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendName: String = "",
    val friendPhone: String = "",
    val upiId: String? = null,
    val title: String = "",
    val amount: Double = 0.0,
    val entryType: String = "OWED_TO_ME", // OWED_TO_ME (+ addition) or PAID_OR_SPENT_FOR_ME (- subtraction)
    val upiApp: String = "GPay",
    val occurredAtMillis: Long = 0L,
    val isCrossedOut: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class FriendBalanceSummary(
    val friendName: String,
    val friendPhone: String,
    val upiId: String? = null,
    val totalOwedToMe: Double,
    val totalPaidOrSpentForMe: Double,
    val netBalance: Double, // Positive = Friend owes Midhun; Negative = Midhun owes Friend
    val entries: List<FriendLedgerEntry>,
    val lastUpdatedMillis: Long
) {
    val name: String
        get() = friendName
}

@IgnoreExtraProperties
data class ExpenseGroup(
    @DocumentId val id: String = "",
    val userId: String = "",
    val groupName: String = "",
    val members: List<String> = emptyList(),
    val totalSpend: Double = 0.0,
    val myNetShareOwed: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class GroupExpenseItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val paidBy: String = "Me (Midhun)",
    val splitCount: Long = 2L,
    val upiApp: String = "GPay",
    val isSettled: Boolean = false,
    val occurredAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class RecurringBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val frequency: String = "MONTHLY", // WEEKLY or MONTHLY
    val dueDay: Long = 5L,
    val category: String = "Bills & Utilities",
    val upiApp: String = "GPay",
    val isPaidThisCycle: Boolean = false,
    val lastPaidAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class UpiPlatform(val label: String, val shortCode: String, val badgeHex: Long) {
    GPAY("GPay", "GP", 0xFF4285F4),
    PHONEPE("PhonePe", "PP", 0xFF8B5CF6),
    PAYTM("Paytm", "PT", 0xFF00BAF2),
    BHIM("BHIM", "BH", 0xFFFF6D00),
    AMAZON_PAY("Amazon Pay", "AP", 0xFFFF9900),
    CRED("CRED", "CR", 0xFF10B981),
    CASH_BANK("Cash/Bank", "CB", 0xFF64748B);

    companion object {
        fun fromLabel(label: String): UpiPlatform {
            return entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: GPAY
        }
    }
}
