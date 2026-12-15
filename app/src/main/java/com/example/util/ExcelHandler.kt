package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.Student
import com.example.model.StudentAbsenceReport
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportedStudentRow(
    val firstName: String,
    val lastName: String,
    val grade: String,
    val className: String
)

data class ExcelImportResult(
    val students: List<ImportedStudentRow>,
    val skippedRows: Int,
    val detectedFormat: String
)

object ExcelHandler {

    fun importFromUri(context: Context, uri: Uri): ExcelImportResult {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("امکان خواندن فایل انتخاب‌شده وجود ندارد.")

        if (bytes.isEmpty()) {
            throw IllegalArgumentException("فایل انتخاب‌شده خالی است.")
        }

        // Check ZIP signature (PK\x03\x04) for .xlsx
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            val rows = parseXlsx(ByteArrayInputStream(bytes))
            return mapRowsToStudents(rows, "XLSX")
        }

        // Check legacy binary OLE2 .xls signature (D0 CF 11 E0)
        if (bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        ) {
            throw IllegalArgumentException(
                "فایل با فرمت قدیمی باینری (.xls) است. لطفاً فایل را در اکسل با فرمت .xlsx یا .csv ذخیره کرده و دوباره آپلود کنید."
            )
        }

        val text = decodeTextBytes(bytes)
        val trimmed = text.trimStart()
        return when {
            trimmed.contains("<table", ignoreCase = true) || trimmed.contains("<tr", ignoreCase = true) -> {
                val rows = parseHtmlTable(text)
                mapRowsToStudents(rows, "HTML-XLS")
            }
            trimmed.contains("<Workbook", ignoreCase = true) || trimmed.contains("<Row", ignoreCase = true) -> {
                val rows = parseSpreadsheetMl(text)
                mapRowsToStudents(rows, "XML-XLS")
            }
            else -> {
                val rows = parseCsv(text)
                mapRowsToStudents(rows, "CSV")
            }
        }
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val offset = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) 3 else 0
        return String(bytes, offset, bytes.size - offset, StandardCharsets.UTF_8)
    }

    private fun parseXlsx(input: InputStream): List<List<String>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()

        // Find first sheet path
        val sheetPath = resolveFirstSheetPath(entries)
            ?: entries.keys.sorted().firstOrNull { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            ?: throw IllegalArgumentException("هیچ کاربرگ (Sheet) معتبری در فایل اکسل یافت نشد.")

        val sheetBytes = entries[sheetPath]
            ?: throw IllegalArgumentException("کاربرگ اکسل یافت نشد.")

        return parseSheetXml(sheetBytes, sharedStrings)
    }

    private fun resolveFirstSheetPath(entries: Map<String, ByteArray>): String? {
        val workbookBytes = entries["xl/workbook.xml"] ?: return null
        val relsBytes = entries["xl/_rels/workbook.xml.rels"] ?: return null

        var firstRelId: String? = null
        val wbParser = Xml.newPullParser()
        wbParser.setInput(ByteArrayInputStream(workbookBytes), "UTF-8")
        var event = wbParser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && wbParser.name == "sheet") {
                firstRelId = wbParser.getAttributeValue(null, "r:id")
                    ?: (0 until wbParser.attributeCount)
                        .firstOrNull { wbParser.getAttributeName(it) == "id" }
                        ?.let { wbParser.getAttributeValue(it) }
                if (!firstRelId.isNullOrBlank()) break
            }
            event = wbParser.next()
        }
        if (firstRelId == null) return null

        val relParser = Xml.newPullParser()
        relParser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
        event = relParser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && relParser.name == "Relationship") {
                val id = relParser.getAttributeValue(null, "Id")
                val target = relParser.getAttributeValue(null, "Target")
                if (id == firstRelId && !target.isNullOrBlank()) {
                    val clean = target.trimStart('/')
                    return if (clean.startsWith("xl/")) clean else "xl/$clean"
                }
            }
            event = relParser.next()
        }
        return null
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        var inSi = false
        var inT = false
        val current = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            current.clear()
                        }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) current.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inT = false
                        "si" -> {
                            list.add(current.toString())
                            inSi = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var event = parser.eventType
        var currentRow = mutableListOf<String>()
        var inRow = false
        var cellType: String? = null
        var cellColIndex = -1
        var inV = false
        var inIsT = false
        val valueBuilder = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        "c" -> if (inRow) {
                            cellType = parser.getAttributeValue(null, "t")
                            val ref = parser.getAttributeValue(null, "r")
                            cellColIndex = if (ref != null) columnIndexFromRef(ref) else currentRow.size
                            valueBuilder.clear()
                        }
                        "v" -> if (inRow) inV = true
                        "t" -> if (inRow && cellType == "inlineStr") inIsT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inV || inIsT) {
                        valueBuilder.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inV = false
                        "t" -> inIsT = false
                        "c" -> if (inRow) {
                            val raw = valueBuilder.toString().trim()
                            val resolved = when (cellType) {
                                "s" -> {
                                    val idx = raw.toIntOrNull()
                                    if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else raw
                                }
                                else -> raw
                            }
                            while (currentRow.size <= cellColIndex) {
                                currentRow.add("")
                            }
                            if (cellColIndex >= 0) {
                                currentRow[cellColIndex] = resolved.trim()
                            }
                            cellType = null
                        }
                        "row" -> {
                            if (inRow && currentRow.any { it.isNotBlank() }) {
                                rows.add(currentRow)
                            }
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun parseCsv(text: String): List<List<String>> {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val firstLine = lines.first()
        val delimiter = when {
            firstLine.count { it == ';' } > firstLine.count { it == ',' } -> ';'
            firstLine.count { it == '\t' } > firstLine.count { it == ',' } -> '\t'
            else -> ','
        }

        val rows = mutableListOf<List<String>>()
        for (line in lines) {
            val row = mutableListOf<String>()
            val sb = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            sb.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == delimiter && !inQuotes -> {
                        row.add(sb.toString().trim())
                        sb.clear()
                    }
                    else -> sb.append(ch)
                }
                i++
            }
            row.add(sb.toString().trim())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    private fun parseHtmlTable(html: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val trRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val tagRegex = Regex("<[^>]+>")

        for (trMatch in trRegex.findAll(html)) {
            val row = mutableListOf<String>()
            for (cellMatch in cellRegex.findAll(trMatch.groupValues[1])) {
                val clean = cellMatch.groupValues[1]
                    .replace(tagRegex, " ")
                    .replace("&nbsp;", " ")
                    .replace("&zwnj;", "\u200C")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                row.add(clean)
            }
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    private fun parseSpreadsheetMl(xml: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)), "UTF-8")
        var event = parser.eventType
        var currentRow = mutableListOf<String>()
        var inRow = false
        var inData = false
        val sb = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "Row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        "Data" -> if (inRow) {
                            inData = true
                            sb.clear()
                        }
                    }
                }
                XmlPullParser.TEXT -> if (inData) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "Data" -> if (inData) {
                            currentRow.add(sb.toString().trim())
                            inData = false
                        }
                        "Row" -> {
                            if (inRow && currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun normalizeHeader(raw: String): String {
        return raw.trim()
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace("\u200C", " ")
            .replace("_", " ")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
            .lowercase()
    }

    private fun mapRowsToStudents(rows: List<List<String>>, format: String): ExcelImportResult {
        if (rows.isEmpty()) {
            throw IllegalArgumentException("هیچ ردیفی در فایل پیدا نشد.")
        }

        var headerRowIndex = -1
        var firstNameIdx = -1
        var lastNameIdx = -1
        var fullNameIdx = -1
        var gradeIdx = -1
        var classIdx = -1

        val searchLimit = minOf(5, rows.size)
        for (r in 0 until searchLimit) {
            val row = rows[r]
            var fn = -1
            var ln = -1
            var full = -1
            var gr = -1
            var cl = -1

            row.forEachIndexed { idx, cell ->
                val norm = normalizeHeader(cell)
                when {
                    norm in listOf("نام و نام خانوادگی", "نام کامل", "نام دانش آموز", "full name", "fullname") -> full = idx
                    norm in listOf("نام", "نام کوچک", "first name", "firstname", "name") -> fn = idx
                    norm in listOf("نام خانوادگی", "فامیل", "نام خانوادگي", "last name", "lastname", "family") -> ln = idx
                    norm.contains("نام خانوادگی") -> ln = idx
                    norm in listOf("پایه", "پایه تحصیلی", "مقطع", "grade", "level") || norm.contains("پایه") -> gr = idx
                    norm in listOf("کلاس", "نام کلاس", "شعبه", "کلاس درس", "class", "classname", "section") || norm.contains("کلاس") -> cl = idx
                }
            }

            if ((fn >= 0 && ln >= 0) || (full >= 0 && (gr >= 0 || cl >= 0))) {
                headerRowIndex = r
                firstNameIdx = fn
                lastNameIdx = ln
                fullNameIdx = full
                gradeIdx = gr
                classIdx = cl
                break
            }
        }

        val startRow: Int
        if (headerRowIndex >= 0) {
            startRow = headerRowIndex + 1
        } else {
            // Positional fallback: 0=نام, 1=نام خانوادگی, 2=پایه, 3=کلاس
            startRow = 0
            firstNameIdx = 0
            lastNameIdx = 1
            gradeIdx = 2
            classIdx = 3
        }

        val result = mutableListOf<ImportedStudentRow>()
        var skipped = 0

        for (i in startRow until rows.size) {
            val row = rows[i]
            val firstName: String
            val lastName: String

            if (firstNameIdx >= 0 && lastNameIdx >= 0) {
                firstName = row.getOrNull(firstNameIdx)?.trim().orEmpty()
                lastName = row.getOrNull(lastNameIdx)?.trim().orEmpty()
            } else if (fullNameIdx >= 0) {
                val combined = row.getOrNull(fullNameIdx)?.trim().orEmpty()
                val parts = combined.split(Regex("\\s+"), limit = 2)
                firstName = parts.getOrNull(0).orEmpty()
                lastName = parts.getOrNull(1).orEmpty().ifBlank { "-" }
            } else {
                skipped++
                continue
            }

            val grade = if (gradeIdx >= 0) row.getOrNull(gradeIdx)?.trim().orEmpty() else ""
            val className = if (classIdx >= 0) row.getOrNull(classIdx)?.trim().orEmpty() else ""

            if (firstName.isBlank() || lastName.isBlank()) {
                skipped++
                continue
            }

            result.add(
                ImportedStudentRow(
                    firstName = firstName.take(80),
                    lastName = lastName.take(80),
                    grade = grade.ifBlank { "نامشخص" }.take(50),
                    className = className.ifBlank { "عمومی" }.take(50)
                )
            )
        }

        if (result.isEmpty()) {
            throw IllegalArgumentException(
                "ستون‌های معتبر (نام، نام خانوادگی، پایه، کلاس) در فایل پیدا نشد یا داده‌ای ثبت نشده است."
            )
        }

        return ExcelImportResult(students = result, skippedRows = skipped, detectedFormat = format)
    }

    fun createSampleTemplateXlsx(): ByteArray {
        val sheets = listOf(
            SheetData(
                name = "دانش آموزان",
                rows = listOf(
                    listOf("نام", "نام خانوادگی", "پایه", "کلاس"),
                    listOf("امیرعلی", "محمدی", "دهم", "۱۰۱"),
                    listOf("فاطمه", "احمدی", "دهم", "۱۰۱"),
                    listOf("رضا", "کریمی", "دهم", "۱۰۲")
                )
            )
        )
        return buildXlsxBytes(sheets)
    }

    fun createAttendanceReportXlsx(
        reports: List<StudentAbsenceReport>,
        students: List<Student>,
        records: List<AttendanceRecord>,
        filterSummary: String,
        generatedDate: JalaliDate
    ): ByteArray {
        val summaryRows = mutableListOf<List<String>>()
        summaryRows.add(listOf("گزارش حضور و غیاب دانش‌آموزان", filterSummary, "تاریخ گزارش: ${generatedDate.shortFormatted}"))
        summaryRows.add(
            listOf(
                "ردیف",
                "نام",
                "نام خانوادگی",
                "پایه",
                "کلاس",
                "تعداد غیبت (زنگ)",
                "روزهای دارای غیبت",
                "جلسات حاضر",
                "درصد حضور"
            )
        )
        reports.forEachIndexed { index, item ->
            summaryRows.add(
                listOf(
                    (index + 1).toString(),
                    item.student.firstName,
                    item.student.lastName,
                    item.student.grade,
                    item.student.className,
                    item.absentPeriods.toString(),
                    item.absentDays.toString(),
                    item.presentPeriods.toString(),
                    "${item.attendancePercent}%"
                )
            )
        }

        val studentMap = students.associateBy { it.id }
        val dailyRows = mutableListOf<List<String>>()
        dailyRows.add(
            listOf(
                "تاریخ شمسی",
                "روز هفته",
                "نام",
                "نام خانوادگی",
                "پایه",
                "کلاس",
                "زنگ ۱",
                "زنگ ۲",
                "زنگ ۳",
                "زنگ ۴",
                "غیبت روز"
            )
        )
        records.sortedWith(compareByDescending<AttendanceRecord> { it.dateKey }.thenBy { studentMap[it.studentId]?.lastName ?: "" })
            .forEach { rec ->
                val student = studentMap[rec.studentId] ?: return@forEach
                val jDate = JalaliCalendar.parseDateKey(rec.dateKey)
                val dayName = jDate?.dayOfWeekName ?: ""
                val displayDate = jDate?.shortFormatted ?: rec.dateKey
                val statuses = listOf(rec.statusOf(1), rec.statusOf(2), rec.statusOf(3), rec.statusOf(4))
                val absCount = statuses.count { it == AttendanceStatus.ABSENT }
                dailyRows.add(
                    listOf(
                        displayDate,
                        dayName,
                        student.firstName,
                        student.lastName,
                        student.grade,
                        student.className,
                        statuses[0].persianLabel,
                        statuses[1].persianLabel,
                        statuses[2].persianLabel,
                        statuses[3].persianLabel,
                        absCount.toString()
                    )
                )
            }

        return buildXlsxBytes(
            listOf(
                SheetData("خلاصه غیبت ها", summaryRows),
                SheetData("جزئیات روزانه", dailyRows)
            )
        )
    }

    private data class SheetData(val name: String, val rows: List<List<String>>)

    private fun buildXlsxBytes(sheets: List<SheetData>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            val contentTypes = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
                append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
                append("""<Default Extension="xml" ContentType="application/xml"/>""")
                append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
                append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
                sheets.indices.forEach { idx ->
                    append("""<Override PartName="/xl/worksheets/sheet${idx + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
                }
                append("""</Types>""")
            }
            writeZipEntry(zos, "[Content_Types].xml", contentTypes)

            val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            writeZipEntry(zos, "_rels/.rels", rootRels)

            val workbookRels = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                sheets.indices.forEach { idx ->
                    append("""<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>""")
                }
                append("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
                append("""</Relationships>""")
            }
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", workbookRels)

            val workbookXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
                append("""<sheets>""")
                sheets.forEachIndexed { idx, sheet ->
                    append("""<sheet name="${escapeXml(sheet.name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
                }
                append("""</sheets></workbook>""")
            }
            writeZipEntry(zos, "xl/workbook.xml", workbookXml)

            val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Tahoma"/></font>
    <font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Tahoma"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F766E"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="3">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""
            writeZipEntry(zos, "xl/styles.xml", stylesXml)

            sheets.forEachIndexed { idx, sheet ->
                val sheetXml = buildSheetXml(sheet.rows)
                writeZipEntry(zos, "xl/worksheets/sheet${idx + 1}.xml", sheetXml)
            }
        }
        return baos.toByteArray()
    }

    private fun buildSheetXml(rows: List<List<String>>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("""<sheetViews><sheetView workbookViewId="0" rightToLeft="1"/></sheetViews>""")
        append("""<sheetData>""")
        val hasTitleBanner = rows.firstOrNull()?.firstOrNull()?.startsWith("گزارش") == true
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            append("""<row r="$rowNum">""")
            val styleIdx = when {
                hasTitleBanner && rIdx == 0 -> 2
                hasTitleBanner && rIdx == 1 -> 1
                !hasTitleBanner && rIdx == 0 -> 1
                else -> 0
            }
            row.forEachIndexed { cIdx, value ->
                val ref = "${colName(cIdx)}$rowNum"
                val num = value.toDoubleOrNull()
                if (num != null && !value.startsWith("0") && value.length <= 10 && !value.contains("-")) {
                    append("""<c r="$ref" s="$styleIdx"><v>$value</v></c>""")
                } else {
                    append("""<c r="$ref" t="inlineStr" s="$styleIdx"><is><t>${escapeXml(value)}</t></is></c>""")
                }
            }
            append("""</row>""")
        }
        append("""</sheetData></worksheet>""")
    }

    private fun colName(index: Int): String {
        var idx = index
        val sb = StringBuilder()
        do {
            sb.append(('A' + (idx % 26)))
            idx = idx / 26 - 1
        } while (idx >= 0)
        return sb.reverse().toString()
    }

    private fun escapeXml(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\n' || ch == '\r' || ch == '\t') append(ch)
            }
        }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }
}
