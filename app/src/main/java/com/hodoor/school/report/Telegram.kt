package com.hodoor.school.report

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Telegram Bot API client over plain HTTPS. No Play Services needed. */
object Telegram {

    data class Chat(val id: String, val title: String)

    private fun conn(token: String, method: String): HttpURLConnection {
        val c = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
        c.connectTimeout = 12000
        c.readTimeout = 20000
        return c
    }

    private fun postJson(token: String, method: String, body: JSONObject): Boolean {
        return try {
            val c = conn(token, method)
            c.requestMethod = "POST"
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            c.responseCode == 200 && JSONObject(readBody(c)).optBoolean("ok")
        } catch (e: Exception) { false }
    }

    private fun readBody(c: HttpURLConnection): String {
        val stream = try { c.inputStream } catch (e: Exception) { c.errorStream } ?: return ""
        return stream.bufferedReader().readText()
    }

    private fun postFile(token: String, method: String, chatId: String, field: String,
                         filename: String, mime: String, bytes: ByteArray, caption: String): Boolean {
        return try {
            val boundary = "----hodoor" + System.currentTimeMillis()
            val c = conn(token, method)
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val out = DataOutputStream(c.outputStream)
            fun textPart(name: String, value: String) {
                out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
            }
            textPart("chat_id", chatId)
            if (caption.isNotBlank()) textPart("caption", caption)
            out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"$field\"; filename=\"$filename\"\r\nContent-Type: $mime\r\n\r\n")
            out.write(bytes)
            out.writeBytes("\r\n--$boundary--\r\n")
            out.flush()
            out.close()
            c.responseCode == 200 && JSONObject(readBody(c)).optBoolean("ok")
        } catch (e: Exception) { false }
    }

    fun sendMessage(token: String, chatId: String, text: String): Boolean =
        postJson(token, "sendMessage", JSONObject().put("chat_id", chatId).put("text", text))

    fun sendPhoto(token: String, chatId: String, png: ByteArray, caption: String): Boolean =
        postFile(token, "sendPhoto", chatId, "photo", "report.png", "image/png", png, caption)

    fun sendDocument(token: String, chatId: String, pdf: ByteArray, filename: String, caption: String): Boolean =
        postFile(token, "sendDocument", chatId, "document", filename, "application/pdf", pdf, caption)

    /** Recent chats that messaged the bot, for picking the manager's chat id in settings. */
    fun recentChats(token: String): List<Chat> {
        return try {
            val c = conn(token, "getUpdates")
            if (c.responseCode != 200) return emptyList()
            val json = JSONObject(readBody(c))
            if (!json.optBoolean("ok")) return emptyList()
            val result = json.optJSONArray("result") ?: JSONArray()
            val seen = LinkedHashMap<String, String>()
            for (i in 0 until result.length()) {
                val upd = result.optJSONObject(i) ?: continue
                val msg = upd.optJSONObject("message") ?: upd.optJSONObject("channel_post") ?: continue
                val chat = msg.optJSONObject("chat") ?: continue
                val id = chat.optLong("id").toString()
                val title = buildString {
                    val fn = chat.optString("first_name"); val ln = chat.optString("last_name")
                    val un = chat.optString("username"); val t = chat.optString("title")
                    append(listOf(fn, ln).filter { it.isNotBlank() }.joinToString(" "))
                    if (un.isNotBlank()) append(" (@$un)")
                    if (t.isNotBlank()) append(t)
                }.trim().ifBlank { id }
                seen[id] = title
            }
            seen.map { Chat(it.key, it.value) }.reversed()
        } catch (e: Exception) { emptyList() }
    }
}
