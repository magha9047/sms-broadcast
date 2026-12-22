package com.example.smsbroadcast

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class HistoryItem(
    val id: Long,
    val date: String,
    val message: String,
    val sentNames: List<String>,
    val failedNames: List<String>,
    val failedNumbers: List<String>
)

object HistoryStore {
    private const val PREFS = "sms_history_prefs"
    private const val KEY_HISTORY = "history"

    fun save(context: Context, item: HistoryItem) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(KEY_HISTORY, "[]"))
        val obj = JSONObject().apply {
            put("id", item.id)
            put("date", item.date)
            put("message", item.message)
            put("sent", JSONArray(item.sentNames))
            put("failed", JSONArray(item.failedNames))
            put("failedNumbers", JSONArray(item.failedNumbers))
        }
        arr.put(obj)
        val trimmed = if (arr.length() > 100) {
            val newArr = JSONArray()
            for (i in arr.length() - 100 until arr.length()) newArr.put(arr.get(i))
            newArr
        } else arr
        prefs.edit().putString(KEY_HISTORY, trimmed.toString()).apply()
    }

    fun load(context: Context): List<HistoryItem> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(KEY_HISTORY, "[]"))
        val result = mutableListOf<HistoryItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            result.add(
                HistoryItem(
                    id = o.optLong("id", System.nanoTime()),
                    date = o.getString("date"),
                    message = o.getString("message"),
                    sentNames = o.getJSONArray("sent").let { a ->
                        List(a.length()) { a.getString(it) }
                    },
                    failedNames = o.getJSONArray("failed").let { a ->
                        List(a.length()) { a.getString(it) }
                    },
                    failedNumbers = o.optJSONArray("failedNumbers")?.let { a ->
                        List(a.length()) { a.getString(it) }
                    } ?: emptyList()
                )
            )
        }
        return result.reversed()
    }

    fun delete(context: Context, id: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(KEY_HISTORY, "[]"))
        val newArr = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optLong("id", -1) != id) newArr.put(o)
        }
        prefs.edit().putString(KEY_HISTORY, newArr.toString()).apply()
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_HISTORY).apply()
    }

    fun toPersianDate(date: Date): String {
        val cal = Calendar.getInstance()
        cal.time = date
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)

        val g_d_m = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + g_d_m[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        val persianMonths = arrayOf(
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
        )
        val time = SimpleDateFormat("HH:mm", Locale.US).format(date)
        return "$jd ${persianMonths[jm - 1]} $jy - $time"
    }
}
