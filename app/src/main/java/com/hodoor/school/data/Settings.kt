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
    // workdays: java.time.DayOfWeek values 1=Mon..7=Sun; default Iraqi school week Sun..Thu
    val workdays: Set<Int> = setOf(7, 1, 2, 3, 4)
)

class SettingsRepo(private val context: Context) {
    private object K {
        val SCHOOL = stringPreferencesKey("school_name")
        val DARK = booleanPreferencesKey("dark_mode")
        val PIN = stringPreferencesKey("admin_pin")
        val SH = intPreferencesKey("start_hour")
        val SM = intPreferencesKey("start_minute")
        val GRACE = intPreferencesKey("grace_minutes")
        val THRESH = floatPreferencesKey("threshold")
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
            threshold = p[K.THRESH] ?: 0.72f,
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
                threshold = p[K.THRESH] ?: 0.72f,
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
            p[K.WORKDAYS] = n.workdays.map { it.toString() }.toSet()
        }
    }
}
