package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.StudentAbsenceReport
import com.example.ui.components.GradeClassFilterBar
import com.example.ui.components.shareExportedFile
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedContainer
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenContainer
import com.example.util.ExcelHandler
import com.example.util.JalaliCalendar
import com.example.util.JalaliDate
import com.example.util.PdfReportGenerator
import com.example.viewmodel.AttendanceScreenData
import com.example.viewmodel.ReportRangeFilter

private enum class ExportType { PDF, EXCEL }

@Composable
fun ReportsScreen(
    data: AttendanceScreenData,
    selectedDate: JalaliDate,
    selectedGrade: String?,
    selectedClassName: String?,
    searchQuery: String,
    reportRange: ReportRangeFilter,
    onSelectGrade: (String?) -> Unit,
    onSelectClassName: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectReportRange: (ReportRangeFilter) -> Unit,
    onEmitMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var pendingExportType by remember { mutableStateOf<ExportType?>(null) }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }

    val filterSummary = remember(selectedGrade, selectedClassName, reportRange) {
        val gradeLabel = selectedGrade ?: "همه پایه‌ها"
        val classLabel = selectedClassName ?: "همه کلاس‌ها"
        "${reportRange.label} • پایه: $gradeLabel • کلاس: $classLabel"
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val bytes = pendingBytes
        pendingBytes = null
        if (uri != null && bytes != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                onEmitMessage("گزارش PDF با موفقیت ذخیره شد.")
            } catch (e: Exception) {
                onEmitMessage("خطا در ذخیره فایل PDF: ${e.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        val bytes = pendingBytes
        pendingBytes = null
        if (uri != null && bytes != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                onEmitMessage("گزارش اکسل با موفقیت ذخیره شد.")
            } catch (e: Exception) {
                onEmitMessage("خطا در ذخیره فایل اکسل: ${e.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    if (pendingExportType != null) {
        val type = pendingExportType!!
        val isPdf = type == ExportType.PDF
        val today = JalaliCalendar.today()
        val fileName = if (isPdf) {
            "gozaresh-hozoor-${today.dateKey}.pdf"
        } else {
            "gozaresh-hozoor-${today.dateKey}.xlsx"
        }
        val mimeType = if (isPdf) {
            "application/pdf"
        } else {
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        }

        fun generateBytes(): ByteArray {
            return if (isPdf) {
                PdfReportGenerator.generateReportPdf(
                    context = context,
                    reports = data.reports,
                    filterSummary = filterSummary,
                    generatedDate = today
                )
            } else {
                ExcelHandler.createAttendanceReportXlsx(
                    reports = data.reports,
                    students = data.filteredStudents,
                    records = data.allRecords,
                    filterSummary = filterSummary,
                    generatedDate = today
                )
            }
        }

        AlertDialog(
            onDismissRequest = { pendingExportType = null },
            title = {
                Text(
                    text = if (isPdf) "خروجی گزارش PDF" else "خروجی گزارش اکسل (.xlsx)",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "می‌توانید فایل گزارش را در حافظه دستگاه ذخیره کنید یا مستقیماً در پیام‌رسان‌ها و ایمیل به اشتراک بگذارید.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        try {
                            val bytes = generateBytes()
                            pendingBytes = bytes
                            pendingExportType = null
                            if (isPdf) {
                                savePdfLauncher.launch(fileName)
                            } else {
                                saveExcelLauncher.launch(fileName)
                            }
                        } catch (e: Exception) {
                            pendingExportType = null
                            onEmitMessage("خطا در تولید گزارش: ${e.localizedMessage ?: "نامشخص"}")
                        }
                    },
                    modifier = Modifier.testTag("export_save_to_device_button")
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ذخیره در دستگاه")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { pendingExportType = null }) {
                        Text("بستن")
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                val bytes = generateBytes()
                                pendingExportType = null
                                shareExportedFile(context, fileName, mimeType, bytes)
                            } catch (e: Exception) {
                                pendingExportType = null
                                onEmitMessage("خطا در اشتراک‌گذاری: ${e.localizedMessage ?: "نامشخص"}")
                            }
                        },
                        modifier = Modifier.testTag("export_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اشتراک‌گذاری")
                    }
                }
            }
        )
    }

    val totalAbsences = data.reports.sumOf { it.absentPeriods }
    val totalPresent = data.reports.sumOf { it.presentPeriods }
    val avgAttendance = if (data.reports.isEmpty()) 100 else data.reports.sumOf { it.attendancePercent } / data.reports.size

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Export Action Card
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Assessment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "گزارش جامع غیبت‌ها",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "مبنای تاریخ: ${selectedDate.monthName} ${JalaliCalendar.toPersianDigits(selectedDate.year.toString())}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { pendingExportType = ExportType.PDF },
                            enabled = data.reports.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("خروجی PDF")
                        }
                        OutlinedButton(
                            onClick = { pendingExportType = ExportType.EXCEL },
                            enabled = data.reports.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_excel_button")
                        ) {
                            Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("خروجی اکسل")
                        }
                    }
                }
            }
        }

        // 2. KPI Summary Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportKpiCard(
                    title = "کل غیبت (زنگ)",
                    value = JalaliCalendar.toPersianDigits(totalAbsences.toString()),
                    tint = AbsentRed,
                    container = AbsentRedContainer.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f)
                )
                ReportKpiCard(
                    title = "جلسات حاضر",
                    value = JalaliCalendar.toPersianDigits(totalPresent.toString()),
                    tint = PresentGreen,
                    container = PresentGreenContainer.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f)
                )
                ReportKpiCard(
                    title = "میانگین حضور",
                    value = JalaliCalendar.toPersianDigits("$avgAttendance%"),
                    tint = MaterialTheme.colorScheme.primary,
                    container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Time Range + Grade/Class Filters + Search
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "بازه:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ReportRangeFilter.entries.forEach { range ->
                        FilterChip(
                            selected = reportRange == range,
                            onClick = { onSelectReportRange(range) },
                            label = { Text(range.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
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

        if (data.reports.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "دانش‌آموزی برای نمایش در گزارش وجود ندارد.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            items(
                items = data.reports,
                key = { it.student.id }
            ) { report ->
                StudentAbsenceReportCard(report = report)
            }
        }
    }
}

@Composable
private fun ReportKpiCard(
    title: String,
    value: String,
    tint: androidx.compose.ui.graphics.Color,
    container: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tint
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudentAbsenceReportCard(report: StudentAbsenceReport) {
    var expanded by remember { mutableStateOf(false) }
    val hasAbsences = report.absentPeriods > 0

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = report.absentDateDetails.isNotEmpty()) { expanded = !expanded }
            .testTag("report_student_card_${report.student.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.student.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "پایه ${JalaliCalendar.toPersianDigits(report.student.grade)} • کلاس ${JalaliCalendar.toPersianDigits(report.student.className)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = if (hasAbsences) AbsentRedContainer else PresentGreenContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (hasAbsences) {
                                "${JalaliCalendar.toPersianDigits(report.absentPeriods.toString())} غیبت"
                            } else {
                                "بدون غیبت"
                            },
                            color = if (hasAbsences) AbsentRed else PresentGreen,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    if (report.absentDateDetails.isNotEmpty()) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "جزئیات روزهای غیبت",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "روزهای غیبت: ${JalaliCalendar.toPersianDigits(report.absentDays.toString())} روز",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "جلسات حاضر: ${JalaliCalendar.toPersianDigits(report.presentPeriods.toString())} • حضور: ${JalaliCalendar.toPersianDigits("${report.attendancePercent}%")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PresentGreen,
                    fontWeight = FontWeight.Medium
                )
            }

            AnimatedVisibility(visible = expanded && report.absentDateDetails.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "تاریخ‌های دارای غیبت:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    report.absentDateDetails.forEach { (dateKey, count) ->
                        val formatted = JalaliCalendar.parseDateKey(dateKey)?.fullFormatted ?: dateKey
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatted,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "${JalaliCalendar.toPersianDigits(count.toString())} زنگ غیبت",
                                style = MaterialTheme.typography.bodySmall,
                                color = AbsentRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
