package com.hodoor.school.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

const val TYPE_STUDENT = "student"
const val TYPE_STAFF = "staff"

@Entity(tableName = "persons")
data class Person(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // student | staff
    val name: String,
    val grade: String = "",   // student: الصف
    val section: String = "", // student: الشعبة
    val roleTitle: String = "", // staff: المسمى
    val phone: String = "",
    val photoPath: String? = null,
    val embedding: ByteArray? = null,
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "attendance")
data class Attendance(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val date: String, // yyyy-MM-dd
    val timeMillis: Long,
    val status: String // present | late
)

@Entity(tableName = "leaves")
data class Leave(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val fromDate: String,
    val toDate: String,
    val reason: String = ""
)

@Dao
interface SchoolDao {
    @Insert suspend fun insertPerson(p: Person): Long
    @Update suspend fun updatePerson(p: Person)
    @Query("SELECT * FROM persons WHERE id = :id") suspend fun personById(id: Long): Person?
    @Query("SELECT * FROM persons WHERE active = 1 ORDER BY name") fun activePersons(): Flow<List<Person>>
    @Query("SELECT * FROM persons WHERE type = :type AND active = 1 ORDER BY name") fun personsByType(type: String): Flow<List<Person>>
    @Query("SELECT * FROM persons WHERE active = 1 AND embedding IS NOT NULL") suspend fun enrolledPersons(): List<Person>
    @Query("SELECT * FROM persons WHERE active = 1") suspend fun allActive(): List<Person>
    @Query("UPDATE persons SET active = 0 WHERE id = :id") suspend fun archivePerson(id: Long)
    @Query("DELETE FROM persons WHERE id = :id") suspend fun deletePerson(id: Long)

    @Insert suspend fun insertAttendance(a: Attendance): Long
    @Query("SELECT * FROM attendance WHERE personId = :pid AND date = :date LIMIT 1") suspend fun attendanceFor(pid: Long, date: String): Attendance?
    @Query("SELECT * FROM attendance WHERE date = :date") fun attendanceOn(date: String): Flow<List<Attendance>>
    @Query("SELECT * FROM attendance WHERE date = :date") suspend fun attendanceOnSync(date: String): List<Attendance>
    @Query("SELECT * FROM attendance WHERE date BETWEEN :from AND :to") suspend fun attendanceBetween(from: String, to: String): List<Attendance>
    @Query("SELECT * FROM attendance WHERE personId = :pid AND date BETWEEN :from AND :to") suspend fun attendanceForBetween(pid: Long, from: String, to: String): List<Attendance>

    @Insert suspend fun insertLeave(l: Leave): Long
    @Delete suspend fun deleteLeave(l: Leave)
    @Query("SELECT * FROM leaves ORDER BY fromDate DESC") fun allLeaves(): Flow<List<Leave>>
    @Query("SELECT * FROM leaves WHERE personId = :pid AND :date BETWEEN fromDate AND toDate LIMIT 1") suspend fun leaveFor(pid: Long, date: String): Leave?
}

@Database(entities = [Person::class, Attendance::class, Leave::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SchoolDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "hodoor.db")
                .build().also { instance = it }
        }
    }
}
