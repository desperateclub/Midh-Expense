package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MidhExpenseRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun createAndObserveTransactionsAndFriendLedger_authenticatedOwner_succeeds() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val repository = MidhExpenseRepository(firestore)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.ensureOrSaveUserProfile(
                displayName = "Midhun",
                monthlySalary = 15000.0,
                savingsGoal = 3000.0,
                salaryDay = 1L,
                autoSyncEnabled = true
            ).getOrThrow()
        }

        val txId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.addTransaction(
                title = "Swiggy Lunch",
                amount = 220.0,
                type = "EXPENSE",
                category = "Food & Dining",
                upiApp = "GPay"
            ).getOrThrow()
        }
        assertTrue(txId.isNotEmpty())

        val owedEntryId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.addFriendLedgerEntry(
                friendName = "Rahul",
                friendPhone = "rahul@okaxis",
                title = "Movie Tickets",
                amount = 400.0,
                entryType = "OWED_TO_ME",
                upiApp = "GPay",
                alsoLogInUpiTransactions = false
            ).getOrThrow()
        }
        assertTrue(owedEntryId.isNotEmpty())

        val paidEntryId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.addFriendLedgerEntry(
                friendName = "Rahul",
                friendPhone = "rahul@okaxis",
                title = "Paid back via PhonePe",
                amount = 150.0,
                entryType = "PAID_OR_SPENT_FOR_ME",
                upiApp = "PhonePe",
                alsoLogInUpiTransactions = false
            ).getOrThrow()
        }
        assertTrue(paidEntryId.isNotEmpty())

        val emittedLedgers = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeFriendLedgers(aliceUid).first { list ->
                list.any { it.id == owedEntryId } && list.any { it.id == paidEntryId }
            }
        }
        assertTrue(emittedLedgers.size >= 2)
    }

    @Test
    fun crossUserAccess_readingAnotherUsersTransactions_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = MidhExpenseRepository(firestore)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.addTransaction(
                title = "Alice Private Expense",
                amount = 500.0,
                type = "EXPENSE",
                category = "Shopping",
                upiApp = "PhonePe"
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = MidhExpenseRepository(firestore)
        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.getTransactions(aliceUid)
        }
        assertTrue(result.isFailure)
        val exception = result.exceptionOrNull() as? FirebaseFirestoreException
        assertNotNull(exception)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, exception?.code)
    }

    @Test
    fun unauthenticatedUser_observingFriendLedgers_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        auth.signOut()
        val repository = MidhExpenseRepository(firestore)

        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeFriendLedgers(aliceUid).first()
            }
            fail("Expected FirebaseFirestoreException PERMISSION_DENIED")
        } catch (e: Exception) {
            val firestoreEx = generateSequence(e as Throwable?) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            assertNotNull("Expected cause to be FirebaseFirestoreException, got $e", firestoreEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
        }
    }

    private companion object {
        const val ALICE_EMAIL = "midhun_alice@test.com"
        const val BOB_EMAIL = "midhun_bob@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
