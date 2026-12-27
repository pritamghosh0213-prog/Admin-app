package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class MainTab(val label: String) {
    HOME("Home"),
    STUDENTS("Students"),
    FEES("Fees"),
    REPORTS("Reports"),
    MORE("More"),
}

sealed interface AppScreen {
    data object MainShell : AppScreen
    data object AdmissionForm : AppScreen
    data class StudentProfile(val studentId: String) : AppScreen
    data object TeachersList : AppScreen
    data class TeacherProfile(val teacherId: String) : AppScreen
    data class TeacherForm(val teacherId: String? = null) : AppScreen
    data object BatchesList : AppScreen
    data class BatchDetail(val batchId: String) : AppScreen
    data class BatchForm(val batchId: String? = null) : AppScreen
    data object RoutineScreen : AppScreen
    data object PayTeachersScreen : AppScreen
    data object ExpensesScreen : AppScreen
    data object AdminsSettingsScreen : AppScreen
}

data class FeedbackMessage(
    val text: String,
    val isError: Boolean = false,
)

class InstituteViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val repository = InstituteRepository(db)
    private val prefs = application.getSharedPreferences("gm_session", Context.MODE_PRIVATE)

    val snapshot: StateFlow<InstituteSnapshot> = repository.snapshotFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = InstituteSnapshot(),
        )

    private val _currentAdmin = MutableStateFlow<AdminEntity?>(null)
    val currentAdmin: StateFlow<AdminEntity?> = _currentAdmin.asStateFlow()

    private val _isCheckingSession = MutableStateFlow(true)
    val isCheckingSession: StateFlow<Boolean> = _isCheckingSession.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _pinRequiredFor = MutableStateFlow<AdminEntity?>(null)
    val pinRequiredFor: StateFlow<AdminEntity?> = _pinRequiredFor.asStateFlow()

    private val _activeTab = MutableStateFlow(MainTab.HOME)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _backStack = MutableStateFlow<List<AppScreen>>(listOf(AppScreen.MainShell))
    val currentScreen: StateFlow<AppScreen> = _backStack
        .map { it.lastOrNull() ?: AppScreen.MainShell }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppScreen.MainShell)

    private val _selectedMonth = MutableStateFlow(FormatUtils.currentMonth())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _selectedYear = MutableStateFlow(FormatUtils.parseYear(FormatUtils.currentMonth()))
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _feedback = MutableStateFlow<FeedbackMessage?>(null)
    val feedback: StateFlow<FeedbackMessage?> = _feedback.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    // Keep current admin fresh if their role/name/pin changes in DB
    init {
        viewModelScope.launch {
            repository.ensureMainAdminSeeded()
            val savedPhone = prefs.getString("logged_in_phone", null)
            if (!savedPhone.isNullOrBlank()) {
                val adm = repository.findAdminByPhone(savedPhone)
                _currentAdmin.value = adm
            }
            _isCheckingSession.value = false
        }
        viewModelScope.launch {
            snapshot.collect { snap ->
                val cur = _currentAdmin.value ?: return@collect
                val latest = snap.admins.firstOrNull { it.phone == cur.phone && it.active }
                if (latest == null) {
                    _currentAdmin.value = null
                    prefs.edit().remove("logged_in_phone").apply()
                } else if (latest != cur) {
                    _currentAdmin.value = latest
                }
            }
        }
    }

    val isMainAdmin: Boolean
        get() = _currentAdmin.value?.role == ROLE_MAIN

    val actorLabel: String
        get() = _currentAdmin.value?.let { "${it.name} (${it.phone})" } ?: "Unknown"

    fun clearFeedback() {
        _feedback.value = null
    }

    fun showMessage(text: String, isError: Boolean = false) {
        _feedback.value = FeedbackMessage(text, isError)
    }

    fun loginWithPhone(phoneInput: String, pinInput: String = "") {
        _loginError.value = null
        val clean = FormatUtils.cleanPhone10(phoneInput)
        if (clean.length != 10) {
            _loginError.value = "Enter a valid 10-digit mobile number."
            return
        }
        viewModelScope.launch {
            val admin = repository.findAdminByPhone(clean)
            if (admin == null) {
                _pinRequiredFor.value = null
                _loginError.value = "This phone number is not authorized. Students, teachers, and guardians do not have login access."
                return@launch
            }
            if (!admin.pinHash.isNullOrBlank()) {
                if (pinInput.isBlank()) {
                    _pinRequiredFor.value = admin
                    _loginError.value = "Enter your 4-digit PIN to continue."
                    return@launch
                }
                if (FormatUtils.hashPin(pinInput.trim()) != admin.pinHash) {
                    _pinRequiredFor.value = admin
                    _loginError.value = "Incorrect PIN. Please try again."
                    return@launch
                }
            }
            _pinRequiredFor.value = null
            _currentAdmin.value = admin
            prefs.edit().putString("logged_in_phone", admin.phone).apply()
            _backStack.value = listOf(AppScreen.MainShell)
            _activeTab.value = MainTab.HOME
        }
    }

    fun logout() {
        prefs.edit().remove("logged_in_phone").apply()
        _currentAdmin.value = null
        _pinRequiredFor.value = null
        _loginError.value = null
        _backStack.value = listOf(AppScreen.MainShell)
        _activeTab.value = MainTab.HOME
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
        _backStack.value = listOf(AppScreen.MainShell)
    }

    fun navigateTo(screen: AppScreen) {
        val stack = _backStack.value
        if (stack.lastOrNull() == screen) return
        _backStack.value = stack + screen
    }

    fun popScreen() {
        val stack = _backStack.value
        if (stack.size > 1) {
            _backStack.value = stack.dropLast(1)
        } else {
            _backStack.value = listOf(AppScreen.MainShell)
        }
    }

    fun setMonth(month: String) {
        _selectedMonth.value = month
        _selectedYear.value = FormatUtils.parseYear(month)
    }

    fun setYear(year: Int) {
        _selectedYear.value = year
        val mIdx = FormatUtils.parseMonthIndex(_selectedMonth.value)
        _selectedMonth.value = FormatUtils.makeMonth(year, mIdx)
    }

    private fun runMutation(
        successMessage: String? = null,
        onSuccess: (() -> Unit)? = null,
        block: suspend () -> Result<*>,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = try {
                block()
            } catch (e: Throwable) {
                Result.failure<Unit>(e)
            } finally {
                _isBusy.value = false
            }
            result.onSuccess {
                if (!successMessage.isNullOrBlank()) showMessage(successMessage, isError = false)
                onSuccess?.invoke()
            }.onFailure { err ->
                showMessage(err.message ?: "Could not save changes. Please try again.", isError = true)
            }
        }
    }

    // ---- Teachers ----
    fun saveTeacher(
        existingId: String?,
        name: String,
        subjectsCsv: String,
        classesTaught: String,
        qualification: String,
        dob: String,
        mobile: String,
        whatsapp: String,
        address: String,
        joiningDate: String,
        onDone: () -> Unit,
    ) = runMutation("Teacher saved.", onDone) {
        repository.saveTeacher(
            existingId, name, subjectsCsv, classesTaught, qualification,
            dob, mobile, whatsapp, address, joiningDate, actorLabel
        )
    }

    fun deleteTeacher(teacherId: String, onDone: () -> Unit = {}) {
        val adm = _currentAdmin.value ?: return
        runMutation("Teacher removed.", onDone) { repository.deleteTeacher(teacherId, adm) }
    }

    fun restoreTeacher(teacherId: String) {
        val adm = _currentAdmin.value ?: return
        runMutation("Teacher restored.") { repository.restoreTeacher(teacherId, adm) }
    }

    // ---- Batches ----
    fun saveNewBatch(
        name: String,
        classLevel: String,
        subject: String,
        startMonth: String,
        teacherId: String,
        defaultFee: Int,
        payType: String,
        defaultTeacherAmount: Int,
        fixedSalary: Int,
        defaultAdmissionFee: Int,
        classSlots: List<ClassSlot>,
        onDone: () -> Unit,
    ) = runMutation("Batch created.", onDone) {
        repository.saveNewBatch(
            name, classLevel, subject, startMonth, teacherId, defaultFee,
            payType, defaultTeacherAmount, fixedSalary, defaultAdmissionFee, classSlots, actorLabel
        )
    }

    fun updateBatch(
        batchId: String,
        name: String,
        classLevel: String,
        subject: String,
        teacherId: String,
        defaultFee: Int,
        payType: String,
        defaultTeacherAmount: Int,
        fixedSalary: Int,
        defaultAdmissionFee: Int,
        classSlots: List<ClassSlot>,
        effectiveFromMonth: String,
        applyFeeToPresentStudents: Boolean,
        onDone: () -> Unit,
    ) = runMutation("Batch updated.", onDone) {
        repository.updateBatch(
            batchId, name, classLevel, subject, teacherId, defaultFee,
            payType, defaultTeacherAmount, fixedSalary, defaultAdmissionFee, classSlots,
            effectiveFromMonth, applyFeeToPresentStudents, actorLabel
        )
    }

    fun deleteBatchFromMonth(batchId: String, endFromMonth: String, onDone: () -> Unit = {}) {
        val adm = _currentAdmin.value ?: return
        runMutation("Batch ended from ${FormatUtils.formatMonthLabel(endFromMonth)}.", onDone) {
            repository.deleteBatchFromMonth(batchId, endFromMonth, adm)
        }
    }

    fun restoreBatch(batchId: String) {
        val adm = _currentAdmin.value ?: return
        runMutation("Batch restored.") { repository.restoreBatch(batchId, adm) }
    }

    // ---- Routine ----
    fun applyRoutineImport(changes: List<RoutineBatchChange>, onDone: () -> Unit) =
        runMutation("Routine updated for ${changes.size} batch(es).", onDone) {
            repository.applyRoutineImport(changes, actorLabel)
        }

    // ---- Students & Admission ----
    fun admitStudent(
        name: String,
        fatherName: String,
        motherName: String,
        mobile: String,
        whatsapp: String,
        whatsappSameAsMobile: Boolean,
        classLevel: String,
        schoolOrCollege: String,
        address: String,
        dob: String,
        subjectsWanted: String,
        admissionDate: String,
        batchDrafts: List<AdmissionBatchDraft>,
        onDone: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.admitStudent(
                name, fatherName, motherName, mobile, whatsapp, whatsappSameAsMobile,
                classLevel, schoolOrCollege, address, dob, subjectsWanted, admissionDate,
                batchDrafts, actorLabel
            )
            _isBusy.value = false
            res.onSuccess { student ->
                showMessage("Student admitted and saved.")
                onDone(student.id)
            }.onFailure { err ->
                showMessage(err.message ?: "Could not save admission.", isError = true)
            }
        }
    }

    fun updateStudentProfile(
        studentId: String,
        name: String,
        fatherName: String,
        motherName: String,
        mobile: String,
        whatsapp: String,
        whatsappSameAsMobile: Boolean,
        classLevel: String,
        schoolOrCollege: String,
        address: String,
        dob: String,
        subjectsWanted: String,
        onDone: () -> Unit,
    ) = runMutation("Student profile updated.", onDone) {
        repository.updateStudentProfile(
            studentId, name, fatherName, motherName, mobile, whatsapp, whatsappSameAsMobile,
            classLevel, schoolOrCollege, address, dob, subjectsWanted, actorLabel
        )
    }

    fun addStudentToBatch(studentId: String, draft: AdmissionBatchDraft, onDone: () -> Unit) =
        runMutation("Added student to batch.", onDone) {
            repository.addStudentToBatch(studentId, draft, actorLabel)
        }

    fun editEnrolmentFeeFromMonth(
        enrolmentId: String,
        fromMonth: String,
        newFee: Int,
        newTeacherAmount: Int,
        onDone: () -> Unit,
    ) = runMutation("Payment details updated from ${FormatUtils.formatMonthLabel(fromMonth)}.", onDone) {
        repository.editEnrolmentFeeFromMonth(enrolmentId, fromMonth, newFee, newTeacherAmount, actorLabel)
    }

    fun leaveBatchFromMonth(enrolmentId: String, leaveFromMonth: String, onDone: () -> Unit) =
        runMutation("Batch ended from ${FormatUtils.formatMonthLabel(leaveFromMonth)}.", onDone) {
            repository.leaveBatchFromMonth(enrolmentId, leaveFromMonth, actorLabel)
        }

    fun deleteStudentFromMonth(studentId: String, leaveFromMonth: String, onDone: () -> Unit) {
        val adm = _currentAdmin.value ?: return
        runMutation("Student archived from ${FormatUtils.formatMonthLabel(leaveFromMonth)}.", onDone) {
            repository.deleteStudentFromMonth(studentId, leaveFromMonth, adm)
        }
    }

    fun restoreStudent(studentId: String) {
        val adm = _currentAdmin.value ?: return
        runMutation("Student restored.") { repository.restoreStudent(studentId, adm) }
    }

    // ---- Fees ----
    fun markFeePaid(
        enrolmentIds: List<String>,
        month: String,
        paidDate: String,
        method: String,
        reference: String,
        onDone: () -> Unit = {},
    ) = runMutation("Fee payment saved.", onDone) {
        repository.markFeePaid(enrolmentIds, month, paidDate, method, reference, actorLabel)
    }

    fun reverseFeePayment(enrolmentId: String, month: String) =
        runMutation("Fee payment reversed.") {
            repository.reverseFeePayment(enrolmentId, month, actorLabel)
        }

    fun markAdmissionFeePaid(
        enrolmentId: String,
        paidDate: String,
        method: String,
        reference: String,
        onDone: () -> Unit = {},
    ) = runMutation("Admission fee saved.", onDone) {
        repository.markAdmissionFeePaid(enrolmentId, paidDate, method, reference, actorLabel)
    }

    fun reverseAdmissionFeePayment(enrolmentId: String) =
        runMutation("Admission fee reversed.") {
            repository.reverseAdmissionFeePayment(enrolmentId, actorLabel)
        }

    // ---- Teacher Payments ----
    fun recordTeacherPayment(
        teacherId: String,
        month: String,
        amount: Int,
        paidDate: String,
        method: String,
        reference: String,
        onDone: () -> Unit = {},
    ) = runMutation("Teacher payment recorded.", onDone) {
        repository.recordTeacherPayment(teacherId, month, amount, paidDate, method, reference, actorLabel)
    }

    fun cancelTeacherPayments(teacherId: String, month: String) =
        runMutation("Teacher payment cancelled.") {
            repository.cancelTeacherPaymentsForMonth(teacherId, month, actorLabel)
        }

    // ---- Expenses ----
    fun saveExpense(
        existingId: String?,
        type: String,
        amount: Int,
        month: String,
        datePaid: String,
        details: String,
        onDone: () -> Unit = {},
    ) = runMutation("Expense saved.", onDone) {
        repository.saveExpense(existingId, type, amount, month, datePaid, details, actorLabel)
    }

    fun deleteExpense(expenseId: String) {
        val adm = _currentAdmin.value ?: return
        runMutation("Expense deleted.") { repository.deleteExpense(expenseId, adm) }
    }

    // ---- Admins & Backup ----
    fun assignTeacherAsAdmin(teacher: TeacherEntity, email: String, onDone: () -> Unit = {}) {
        val adm = _currentAdmin.value ?: return
        runMutation("${teacher.name} added as secondary admin.", onDone) {
            repository.assignTeacherAsAdmin(teacher, email, adm)
        }
    }

    fun removeSecondaryAdmin(phone: String) {
        val adm = _currentAdmin.value ?: return
        runMutation("Admin access removed.") { repository.removeSecondaryAdmin(phone, adm) }
    }

    fun updateMyPin(newPin: String?, onDone: () -> Unit = {}) {
        val adm = _currentAdmin.value ?: return
        val msg = if (newPin.isNullOrBlank()) "PIN removed." else "4-digit PIN saved."
        runMutation(msg, onDone) { repository.updateAdminPin(adm.phone, newPin, actorLabel) }
    }

    suspend fun exportBackupJson(): Result<String> {
        val adm = _currentAdmin.value ?: return Result.failure(IllegalStateException("Not logged in."))
        return repository.exportBackupJson(adm)
    }

    fun restoreBackupJson(json: String) {
        val adm = _currentAdmin.value ?: return
        runMutation("Backup restored.") { repository.restoreBackupJson(json, adm) }
    }

    fun buildYearReportCsv(year: Int, snap: InstituteSnapshot): String {
        val reports = FormatUtils.monthsInYear(year).map { m ->
            AccountingEngine.computeMonthlyReport(
                m, snap.students, snap.teachers, snap.batches,
                snap.enrolments, snap.payments, snap.teacherPayments, snap.expenses
            )
        }
        return repository.buildMonthlyReportCsv(year, reports)
    }
}
