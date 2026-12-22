package com.example.smsbroadcast

import android.content.Context
import android.os.Build
import android.telephony.SmsManager

class SmsSender(private val context: Context) {

    fun sendAll(
        numbers: List<Pair<String, String>>, // (number, displayName)
        message: String,
        onProgress: (index: Int, total: Int) -> Unit,
        onDone: (
            sentNames: List<String>,
            failedNames: List<String>,
            failedNumbers: List<String>
        ) -> Unit
    ) {
        val smsManager: SmsManager =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                context.getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()

        Thread {
            val sentNames = mutableListOf<String>()
            val failedNames = mutableListOf<String>()
            val failedNumbers = mutableListOf<String>()

            numbers.forEachIndexed { idx, (rawNumber, name) ->
                val number = ContactsHelper.normalizeNumber(rawNumber)
                val displayName = if (name.isBlank() || name == "بدون نام") number else name

                try {
                    val parts = smsManager.divideMessage(message)
                    if (parts.size == 1) {
                        smsManager.sendTextMessage(number, null, message, null, null)
                    } else {
                        smsManager.sendMultipartTextMessage(number, null, parts, null, null)
                    }
                    sentNames.add(displayName)
                } catch (e: Exception) {
                    failedNames.add(displayName)
                    failedNumbers.add(number)
                }

                onProgress(idx + 1, numbers.size)
                // تاخیر بسیار کوتاه تا سیستم فرصت پردازش داشته باشد
                Thread.sleep(300)
            }

            onDone(sentNames.toList(), failedNames.toList(), failedNumbers.toList())
        }.start()
    }
}
