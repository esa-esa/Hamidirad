package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Student
import com.example.ui.components.ExcelImportPreviewDialog
import com.example.ui.components.GradeClassFilterBar
import com.example.ui.components.StudentFormDialog
import com.example.util.ExcelHandler
import com.example.util.ExcelImportResult
import com.example.util.ImportedStudentRow
import com.example.util.JalaliCalendar
import com.example.viewmodel.AttendanceScreenData

@Composable
fun StudentsScreen(
    data: AttendanceScreenData,
    selectedGrade: String?,
    selectedClassName: String?,
    searchQuery: String,
    isBusy: Boolean,
    onSelectGrade: (String?) -> Unit,
    onSelectClassName: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAddStudent: (String, String, String, String) -> Unit,
    onUpdateStudent: (String, String, String, String, String) -> Unit,
    onDeleteStudent: (Student) -> Unit,
    onConfirmExcelImport: (List<ImportedStudentRow>, Boolean, Int) -> Unit,
    onEmitMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showStudentDialog by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<Student?>(null) }
    var deletingStudent by remember { mutableStateOf<Student?>(null) }
    var pendingImportResult by remember { mutableStateOf<ExcelImportResult?>(null) }

    val openExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val result = ExcelHandler.importFromUri(context, uri)
                pendingImportResult = result
            } catch (e: Exception) {
                onEmitMessage(e.localizedMessage ?: "خطا در خواندن فایل اکسل")
            }
        }
    }

    val saveSampleExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val sampleBytes = ExcelHandler.createSampleTemplateXlsx()
                context.contentResolver.openOutputStream(uri)?.use { it.write(sampleBytes) }
                onEmitMessage("فایل نمونه اکسل ذخیره شد.")
            } catch (e: Exception) {
                onEmitMessage("خطا در ذخیره فایل نمونه: ${e.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    if (showStudentDialog) {
        StudentFormDialog(
            initialStudent = editingStudent,
            onConfirm = { first, last, grade, cls ->
                val target = editingStudent
                showStudentDialog = false
                editingStudent = null
                if (target == null) {
                    onAddStudent(first, last, grade, cls)
                } else {
                    onUpdateStudent(target.id, first, last, grade, cls)
                }
            },
            onDismiss = {
                showStudentDialog = false
                editingStudent = null
            }
        )
    }

    if (deletingStudent != null) {
        val target = deletingStudent!!
        AlertDialog(
            onDismissRequest = { deletingStudent = null },
            title = { Text("حذف دانش‌آموز", fontWeight = FontWeight.Bold) },
            text = {
                Text("آیا از حذف «${target.fullName}» و سوابق حضور و غیاب او مطمئن هستید؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deletingStudent = null
                        onDeleteStudent(target)
                    }
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingStudent = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (pendingImportResult != null) {
        val result = pendingImportResult!!
        ExcelImportPreviewDialog(
            importResult = result,
            hasExistingStudents = data.students.isNotEmpty(),
            onConfirm = { replaceExisting ->
                pendingImportResult = null
                onConfirmExcelImport(result.students, replaceExisting, result.skippedRows)
            },
            onDismiss = { pendingImportResult = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Excel Upload Hero Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ورود فهرست دانش‌آموزان از اکسل",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ستون‌های مورد انتظار: نام | نام خانوادگی | پایه | کلاس (فرمت .xlsx یا .csv)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                openExcelLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("upload_excel_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.upload_excel))
                        }

                        OutlinedButton(
                            onClick = {
                                saveSampleExcelLauncher.launch("nemooneh-danesh-amoozan.xlsx")
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("download_sample_excel_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("فایل نمونه")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            editingStudent = null
                            showStudentDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_student_manual_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("افزودن دستی دانش‌آموز")
                    }
                }
            }
        }

        // 2. Search & Filters
        if (data.students.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "لیست دانش‌آموزان (${JalaliCalendar.toPersianDigits(data.filteredStudents.size.toString())} نفر)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    GradeClassFilterBar(
                        grades = data.grades,
                        selectedGrade = selectedGrade,
                        classesForGrade = data.classesForSelectedGrade,
                        selectedClassName = selectedClassName,
                        onSelectGrade = onSelectGrade,
                        onSelectClassName = onSelectClassName,
                        searchQuery = searchQuery,
                        onSearchQueryChange = onSearchQueryChange
                    )
                }
            }
        }

        if (data.filteredStudents.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (data.students.isEmpty()) {
                            "هنوز دانش‌آموزی اضافه نشده است. فایل اکسل خود را آپلود کنید."
                        } else {
                            "دانش‌آموزی با فیلتر فعلی پیدا نشد."
                        },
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
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_list_card_${student.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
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
                        }

                        Row {
                            IconButton(
                                onClick = {
                                    editingStudent = student
                                    showStudentDialog = true
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "ویرایش ${student.fullName}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { deletingStudent = student }
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "حذف ${student.fullName}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
