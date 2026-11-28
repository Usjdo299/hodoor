package com.hodoor.school.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.hodoor.school.data.*
import com.hodoor.school.ml.FaceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import android.util.Base64

object Backup {

    suspend fun export(context: Context, db: AppDatabase, engine: FaceEngine): Uri? = withContext(Dispatchers.IO) {
        try {
            val dao = db.dao()
            val persons = dao.activePersons().first()
            val attendance = dao.attendanceBetween("2000-01-01", "2999-01-01")
            val leavesJson = JSONArray()
            // leaves: read all
            val leaves = dao.allLeaves().first()

            val personsJson = JSONArray()
            for (p in persons) {
                personsJson.put(JSONObject().apply {
                    put("id", p.id); put("type", p.type); put("name", p.name)
                    put("grade", p.grade); put("section", p.section); put("roleTitle", p.roleTitle)
                    put("phone", p.phone); put("photoPath", p.photoPath ?: "")
                    put("embedding", p.embedding?.let { Base64.encodeToString(it, Base64.NO_WRAP) } ?: "")
                })
            }
            val attJson = JSONArray()
            for (a in attendance) {
                attJson.put(JSONObject().apply {
                    put("personId", a.personId); put("date", a.date)
                    put("timeMillis", a.timeMillis); put("status", a.status)
                })
            }
            for (l in leaves) {
                leavesJson.put(JSONObject().apply {
                    put("personId", l.personId); put("fromDate", l.fromDate)
                    put("toDate", l.toDate); put("reason", l.reason)
                })
            }
            val root = JSONObject().apply {
                put("version", 1)
                put("persons", personsJson)
                put("attendance", attJson)
                put("leaves", leavesJson)
            }
            val dir = File(context.cacheDir, "backup")
            dir.mkdirs()
            val file = File(dir, "hodoor-backup.json")
            file.writeText(root.toString())
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun import(context: Context, db: AppDatabase, engine: FaceEngine, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: return@withContext false
            val root = JSONObject(text)
            val dao = db.dao()
            val idMap = HashMap<Long, Long>()
            val persons = root.getJSONArray("persons")
            for (i in 0 until persons.length()) {
                val o = persons.getJSONObject(i)
                val emb = o.optString("embedding")
                val newId = dao.insertPerson(
                    Person(
                        type = o.optString("type", TYPE_STUDENT),
                        name = o.optString("name"),
                        grade = o.optString("grade"),
                        section = o.optString("section"),
                        roleTitle = o.optString("roleTitle"),
                        phone = o.optString("phone"),
                        photoPath = o.optString("photoPath").ifEmpty { null },
                        embedding = if (emb.isEmpty()) null else Base64.decode(emb, Base64.NO_WRAP)
                    )
                )
                idMap[o.getLong("id")] = newId
            }
            val att = root.optJSONArray("attendance")
            if (att != null) for (i in 0 until att.length()) {
                val o = att.getJSONObject(i)
                val pid = idMap[o.getLong("personId")] ?: continue
                if (dao.attendanceFor(pid, o.getString("date")) == null) {
                    dao.insertAttendance(Attendance(personId = pid, date = o.getString("date"),
                        timeMillis = o.getLong("timeMillis"), status = o.optString("status", "present")))
                }
            }
            val leaves = root.optJSONArray("leaves")
            if (leaves != null) for (i in 0 until leaves.length()) {
                val o = leaves.getJSONObject(i)
                val pid = idMap[o.getLong("personId")] ?: continue
                dao.insertLeave(Leave(personId = pid, fromDate = o.getString("fromDate"),
                    toDate = o.getString("toDate"), reason = o.optString("reason")))
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
