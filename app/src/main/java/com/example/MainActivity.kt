package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FormatUtils
import com.example.data.ROLE_MAIN
import com.example.ui.AppScreen
import com.example.ui.InstituteViewModel
import com.example.ui.MainTab
import com.example.ui.components.GyanTopBar
import com.example.ui.screens.*
import com.example.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GyanMukutTheme {
                GyanMukutApp()
            }
        }
    }
}

private data class NavTabMeta(
    val tab: MainTab,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector,
)

private val NAV_TABS = listOf(
    NavTabMeta(MainTab.HOME, Icons.Filled.Home, Icons.Outlined.Home),
    NavTabMeta(MainTab.STUDENTS, Icons.Filled.School, Icons.Outlined.School),
    NavTabMeta(MainTab.FEES, Icons.Filled.Payments, Icons.Outlined.Payments),
    NavTabMeta(MainTab.REPORTS, Icons.Filled.Assessment, Icons.Outlined.Assessment),
    NavTabMeta(MainTab.MORE, Icons.Filled.Menu, Icons.Outlined.Menu),
)

@Composable
fun GyanMukutApp(vm: InstituteViewModel = viewModel()) {
    val isChecking by vm.isCheckingSession.collectAsStateWithLifecycle()
    val currentAdmin by vm.currentAdmin.collectAsStateWithLifecycle()
    val loginError by vm.loginError.collectAsStateWithLifecycle()
    val pinRequiredFor by vm.pinRequiredFor.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val activeTab by vm.activeTab.collectAsStateWithLifecycle()
    val screen by vm.currentScreen.collectAsStateWithLifecycle()
    val selectedMonth by vm.selectedMonth.collectAsStateWithLifecycle()
    val selectedYear by vm.selectedYear.collectAsStateWithLifecycle()
    val feedback by vm.feedback.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedback) {
        feedback?.let { msg ->
            snackbarHostState.showSnackbar(
                message = msg.text,
                duration = if (msg.isError) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            vm.clearFeedback()
        }
    }

    if (isChecking) {
        Box(
            modifier = Modifier.fillMaxSize().background(SurfaceSoft),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = MaroonPrimary)
        }
        return
    }

    val admin = currentAdmin
    if (admin == null) {
        LoginScreen(
            loginError = loginError,
            pinRequiredFor = pinRequiredFor,
            onSignIn = { phone, pin -> vm.loginWithPhone(phone, pin) },
        )
        return
    }

    val isMainAdmin = admin.role == ROLE_MAIN

    Box(modifier = Modifier.fillMaxSize()) {
        when (val cur = screen) {
            AppScreen.MainShell -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 840.dp
                    if (useRail) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            NavigationRail(
                                containerColor = Color.White,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)),
                            ) {
                                Spacer(Modifier.height(12.dp))
                                NAV_TABS.forEach { meta ->
                                    val selected = activeTab == meta.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { vm.selectTab(meta.tab) },
                                        icon = {
                                            Icon(
                                                if (selected) meta.iconSelected else meta.iconUnselected,
                                                contentDescription = meta.tab.label,
                                            )
                                        },
                                        label = { Text(meta.tab.label) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaroonPrimary,
                                            selectedTextColor = MaroonPrimary,
                                            indicatorColor = MaroonContainer,
                                        ),
                                    )
                                }
                            }
                            Scaffold(
                                topBar = {
                                    GyanTopBar(
                                        title = if (activeTab == MainTab.HOME) "Gyan Mukut" else activeTab.label,
                                        subtitle = FormatUtils.formatMonthLabel(selectedMonth),
                                    )
                                },
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                containerColor = SurfaceSoft,
                                modifier = Modifier.weight(1f),
                            ) { innerPadding ->
                                MainTabContent(
                                    activeTab = activeTab,
                                    vm = vm,
                                    admin = admin,
                                    snapshot = snapshot,
                                    selectedMonth = selectedMonth,
                                    selectedYear = selectedYear,
                                    isMainAdmin = isMainAdmin,
                                    modifier = Modifier.padding(innerPadding),
                                )
                            }
                        }
                    } else {
                        Scaffold(
                            topBar = {
                                GyanTopBar(
                                    title = if (activeTab == MainTab.HOME) "Gyan Mukut" else activeTab.label,
                                    subtitle = FormatUtils.formatMonthLabel(selectedMonth),
                                )
                            },
                            bottomBar = {
                                NavigationBar(
                                    containerColor = Color.White,
                                    windowInsets = WindowInsets.navigationBars,
                                ) {
                                    NAV_TABS.forEach { meta ->
                                        val selected = activeTab == meta.tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { vm.selectTab(meta.tab) },
                                            icon = {
                                                Icon(
                                                    if (selected) meta.iconSelected else meta.iconUnselected,
                                                    contentDescription = meta.tab.label,
                                                )
                                            },
                                            label = { Text(meta.tab.label, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaroonPrimary,
                                                selectedTextColor = MaroonPrimary,
                                                indicatorColor = MaroonContainer,
                                            ),
                                            modifier = Modifier.testTag("nav_${meta.tab.name.lowercase()}"),
                                        )
                                    }
                                }
                            },
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            containerColor = SurfaceSoft,
                        ) { innerPadding ->
                            MainTabContent(
                                activeTab = activeTab,
                                vm = vm,
                                admin = admin,
                                snapshot = snapshot,
                                selectedMonth = selectedMonth,
                                selectedYear = selectedYear,
                                isMainAdmin = isMainAdmin,
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                    }
                }
            }

            AppScreen.AdmissionForm -> AdmissionScreen(
                snapshot = snapshot,
                defaultMonth = selectedMonth,
                onSubmit = { name, father, mother, mobile, wa, same, cls, school, addr, dob, subj, admDate, drafts ->
                    vm.admitStudent(name, father, mother, mobile, wa, same, cls, school, addr, dob, subj, admDate, drafts) { newId ->
                        vm.popScreen()
                        vm.navigateTo(AppScreen.StudentProfile(newId))
                    }
                },
                onBack = { vm.popScreen() },
                onOpenBatches = { vm.navigateTo(AppScreen.BatchesList) },
            )

            is AppScreen.StudentProfile -> StudentProfileScreen(
                studentId = cur.studentId,
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                isMainAdmin = isMainAdmin,
                onBack = { vm.popScreen() },
                onUpdateProfile = { n, f, m, mob, wa, same, cls, sch, addr, dob, subj, onDone ->
                    vm.updateStudentProfile(cur.studentId, n, f, m, mob, wa, same, cls, sch, addr, dob, subj, onDone)
                },
                onAddToBatch = { draft, onDone -> vm.addStudentToBatch(cur.studentId, draft, onDone) },
                onEditPayment = { enrId, fromM, fee, tAmt, onDone ->
                    vm.editEnrolmentFeeFromMonth(enrId, fromM, fee, tAmt, onDone)
                },
                onLeaveBatch = { enrId, m, onDone -> vm.leaveBatchFromMonth(enrId, m, onDone) },
                onDeleteStudent = { m, onDone -> vm.deleteStudentFromMonth(cur.studentId, m, onDone) },
                onRestoreStudent = { vm.restoreStudent(cur.studentId) },
                onOpenBatch = { bId -> vm.navigateTo(AppScreen.BatchDetail(bId)) },
            )

            AppScreen.TeachersList -> TeachersListScreen(
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                isMainAdmin = isMainAdmin,
                onAddTeacher = { vm.navigateTo(AppScreen.TeacherForm(null)) },
                onOpenTeacher = { tId -> vm.navigateTo(AppScreen.TeacherProfile(tId)) },
                onRestoreTeacher = { tId -> vm.restoreTeacher(tId) },
                onBack = { vm.popScreen() },
            )

            is AppScreen.TeacherProfile -> TeacherProfileScreen(
                teacherId = cur.teacherId,
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                isMainAdmin = isMainAdmin,
                onEdit = { vm.navigateTo(AppScreen.TeacherForm(cur.teacherId)) },
                onDelete = { vm.deleteTeacher(cur.teacherId) { vm.popScreen() } },
                onOpenBatch = { bId -> vm.navigateTo(AppScreen.BatchDetail(bId)) },
                onBack = { vm.popScreen() },
            )

            is AppScreen.TeacherForm -> TeacherFormScreen(
                existing = cur.teacherId?.let { id -> snapshot.teachers.firstOrNull { it.id == id } },
                onSave = { name, subj, cls, qual, dob, mob, wa, addr, join ->
                    vm.saveTeacher(cur.teacherId, name, subj, cls, qual, dob, mob, wa, addr, join) { vm.popScreen() }
                },
                onBack = { vm.popScreen() },
            )

            AppScreen.BatchesList -> BatchesListScreen(
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                isMainAdmin = isMainAdmin,
                onAddBatch = { vm.navigateTo(AppScreen.BatchForm(null)) },
                onOpenBatch = { bId -> vm.navigateTo(AppScreen.BatchDetail(bId)) },
                onRestoreBatch = { bId -> vm.restoreBatch(bId) },
                onBack = { vm.popScreen() },
            )

            is AppScreen.BatchDetail -> BatchDetailScreen(
                batchId = cur.batchId,
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                isMainAdmin = isMainAdmin,
                onEdit = { vm.navigateTo(AppScreen.BatchForm(cur.batchId)) },
                onDeleteFromMonth = { m -> vm.deleteBatchFromMonth(cur.batchId, m) { vm.popScreen() } },
                onOpenStudent = { sId -> vm.navigateTo(AppScreen.StudentProfile(sId)) },
                onBack = { vm.popScreen() },
            )

            is AppScreen.BatchForm -> BatchFormScreen(
                existing = cur.batchId?.let { id -> snapshot.batches.firstOrNull { it.id == id } },
                snapshot = snapshot,
                defaultMonth = selectedMonth,
                onSaveNew = { name, cls, subj, startM, tId, fee, payType, share, fixed, adm, slots ->
                    vm.saveNewBatch(name, cls, subj, startM, tId, fee, payType, share, fixed, adm, slots) { vm.popScreen() }
                },
                onUpdate = { bId, name, cls, subj, tId, fee, payType, share, fixed, adm, slots, effM, applyAll ->
                    vm.updateBatch(bId, name, cls, subj, tId, fee, payType, share, fixed, adm, slots, effM, applyAll) { vm.popScreen() }
                },
                onOpenTeachers = { vm.navigateTo(AppScreen.TeachersList) },
                onBack = { vm.popScreen() },
            )

            AppScreen.RoutineScreen -> RoutineScreen(
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                onApplyImport = { changes, onDone -> vm.applyRoutineImport(changes, onDone) },
                onOpenBatch = { bId -> vm.navigateTo(AppScreen.BatchDetail(bId)) },
                onFeedback = { text, isErr -> vm.showMessage(text, isErr) },
                onBack = { vm.popScreen() },
            )

            AppScreen.PayTeachersScreen -> PayTeachersScreen(
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                onMonthChange = { vm.setMonth(it) },
                onRecordPayment = { tId, m, amt, date, method, ref -> vm.recordTeacherPayment(tId, m, amt, date, method, ref) },
                onCancelPayments = { tId, m -> vm.cancelTeacherPayments(tId, m) },
                onOpenTeacher = { tId -> vm.navigateTo(AppScreen.TeacherProfile(tId)) },
                onBack = { vm.popScreen() },
            )

            AppScreen.ExpensesScreen -> ExpensesScreen(
                snapshot = snapshot,
                selectedMonth = selectedMonth,
                isMainAdmin = isMainAdmin,
                onMonthChange = { vm.setMonth(it) },
                onSaveExpense = { exId, type, amt, m, date, details, onDone ->
                    vm.saveExpense(exId, type, amt, m, date, details, onDone)
                },
                onDeleteExpense = { id -> vm.deleteExpense(id) },
                onBack = { vm.popScreen() },
            )

            AppScreen.AdminsSettingsScreen -> AdminsSettingsScreen(
                admin = admin,
                snapshot = snapshot,
                onAssignTeacherAdmin = { t, email, onDone -> vm.assignTeacherAsAdmin(t, email, onDone) },
                onRemoveAdmin = { phone -> vm.removeSecondaryAdmin(phone) },
                onUpdatePin = { pin, onDone -> vm.updateMyPin(pin, onDone) },
                onExportBackupJson = { vm.exportBackupJson() },
                onRestoreBackupJson = { json -> vm.restoreBackupJson(json) },
                onFeedback = { text, isErr -> vm.showMessage(text, isErr) },
                onLogout = { vm.logout() },
                onBack = { vm.popScreen() },
            )
        }

        // Global Snackbar for sub-screens too
        if (screen != AppScreen.MainShell) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp),
            )
        }

        if (isBusy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                color = GoldAccent,
            )
        }
    }
}

