package com.example.smsbroadcast

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

class SmsSender(private val context: Context) {

    data class Result(
        val number: String,
        val displayName: String,
        val success: Boolean,
        val reason: String? = null
    )

    private val sentReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            val number = intent?.getStringExtra("number") ?: ""
            val name = intent?.getStringExtra("name") ?: number
            val ok = resultCode == android.app.Activity.RESULT_OK
            onResult?.invoke(Result(number, name, ok, if (ok) null else "خطای ارسال"))
        }
    }

    private var onResult: ((Result) -> Unit)? = null

    fun sendAll(
        numbers: List<Pair<String, String>>, // (number, displayName)
        message: String,
        delayMs: Long,
        onProgress: (index: Int, total: Int, result: Result) -> Unit,
        onDone: (sentNames: List<String>, failedNames: List<String>) -> Unit
    ) {
        val smsManager: SmsManager =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                context.getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()

        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT

        val sentNames = mutableListOf<String>()
        val failedNames = mutableListOf<String>()

        onResult = { result ->
            synchronized(this) {
                if (result.success) sentNames.add(result.displayName)
                else failedNames.add(result.displayName)
            }
        }

        ContextCompat.registerReceiver(
            context, sentReceiver, IntentFilter("SMS_SENT_ACTION"),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        Thread {
            numbers.forEachIndexed { idx, (rawNumber, name) ->
                val number = ContactsHelper.normalizeNumber(rawNumber)
                val displayName = if (name.isBlank() || name == "بدون نام") number else name

                val intent = Intent("SMS_SENT_ACTION")
                    .putExtra("number", number)
                    .putExtra("name", displayName)
                val pi = PendingIntent.getBroadcast(context, idx, intent, flag)

                try {
                    val parts = smsManager.divideMessage(message)
                    if (parts.size == 1) {
                        smsManager.sendTextMessage(number, null, message, pi, null)
                    } else {
                        val sentIntents = ArrayList(parts.map { pi })
                        smsManager.sendMultipartTextMessage(number, null, parts, sentIntents, null)
                    }
                    onProgress(idx + 1, numbers.size, Result(number, displayName, true))
                } catch (e: Exception) {
                    synchronized(this) { failedNames.add(displayName) }
                    onProgress(idx + 1, numbers.size, Result(number, displayName, false, e.message))
                }

                if (idx < numbers.lastIndex) Thread.sleep(delayMs)
            }

            Thread.sleep(1500)
            try { context.unregisterReceiver(sentReceiver) } catch (_: Exception) {}
            onDone(sentNames.toList(), failedNames.toList())
        }.start()
    }
}
