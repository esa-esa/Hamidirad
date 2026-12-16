package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AttendanceRepository
import com.example.data.local.AppDatabase
import com.example.model.AttendanceStatus
import com.example.model.UiState
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.StudentsScreen
import com.example.ui.theme.HozoorTheme
import com.example.viewmodel.AttendanceViewModel

enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    ATTENDANCE(
        labelRes = R.string.nav_attendance,
        selectedIcon = Icons.Rounded.Checklist,
        unselectedIcon = Icons.Outlined.Checklist,
        testTag = "tab_attendance"
    ),
    REPORTS(
        labelRes = R.string.nav_reports,
        selectedIcon = Icons.Rounded.Assessment,
        unselectedIcon = Icons.Outlined.Assessment,
        testTag = "tab_reports"
    ),
    STUDENTS(
        labelRes = R.string.nav_students,
        selectedIcon = Icons.Rounded.Groups,
        unselectedIcon = Icons.Outlined.Groups,
        testTag = "tab_students"
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HozoorTheme {
                HozoorApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HozoorApp() {
    val viewModel: AttendanceViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = AppDatabase.getInstance(app)
                AttendanceViewModel(AttendanceRepository(db))
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val selectedGrade by viewModel.selectedGrade.collectAsStateWithLifecycle()
    val selectedClassName by viewModel.selectedClassName.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val reportRange by viewModel.reportRange.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.ATTENDANCE) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (currentTab != AppTab.ATTENDANCE) {
        BackHandler {
            currentTab = AppTab.ATTENDANCE
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = selectedDate.fullFormatted,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .fillMaxHeight()
                    ) {
                        when (val state = uiState) {
                            is UiState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator()
                                        Text("در حال بارگذاری اطلاعات...")
                                    }
                                }
                            }
                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "خطا در بارگذاری اطلاعات:\n${state.message}",
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            is UiState.Success -> {
                                val screenData = state.data
                                when (currentTab) {
                                    AppTab.ATTENDANCE -> AttendanceScreen(
                                        data = screenData,
                                        selectedDate = selectedDate,
                                        selectedGrade = selectedGrade,
                                        selectedClassName = selectedClassName,
                                        isBusy = isBusy,
                                        onSelectDate = viewModel::selectDate,
                                        onPreviousWeek = viewModel::previousWeek,
                                        onNextWeek = viewModel::nextWeek,
                                        onGoToToday = viewModel::goToToday,
                                        onSelectGrade = viewModel::selectGrade,
                                        onSelectClassName = viewModel::selectClassName,
                                        onTogglePeriod = viewModel::togglePeriod,
                                        onSetAllPeriodsForStudent = { student, status, _ ->
                                            viewModel.setAllPeriodsForStudent(student, status)
                                        },
                                        onMarkAllPresentForDay = { students, _ ->
                                            viewModel.markFilteredStudentsForDay(
                                                students = students,
                                                targetStatus = AttendanceStatus.PRESENT
                                            )
                                        },
                                        onNavigateToStudents = { currentTab = AppTab.STUDENTS }
                                    )
                                    AppTab.REPORTS -> ReportsScreen(
                                        data = screenData,
                                        selectedDate = selectedDate,
                                        selectedGrade = selectedGrade,
                                        selectedClassName = selectedClassName,
                                        searchQuery = searchQuery,
                                        reportRange = reportRange,
                                        onSelectGrade = viewModel::selectGrade,
                                        onSelectClassName = viewModel::selectClassName,
                                        onSearchQueryChange = viewModel::updateSearchQuery,
                                        onSelectReportRange = viewModel::selectReportRange,
                                        onEmitMessage = viewModel::emitMessage
                                    )
                                    AppTab.STUDENTS -> StudentsScreen(
                                        data = screenData,
                                        selectedGrade = selectedGrade,
                                        selectedClassName = selectedClassName,
                                        searchQuery = searchQuery,
                                        isBusy = isBusy,
                                        onSelectGrade = viewModel::selectGrade,
                                        onSelectClassName = viewModel::selectClassName,
                                        onSearchQueryChange = viewModel::updateSearchQuery,
                                        onAddStudent = viewModel::addStudent,
                                        onUpdateStudent = viewModel::updateStudent,
                                        onDeleteStudent = { student ->
                                            viewModel.deleteStudent(student)
                                        },
                                        onConfirmExcelImport = { rows, replace, skipped ->
                                            viewModel.importStudentsFromExcel(
                                                rows = rows,
                                                replaceExisting = replace,
                                                skippedRows = skipped
                                            )
                                        },
                                        onEmitMessage = viewModel::emitMessage
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