@Composable
private fun MainTabContent(
    activeTab: MainTab,
    vm: InstituteViewModel,
    admin: com.example.data.AdminEntity,
    snapshot: com.example.data.InstituteSnapshot,
    selectedMonth: String,
    selectedYear: Int,
    isMainAdmin: Boolean,
    modifier: Modifier = Modifier,
) {
    when (activeTab) {
        MainTab.HOME -> HomeScreen(
            snapshot = snapshot,
            selectedMonth = selectedMonth,
            admin = admin,
            onNewAdmission = { vm.navigateTo(AppScreen.AdmissionForm) },
            onOpenStudent = { vm.navigateTo(AppScreen.StudentProfile(it)) },
            onOpenBatch = { vm.navigateTo(AppScreen.BatchDetail(it)) },
            onOpenReceiveFees = { vm.selectTab(MainTab.FEES) },
            onOpenRoutine = { vm.navigateTo(AppScreen.RoutineScreen) },
            onOpenPayTeachers = { vm.navigateTo(AppScreen.PayTeachersScreen) },
            onOpenExpenses = { vm.navigateTo(AppScreen.ExpensesScreen) },
            onOpenSettings = { vm.navigateTo(AppScreen.AdminsSettingsScreen) },
            modifier = modifier,
        )

        MainTab.STUDENTS -> StudentsScreen(
            snapshot = snapshot,
            selectedMonth = selectedMonth,
            isMainAdmin = isMainAdmin,
            onNewAdmission = { vm.navigateTo(AppScreen.AdmissionForm) },
            onOpenStudent = { vm.navigateTo(AppScreen.StudentProfile(it)) },
            onRestoreStudent = { vm.restoreStudent(it) },
            modifier = modifier,
        )

        MainTab.FEES -> ReceiveFeesScreen(
            snapshot = snapshot,
            selectedMonth = selectedMonth,
            onMonthChange = { vm.setMonth(it) },
            onMarkFeesPaid = { enrIds, m, date, method, ref -> vm.markFeePaid(enrIds, m, date, method, ref) },
            onReverseFee = { enrId, m -> vm.reverseFeePayment(enrId, m) },
            onMarkAdmissionPaid = { enrId, date, method, ref -> vm.markAdmissionFeePaid(enrId, date, method, ref) },
            onReverseAdmission = { enrId -> vm.reverseAdmissionFeePayment(enrId) },
            onOpenStudent = { vm.navigateTo(AppScreen.StudentProfile(it)) },
            modifier = modifier,
        )

        MainTab.REPORTS -> ReportsScreen(
            snapshot = snapshot,
            selectedMonth = selectedMonth,
            selectedYear = selectedYear,
            onMonthChange = { vm.setMonth(it) },
            buildCsv = { year -> vm.buildYearReportCsv(year, snapshot) },
            onFeedback = { text, isErr -> vm.showMessage(text, isErr) },
            modifier = modifier,
        )

        MainTab.MORE -> MoreHubScreen(
            admin = admin,
            teacherCount = snapshot.teachers.count { !it.deleted },
            batchCount = snapshot.batches.count { !it.deleted },
            onOpenTeachers = { vm.navigateTo(AppScreen.TeachersList) },
            onOpenBatches = { vm.navigateTo(AppScreen.BatchesList) },
            onOpenRoutine = { vm.navigateTo(AppScreen.RoutineScreen) },
            onOpenPayTeachers = { vm.navigateTo(AppScreen.PayTeachersScreen) },
            onOpenExpenses = { vm.navigateTo(AppScreen.ExpensesScreen) },
            onOpenAdminsSettings = { vm.navigateTo(AppScreen.AdminsSettingsScreen) },
            modifier = modifier,
        )
    }
}
