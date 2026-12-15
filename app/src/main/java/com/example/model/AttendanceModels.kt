package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AttendanceStatus(val persianLabel: String) {
    UNMARKED("ثبت‌نشده"),
    PRESENT("حاضر"),
    ABSENT("غایب");

    fun nextCycle(): AttendanceStatus = when (this) {
        UNMARKED -> PRESENT
        PRESENT -> ABSENT
        ABSENT -> UNMARKED
    }

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: UNMARKED
    }
}

@Keep
@IgnoreExtraProperties
data class Student(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val grade: String = "",
    val className: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val fullName: String
        get() = "$firstName $lastName".trim()
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentId: String = "",
    val dateKey: String = "",
    val p1: String = AttendanceStatus.UNMARKED.name,
    val p2: String = AttendanceStatus.UNMARKED.name,
    val p3: String = AttendanceStatus.UNMARKED.name,
    val p4: String = AttendanceStatus.UNMARKED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusOf(period: Int): AttendanceStatus = when (period) {
        1 -> AttendanceStatus.fromRaw(p1)
        2 -> AttendanceStatus.fromRaw(p2)
        3 -> AttendanceStatus.fromRaw(p3)
        4 -> AttendanceStatus.fromRaw(p4)
        else -> AttendanceStatus.UNMARKED
    }

    fun absentCountInDay(): Int =
        (1..4).count { statusOf(it) == AttendanceStatus.ABSENT }

    fun presentCountInDay(): Int =
        (1..4).count { statusOf(it) == AttendanceStatus.PRESENT }
}

data class StudentAbsenceReport(
    val student: Student,
    val absentPeriods: Int,
    val presentPeriods: Int,
    val absentDays: Int,
    val recordedDays: Int,
    val attendancePercent: Int,
    val absentDateDetails: List<Pair<String, Int>> // dateKey -> absent periods count
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
