package com.example.ui.auth

import android.content.Context

object LocalAccountStore {
    private const val PREFS_NAME = "midh_expense_account_prefs"
    private const val KEY_ACTIVE_USERNAME = "saved_username"
    private const val KEY_SESSION_UNLOCKED = "session_unlocked"
    private const val KEY_USER_PASS_PREFIX = "account_pass_"
    private const val KEY_BIOMETRIC_ENABLED = "biometric_lock_enabled"

    fun toAccountId(username: String): String {
        val clean = username.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "midhun" }
            .take(50)
        return "acct_$clean"
    }

    fun getSavedUsername(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACTIVE_USERNAME, "") ?: ""
    }

    fun getActiveUserId(context: Context): String {
        if (!isSessionUnlocked(context)) return ""
        val username = getSavedUsername(context)
        if (username.isBlank()) return ""
        return toAccountId(username)
    }

    fun hasAccount(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedUser = prefs.getString(KEY_ACTIVE_USERNAME, null)
        if (savedUser.isNullOrBlank()) return false
        val passKey = KEY_USER_PASS_PREFIX + savedUser.trim().lowercase()
        return !prefs.getString(passKey, null).isNullOrBlank()
    }

    fun registerAccount(context: Context, username: String, password: String): String {
        val cleanUser = username.trim()
        val passKey = KEY_USER_PASS_PREFIX + cleanUser.lowercase()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_ACTIVE_USERNAME, cleanUser)
            .putString(passKey, password)
            .putBoolean(KEY_SESSION_UNLOCKED, true)
            .apply()
        return toAccountId(cleanUser)
    }

    fun verifyLogin(context: Context, username: String, password: String): Boolean {
        val cleanUser = username.trim()
        val passKey = KEY_USER_PASS_PREFIX + cleanUser.lowercase()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedPass = prefs.getString(passKey, null)

        val legacyUser = prefs.getString(KEY_ACTIVE_USERNAME, null)
        val legacyPass = prefs.getString("saved_password", null)

        val matches = when {
            !savedPass.isNullOrBlank() -> savedPass == password
            !legacyUser.isNullOrBlank() && legacyUser.equals(cleanUser, ignoreCase = true) && !legacyPass.isNullOrBlank() ->
                legacyPass == password
            else -> false
        }

        if (matches) {
            prefs.edit()
                .putString(KEY_ACTIVE_USERNAME, cleanUser)
                .putString(passKey, password)
                .putBoolean(KEY_SESSION_UNLOCKED, true)
                .apply()
        }
        return matches
    }

    fun unlockWithBiometric(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedUser = prefs.getString(KEY_ACTIVE_USERNAME, null)?.ifBlank { "Midhun" } ?: "Midhun"
        prefs.edit()
            .putString(KEY_ACTIVE_USERNAME, savedUser)
            .putBoolean(KEY_SESSION_UNLOCKED, true)
            .apply()
        return toAccountId(savedUser)
    }

    fun isBiometricEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
    }

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    }

    fun isSessionUnlocked(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SESSION_UNLOCKED, false)
    }

    fun lockSession(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_SESSION_UNLOCKED, false).apply()
    }
}
