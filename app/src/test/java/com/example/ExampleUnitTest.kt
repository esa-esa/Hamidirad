package com.example

import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.Student
import com.example.model.StudentAbsenceReport
import com.example.util.ExcelHandler
import com.example.util.JalaliCalendar
import com.example.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class ExampleUnitTest {

    @Test
    fun gregorianToJalali_matchesKnownDatesAndLeapYears() {
        assertEquals(JalaliDate(1405, 9, 24), JalaliCalendar.gregorianToJalali(2026, 12, 15))
        assertEquals(JalaliDate(1405, 1, 1), JalaliCalendar.gregorianToJalali(2026, 3, 21))
        assertEquals(JalaliDate(1404, 1, 1), JalaliCalendar.gregorianToJalali(2025, 3, 21))
        assertTrue(JalaliCalendar.isJalaliLeapYear(1403))
        assertFalse(JalaliCalendar.isJalaliLeapYear(1404))
        assertFalse(JalaliCalendar.isJalaliLeapYear(1405))
    }

    @Test
    fun jalaliRoundtrip_isConsistentFor2000Days() {
        var current = JalaliDate(1403, 1, 1)
        repeat(2000) {
            val (gy, gm, gd) = JalaliCalendar.jalaliToGregorian(current.year, current.month, current.day)
            val back = JalaliCalendar.gregorianToJalali(gy, gm, gd)
            assertEquals(current, back)
            current = JalaliCalendar.addDays(current, 1)
        }
    }

    @Test
    fun jalaliWeekDays_startsOnSaturday() {
        val tuesday = JalaliDate(1405, 9, 24)
        assertEquals("سه‌شنبه", tuesday.dayOfWeekName)
        val week = JalaliCalendar.weekDaysOf(tuesday)
        assertEquals(7, week.size)
        assertEquals("شنبه", week.first().dayOfWeekName)
        assertEquals("جمعه", week.last().dayOfWeekName)
        assertEquals(JalaliDate(1405, 9, 21), week.first())
    }

    @Test
    fun xlsxGenerator_createsValidOoxmlArchive() {
        val sampleBytes = ExcelHandler.createSampleTemplateXlsx()
        val entries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(sampleBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries.add(e.name)
                e = zis.nextEntry
            }
        }
        assertTrue(entries.contains("[Content_Types].xml"))
        assertTrue(entries.contains("xl/workbook.xml"))
        assertTrue(entries.contains("xl/worksheets/sheet1.xml"))

        val student = Student(id = "st_1", firstName = "علی", lastName = "رضایی", grade = "دهم", className = "۱۰۱")
        val record = AttendanceRecord(
            id = "1405-09-24_st_1",
            studentId = "st_1",
            dateKey = "1405-09-24",
            p1 = AttendanceStatus.PRESENT.name,
            p2 = AttendanceStatus.ABSENT.name,
            p3 = AttendanceStatus.PRESENT.name,
            p4 = AttendanceStatus.ABSENT.name
        )
        val report = StudentAbsenceReport(
            student = student,
            absentPeriods = 2,
            presentPeriods = 2,
            absentDays = 1,
            recordedDays = 1,
            attendancePercent = 50,
            absentDateDetails = listOf("1405-09-24" to 2)
        )
        val reportBytes = ExcelHandler.createAttendanceReportXlsx(
            reports = listOf(report),
            students = listOf(student),
            records = listOf(record),
            filterSummary = "کل سوابق",
            generatedDate = JalaliDate(1405, 9, 24)
        )
        val reportEntries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(reportBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                reportEntries.add(e.name)
                e = zis.nextEntry
            }
        }
        assertTrue(reportEntries.contains("xl/worksheets/sheet1.xml"))
        assertTrue(reportEntries.contains("xl/worksheets/sheet2.xml"))
    }
}
