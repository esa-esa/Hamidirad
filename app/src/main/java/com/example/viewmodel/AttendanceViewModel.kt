package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.Student
import com.example.model.StudentAbsenceReport
import com.example.model.UiState
import com.example.util.ImportedStudentRow
import com.example.util.JalaliCalendar
import com.example.util.JalaliDate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ReportRangeFilter(val label: String) {
    ALL("کل سوابق"),
    CURRENT_WEEK("هفته جاری"),
    CURRENT_MONTH("ماه جاری شمسی")
}

data class AttendanceScreenData(
    val students: List<Student>,
    val filteredStudents: List<Student>,
    val grades: List<String>,
    val classesForSelectedGrade: List<String>,
    val recordsForSelectedDate: Map<String, AttendanceRecord>,
    val allRecords: List<AttendanceRecord>,
    val allRecordsUnfiltered: List<AttendanceRecord>,
    val reports: List<StudentAbsenceReport>
)

class AttendanceViewModel(
    private val repository: AttendanceRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(JalaliCalendar.today())
    val selectedDate: StateFlow<JalaliDate> = _selectedDate.asStateFlow()

    private val _selectedGrade = MutableStateFlow<String?>(null)
    val selectedGrade: StateFlow<String?> = _selectedGrade.asStateFlow()

    private val _selectedClassName = MutableStateFlow<String?>(null)
    val selectedClassName: StateFlow<String?> = _selectedClassName.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _reportRange = MutableStateFlow(ReportRangeFilter.ALL)
    val reportRange: StateFlow<ReportRangeFilter> = _reportRange.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val studentsStream = repository.observeStudents(currentUserId)
        .map<List<Student>, UiState<List<Student>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing students", rootError)
            emit(UiState.Error(rootError.message ?: "خطا در دریافت لیست دانش‌آموزان"))
        }

    private val attendanceStream = repository.observeAllAttendance(currentUserId)
        .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing attendance", rootError)
            emit(UiState.Error(rootError.message ?: "خطا در دریافت سوابق حضور و غیاب"))
        }

    private val filterFlow = combine(
        _selectedDate,
        _selectedGrade,
        _selectedClassName,
        _searchQuery,
        _reportRange
    ) { date, grade, cls, query, range ->
        FilterParams(date, grade, cls, query, range)
    }

    val uiState: StateFlow<UiState<AttendanceScreenData>> = combine(
        studentsStream,
        attendanceStream,
        filterFlow
    ) { stState, attState, filters ->
        when {
            stState is UiState.Error -> UiState.Error(stState.message)
            attState is UiState.Error -> UiState.Error(attState.message)
            stState is UiState.Loading || attState is UiState.Loading -> UiState.Loading
            stState is UiState.Success && attState is UiState.Success -> {
                val students = stState.data
                val records = attState.data
                val grades = students.map { it.grade }.distinct().sorted()
                val activeGrade = filters.grade?.takeIf { it in grades }
                val classesForGrade = students
                    .filter { activeGrade == null || it.grade == activeGrade }
                    .map { it.className }
                    .distinct()
                    .sorted()
                val activeClass = filters.className?.takeIf { it in classesForGrade }

                val queryTrimmed = filters.query.trim()
                val filteredStudents = students.filter { st ->
                    (activeGrade == null || st.grade == activeGrade) &&
                        (activeClass == null || st.className == activeClass) &&
                        (queryTrimmed.isEmpty() ||
                            st.fullName.contains(queryTrimmed, ignoreCase = true) ||
                            st.grade.contains(queryTrimmed, ignoreCase = true) ||
                            st.className.contains(queryTrimmed, ignoreCase = true))
                }

                val selectedKey = filters.date.dateKey
                val recordsForDate = records
                    .filter { it.dateKey == selectedKey }
                    .associateBy { it.studentId }

                val today = JalaliCalendar.today()
                val weekKeys = JalaliCalendar.weekDaysOf(filters.date).map { it.dateKey }.toSet()
                val monthPrefix = "%04d-%02d-".format(java.util.Locale.US, filters.date.year, filters.date.month)

                val rangeRecords = when (filters.range) {
                    ReportRangeFilter.ALL -> records
                    ReportRangeFilter.CURRENT_WEEK -> records.filter { it.dateKey in weekKeys }
                    ReportRangeFilter.CURRENT_MONTH -> records.filter { it.dateKey.startsWith(monthPrefix) }
                }

                val recordsByStudent = rangeRecords.groupBy { it.studentId }
                val reports = filteredStudents.map { st ->
                    val stRecs = recordsByStudent[st.id].orEmpty()
                    var absPeriods = 0
                    var presPeriods = 0
                    var absDays = 0
                    var recordedDays = 0
                    val details = mutableListOf<Pair<String, Int>>()

                    stRecs.sortedByDescending { it.dateKey }.forEach { rec ->
                        val abs = rec.absentCountInDay()
                        val pres = rec.presentCountInDay()
                        if (abs > 0 || pres > 0) {
                            recordedDays++
                        }
                        if (abs > 0) {
                            absDays++
                            details.add(rec.dateKey to abs)
                        }
                        absPeriods += abs
                        presPeriods += pres
                    }
                    val totalMarked = absPeriods + presPeriods
                    val percent = if (totalMarked == 0) 100 else ((presPeriods * 100.0) / totalMarked).toInt()
                    StudentAbsenceReport(
                        student = st,
                        absentPeriods = absPeriods,
                        presentPeriods = presPeriods,
                        absentDays = absDays,
                        recordedDays = recordedDays,
                        attendancePercent = percent,
                        absentDateDetails = details
                    )
                }.sortedByDescending { it.absentPeriods }

                UiState.Success(
                    AttendanceScreenData(
                        students = students,
                        filteredStudents = filteredStudents,
                        grades = grades,
                        classesForSelectedGrade = classesForGrade,
                        recordsForSelectedDate = recordsForDate,
                        allRecords = rangeRecords,
                        allRecordsUnfiltered = records,
                        reports = reports
                    )
                )
            }
            else -> UiState.Loading
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    fun selectDate(date: JalaliDate) {
        _selectedDate.value = date
    }

    fun previousWeek() {
        _selectedDate.value = JalaliCalendar.addDays(_selectedDate.value, -7)
    }

    fun nextWeek() {
        _selectedDate.value = JalaliCalendar.addDays(_selectedDate.value, 7)
    }

    fun goToToday() {
        _selectedDate.value = JalaliCalendar.today()
    }

    fun selectGrade(grade: String?) {
        _selectedGrade.value = grade
        _selectedClassName.value = null
    }

    fun selectClassName(className: String?) {
        _selectedClassName.value = className
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectReportRange(range: ReportRangeFilter) {
        _reportRange.value = range
    }

    fun togglePeriod(
        student: Student,
        period: Int,
        existingRecord: AttendanceRecord?
    ) {
        val current = existingRecord?.statusOf(period) ?: AttendanceStatus.UNMARKED
        val next = current.nextCycle()
        val p1 = if (period == 1) next else existingRecord?.statusOf(1) ?: AttendanceStatus.UNMARKED
        val p2 = if (period == 2) next else existingRecord?.statusOf(2) ?: AttendanceStatus.UNMARKED
        val p3 = if (period == 3) next else existingRecord?.statusOf(3) ?: AttendanceStatus.UNMARKED
        val p4 = if (period == 4) next else existingRecord?.statusOf(4) ?: AttendanceStatus.UNMARKED

        viewModelScope.launch {
            val result = repository.setAttendanceRecord(
                studentId = student.id,
                dateKey = _selectedDate.value.dateKey,
                p1 = p1,
                p2 = p2,
                p3 = p3,
                p4 = p4,
                existingRecord = existingRecord
            )
            result.onFailure {
                _messages.tryEmit("خطا در ذخیره حضور و غیاب: ${it.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun setAllPeriodsForStudent(
        student: Student,
        targetStatus: AttendanceStatus,
        existingRecord: AttendanceRecord?
    ) {
        viewModelScope.launch {
            val result = repository.setAttendanceRecord(
                studentId = student.id,
                dateKey = _selectedDate.value.dateKey,
                p1 = targetStatus,
                p2 = targetStatus,
                p3 = targetStatus,
                p4 = targetStatus,
                existingRecord = existingRecord
            )
            result.onFailure {
                _messages.tryEmit("خطا در ثبت وضعیت دانش‌آموز: ${it.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun markFilteredStudentsForDay(
        students: List<Student>,
        targetStatus: AttendanceStatus,
        recordsByStudentId: Map<String, AttendanceRecord>
    ) {
        if (students.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.markStudentsForDayBatch(
                students = students,
                dateKey = _selectedDate.value.dateKey,
                targetStatus = targetStatus,
                existingRecordsByStudentId = recordsByStudentId
            )
            _isBusy.value = false
            result.onSuccess {
                val label = when (targetStatus) {
                    AttendanceStatus.PRESENT -> "حاضر"
                    AttendanceStatus.ABSENT -> "غایب"
                    AttendanceStatus.UNMARKED -> "ثبت‌نشده"
                }
                _messages.tryEmit("وضعیت تمام دانش‌آموزان نمایش‌داده‌شده به «$label» تغییر یافت.")
            }.onFailure {
                _messages.tryEmit("خطا در ثبت گروهی: ${it.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun addStudent(firstName: String, lastName: String, grade: String, className: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addStudent(firstName, lastName, grade, className)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("دانش‌آموز «$firstName $lastName» با موفقیت اضافه شد.")
            }.onFailure {
                _messages.tryEmit("خطا در افزودن دانش‌آموز: ${it.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun updateStudent(studentId: String, firstName: String, lastName: String, grade: String, className: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateStudent(studentId, firstName, lastName, grade, className)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("مشخصات دانش‌آموز بروزرسانی شد.")
            }.onFailure {
                _messages.tryEmit("خطا در ویرایش: ${it.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun deleteStudent(student: Student, allRecords: List<AttendanceRecord>) {
        viewModelScope.launch {
            _isBusy.value = true
            val relatedIds = allRecords.filter { it.studentId == student.id }.map { it.id }
            val result = repository.deleteStudent(student.id, relatedIds)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("دانش‌آموز «${student.fullName}» حذف شد.")
            }.onFailure {
                _messages.tryEmit("خطا در حذف دانش‌آموز: ${it.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun importStudentsFromExcel(
        rows: List<ImportedStudentRow>,
        replaceExisting: Boolean,
        existingStudents: List<Student>,
        skippedRows: Int
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.importStudentsBatch(rows, replaceExisting, existingStudents)
            _isBusy.value = false
            result.onSuccess { count ->
                val countFa = JalaliCalendar.toPersianDigits(count.toString())
                val skipNote = if (skippedRows > 0) {
                    " (${JalaliCalendar.toPersianDigits(skippedRows.toString())} ردیف ناقص نادیده گرفته شد)"
                } else ""
                _messages.tryEmit("$countFa دانش‌آموز از فایل اکسل با موفقیت وارد شد$skipNote.")
            }.onFailure {
                _messages.tryEmit("خطا در ذخیره فایل اکسل: ${it.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private data class FilterParams(
        val date: JalaliDate,
        val grade: String?,
        val className: String?,
        val query: String,
        val range: ReportRangeFilter
    )

    private companion object {
        const val TAG = "AttendanceVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
