package com.hodoor.school.report

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hodoor.school.App
import com.hodoor.school.data.SettingsRepo
import com.hodoor.school.util.Dates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

object ReportScheduler {
    const val ACTION = "com.hodoor.school.DAILY_REPORT"

    fun reschedule(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(context)
        am.cancel(pi)
        if (!enabled) return
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        // inexact daily alarm: reliable without special permissions, no Play Services needed
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
    }

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 771, Intent(context, ReportReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}

class ReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ReportScheduler.ACTION && action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as App
        val repo = SettingsRepo(context)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = repo.settings.first()
                if (settings.telegramEnabled) {
                    if (action == ReportScheduler.ACTION) {
                        ReportBuilder.sendDaily(context, app.db.dao(), settings, Dates.today())
                    }
                    // schedule the next occurrence (also re-arms after reboot)
                    ReportScheduler.reschedule(context, true, settings.reportHour, settings.reportMinute)
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
