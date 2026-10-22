package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ExpenseGroup
import com.example.data.model.FriendLedgerEntry
import com.example.data.model.GroupExpenseItem
import com.example.data.model.RecurringBill
import com.example.data.model.UpiTransaction
import com.example.data.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MidhExpenseRepository(
    private val db: FirebaseFirestore,
    private val explicitUserId: String? = null
) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth: FirebaseAuth
        get() = FirebaseAuth.getInstance()

    private fun requireUserId(): String {
        return explicitUserId?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    // --- 1. User Profile & Salary Configuration ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { error ->
                if (error is Exception) handleFirestoreError(error, OperationType.GET, path)
                throw error
            }
    }

    suspend fun ensureOrSaveUserProfile(
        displayName: String = "Midhun",
        monthlySalary: Double = 15000.0,
        savingsGoal: Double = 3000.0,
        salaryDay: Long = 1L,
        autoSyncEnabled: Boolean = true
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid)
        val existingSnap = try {
            docRef.get().await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            throw e
        }

        val cleanName = displayName.trim().ifBlank { "Midhun" }.take(80)
        val safeSalary = monthlySalary.coerceIn(0.0, 100000000.0)
        val safeSavings = savingsGoal.coerceIn(0.0, 100000000.0)
        val safeDay = salaryDay.coerceIn(1L, 31L)

        try {
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "monthlySalary" to safeSalary,
                    "savingsGoal" to safeSavings,
                    "salaryDay" to safeDay,
                    "autoSyncEnabled" to autoSyncEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to cleanName,
                    "monthlySalary" to safeSalary,
                    "savingsGoal" to safeSavings,
                    "salaryDay" to safeDay,
                    "autoSyncEnabled" to autoSyncEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingSnap.exists()) OperationType.UPDATE else OperationType.CREATE
            handleFirestoreError(e, op, docRef.path)
            throw e
        }
    }

    // --- 2. Central UPI Transactions Aggregator ---

    fun observeTransactions(userId: String): Flow<List<UpiTransaction>> {
        val path = "users/$userId/transactions"
        return db.collection("users").document(userId).collection("transactions")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    UpiTransaction::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.occurredAtMillis }
            }
            .catch { error ->
                if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun getTransactions(userId: String): Result<List<UpiTransaction>> = runCatching {
        val path = "users/$userId/transactions"
        try {
            val snapshot = db.collection("users").document(userId).collection("transactions")
                .get()
                .await()
            snapshot.toObjects(
                UpiTransaction::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.occurredAtMillis }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    suspend fun addTransaction(
        title: String,
        amount: Double,
        type: String = "EXPENSE",
        category: String = "Food & Dining",
        upiApp: String = "GPay",
        referenceId: String = "",
        isAutoSynced: Boolean = false,
        occurredAtMillis: Long = System.currentTimeMillis()
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val docId = "tx_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docRef = db.collection("users").document(uid).collection("transactions").document(docId)
        val payload = mapOf(
            "userId" to uid,
            "title" to title.trim().ifBlank { "UPI Spend" }.take(120),
            "amount" to amount.coerceIn(0.01, 10000000.0),
            "type" to if (type == "INCOME") "INCOME" else "EXPENSE",
            "category" to category.trim().ifBlank { "General" }.take(50),
            "upiApp" to upiApp.trim().ifBlank { "GPay" }.take(40),
            "referenceId" to referenceId.trim().take(60),
            "isAutoSynced" to isAutoSynced,
            "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            docId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteTransaction(transactionId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("transactions").document(transactionId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // --- 3. Friend Ledger (+ Owed to Me / - Paid or Spent for Me with Cross Mark) ---

    fun observeFriendLedgers(userId: String): Flow<List<FriendLedgerEntry>> {
        val path = "users/$userId/friend_ledgers"
        return db.collection("users").document(userId).collection("friend_ledgers")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FriendLedgerEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.occurredAtMillis }
            }
            .catch { error ->
                if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun addFriendLedgerEntry(
        friendName: String,
        friendPhone: String = "",
        title: String,
        amount: Double,
        entryType: String, // "OWED_TO_ME" or "PAID_OR_SPENT_FOR_ME"
        upiApp: String = "GPay",
        occurredAtMillis: Long = System.currentTimeMillis(),
        alsoLogInUpiTransactions: Boolean = true,
        upiId: String? = null
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val cleanEntryType = if (entryType == "PAID_OR_SPENT_FOR_ME") "PAID_OR_SPENT_FOR_ME" else "OWED_TO_ME"
        val docId = "fl_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docRef = db.collection("users").document(uid).collection("friend_ledgers").document(docId)
        val resolvedUpiId = upiId?.trim()?.takeIf { it.isNotBlank() }?.take(80)
            ?: friendPhone.trim().takeIf { it.contains("@") }?.take(80)
        val payload = buildMap<String, Any?> {
            put("userId", uid)
            put("friendName", friendName.trim().ifBlank { "Friend" }.take(80))
            put("friendPhone", (resolvedUpiId ?: friendPhone.trim()).take(80))
            put("upiId", resolvedUpiId)
            put(
                "title",
                title.trim().ifBlank {
                    if (cleanEntryType == "OWED_TO_ME") "Spent for $friendName" else "Paid back / Spent for me"
                }.take(120)
            )
            put("amount", amount.coerceIn(0.01, 10000000.0))
            put("entryType", cleanEntryType)
            put("upiApp", upiApp.trim().ifBlank { "GPay" }.take(40))
            put("occurredAtMillis", occurredAtMillis.coerceAtLeast(1L))
            put("isCrossedOut", cleanEntryType == "PAID_OR_SPENT_FOR_ME")
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        try {
            docRef.set(payload).await()
            if (alsoLogInUpiTransactions && cleanEntryType == "OWED_TO_ME") {
                addTransaction(
                    title = "Spent for ${friendName.trim()}: ${title.trim()}",
                    amount = amount,
                    type = "EXPENSE",
                    category = "Friend Split",
                    upiApp = upiApp,
                    referenceId = "SPLIT-$docId".take(60),
                    isAutoSynced = false,
                    occurredAtMillis = occurredAtMillis
                )
            }
            docId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun updateFriendUpiId(friendName: String, upiId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val cleanTargetName = friendName.trim()
        val cleanUpiId = upiId.trim().take(80)
        val colRef = db.collection("users").document(uid).collection("friend_ledgers")
        try {
            val snapshot = colRef.get().await()
            val matchingDocs = snapshot.documents.filter { doc ->
                val docFriendName = doc.getString("friendName")?.trim().orEmpty()
                docFriendName.equals(cleanTargetName, ignoreCase = true)
            }
            for (doc in matchingDocs) {
                colRef.document(doc.id).update(
                    mapOf(
                        "upiId" to cleanUpiId.ifBlank { null },
                        "friendPhone" to cleanUpiId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/friend_ledgers")
            throw e
        }
    }

    suspend fun toggleFriendEntryCrossedOut(entryId: String, crossedOut: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("friend_ledgers").document(entryId)
        try {
            docRef.update(
                mapOf(
                    "isCrossedOut" to crossedOut,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteFriendLedgerEntry(entryId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("friend_ledgers").document(entryId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // --- 4. Shared Groups & Group Expense Splitting ---

    fun observeGroups(userId: String): Flow<List<ExpenseGroup>> {
        val path = "users/$userId/groups"
        return db.collection("users").document(userId).collection("groups")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ExpenseGroup::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }
    }

    fun observeGroupExpenses(userId: String): Flow<List<GroupExpenseItem>> {
        val path = "users/$userId/group_expenses"
        return db.collection("users").document(userId).collection("group_expenses")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    GroupExpenseItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.occurredAtMillis }
            }
            .catch { error ->
                if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun createGroup(groupName: String, members: List<String>): Result<String> = runCatching {
        val uid = requireUserId()
        val docId = "grp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docRef = db.collection("users").document(uid).collection("groups").document(docId)
        val cleanMembers = (listOf("Me (Midhun)") + members.map { it.trim() }.filter { it.isNotBlank() && !it.equals("Me (Midhun)", ignoreCase = true) })
            .distinct()
            .take(15)
            .map { it.take(60) }

        val payload = mapOf(
            "userId" to uid,
            "groupName" to groupName.trim().ifBlank { "Shared Squad" }.take(80),
            "members" to cleanMembers,
            "totalSpend" to 0.0,
            "myNetShareOwed" to 0.0,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            docId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun addGroupExpense(
        group: ExpenseGroup,
        title: String,
        amount: Double,
        paidBy: String,
        upiApp: String = "GPay",
        occurredAtMillis: Long = System.currentTimeMillis()
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val expId = "gexp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val expRef = db.collection("users").document(uid).collection("group_expenses").document(expId)
        val splitCount = group.members.size.coerceIn(1, 20).toLong()
        val payload = mapOf(
            "userId" to uid,
            "groupId" to group.id,
            "groupName" to group.groupName.take(80),
            "title" to title.trim().ifBlank { "Group Expense" }.take(120),
            "amount" to amount.coerceIn(0.01, 10000000.0),
            "paidBy" to paidBy.trim().ifBlank { "Me (Midhun)" }.take(60),
            "splitCount" to splitCount,
            "upiApp" to upiApp.trim().ifBlank { "GPay" }.take(40),
            "isSettled" to false,
            "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            expRef.set(payload).await()
            // Update group totals
            val perHead = amount / splitCount.toDouble()
            val deltaOwedToMe = if (paidBy.startsWith("Me", ignoreCase = true)) {
                amount - perHead
            } else {
                -perHead
            }
            val groupRef = db.collection("users").document(uid).collection("groups").document(group.id)
            groupRef.update(
                mapOf(
                    "totalSpend" to (group.totalSpend + amount).coerceIn(0.0, 100000000.0),
                    "myNetShareOwed" to (group.myNetShareOwed + deltaOwedToMe).coerceIn(-100000000.0, 100000000.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            expId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, expRef.path)
            throw e
        }
    }

    suspend fun toggleGroupExpenseSettled(expense: GroupExpenseItem, settled: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("group_expenses").document(expense.id)
        try {
            docRef.update(
                mapOf(
                    "isSettled" to settled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteGroup(groupId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("groups").document(groupId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // --- 5. Weekly & Monthly Payable Bills ---

    fun observeBills(userId: String): Flow<List<RecurringBill>> {
        val path = "users/$userId/bills"
        return db.collection("users").document(userId).collection("bills")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    RecurringBill::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.dueDay }
            }
            .catch { error ->
                if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun addRecurringBill(
        title: String,
        amount: Double,
        frequency: String = "MONTHLY",
        dueDay: Long = 5L,
        category: String = "Bills & Utilities",
        upiApp: String = "GPay"
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val docId = "bill_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docRef = db.collection("users").document(uid).collection("bills").document(docId)
        val payload = mapOf(
            "userId" to uid,
            "title" to title.trim().ifBlank { "Monthly Bill" }.take(100),
            "amount" to amount.coerceIn(0.01, 10000000.0),
            "frequency" to if (frequency == "WEEKLY") "WEEKLY" else "MONTHLY",
            "dueDay" to dueDay.coerceIn(1L, 31L),
            "category" to category.trim().ifBlank { "Bills & Utilities" }.take(50),
            "upiApp" to upiApp.trim().ifBlank { "GPay" }.take(40),
            "isPaidThisCycle" to false,
            "lastPaidAtMillis" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            docId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun toggleBillPaidStatus(bill: RecurringBill, paid: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("bills").document(bill.id)
        val now = System.currentTimeMillis()
        try {
            docRef.update(
                mapOf(
                    "isPaidThisCycle" to paid,
                    "lastPaidAtMillis" to if (paid) now else 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (paid) {
                addTransaction(
                    title = "${bill.title} (${bill.frequency.lowercase().replaceFirstChar { it.uppercase() }} Bill)",
                    amount = bill.amount,
                    type = "EXPENSE",
                    category = bill.category,
                    upiApp = bill.upiApp,
                    referenceId = "BILL-${bill.id}".take(60),
                    isAutoSynced = true,
                    occurredAtMillis = now
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteBill(billId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("bills").document(billId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // --- 6. Smart UPI SMS / Notification Parser & Multi-UPI Sync ---

    suspend fun parseAndSyncUpiMessage(rawMessage: String): Result<String> {
        val amountRegex = Regex("""(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
        val amountMatch = amountRegex.find(rawMessage)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            ?: Regex("""([0-9]+(?:\.[0-9]{1,2})?)""").find(rawMessage)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: 150.0

        val lower = rawMessage.lowercase()
        val detectedApp = when {
            "phonepe" in lower -> "PhonePe"
            "paytm" in lower -> "Paytm"
            "bhim" in lower -> "BHIM"
            "amazon" in lower -> "Amazon Pay"
            "cred" in lower -> "CRED"
            else -> "GPay"
        }

        val merchantRegex = Regex("""(?:to|at|towards)\s+([A-Za-z0-9 &._\-]{2,35}?)(?:\s+on|\s+via|\s+UPI|\s+Ref|\.|$)""", RegexOption.IGNORE_CASE)
        val detectedMerchant = merchantRegex.find(rawMessage)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "UPI Merchant Spend"

        val refRegex = Regex("""(?:Ref|UPI|Txn|ID)[:\s#]*([0-9A-Za-z]{6,18})""", RegexOption.IGNORE_CASE)
        val refId = refRegex.find(rawMessage)?.groupValues?.getOrNull(1) ?: "SYNC${System.currentTimeMillis() % 1000000}"

        val detectedCategory = when {
            lower.contains("swiggy") || lower.contains("zomato") || lower.contains("cafe") || lower.contains("hotel") || lower.contains("tea") || lower.contains("biryani") -> "Food & Dining"
            lower.contains("uber") || lower.contains("ola") || lower.contains("petrol") || lower.contains("metro") || lower.contains("bus") -> "Transport"
            lower.contains("jio") || lower.contains("airtel") || lower.contains("vi") || lower.contains("electricity") || lower.contains("wifi") || lower.contains("rent") -> "Bills & Utilities"
            lower.contains("mart") || lower.contains("grocery") || lower.contains("milk") || lower.contains("blinkit") || lower.contains("instamart") -> "Groceries"
            else -> "Shopping"
        }

        val type = if (lower.contains("credited") || lower.contains("received from")) "INCOME" else "EXPENSE"

        return addTransaction(
            title = detectedMerchant,
            amount = amountMatch,
            type = type,
            category = detectedCategory,
            upiApp = detectedApp,
            referenceId = refId,
            isAutoSynced = true,
            occurredAtMillis = System.currentTimeMillis()
        )
    }

    // --- 7. Full Account Cloud Control: Seed Starter ₹15k Telemetry or Wipe Cloud Vault ---

    suspend fun seedStarterTelemetryData(): Result<Unit> = runCatching {
        val uid = requireUserId()
        ensureOrSaveUserProfile(
            displayName = "Midhun",
            monthlySalary = 15000.0,
            savingsGoal = 3000.0,
            salaryDay = 1L,
            autoSyncEnabled = true
        ).getOrThrow()

        val now = System.currentTimeMillis()
        val hour = 3600_000L
        val day = 24 * hour

        // Multi-UPI Aggregated Transactions with Spider-Man & MCU Easter Eggs
        addTransaction("Delmar's Deli-Grocery (#5 Sub & Pickles)", 240.0, "EXPENSE", "Food & Dining", "GPay", "SPIDEY616", true, now - 3 * hour)
        addTransaction("Shawarma Palace (Avengers Post-Shift)", 350.0, "EXPENSE", "Food & Dining", "PhonePe", "STARK3000", true, now - 18 * hour)
        addTransaction("FEAST Center & Daily Groceries", 620.0, "EXPENSE", "Groceries", "Paytm", "MAYPARKER", true, now - 2 * day)
        addTransaction("Sanctum Sanctorum Chai & Tuna Melt", 85.0, "EXPENSE", "Food & Dining", "BHIM", "WONG177A", true, now - 3 * day)
        addTransaction("Stark Lab Web-Fluid Cartridges & USB-C", 399.0, "EXPENSE", "Shopping", "Amazon Pay", "EDITH001", true, now - 4 * day)

        // Friend Ledger: Clear demonstration of + Owed to Me and - Paid/Spent for Me (Subtracted with Cross Mark)
        addFriendLedgerEntry(
            friendName = "Ned Leeds",
            friendPhone = "guyinthechair@okaxis",
            title = "Lego Death Star Pieces & Pizza Time",
            amount = 450.0,
            entryType = "OWED_TO_ME",
            upiApp = "GPay",
            occurredAtMillis = now - 3 * day,
            alsoLogInUpiTransactions = false,
            upiId = "guyinthechair@okaxis"
        )
        addFriendLedgerEntry(
            friendName = "Ned Leeds",
            friendPhone = "guyinthechair@okaxis",
            title = "IMAX Tickets (Paid for Ned)",
            amount = 350.0,
            entryType = "OWED_TO_ME",
            upiApp = "PhonePe",
            occurredAtMillis = now - 2 * day,
            alsoLogInUpiTransactions = false,
            upiId = "guyinthechair@okaxis"
        )
        addFriendLedgerEntry(
            friendName = "Ned Leeds",
            friendPhone = "guyinthechair@okaxis",
            title = "Paid for my Queens Metro & Churros (Subtracted)",
            amount = 280.0,
            entryType = "PAID_OR_SPENT_FOR_ME",
            upiApp = "GPay",
            occurredAtMillis = now - 6 * hour,
            alsoLogInUpiTransactions = false,
            upiId = "guyinthechair@okaxis"
        )

        addFriendLedgerEntry(
            friendName = "Happy Hogan",
            friendPhone = "",
            title = "Cheeseburgers (I Love You 3000 Split)",
            amount = 500.0,
            entryType = "OWED_TO_ME",
            upiApp = "Paytm",
            occurredAtMillis = now - 4 * day,
            alsoLogInUpiTransactions = false,
            upiId = null
        )
        addFriendLedgerEntry(
            friendName = "Happy Hogan",
            friendPhone = "",
            title = "Stark Jet Fuel Reimbursement on PhonePe",
            amount = 200.0,
            entryType = "PAID_OR_SPENT_FOR_ME",
            upiApp = "PhonePe",
            occurredAtMillis = now - 1 * day,
            alsoLogInUpiTransactions = false,
            upiId = null
        )

        // Shared Group & Split
        val grpId = createGroup("Friendly Neighborhood Squad", listOf("Ned Leeds", "MJ", "Peter")).getOrThrow()
        val grp = ExpenseGroup(
            id = grpId,
            userId = uid,
            groupName = "Friendly Neighborhood Squad",
            members = listOf("Me (Midhun)", "Ned Leeds", "MJ", "Peter"),
            totalSpend = 0.0,
            myNetShareOwed = 0.0
        )
        addGroupExpense(
            group = grp,
            title = "Joe's Pizza (29-Minute Guarantee Feast)",
            amount = 1200.0,
            paidBy = "Me (Midhun)",
            upiApp = "GPay",
            occurredAtMillis = now - 2 * day
        )

        // Weekly & Monthly Payable Bills with Spider-Man & MCU Easter Eggs
        addRecurringBill("Mr. Ditkovich's Room Rent ('Give Me Rent!')", 3500.0, "MONTHLY", 5L, "Bills & Utilities", "GPay")
        addRecurringBill("Stark Fiber Quantum Wi-Fi", 299.0, "MONTHLY", 10L, "Bills & Utilities", "PhonePe")
        addRecurringBill("Weekly Sanctum / Mess Tiffin", 600.0, "WEEKLY", 1L, "Food & Dining", "Paytm")
        addRecurringBill("E.D.I.T.H. 5G Comms Recharge", 299.0, "MONTHLY", 18L, "Bills & Utilities", "GPay")
    }

    suspend fun clearAllUserCloudData(): Result<Unit> = runCatching {
        val uid = requireUserId()
        val userDoc = db.collection("users").document(uid)
        val subcollections = listOf("transactions", "friend_ledgers", "groups", "group_expenses", "bills")

        for (sub in subcollections) {
            val path = "users/$uid/$sub"
            try {
                val snap = userDoc.collection(sub).get().await()
                for (doc in snap.documents) {
                    userDoc.collection(sub).document(doc.id).delete().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, path)
                throw e
            }
        }
    }
}
