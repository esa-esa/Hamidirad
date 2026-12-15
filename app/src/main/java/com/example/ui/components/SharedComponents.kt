package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.core.content.FileProvider
import com.example.model.Student
import com.example.util.ExcelImportResult
import com.example.util.JalaliCalendar
import com.example.util.JalaliDate
import java.io.File

@Composable
fun GradeClassFilterBar(
    grades: List<String>,
    selectedGrade: String?,
    classesForGrade: List<String>,
    selectedClassName: String?,
    onSelectGrade: (String?) -> Unit,
    onSelectClassName: (String?) -> Unit,
    searchQuery: String? = null,
    onSearchQueryChange: ((String) -> Unit)? = null
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (searchQuery != null && onSearchQueryChange != null) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("جستجوی نام، پایه یا کلاس...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "پاک کردن جستجو")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_students_input")
            )
        }

        if (grades.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "پایه:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = selectedGrade == null,
                    onClick = { onSelectGrade(null) },
                    label = { Text("همه") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
                grades.forEach { grade ->
                    FilterChip(
                        selected = selectedGrade == grade,
                        onClick = { onSelectGrade(if (selectedGrade == grade) null else grade) },
                        label = { Text(JalaliCalendar.toPersianDigits(grade)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        if (classesForGrade.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "کلاس:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = selectedClassName == null,
                    onClick = { onSelectClassName(null) },
                    label = { Text("همه") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
                classesForGrade.forEach { cls ->
                    FilterChip(
                        selected = selectedClassName == cls,
                        onClick = { onSelectClassName(if (selectedClassName == cls) null else cls) },
                        label = { Text(JalaliCalendar.toPersianDigits(cls)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun JalaliCalendarPickerDialog(
    initialDate: JalaliDate,
    onDateSelected: (JalaliDate) -> Unit,
    onDismiss: () -> Unit
) {
    var displayYear by remember { mutableIntStateOf(initialDate.year) }
    var displayMonth by remember { mutableIntStateOf(initialDate.month) }
    val today = remember { JalaliCalendar.today() }

    val daysCount = JalaliCalendar.daysInMonth(displayYear, displayMonth)
    val firstDayOfMonth = JalaliDate(displayYear, displayMonth, 1)
    val leadingEmptyCells = JalaliCalendar.dayOfWeekIndex(firstDayOfMonth) // 0=شنبه .. 6=جمعه

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (displayMonth == 1) {
                            displayMonth = 12
                            displayYear--
                        } else {
                            displayMonth--
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "ماه قبل")
                }

                Text(
                    text = "${JalaliCalendar.MONTH_NAMES[displayMonth - 1]} ${JalaliCalendar.toPersianDigits(displayYear.toString())}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                IconButton(
                    onClick = {
                        if (displayMonth == 12) {
                            displayMonth = 1
                            displayYear++
                        } else {
                            displayMonth++
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "ماه بعد")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    JalaliCalendar.WEEK_DAYS_SHORT.forEach { dayLabel ->
                        Text(
                            text = dayLabel,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val totalCells = leadingEmptyCells + daysCount
                val rows = (totalCells + 6) / 7
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (c in 0 until 7) {
                            val cellIndex = r * 7 + c
                            val dayNum = cellIndex - leadingEmptyCells + 1
                            if (dayNum in 1..daysCount) {
                                val cellDate = JalaliDate(displayYear, displayMonth, dayNum)
                                val isSelected = cellDate == initialDate
                                val isToday = cellDate == today
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .then(
                                            if (isToday && !isSelected) {
                                                Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                            } else Modifier
                                        )
                                        .clickable {
                                            onDateSelected(cellDate)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = JalaliCalendar.toPersianDigits(dayNum.toString()),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDateSelected(today) }) {
                Text("برو به امروز")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن")
            }
        }
    )
}

@Composable
fun StudentFormDialog(
    initialStudent: Student?,
    onConfirm: (firstName: String, lastName: String, grade: String, className: String) -> Unit,
    onDismiss: () -> Unit
) {
    var firstName by remember(initialStudent) { mutableStateOf(initialStudent?.firstName.orEmpty()) }
    var lastName by remember(initialStudent) { mutableStateOf(initialStudent?.lastName.orEmpty()) }
    var grade by remember(initialStudent) { mutableStateOf(initialStudent?.grade.orEmpty()) }
    var className by remember(initialStudent) { mutableStateOf(initialStudent?.className.orEmpty()) }
    var showValidationError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialStudent == null) "افزودن دانش‌آموز" else "ویرایش دانش‌آموز",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it },
                    label = { Text("نام") },
                    singleLine = true,
                    isError = showValidationError && firstName.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_first_name_input")
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it },
                    label = { Text("نام خانوادگی") },
                    singleLine = true,
                    isError = showValidationError && lastName.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_last_name_input")
                )
                OutlinedTextField(
                    value = grade,
                    onValueChange = { grade = it },
                    label = { Text("پایه (مثلاً دهم)") },
                    singleLine = true,
                    isError = showValidationError && grade.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_grade_input")
                )
                OutlinedTextField(
                    value = className,
                    onValueChange = { className = it },
                    label = { Text("کلاس (مثلاً ۱۰۱)") },
                    singleLine = true,
                    isError = showValidationError && className.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_class_input")
                )
                if (showValidationError) {
                    Text(
                        text = "لطفاً تمام فیلدها را پر کنید.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (firstName.isBlank() || lastName.isBlank() || grade.isBlank() || className.isBlank()) {
                        showValidationError = true
                    } else {
                        onConfirm(firstName, lastName, grade, className)
                    }
                },
                modifier = Modifier.testTag("save_student_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
fun ExcelImportPreviewDialog(
    importResult: ExcelImportResult,
    hasExistingStudents: Boolean,
    onConfirm: (replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var replaceExisting by remember { mutableStateOf(!hasExistingStudents) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("پیش‌نمایش فایل اکسل", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "${JalaliCalendar.toPersianDigits(importResult.students.size.toString())} دانش‌آموز شناسایی شد (${importResult.detectedFormat})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (importResult.skippedRows > 0) {
                            Text(
                                text = "${JalaliCalendar.toPersianDigits(importResult.skippedRows.toString())} ردیف ناقص نادیده گرفته شد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (hasExistingStudents) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { replaceExisting = false }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = !replaceExisting, onClick = { replaceExisting = false })
                            Text("افزودن به لیست فعلی", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { replaceExisting = true }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = replaceExisting, onClick = { replaceExisting = true })
                            Text("جایگزینی لیست فعلی", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(importResult.students.take(30)) { idx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${JalaliCalendar.toPersianDigits((idx + 1).toString())}. ${row.firstName} ${row.lastName}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${row.grade} • ${row.className}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(replaceExisting) },
                modifier = Modifier.testTag("confirm_excel_import_button")
            ) {
                Text("ثبت در برنامه")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

fun shareExportedFile(
    context: Context,
    fileName: String,
    mimeType: String,
    bytes: ByteArray
) {
    val dir = File(context.cacheDir, "reports").apply { mkdirs() }
    val outFile = File(dir, fileName)
    outFile.writeBytes(bytes)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "اشتراک‌گذاری گزارش"))
}
