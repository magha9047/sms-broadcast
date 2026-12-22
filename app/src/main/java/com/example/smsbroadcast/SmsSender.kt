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

    private val sentResults = mutableMapOf<String, Boolean>()

    private val sentReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            val number = intent?.getStringExtra("number") ?: return
            val ok = resultCode == android.app.Activity.RESULT_OK
            synchronized(this) {
                sentResults[number] = ok
            }
        }
    }

    fun sendAll(
        numbers: List<Pair<String, String>>, // (number, displayName)
        message: String,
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

        sentResults.clear()

        ContextCompat.registerReceiver(
            context, sentReceiver, IntentFilter("SMS_SENT_ACTION"),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        Thread {
            val sentNames = mutableListOf<String>()
            val failedNames = mutableListOf<String>()
            val usedRequestCodes = mutableSetOf<Int>()

            numbers.forEachIndexed { idx, (rawNumber, name) ->
                val number = ContactsHelper.normalizeNumber(rawNumber)
                val displayName = if (name.isBlank() || name == "بدون نام") number else name

                // هر شماره یک requestCode یکتا بگیرد تا PendingIntentها تداخل نکنند
                var reqCode = idx
                while (usedRequestCodes.contains(reqCode)) reqCode++
                usedRequestCodes.add(reqCode)

                val intent = Intent("SMS_SENT_ACTION")
                    .putExtra("number", number)
                    .putExtra("name", displayName)
                val pi = PendingIntent.getBroadcast(
                    context, reqCode, intent,
                    flag or PendingIntent.FLAG_ONE_SHOT
                )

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
                    synchronized(this) { sentResults[number] = false }
                    failedNames.add(displayName)
                    onProgress(idx + 1, numbers.size, Result(number, displayName, false, e.message))
                }
            }

            // کمی صبر تا آخرین گزارش‌های سیستم برسند
            Thread.sleep(2000)

            synchronized(this) {
                numbers.forEach { (raw, name) ->
                    val number = ContactsHelper.normalizeNumber(raw)
                    val displayName = if (name.isBlank() || name == "بدون نام") number else name
                    val ok = sentResults[number] ?: false
                    if (ok) {
                        if (!sentNames.contains(displayName)) sentNames.add(displayName)
                    } else {
                        if (!failedNames.contains(displayName)) failedNames.add(displayName)
                    }
                }
            }

            try { context.unregisterReceiver(sentReceiver) } catch (_: Exception) {}

            onDone(sentNames.toList(), failedNames.toList())
        }.start()
    }
}
