package com.hodoor.school.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.hodoor.school.data.*
import com.hodoor.school.util.Dates
import java.io.ByteArrayOutputStream

/** Builds the daily attendance report: text summary + image pages + PDF. */
object ReportBuilder {

    data class Row(val name: String, val detail: String, val status: String, val color: Int)
    data class Report(
        val date: String,
        val school: String,
        val staffRows: List<Row>,
        val studentRows: List<Row>,
        val summary: String,
        val isWorkday: Boolean
    )

    private const val PRESENT = 0xFF2FA36B.toInt()
    private const val LATE = 0xFFC99A2E.toInt()
    private const val ABSENT = 0xFFD96C6C.toInt()
    private const val LEAVE = 0xFF7BA7D9.toInt()

    suspend fun build(context: Context, dao: SchoolDao, settings: SchoolSettings, date: String): Report {
        val persons = dao.allActive()
        val attendance = dao.attendanceOnSync(date)
        val attMap = attendance.associateBy { it.personId }
        val workday = settings.workdays.contains(Dates.dayOfWeek(date))

        fun rowFor(p: Person): Row {
            val a = attMap[p.id]
            val detail = if (p.type == TYPE_STUDENT)
                listOf(p.grade, p.section).filter { it.isNotBlank() }.joinToString(" - ")
            else p.roleTitle
            return when {
                a != null && a.status == "late" -> Row(p.name, detail, "متأخر ${Dates.timeOf(a.timeMillis)}", LATE)
                a != null -> Row(p.name, detail, "حاضر ${Dates.timeOf(a.timeMillis)}", PRESENT)
                else -> {
                    Row(p.name, detail, "غائب", ABSENT)
                }
            }
        }

        val staff = persons.filter { it.type == TYPE_STAFF }.map { rowFor(it) }
        val students = persons.filter { it.type == TYPE_STUDENT }.map { rowFor(it) }

        fun counts(rows: List<Row>): String {
            val pr = rows.count { it.status.startsWith("حاضر") }
            val la = rows.count { it.status.startsWith("متأخر") }
            val ab = rows.count { it.status == "غائب" }
            return "حاضر $pr، متأخر $la، غائب $ab (المجموع ${rows.size})"
        }

        val summary = buildString {
            append("تقرير الحضور اليومي — ${settings.schoolName}\n")
            append("${Dates.weekdayAr(date)} $date\n\n")
            if (!workday) append("هذا اليوم ليس من أيام الدوام.\n")
            append("الكادر والمعلمون: ").append(counts(staff)).append('\n')
            append("الطلاب: ").append(counts(students))
        }
        return Report(date, settings.schoolName, staff, students, summary, workday)
    }

    // ---------- rendering (offscreen views: correct Arabic shaping) ----------

    private fun textView(context: Context, text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(context).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun renderPage(context: Context, r: Report, title: String, rows: List<Row>,
                           pageInfo: String, width: Int): Bitmap {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(11, 18, 32))
            setPadding(48, 48, 48, 40)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(textView(context, r.school, 30f, Color.WHITE, true))
        root.addView(textView(context, "تقرير الحضور اليومي — ${Dates.weekdayAr(r.date)} ${r.date}", 20f, Color.rgb(150, 165, 190)))
        root.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(1, 26) })
        root.addView(textView(context, title, 24f, Color.rgb(120, 200, 255), true))
        root.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(1, 16) })
        if (rows.isEmpty()) {
            root.addView(textView(context, "لا يوجد", 20f, Color.rgb(150, 165, 190)))
        }
        for ((i, row) in rows.withIndex()) {
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(0, 10, 0, 10)
            }
            line.addView(textView(context, "${i + 1}. ${row.name}", 21f, Color.WHITE).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f)
            })
            line.addView(textView(context, row.detail, 18f, Color.rgb(150, 165, 190)).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            line.addView(textView(context, row.status, 19f, row.color, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            root.addView(line)
        }
        root.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(1, 18) })
        if (pageInfo.isNotBlank()) root.addView(textView(context, pageInfo, 15f, Color.rgb(110, 120, 140)))
        root.addView(textView(context, "برمجة وتصميم: علي كاظم", 14f, Color.rgb(110, 120, 140)))

        val wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        root.measure(wSpec, hSpec)
        val h = root.measuredHeight.coerceAtLeast((width * 1.2f).toInt())
        root.layout(0, 0, width, h)
        val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        return bmp
    }

    /** One image per section page (students paginated, 22 rows per page). */
    fun renderImages(context: Context, r: Report): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        val width = 1080
        val staffPage = renderPage(context, r, "الكادر والمعلمون (${r.staffRows.size})", r.staffRows, "", width)
        out.add(png(staffPage))
        val perPage = 22
        val chunks = if (r.studentRows.isEmpty()) listOf(emptyList()) else r.studentRows.chunked(perPage)
        chunks.forEachIndexed { i, chunk ->
            val info = if (chunks.size > 1) "صفحة ${i + 1} من ${chunks.size}" else ""
            val bmp = renderPage(context, r, "الطلاب (${r.studentRows.size})", chunk, info, width)
            out.add(png(bmp))
        }
        return out
    }

    private fun png(b: Bitmap): ByteArray {
        val bos = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, bos)
        b.recycle()
        return bos.toByteArray()
    }

    fun renderPdf(context: Context, r: Report): ByteArray {
        val doc = PdfDocument()
        val width = 1080
        var pageNum = 1
        fun addPage(bmp: Bitmap) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(bmp.width, bmp.height, pageNum++).create())
            page.canvas.drawBitmap(bmp, 0f, 0f, null)
            doc.finishPage(page)
            bmp.recycle()
        }
        addPage(renderPage(context, r, "الكادر والمعلمون (${r.staffRows.size})", r.staffRows, "", width))
        val perPage = 22
        val chunks = if (r.studentRows.isEmpty()) listOf(emptyList()) else r.studentRows.chunked(perPage)
        chunks.forEachIndexed { i, chunk ->
            val info = if (chunks.size > 1) "صفحة ${i + 1} من ${chunks.size}" else ""
            addPage(renderPage(context, r, "الطلاب (${r.studentRows.size})", chunk, info, width))
        }
        val bos = ByteArrayOutputStream()
        doc.writeTo(bos)
        doc.close()
        return bos.toByteArray()
    }

    /** Full send: summary text + images + PDF. Returns null on success, error string otherwise. */
    suspend fun sendDaily(context: Context, dao: SchoolDao, settings: SchoolSettings, date: String): String? {
        if (settings.telegramToken.isBlank() || settings.telegramChatId.isBlank())
            return "أكمل رمز البوت ورقم المحادثة في الإعدادات"
        val report = build(context, dao, settings, date)
        if (!Telegram.sendMessage(settings.telegramToken, settings.telegramChatId, report.summary))
            return "فشل إرسال النص، تحقق من الرمز ورقم المحادثة والإنترنت"
        val caption = "تقرير ${settings.schoolName} — $date"
        for (img in renderImages(context, report)) {
            if (!Telegram.sendPhoto(settings.telegramToken, settings.telegramChatId, img, "")) return "فشل إرسال صورة التقرير"
        }
        val pdf = renderPdf(context, report)
        if (!Telegram.sendDocument(settings.telegramToken, settings.telegramChatId, pdf,
                "hodoor-report-$date.pdf", caption)) return "فشل إرسال ملف PDF"
        return null
    }
}
