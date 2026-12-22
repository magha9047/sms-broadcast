package com.example.smsbroadcast

import android.content.Context

object ListStore {
    private const val PREFS = "sms_prefs"
    private const val KEY_NUMBERS = "numbers"
    private const val KEY_MESSAGE = "message"
    private const val KEY_DELAY = "delay_ms"

    fun save(context: Context, numbers: List<String>, message: String, delayMs: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_NUMBERS, numbers.joinToString(","))
            .putString(KEY_MESSAGE, message)
            .putLong(KEY_DELAY, delayMs)
            .apply()
    }

    fun loadNumbers(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NUMBERS, "") ?: ""
        return if (raw.isBlank()) emptyList()
        else raw.split(",").filter { it.isNotBlank() }
    }

    fun loadMessage(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MESSAGE, "") ?: ""

    fun loadDelay(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_DELAY, 2000L)
}