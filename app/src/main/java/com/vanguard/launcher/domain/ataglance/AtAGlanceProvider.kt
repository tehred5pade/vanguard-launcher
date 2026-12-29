package com.vanguard.launcher.domain.ataglance

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.CalendarContract
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class AtAGlanceState(
    val dateLine: String,
    val subtitle: String,
    val hasUpcomingEvent: Boolean = false
)

object AtAGlanceProvider {

    fun load(context: Context): AtAGlanceState {
        val now = Date()
        val dateStr = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
        val nextEvent = queryNextCalendarEvent(context)
        if (nextEvent != null) {
            return AtAGlanceState(
                dateLine = dateStr,
                subtitle = nextEvent,
                hasUpcomingEvent = true
            )
        }
        val batteryPct = getBatteryPercentage(context)
        val subtitle = if (batteryPct in 0..100) {
            "Battery $batteryPct%"
        } else {
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
        }
        return AtAGlanceState(
            dateLine = dateStr,
            subtitle = subtitle,
            hasUpcomingEvent = false
        )
    }

    private fun queryNextCalendarEvent(context: Context): String? {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        return runCatching {
            val nowMs = System.currentTimeMillis()
            val endMs = nowMs + 24L * 60L * 60L * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, nowMs)
            ContentUris.appendId(builder, endMs)
            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN
            )
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val title = cursor.getString(0)?.trim().orEmpty()
                    val begin = cursor.getLong(1)
                    if (title.isNotBlank()) {
                        val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(begin))
                        "$title · $timeStr"
                    } else null
                } else null
            }
        }.getOrNull()
    }

    private fun getBatteryPercentage(context: Context): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return -1
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    fun openCalendar(context: Context) {
        val uri = CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time")
            .appendPath(System.currentTimeMillis().toString())
            .build()
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
