package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.Student
import com.example.ui.components.GradeClassFilterBar
import com.example.ui.components.JalaliCalendarPickerDialog
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedContainer
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenContainer
import com.example.ui.theme.UnmarkedSlate
import com.example.ui.theme.UnmarkedSlateContainer
import com.example.util.JalaliCalendar
import com.example.util.JalaliDate
import com.example.viewmodel.AttendanceScreenData

@Composable
fun AttendanceScreen(
    data: AttendanceScreenData,
    selectedDate: JalaliDate,
    selectedGrade: String?,
    selectedClassName: String?,
    isBusy: Boolean,
    onSelectDate: (JalaliDate) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onGoToToday: () -> Unit,
    onSelectGrade: (String?) -> Unit,
    onSelectClassName: (String?) -> Unit,
    onTogglePeriod: (Student, Int, AttendanceRecord?) -> Unit,
    onSetAllPeriodsForStudent: (Student, AttendanceStatus, AttendanceRecord?) -> Unit,
    onMarkAllPresentForDay: (List<Student>, Map<String, AttendanceRecord>) -> Unit,
    onNavigateToStudents: () -> Unit
) {
    var showCalendarDialog by remember { mutableStateOf(false) }
    val today = remember { JalaliCalendar.today() }
    val weekDays = remember(selectedDate) { JalaliCalendar.weekDaysOf(selectedDate) }

    if (showCalendarDialog) {
        JalaliCalendarPickerDialog(
            initialDate = selectedDate,
            onDateSelected = {
                onSelectDate(it)
                showCalendarDialog = false
            },
            onDismiss = { showCalendarDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Jalali Week Calendar Header Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onPreviousWeek,
                                modifier = Modifier.testTag("prev_week_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "هفته قبل")
                            }
                            Column {
                                Text(
                                    text = "${selectedDate.monthName} ${JalaliCalendar.toPersianDigits(selectedDate.year.toString())}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = selectedDate.fullFormatted,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onNextWeek,
                                modifier = Modifier.testTag("next_week_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "هفته بعد")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (selectedDate != today) {
                                TextButton(onClick = onGoToToday) {
                                    Text("امروز")
                                }
                            }
                            IconButton(
                                onClick = { showCalendarDialog = true },
                                modifier = Modifier.testTag("open_jalali_calendar_button")
                            ) {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    contentDescription = "انتخاب تاریخ از تقویم شمسی",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // 7 days of the Persian week (شنبه .. جمعه)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        weekDays.forEachIndexed { idx, day ->
                            val isSelected = day == selectedDate
                            val isToday = day == today
                            val isFriday = idx == 6
                            val bgColor by animateColorAsState(
                                targetValue = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                },
                                label = "day_bg"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bgColor)
                                    .then(
                                        if (isToday && !isSelected) {
                                            Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                                        } else Modifier
                                    )
                                    .clickable { onSelectDate(day) }
                                    .padding(vertical = 8.dp, horizontal = 2.dp)
                                    .testTag("week_day_${day.dateKey}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = JalaliCalendar.WEEK_DAYS_SHORT[idx],
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                        isFriday -> AbsentRed
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = JalaliCalendar.toPersianDigits(day.day.toString()),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isFriday -> AbsentRed
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (data.students.isEmpty()) {
            item {
                EmptyStudentsAttendanceState(onNavigateToStudents = onNavigateToStudents)
            }
        } else {
            // 2. Grade & Class Filter Bar
            item {
                GradeClassFilterBar(
                    grades = data.grades,
                    selectedGrade = selectedGrade,
                    classesForGrade = data.classesForSelectedGrade,
                    selectedClassName = selectedClassName,
                    onSelectGrade = onSelectGrade,
                    onSelectClassName = onSelectClassName
                )
            }

            // 3. Legend & Quick "Mark All Present" Bar
            item {
                val presentCount = data.filteredStudents.sumOf { st ->
                    data.recordsForSelectedDate[st.id]?.presentCountInDay() ?: 0
                }
                val absentCount = data.filteredStudents.sumOf { st ->
                    data.recordsForSelectedDate[st.id]?.absentCountInDay() ?: 0
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatusLegendBadge(
                                    label = "حاضر (${JalaliCalendar.toPersianDigits(presentCount.toString())})",
                                    color = PresentGreen,
                                    bg = PresentGreenContainer
                                )
                                StatusLegendBadge(
                                    label = "غایب (${JalaliCalendar.toPersianDigits(absentCount.toString())})",
                                    color = AbsentRed,
                                    bg = AbsentRedContainer
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    onMarkAllPresentForDay(data.filteredStudents, data.recordsForSelectedDate)
                                },
                                enabled = !isBusy && data.filteredStudents.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("mark_all_present_button")
                            ) {
                                Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("همه حاضر", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Text(
                            text = "راهنما: روی هر یک از ۴ تیک ضربه بزنید تا بین «حاضر ✓»، «غایب ✗» و «ثبت‌نشده» تغییر کند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (data.filteredStudents.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "هیچ دانش‌آموزی در پایه یا کلاس انتخاب‌شده یافت نشد.",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            } else {
                items(
                    items = data.filteredStudents,
                    key = { it.id }
                ) { student ->
                    val record = data.recordsForSelectedDate[student.id]
                    StudentDailyAttendanceCard(
                        student = student,
                        record = record,
                        onTogglePeriod = { period -> onTogglePeriod(student, period, record) },
                        onMarkStudentPresentAll = {
                            onSetAllPeriodsForStudent(student, AttendanceStatus.PRESENT, record)
                        },
                        onMarkStudentAbsentAll = {
                            onSetAllPeriodsForStudent(student, AttendanceStatus.ABSENT, record)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusLegendBadge(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    bg: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun StudentDailyAttendanceCard(
    student: Student,
    record: AttendanceRecord?,
    onTogglePeriod: (Int) -> Unit,
    onMarkStudentPresentAll: () -> Unit,
    onMarkStudentAbsentAll: () -> Unit
) {
    val absToday = record?.absentCountInDay() ?: 0

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_student_card_${student.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = student.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "پایه ${JalaliCalendar.toPersianDigits(student.grade)} • کلاس ${JalaliCalendar.toPersianDigits(student.className)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (absToday > 0) {
                        Surface(
                            color = AbsentRedContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${JalaliCalendar.toPersianDigits(absToday.toString())} غیبت",
                                color = AbsentRed,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Quick all-4 present / all-4 absent buttons
                    Surface(
                        color = PresentGreenContainer.copy(alpha = 0.7f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onMarkStudentPresentAll)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = "همه ۴ زنگ حاضر برای ${student.fullName}",
                                tint = PresentGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Surface(
                        color = AbsentRedContainer.copy(alpha = 0.7f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onMarkStudentAbsentAll)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "همه ۴ زنگ غایب برای ${student.fullName}",
                                tint = AbsentRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // 4 Period Checkboxes (۴ تیک روزانه)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (1..4).forEach { period ->
                    val status = record?.statusOf(period) ?: AttendanceStatus.UNMARKED
                    PeriodTickBox(
                        periodNumber = period,
                        status = status,
                        onClick = { onTogglePeriod(period) },
                        modifier = Modifier.weight(1f),
                        testTag = "tick_${student.id}_p$period"
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodTickBox(
    periodNumber: Int,
    status: AttendanceStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val bgColor by animateColorAsState(
        targetValue = when (status) {
            AttendanceStatus.PRESENT -> PresentGreenContainer
            AttendanceStatus.ABSENT -> AbsentRedContainer
            AttendanceStatus.UNMARKED -> UnmarkedSlateContainer
        },
        label = "tick_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = when (status) {
            AttendanceStatus.PRESENT -> PresentGreen
            AttendanceStatus.ABSENT -> AbsentRed
            AttendanceStatus.UNMARKED -> UnmarkedSlate
        },
        label = "tick_fg"
    )

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = 1.dp,
                color = contentColor.copy(alpha = if (status == AttendanceStatus.UNMARKED) 0.25f else 0.55f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = when (status) {
                AttendanceStatus.PRESENT -> Icons.Rounded.CheckCircle
                AttendanceStatus.ABSENT -> Icons.Rounded.Close
                AttendanceStatus.UNMARKED -> Icons.Rounded.Remove
            },
            contentDescription = "زنگ $periodNumber: ${status.persianLabel}",
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = "زنگ ${JalaliCalendar.toPersianDigits(periodNumber.toString())}",
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun EmptyStudentsAttendanceState(onNavigateToStudents: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Text(
                text = "هنوز دانش‌آموزی ثبت نشده است",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "برای شروع حضور و غیاب، لیست اسامی، پایه و کلاس دانش‌آموزان را از طریق فایل اکسل وارد کنید یا به صورت دستی بیفزایید.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onNavigateToStudents,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("empty_go_to_upload_button")
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("ورود به بخش آپلود اکسل")
            }
        }
    }
}
