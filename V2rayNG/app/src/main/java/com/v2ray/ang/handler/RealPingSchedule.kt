package com.v2ray.ang.handler

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class RealPingWindow(
    val dateKey: String,
    val stopAtEpochMillis: Long
)

internal object RealPingSchedule {
    private const val WINDOW_END_BUFFER_MS = 60_000L
    private val tehranTimeZone: TimeZone = TimeZone.getTimeZone("Asia/Tehran")

    fun windowFor(nowEpochMillis: Long): RealPingWindow? {
        val calendar = Calendar.getInstance(tehranTimeZone).apply {
            timeInMillis = nowEpochMillis
        }
        if (calendar.get(Calendar.HOUR_OF_DAY) !in 2..6) return null

        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
            timeZone = tehranTimeZone
        }.format(Date(nowEpochMillis))

        calendar.apply {
            set(Calendar.HOUR_OF_DAY, 7)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val stopAtEpochMillis = calendar.timeInMillis - WINDOW_END_BUFFER_MS
        if (nowEpochMillis >= stopAtEpochMillis) return null
        return RealPingWindow(dateKey, stopAtEpochMillis)
    }

    fun shouldRunAutomatically(
        enabled: Boolean,
        hasCellularNetwork: Boolean,
        alreadyRanToday: Boolean,
        window: RealPingWindow?
    ): Boolean = enabled && hasCellularNetwork && !alreadyRanToday && window != null
}
