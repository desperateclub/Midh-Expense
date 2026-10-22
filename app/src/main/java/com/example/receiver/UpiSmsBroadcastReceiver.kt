package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.R
import com.example.data.model.UpiTransaction
import com.example.data.repository.MidhExpenseRepository
import com.example.ui.auth.LocalAccountStore
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight, zero-overhead local store for SMS-extracted UPI transactions.
 * Persists immediately to SharedPreferences and emits via StateFlow so the UI updates at 120fps
 * without any background polling or foreground services.
 */
object LocalSmsSyncStore {
    private const val PREFS_NAME = "midh_sms_fast_queue"
    private const val KEY_PENDING_JSON = "pending_sms_tx_json"

    private val _liveSmsTransactions = MutableStateFlow<List<UpiTransaction>>(emptyList())
    val liveSmsTransactions: StateFlow<List<UpiTransaction>> = _liveSmsTransactions.asStateFlow()

    fun loadLocalTransactions(context: Context): List<UpiTransaction> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<UpiTransaction>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    UpiTransaction(
                        id = obj.optString("id"),
                        userId = obj.optString("userId"),
                        title = obj.optString("title", "UPI SMS Spend"),
                        amount = obj.optDouble("amount", 0.0),
                        type = obj.optString("type", "EXPENSE"),
                        category = obj.optString("category", "Food & Dining"),
                        upiApp = obj.optString("upiApp", "GPay"),
                        referenceId = obj.optString("referenceId", ""),
                        isAutoSynced = true,
                        occurredAtMillis = obj.optLong("occurredAtMillis", System.currentTimeMillis())
                    )
                )
            }
            _liveSmsTransactions.value = list
            list
        }.getOrDefault(emptyList())
    }

    fun appendTransaction(context: Context, tx: UpiTransaction) {
        val current = loadLocalTransactions(context).toMutableList()
        if (current.none { it.id == tx.id }) {
            current.add(0, tx)
        }
        val trimmed = current.take(50)
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("userId", item.userId)
                    put("title", item.title)
                    put("amount", item.amount)
                    put("type", item.type)
                    put("category", item.category)
                    put("upiApp", item.upiApp)
                    put("referenceId", item.referenceId)
                    put("occurredAtMillis", item.occurredAtMillis)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_JSON, arr.toString())
            .apply()
        _liveSmsTransactions.value = trimmed
    }

    fun clearLocalTransactions(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_JSON)
            .apply()
        _liveSmsTransactions.value = emptyList()
    }
}

/**
 * Zero-Overhead BroadcastReceiver for android.provider.Telephony.SMS_RECEIVED.
 * Uses pre-compiled static Regex patterns and wakes only on incoming SMS events
 * with zero persistent background services or battery drain.
 */
class UpiSmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val fullBody = buildString {
            for (sms in messages) {
                append(sms.displayMessageBody ?: "")
                append(" ")
            }
        }.trim()

        if (fullBody.isBlank() || !KEYWORD_REGEX.containsMatchIn(fullBody)) return

        val parsed = extractUpiTransactionFast(fullBody, context) ?: return

        // 1. Append immediately to the local zero-overhead store
        LocalSmsSyncStore.appendTransaction(context, parsed)

        // 2. Sync asynchronously to Cloud Firestore if an account is active
        val activeUserId = LocalAccountStore.getActiveUserId(context)
            .ifBlank {
                val savedUser = LocalAccountStore.getSavedUsername(context)
                if (savedUser.isNotBlank()) LocalAccountStore.toAccountId(savedUser) else ""
            }

        if (activeUserId.isNotBlank()) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val dbId = context.applicationContext.getString(R.string.firestore_database_id)
                    val repo = MidhExpenseRepository(
                        FirebaseFirestore.getInstance(dbId),
                        activeUserId
                    )
                    repo.addTransaction(
                        title = parsed.title,
                        amount = parsed.amount,
                        type = parsed.type,
                        category = parsed.category,
                        upiApp = parsed.upiApp,
                        referenceId = parsed.referenceId,
                        isAutoSynced = true,
                        occurredAtMillis = parsed.occurredAtMillis
                    )
                } catch (_: Exception) {
                    // Remains safely in LocalSmsSyncStore
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        // Pre-compiled static Regex instances to avoid allocations on the broadcast thread
        private val KEYWORD_REGEX = Regex(
            """\b(debited|spent|paid|upi|sent|credited)\b""",
            RegexOption.IGNORE_CASE
        )
        private val AMOUNT_REGEX = Regex(
            """(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE
        )
        private val FALLBACK_AMOUNT_REGEX = Regex("""\b([0-9]{2,7}(?:\.[0-9]{1,2})?)\b""")
        private val MERCHANT_REGEX = Regex(
            """(?:to|at|towards|from)\s+([A-Za-z0-9 &._'\-#]{2,36}?)(?:\s+on|\s+via|\s+UPI|\s+Ref|\.|$)""",
            RegexOption.IGNORE_CASE
        )
        private val REF_REGEX = Regex(
            """(?:Ref|UPI|Txn|ID)[:\s#]*([0-9A-Za-z]{6,18})""",
            RegexOption.IGNORE_CASE
        )

        fun extractUpiTransactionFast(rawBody: String, context: Context): UpiTransaction? {
            if (!KEYWORD_REGEX.containsMatchIn(rawBody)) return null

            val amount = AMOUNT_REGEX.find(rawBody)?.groupValues?.getOrNull(1)
                ?.replace(",", "")
                ?.toDoubleOrNull()
                ?: FALLBACK_AMOUNT_REGEX.find(rawBody)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: return null

            if (amount <= 0.0) return null

            val lower = rawBody.lowercase()
            val upiApp = when {
                "phonepe" in lower -> "PhonePe"
                "paytm" in lower -> "Paytm"
                "bhim" in lower -> "BHIM"
                "amazon" in lower -> "Amazon Pay"
                "cred" in lower -> "CRED"
                else -> "GPay"
            }

            val merchant = MERCHANT_REGEX.find(rawBody)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "UPI Auto-Detected Spend"

            val refId = REF_REGEX.find(rawBody)?.groupValues?.getOrNull(1)
                ?: "SMS${System.currentTimeMillis() % 1000000}"

            val category = when {
                lower.contains("swiggy") || lower.contains("zomato") || lower.contains("delmar") ||
                    lower.contains("shawarma") || lower.contains("pizza") || lower.contains("cafe") ||
                    lower.contains("tea") -> "Food & Dining"
                lower.contains("uber") || lower.contains("ola") || lower.contains("petrol") ||
                    lower.contains("metro") -> "Transport"
                lower.contains("jio") || lower.contains("airtel") || lower.contains("wifi") ||
                    lower.contains("rent") || lower.contains("electricity") -> "Bills & Utilities"
                lower.contains("grocery") || lower.contains("mart") || lower.contains("milk") -> "Groceries"
                else -> "Shopping"
            }

            val type = if (lower.contains("credited") || lower.contains("received from")) "INCOME" else "EXPENSE"
            val now = System.currentTimeMillis()
            val uid = LocalAccountStore.getActiveUserId(context).ifBlank { "acct_midhun" }

            return UpiTransaction(
                id = "sms_${now}_${refId.take(8)}",
                userId = uid,
                title = merchant,
                amount = amount,
                type = type,
                category = category,
                upiApp = upiApp,
                referenceId = refId,
                isAutoSynced = true,
                occurredAtMillis = now
            )
        }
    }
}
