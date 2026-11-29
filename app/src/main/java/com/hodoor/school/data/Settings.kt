package com.hodoor.school.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class SchoolSettings(
    val schoolName: String = "مدرستي",
    val darkMode: Boolean = true,
    val adminPin: String = "1234",
    val startHour: Int = 8,
    val startMinute: Int = 0,
    val graceMinutes: Int = 10,
    val threshold: Float = 0.72f,
    val telegramEnabled: Boolean = false,
    val telegramToken: String = "",
    val telegramChatId: String = "",
    val reportHour: Int = 13,
    val reportMinute: Int = 30,
    // workdays: java.time.DayOfWeek values 1=Mon..7=Sun; default Iraqi school week Sun..Thu
    val workdays: Set<Int> = setOf(7, 1, 2, 3, 4)
)

// v1.3 shipped with an over-strict 0.78 default that got persisted on any settings save;
// treat exactly 0.78 as the old default and fall back to 0.72 (strictness now comes from voting).
private fun migrateThreshold(raw: Float?): Float {
    val v = raw ?: return 0.72f
    return if (v == 0.78f) 0.72f else v
}

class SettingsRepo(private val context: Context) {
    private object K {
        val SCHOOL = stringPreferencesKey("school_name")
        val DARK = booleanPreferencesKey("dark_mode")
        val PIN = stringPreferencesKey("admin_pin")
        val SH = intPreferencesKey("start_hour")
        val SM = intPreferencesKey("start_minute")
        val GRACE = intPreferencesKey("grace_minutes")
        val THRESH = floatPreferencesKey("threshold")
        val TG_ON = booleanPreferencesKey("telegram_enabled")
        val TG_TOKEN = stringPreferencesKey("telegram_token")
        val TG_CHAT = stringPreferencesKey("telegram_chat_id")
        val TG_HOUR = intPreferencesKey("report_hour")
        val TG_MIN = intPreferencesKey("report_minute")
        val WORKDAYS = stringSetPreferencesKey("workdays")
    }

    val settings: Flow<SchoolSettings> = context.dataStore.data.map { p ->
        SchoolSettings(
            schoolName = p[K.SCHOOL] ?: "مدرستي",
            darkMode = p[K.DARK] ?: true,
            adminPin = p[K.PIN] ?: "1234",
            startHour = p[K.SH] ?: 8,
            startMinute = p[K.SM] ?: 0,
            graceMinutes = p[K.GRACE] ?: 10,
            threshold = migrateThreshold(p[K.THRESH]),
            telegramEnabled = p[K.TG_ON] ?: false,
            telegramToken = p[K.TG_TOKEN] ?: "",
            telegramChatId = p[K.TG_CHAT] ?: "",
            reportHour = p[K.TG_HOUR] ?: 13,
            reportMinute = p[K.TG_MIN] ?: 30,
            workdays = p[K.WORKDAYS]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: setOf(7, 1, 2, 3, 4)
        )
    }

    suspend fun update(transform: (SchoolSettings) -> SchoolSettings) {
        context.dataStore.edit { p ->
            val cur = SchoolSettings(
                schoolName = p[K.SCHOOL] ?: "مدرستي",
                darkMode = p[K.DARK] ?: true,
                adminPin = p[K.PIN] ?: "1234",
                startHour = p[K.SH] ?: 8,
                startMinute = p[K.SM] ?: 0,
                graceMinutes = p[K.GRACE] ?: 10,
                threshold = migrateThreshold(p[K.THRESH]),
            telegramEnabled = p[K.TG_ON] ?: false,
            telegramToken = p[K.TG_TOKEN] ?: "",
            telegramChatId = p[K.TG_CHAT] ?: "",
            reportHour = p[K.TG_HOUR] ?: 13,
            reportMinute = p[K.TG_MIN] ?: 30,
                workdays = p[K.WORKDAYS]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: setOf(7, 1, 2, 3, 4)
            )
            val n = transform(cur)
            p[K.SCHOOL] = n.schoolName
            p[K.DARK] = n.darkMode
            p[K.PIN] = n.adminPin
            p[K.SH] = n.startHour
            p[K.SM] = n.startMinute
            p[K.GRACE] = n.graceMinutes
            p[K.THRESH] = n.threshold
            p[K.TG_ON] = n.telegramEnabled
            p[K.TG_TOKEN] = n.telegramToken
            p[K.TG_CHAT] = n.telegramChatId
            p[K.TG_HOUR] = n.reportHour
            p[K.TG_MIN] = n.reportMinute
            p[K.WORKDAYS] = n.workdays.map { it.toString() }.toSet()
        }
    }
}
