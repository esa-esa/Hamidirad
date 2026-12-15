package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.StudentAbsenceReport
import java.io.ByteArrayOutputStream

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f

    fun generateReportPdf(
        context: Context,
        reports: List<StudentAbsenceReport>,
        filterSummary: String,
        generatedDate: JalaliDate
    ): ByteArray {
        val typeface = ResourcesCompat.getFont(context, R.font.vazirmatn) ?: Typeface.DEFAULT
        val document = PdfDocument()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            color = Color.WHITE
            textSize = 15f
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.parseColor("#CCFBF1")
            textSize = 10f
        }
        val headerCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            color = Color.WHITE
            textSize = 10f
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
        }
        val absentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            color = Color.parseColor("#DC2626")
            textSize = 10f
        }
        val presentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            color = Color.parseColor("#15803D")
            textSize = 9.5f
        }
        val kpiValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            color = Color.parseColor("#0F766E")
            textSize = 13f
        }
        val kpiLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.parseColor("#475569")
            textSize = 8.5f
        }

        val bannerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E") }
        val tableHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#115E59") }
        val zebraBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F0F5F4") }
        val kpiBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        val contentWidth = PAGE_WIDTH - 2 * MARGIN
        // RTL column widths from left to right on canvas (rightmost column is index 0)
        // [درصد حضور, جلسات حاضر, روز غیبت, تعداد غیبت, کلاس, پایه, نام و نام خانوادگی, ردیف]
        val colWidths = floatArrayOf(58f, 62f, 58f, 64f, 58f, 58f, contentWidth - 394f, 36f)
        val headersRtlLeftToRight = listOf(
            "درصد حضور",
            "حاضر",
            "روز غیبت",
            "تعداد غیبت",
            "کلاس",
            "پایه",
            "نام و نام خانوادگی",
            "ردیف"
        )

        val rowHeight = 28f
        val rowsFirstPage = 19
        val rowsNextPage = 23

        val pages = mutableListOf<List<Pair<Int, StudentAbsenceReport>>>()
        val indexed = reports.mapIndexed { idx, r -> (idx + 1) to r }
        if (indexed.isEmpty()) {
            pages.add(emptyList())
        } else {
            var cursor = 0
            var first = true
            while (cursor < indexed.size) {
                val cap = if (first) rowsFirstPage else rowsNextPage
                val end = minOf(cursor + cap, indexed.size)
                pages.add(indexed.subList(cursor, end))
                cursor = end
                first = false
            }
        }

        pages.forEachIndexed { pageIdx, pageRows ->
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            var y = MARGIN

            if (pageIdx == 0) {
                // Header banner
                val bannerRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 66f)
                canvas.drawRoundRect(bannerRect, 10f, 10f, bannerBg)
                drawAlignedText(
                    canvas,
                    "گزارش حضور و غیاب دانش‌آموزان",
                    titlePaint,
                    MARGIN + 14f,
                    y + 12f,
                    contentWidth - 28f,
                    Layout.Alignment.ALIGN_OPPOSITE
                )
                drawAlignedText(
                    canvas,
                    "$filterSummary  |  تاریخ تهیه: ${generatedDate.fullFormatted}",
                    subtitlePaint,
                    MARGIN + 14f,
                    y + 39f,
                    contentWidth - 28f,
                    Layout.Alignment.ALIGN_OPPOSITE
                )
                y += 78f

                // KPI summary cards
                val totalStudents = reports.size
                val totalAbsences = reports.sumOf { it.absentPeriods }
                val totalPresent = reports.sumOf { it.presentPeriods }
                val avgPercent = if (reports.isEmpty()) 100 else reports.sumOf { it.attendancePercent } / reports.size

                val kpis = listOf(
                    "میانگین حضور" to JalaliCalendar.toPersianDigits("$avgPercent%"),
                    "کل جلسات حاضر" to JalaliCalendar.toPersianDigits(totalPresent.toString()),
                    "کل غیبت‌ها (زنگ)" to JalaliCalendar.toPersianDigits(totalAbsences.toString()),
                    "تعداد دانش‌آموزان" to JalaliCalendar.toPersianDigits(totalStudents.toString())
                )
                val gap = 8f
                val cardW = (contentWidth - gap * 3) / 4f
                kpis.forEachIndexed { i, (label, value) ->
                    val left = MARGIN + i * (cardW + gap)
                    val rect = RectF(left, y, left + cardW, y + 48f)
                    canvas.drawRoundRect(rect, 8f, 8f, kpiBg)
                    canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                    drawAlignedText(canvas, value, kpiValuePaint, left + 4f, y + 6f, cardW - 8f, Layout.Alignment.ALIGN_CENTER)
                    drawAlignedText(canvas, label, kpiLabelPaint, left + 4f, y + 28f, cardW - 8f, Layout.Alignment.ALIGN_CENTER)
                }
                y += 60f
            }

            // Table Header
            val headerRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 28f)
            canvas.drawRect(headerRect, tableHeaderBg)
            var x = MARGIN
            headersRtlLeftToRight.forEachIndexed { colIdx, text ->
                val w = colWidths[colIdx]
                drawAlignedText(canvas, text, headerCellPaint, x + 3f, y + 7f, w - 6f, Layout.Alignment.ALIGN_CENTER)
                x += w
            }
            y += 28f

            if (pageRows.isEmpty()) {
                drawAlignedText(
                    canvas,
                    "داده‌ای برای نمایش وجود ندارد.",
                    cellPaint,
                    MARGIN,
                    y + 24f,
                    contentWidth,
                    Layout.Alignment.ALIGN_CENTER
                )
            } else {
                pageRows.forEachIndexed { rowIdx, (rowNumber, item) ->
                    val rowRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight)
                    if (rowIdx % 2 == 1) {
                        canvas.drawRect(rowRect, zebraBg)
                    }
                    canvas.drawRect(rowRect, borderPaint)

                    val values = listOf(
                        JalaliCalendar.toPersianDigits("${item.attendancePercent}%"),
                        JalaliCalendar.toPersianDigits(item.presentPeriods.toString()),
                        JalaliCalendar.toPersianDigits(item.absentDays.toString()),
                        JalaliCalendar.toPersianDigits(item.absentPeriods.toString()),
                        JalaliCalendar.toPersianDigits(item.student.className),
                        JalaliCalendar.toPersianDigits(item.student.grade),
                        "${item.student.firstName} ${item.student.lastName}",
                        JalaliCalendar.toPersianDigits(rowNumber.toString())
                    )

                    var colX = MARGIN
                    values.forEachIndexed { colIdx, value ->
                        val w = colWidths[colIdx]
                        val paintToUse = when (colIdx) {
                            3 -> if (item.absentPeriods > 0) absentPaint else cellPaint
                            1 -> presentPaint
                            else -> cellPaint
                        }
                        val align = if (colIdx == 6) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_CENTER
                        drawAlignedText(canvas, value, paintToUse, colX + 4f, y + 7f, w - 8f, align)
                        if (colIdx > 0) {
                            canvas.drawLine(colX, y, colX, y + rowHeight, borderPaint)
                        }
                        colX += w
                    }
                    y += rowHeight
                }
            }

            // Footer
            val footerText = JalaliCalendar.toPersianDigits("صفحه ${pageIdx + 1} از ${pages.size}")
            drawAlignedText(
                canvas,
                footerText,
                kpiLabelPaint,
                MARGIN,
                PAGE_HEIGHT - MARGIN + 4f,
                contentWidth,
                Layout.Alignment.ALIGN_CENTER
            )

            document.finishPage(page)
        }

        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }

    private fun drawAlignedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        width: Float,
        alignment: Layout.Alignment
    ) {
        val safeWidth = width.toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(alignment)
            .setMaxLines(1)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
