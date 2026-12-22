package com.example.smsbroadcast

import android.content.Context
import android.provider.ContactsContract

object ContactsHelper {

    fun loadContacts(context: Context): List<Contact> {
        val result = mutableListOf<Contact>()
        val seen = mutableSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null, null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(projection[0])
            val numberIdx = cursor.getColumnIndex(projection[1])

            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIdx) ?: "بدون نام"
                val raw = cursor.getString(numberIdx) ?: continue
                val number = normalizeNumber(raw)
                if (number.isNotEmpty() && seen.add(number)) {
                    result.add(Contact(name, number))
                }
            }
        }
        return result
    }

    fun normalizeNumber(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            when (ch) {
                in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
                in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                in '0'..'9', '+' -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}