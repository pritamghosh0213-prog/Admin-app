package com.example.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class InstituteSnapshot(
    val teachers: List<TeacherEntity> = emptyList(),
    val batches: List<BatchEntity> = emptyList(),
    val students: List<StudentEntity> = emptyList(),
    val enrolments: List<EnrolmentEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val teacherPayments: List<TeacherPaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val admins: List<AdminEntity> = emptyList(),
)

data class AdmissionBatchDraft(
    val batchId: String,
    val monthlyFee: Int,
    val teacherAmount: Int,
    val admissionFee: Int,
    val admissionFeePaid: Boolean,
    val startMonth: String,
    val admissionPaidDate: String = FormatUtils.todayDate(),
    val admissionMethod: String = PAYMENT_METHODS.first(),
    val admissionReference: String = "",
)

class InstituteRepository(private val db: AppDatabase) {

    val snapshotFlow: Flow<InstituteSnapshot> = combine(
        combine(
            db.teacherDao().observeAll(),
            db.batchDao().observeAll(),
            db.studentDao().observeAll(),
            db.enrolmentDao().observeAll(),
        ) { teachers, batches, students, enrolments ->
            Quad(teachers, batches, students, enrolments)
        },
        combine(
            db.paymentDao().observeAll(),
            db.teacherPaymentDao().observeAll(),
            db.expenseDao().observeAll(),
            db.adminDao().observeAll(),
        ) { payments, teacherPayments, expenses, admins ->
            Quad(payments, teacherPayments, expenses, admins)
        }
    ) { a, b ->
        InstituteSnapshot(
            teachers = a.first,
            batches = a.second,
            students = a.third,
            enrolments = a.fourth,
            payments = b.first,
            teacherPayments = b.second,
            expenses = b.third,
            admins = b.fourth,
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    suspend fun ensureMainAdminSeeded() {
        val existing = db.adminDao().getByPhone(MAIN_ADMIN_PHONE)
        if (existing == null) {
            db.adminDao().upsert(
                AdminEntity(
                    phone = MAIN_ADMIN_PHONE,
                    name = MAIN_ADMIN_DEFAULT_NAME,
                    email = MAIN_ADMIN_EMAIL,
                    teacherId = null,
                    role = ROLE_MAIN,
                    pinHash = null,
                    active = true,
                    updatedBy = "System",
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun findAdminByPhone(phoneRaw: String): AdminEntity? {
        val clean = FormatUtils.cleanPhone10(phoneRaw)
        if (clean.length != 10) return null
        ensureMainAdminSeeded()
        val admin = db.adminDao().getByPhone(clean)
        return admin?.takeIf { it.active }
    }

    suspend fun updateAdminPin(phone: String, newPin: String?, actor: String): Result<Unit> = runCatching {
        val existing = db.adminDao().getByPhone(phone) ?: error("Admin not found.")
        val hash = newPin?.trim()?.takeIf { it.isNotEmpty() }?.let {
            require(it.length == 4 && it.all(Char::isDigit)) { "PIN must be exactly 4 digits." }
            FormatUtils.hashPin(it)
        }
        db.adminDao().upsert(existing.copy(pinHash = hash, updatedBy = actor, updatedAt = System.currentTimeMillis()))
    }

    suspend fun assignTeacherAsAdmin(
        teacher: TeacherEntity,
        email: String,
        actor: AdminEntity,
    ): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can add admins." }
        val cleanPhone = FormatUtils.cleanPhone10(teacher.mobile)
        require(cleanPhone.length == 10) { "Teacher must have a valid 10-digit mobile number." }
        require(cleanPhone != MAIN_ADMIN_PHONE) { "This phone number already belongs to the main admin." }
        db.adminDao().upsert(
            AdminEntity(
                phone = cleanPhone,
                name = teacher.name,
                email = email.trim(),
                teacherId = teacher.id,
                role = ROLE_SECONDARY,
                pinHash = null,
                active = true,
                updatedBy = "${actor.name} (${actor.phone})",
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun removeSecondaryAdmin(phone: String, actor: AdminEntity): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can remove admins." }
        require(phone != MAIN_ADMIN_PHONE) { "The main admin cannot be removed." }
        val existing = db.adminDao().getByPhone(phone) ?: return@runCatching
        db.adminDao().upsert(
            existing.copy(active = false, updatedBy = "${actor.name} (${actor.phone})", updatedAt = System.currentTimeMillis())
        )
    }

    // ---------- TEACHERS ----------

    suspend fun saveTeacher(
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
        actor: String,
    ): Result<TeacherEntity> = runCatching {
        require(name.trim().isNotEmpty()) { "Teacher name is required." }
        val subjects = subjectsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        require(subjects.isNotEmpty()) { "At least one subject is required." }
        require(FormatUtils.isValidPhone10(mobile)) { "Enter a valid 10-digit mobile number." }
        val cleanMobile = FormatUtils.cleanPhone10(mobile)
        val cleanWa = if (whatsapp.isBlank()) cleanMobile else FormatUtils.cleanPhone10(whatsapp)
        val id = existingId ?: UUID.randomUUID().toString()
        val prev = existingId?.let { db.teacherDao().getById(it) }
        val entity = TeacherEntity(
            id = id,
            name = name.trim(),
            subjectsCsv = subjects.joinToString(", "),
            classesTaught = classesTaught.trim(),
            qualification = qualification.trim(),
            dob = dob.trim(),
            mobile = cleanMobile,
            whatsapp = cleanWa,
            address = address.trim(),
            joiningDate = joiningDate.trim().ifBlank { FormatUtils.todayDate() },
            deleted = prev?.deleted ?: false,
            updatedBy = actor,
            updatedAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            db.teacherDao().upsert(entity)
            // Keep linked secondary admin display name in sync if phone changed or name changed
            val linkedAdmin = db.adminDao().getAll().firstOrNull { it.teacherId == id && it.role == ROLE_SECONDARY }
            if (linkedAdmin != null) {
                if (linkedAdmin.phone == cleanMobile) {
                    db.adminDao().upsert(linkedAdmin.copy(name = entity.name, updatedBy = actor, updatedAt = System.currentTimeMillis()))
                } else {
                    db.adminDao().upsert(linkedAdmin.copy(active = false, updatedBy = actor, updatedAt = System.currentTimeMillis()))
                    db.adminDao().upsert(linkedAdmin.copy(phone = cleanMobile, name = entity.name, updatedBy = actor, updatedAt = System.currentTimeMillis()))
                }
            }
        }
        entity
    }

    suspend fun deleteTeacher(teacherId: String, actor: AdminEntity): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can delete teachers." }
        val teacher = db.teacherDao().getById(teacherId) ?: error("Teacher not found.")
        val currentMonth = FormatUtils.currentMonth()
        val runningBatches = db.batchDao().getAll().filter { b ->
            !b.deleted && (b.endMonth == null || b.endMonth > currentMonth) &&
                AccountingEngine.teacherHistoryForMonth(b, currentMonth)?.teacherId == teacherId
        }
        require(runningBatches.isEmpty()) {
            "Cannot delete ${teacher.name} while assigned to running batch(es): ${runningBatches.joinToString { it.name }}."
        }
        db.withTransaction {
            db.teacherDao().upsert(teacher.copy(deleted = true, updatedBy = "${actor.name} (${actor.phone})", updatedAt = System.currentTimeMillis()))
            // Deactivate secondary admin login if assigned
            db.adminDao().getAll().filter { it.teacherId == teacherId && it.role == ROLE_SECONDARY }.forEach { adm ->
                db.adminDao().upsert(adm.copy(active = false, updatedBy = "${actor.name} (${actor.phone})", updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun restoreTeacher(teacherId: String, actor: AdminEntity): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can restore teachers." }
        val teacher = db.teacherDao().getById(teacherId) ?: error("Teacher not found.")
        db.teacherDao().upsert(teacher.copy(deleted = false, updatedBy = "${actor.name} (${actor.phone})", updatedAt = System.currentTimeMillis()))
    }

    // ---------- BATCHES ----------

    suspend fun saveNewBatch(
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
        actor: String,
    ): Result<BatchEntity> = runCatching {
        require(name.trim().isNotEmpty()) { "Batch name is required." }
        require(subject.trim().isNotEmpty()) { "Subject is required." }
        require(teacherId.isNotBlank()) { "Please select a teacher." }
        require(defaultFee >= 0) { "Monthly fee cannot be negative." }
        require(defaultAdmissionFee >= 0) { "Admission fee cannot be negative." }
        val safeShare = if (payType == PAY_TYPE_FIXED) 0 else defaultTeacherAmount
        require(safeShare in 0..defaultFee) { "Teacher's amount cannot be more than the fee." }
        require(fixedSalary >= 0) { "Fixed salary cannot be negative." }

        val history = listOf(
            BatchTeacherHistory(
                fromMonth = startMonth,
                teacherId = teacherId,
                payType = payType,
                fixedSalary = if (payType == PAY_TYPE_FIXED) fixedSalary else 0,
            )
        )
        val batch = BatchEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            classLevel = classLevel.trim(),
            subject = subject.trim(),
            startMonth = startMonth,
            endMonth = null,
            defaultFee = defaultFee,
            defaultTeacherAmount = safeShare,
            defaultAdmissionFee = defaultAdmissionFee,
            classDaysJson = JsonCoders.encodeSlots(classSlots),
            teacherHistoryJson = JsonCoders.encodeTeacherHistory(history),
            deleted = false,
            updatedBy = actor,
            updatedAt = System.currentTimeMillis(),
        )
        db.batchDao().upsert(batch)
        batch
    }

    suspend fun updateBatch(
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
        actor: String,
    ): Result<BatchEntity> = runCatching {
        val existing = db.batchDao().getById(batchId) ?: error("Batch not found.")
        require(name.trim().isNotEmpty()) { "Batch name is required." }
        require(subject.trim().isNotEmpty()) { "Subject is required." }
        require(teacherId.isNotBlank()) { "Please select a teacher." }
        require(defaultFee >= 0) { "Monthly fee cannot be negative." }
        val safeShare = if (payType == PAY_TYPE_FIXED) 0 else defaultTeacherAmount
        require(safeShare in 0..defaultFee) { "Teacher's amount cannot be more than the fee." }

        val oldHist = existing.teacherHistory()
        val prevEffective = oldHist.filter { it.fromMonth <= effectiveFromMonth }.maxByOrNull { it.fromMonth }
        val teacherOrPayChanged = prevEffective == null ||
            prevEffective.teacherId != teacherId ||
            prevEffective.payType != payType ||
            prevEffective.fixedSalary != (if (payType == PAY_TYPE_FIXED) fixedSalary else 0)

        val updatedHist = if (teacherOrPayChanged) {
            oldHist.filter { it.fromMonth != effectiveFromMonth } +
                BatchTeacherHistory(
                    fromMonth = effectiveFromMonth,
                    teacherId = teacherId,
                    payType = payType,
                    fixedSalary = if (payType == PAY_TYPE_FIXED) fixedSalary else 0,
                )
        } else oldHist

        val updatedBatch = existing.copy(
            name = name.trim(),
            classLevel = classLevel.trim(),
            subject = subject.trim(),
            defaultFee = defaultFee,
            defaultTeacherAmount = safeShare,
            defaultAdmissionFee = defaultAdmissionFee,
            classDaysJson = JsonCoders.encodeSlots(classSlots),
            teacherHistoryJson = JsonCoders.encodeTeacherHistory(updatedHist),
            updatedBy = actor,
            updatedAt = System.currentTimeMillis(),
        )

        db.withTransaction {
            db.batchDao().upsert(updatedBatch)
            if (applyFeeToPresentStudents) {
                val enrolments = db.enrolmentDao().getByBatch(batchId)
                enrolments.filter { it.endMonth == null || it.endMonth > effectiveFromMonth }.forEach { enr ->
                    val newFeeHist = enr.feeHistory().filter { it.fromMonth != effectiveFromMonth } +
                        EnrolmentFeeHistory(fromMonth = effectiveFromMonth, fee = defaultFee, teacherAmount = safeShare)
                    db.enrolmentDao().upsert(
                        enr.copy(
                            feeHistoryJson = JsonCoders.encodeFeeHistory(newFeeHist),
                            updatedBy = actor,
                            updatedAt = System.currentTimeMillis(),
                        )
                    )
                }
            }
        }
        updatedBatch
    }

    /**
     * Rule 11: Deleting a batch ends it for ALL its students from [endFromMonth] atomically.
     * Past payments stay intact.
     */
    suspend fun deleteBatchFromMonth(
        batchId: String,
        endFromMonth: String,
        actor: AdminEntity,
    ): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can delete batches." }
        val batch = db.batchDao().getById(batchId) ?: error("Batch not found.")
        val stamp = System.currentTimeMillis()
        val who = "${actor.name} (${actor.phone})"
        db.withTransaction {
            db.batchDao().upsert(
                batch.copy(deleted = true, endMonth = endFromMonth, updatedBy = who, updatedAt = stamp)
            )
            val enrolments = db.enrolmentDao().getByBatch(batchId)
            enrolments.forEach { enr ->
                if (enr.endMonth == null || enr.endMonth > endFromMonth) {
                    db.enrolmentDao().upsert(
                        enr.copy(endMonth = endFromMonth, updatedBy = who, updatedAt = stamp)
                    )
                }
            }
        }
    }

    suspend fun restoreBatch(batchId: String, actor: AdminEntity): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can restore batches." }
        val batch = db.batchDao().getById(batchId) ?: error("Batch not found.")
        val prevEnd = batch.endMonth
        val stamp = System.currentTimeMillis()
        val who = "${actor.name} (${actor.phone})"
        db.withTransaction {
            db.batchDao().upsert(
                batch.copy(deleted = false, endMonth = null, updatedBy = who, updatedAt = stamp)
            )
            if (prevEnd != null) {
                db.enrolmentDao().getByBatch(batchId).forEach { enr ->
                    if (enr.endMonth == prevEnd) {
                        db.enrolmentDao().upsert(enr.copy(endMonth = null, updatedBy = who, updatedAt = stamp))
                    }
                }
            }
        }
    }

    // ---------- ROUTINE IMPORT ----------

    suspend fun applyRoutineImport(changes: List<RoutineBatchChange>, actor: String): Result<Unit> = runCatching {
        require(changes.isNotEmpty()) { "No valid batch routine changes to apply." }
        val stamp = System.currentTimeMillis()
        db.withTransaction {
            for (change in changes) {
                val latest = db.batchDao().getById(change.batch.id) ?: continue
                db.batchDao().upsert(
                    latest.copy(
                        classDaysJson = JsonCoders.encodeSlots(change.newSlots),
                        updatedBy = actor,
                        updatedAt = stamp,
                    )
                )
            }
        }
    }

    // ---------- STUDENTS & ADMISSION ----------

    suspend fun admitStudent(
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
        actor: String,
    ): Result<StudentEntity> = runCatching {
        require(name.trim().isNotEmpty()) { "Student's name is required." }
        require(fatherName.trim().isNotEmpty() || motherName.trim().isNotEmpty()) {
            "At least one of father's name or mother's name is required."
        }
        require(FormatUtils.isValidPhone10(mobile)) { "Enter a valid 10-digit mobile number." }
        require(batchDrafts.isNotEmpty()) { "Select at least one batch." }
        val uniqueBatchIds = batchDrafts.map { it.batchId }.toSet()
        require(uniqueBatchIds.size == batchDrafts.size) { "The same batch cannot be chosen twice." }
        batchDrafts.forEach { d ->
            require(d.monthlyFee >= 0) { "Monthly fee cannot be negative." }
            require(d.teacherAmount in 0..d.monthlyFee) { "Teacher's amount cannot be more than the fee." }
            require(d.admissionFee >= 0) { "Admission fee cannot be negative." }
        }

        val cleanMobile = FormatUtils.cleanPhone10(mobile)
        val cleanWa = if (whatsappSameAsMobile || whatsapp.isBlank()) cleanMobile else FormatUtils.cleanPhone10(whatsapp)
        val stamp = System.currentTimeMillis()
        val student = StudentEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            fatherName = fatherName.trim(),
            motherName = motherName.trim(),
            mobile = cleanMobile,
            whatsapp = cleanWa,
            whatsappSameAsMobile = whatsappSameAsMobile,
            classLevel = classLevel.trim(),
            schoolOrCollege = schoolOrCollege.trim(),
            address = address.trim(),
            dob = dob.trim(),
            subjectsWanted = subjectsWanted.trim(),
            admissionDate = admissionDate.ifBlank { FormatUtils.todayDate() },
            deleted = false,
            deletedFromMonth = null,
            updatedBy = actor,
            updatedAt = stamp,
        )

        db.withTransaction {
            db.studentDao().upsert(student)
            for (d in batchDrafts) {
                val paidMonth = if (d.admissionFeePaid && d.admissionFee > 0) {
                    FormatUtils.monthOfDate(d.admissionPaidDate) ?: d.startMonth
                } else null
                val enrolment = EnrolmentEntity(
                    id = UUID.randomUUID().toString(),
                    studentId = student.id,
                    batchId = d.batchId,
                    startMonth = d.startMonth,
                    endMonth = null,
                    feeHistoryJson = JsonCoders.encodeFeeHistory(
                        listOf(EnrolmentFeeHistory(d.startMonth, d.monthlyFee, d.teacherAmount))
                    ),
                    admissionFee = d.admissionFee,
                    admissionFeePaid = d.admissionFeePaid && d.admissionFee > 0,
                    admissionFeePaidDate = if (d.admissionFeePaid && d.admissionFee > 0) d.admissionPaidDate else null,
                    admissionFeePaidMonth = paidMonth,
                    admissionFeeMethod = if (d.admissionFeePaid && d.admissionFee > 0) d.admissionMethod else null,
                    admissionFeeReference = if (d.admissionFeePaid && d.admissionFee > 0) d.admissionReference.trim() else null,
                    updatedBy = actor,
                    updatedAt = stamp,
                )
                db.enrolmentDao().upsert(enrolment)
            }
        }
        student
    }

    suspend fun updateStudentProfile(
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
        actor: String,
    ): Result<StudentEntity> = runCatching {
        val existing = db.studentDao().getById(studentId) ?: error("Student not found.")
        require(name.trim().isNotEmpty()) { "Student's name is required." }
        require(fatherName.trim().isNotEmpty() || motherName.trim().isNotEmpty()) {
            "At least one of father's name or mother's name is required."
        }
        require(FormatUtils.isValidPhone10(mobile)) { "Enter a valid 10-digit mobile number." }
        val cleanMobile = FormatUtils.cleanPhone10(mobile)
        val cleanWa = if (whatsappSameAsMobile || whatsapp.isBlank()) cleanMobile else FormatUtils.cleanPhone10(whatsapp)
        val updated = existing.copy(
            name = name.trim(),
            fatherName = fatherName.trim(),
            motherName = motherName.trim(),
            mobile = cleanMobile,
            whatsapp = cleanWa,
            whatsappSameAsMobile = whatsappSameAsMobile,
            classLevel = classLevel.trim(),
            schoolOrCollege = schoolOrCollege.trim(),
            address = address.trim(),
            dob = dob.trim(),
            subjectsWanted = subjectsWanted.trim(),
            updatedBy = actor,
            updatedAt = System.currentTimeMillis(),
        )
        db.studentDao().upsert(updated)
        updated
    }

    suspend fun addStudentToBatch(
        studentId: String,
        draft: AdmissionBatchDraft,
        actor: String,
    ): Result<EnrolmentEntity> = runCatching {
        require(draft.monthlyFee >= 0) { "Monthly fee cannot be negative." }
        require(draft.teacherAmount in 0..draft.monthlyFee) { "Teacher's amount cannot be more than the fee." }
        val existingActive = db.enrolmentDao().getByStudent(studentId).any {
            it.batchId == draft.batchId && (it.endMonth == null || it.endMonth > draft.startMonth)
        }
        require(!existingActive) { "Student is already enrolled in this batch." }

        val paidMonth = if (draft.admissionFeePaid && draft.admissionFee > 0) {
            FormatUtils.monthOfDate(draft.admissionPaidDate) ?: draft.startMonth
        } else null
        val enrolment = EnrolmentEntity(
            id = UUID.randomUUID().toString(),
            studentId = studentId,
            batchId = draft.batchId,
            startMonth = draft.startMonth,
            endMonth = null,
            feeHistoryJson = JsonCoders.encodeFeeHistory(
                listOf(EnrolmentFeeHistory(draft.startMonth, draft.monthlyFee, draft.teacherAmount))
            ),
            admissionFee = draft.admissionFee,
            admissionFeePaid = draft.admissionFeePaid && draft.admissionFee > 0,
            admissionFeePaidDate = if (draft.admissionFeePaid && draft.admissionFee > 0) draft.admissionPaidDate else null,
            admissionFeePaidMonth = paidMonth,
            admissionFeeMethod = if (draft.admissionFeePaid && draft.admissionFee > 0) draft.admissionMethod else null,
            admissionFeeReference = if (draft.admissionFeePaid && draft.admissionFee > 0) draft.admissionReference.trim() else null,
            updatedBy = actor,
            updatedAt = System.currentTimeMillis(),
        )
        db.enrolmentDao().upsert(enrolment)
        enrolment
    }

    suspend fun editEnrolmentFeeFromMonth(
        enrolmentId: String,
        fromMonth: String,
        newFee: Int,
        newTeacherAmount: Int,
        actor: String,
    ): Result<Unit> = runCatching {
        val enr = db.enrolmentDao().getById(enrolmentId) ?: error("Enrolment not found.")
        require(newFee >= 0) { "Fee cannot be negative." }
        require(newTeacherAmount in 0..newFee) { "Teacher's amount cannot be more than the fee." }
        val updatedHist = enr.feeHistory().filter { it.fromMonth != fromMonth } +
            EnrolmentFeeHistory(fromMonth = fromMonth, fee = newFee, teacherAmount = newTeacherAmount)
        db.enrolmentDao().upsert(
            enr.copy(
                feeHistoryJson = JsonCoders.encodeFeeHistory(updatedHist),
                updatedBy = actor,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun leaveBatchFromMonth(
        enrolmentId: String,
        leaveFromMonth: String,
        actor: String,
    ): Result<Unit> = runCatching {
        val enr = db.enrolmentDao().getById(enrolmentId) ?: error("Enrolment not found.")
        db.enrolmentDao().upsert(
            enr.copy(endMonth = leaveFromMonth, updatedBy = actor, updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun deleteStudentFromMonth(
        studentId: String,
        leaveFromMonth: String,
        actor: AdminEntity,
    ): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can delete students." }
        val student = db.studentDao().getById(studentId) ?: error("Student not found.")
        val stamp = System.currentTimeMillis()
        val who = "${actor.name} (${actor.phone})"
        db.withTransaction {
            db.studentDao().upsert(
                student.copy(deleted = true, deletedFromMonth = leaveFromMonth, updatedBy = who, updatedAt = stamp)
            )
            db.enrolmentDao().getByStudent(studentId).forEach { enr ->
                if (enr.endMonth == null || enr.endMonth > leaveFromMonth) {
                    db.enrolmentDao().upsert(enr.copy(endMonth = leaveFromMonth, updatedBy = who, updatedAt = stamp))
                }
            }
        }
    }

    suspend fun restoreStudent(studentId: String, actor: AdminEntity): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can restore students." }
        val student = db.studentDao().getById(studentId) ?: error("Student not found.")
        val deletedFrom = student.deletedFromMonth
        val stamp = System.currentTimeMillis()
        val who = "${actor.name} (${actor.phone})"
        db.withTransaction {
            db.studentDao().upsert(
                student.copy(deleted = false, deletedFromMonth = null, updatedBy = who, updatedAt = stamp)
            )
            if (deletedFrom != null) {
                db.enrolmentDao().getByStudent(studentId).forEach { enr ->
                    if (enr.endMonth == deletedFrom) {
                        db.enrolmentDao().upsert(enr.copy(endMonth = null, updatedBy = who, updatedAt = stamp))
                    }
                }
            }
        }
    }

    // ---------- RECEIVE FEES (Rule 3 & Rule 12) ----------

    suspend fun markFeePaid(
        enrolmentIds: List<String>,
        month: String,
        paidDate: String,
        method: String,
        reference: String,
        actor: String,
    ): Result<Unit> = runCatching {
        require(enrolmentIds.isNotEmpty()) { "Select at least one batch fee to mark paid." }
        val stamp = System.currentTimeMillis()
        db.withTransaction {
            for (enrId in enrolmentIds) {
                val enr = db.enrolmentDao().getById(enrId) ?: continue
                val batch = db.batchDao().getById(enr.batchId) ?: continue
                val pId = paymentDocId(enrId, month)
                val existing = db.paymentDao().getById(pId)
                // If already paid, do not overwrite snapshot (Rule 3 & 12)
                if (existing?.paid == true) continue

                val feeHist = AccountingEngine.feeHistoryForMonth(enr, month)
                val feeAmt = (feeHist?.fee ?: batch.defaultFee).coerceAtLeast(0)
                val batchHist = AccountingEngine.teacherHistoryForMonth(batch, month)
                val isFixed = batchHist?.payType == PAY_TYPE_FIXED
                val teacherId = batchHist?.teacherId ?: ""
                val teacherAmt = if (isFixed) 0 else (feeHist?.teacherAmount ?: batch.defaultTeacherAmount).coerceIn(0, feeAmt)

                db.paymentDao().upsert(
                    PaymentEntity(
                        id = pId,
                        enrolmentId = enrId,
                        studentId = enr.studentId,
                        batchId = enr.batchId,
                        month = month,
                        amount = feeAmt,
                        teacherId = teacherId,
                        teacherAmount = teacherAmt,
                        paid = true,
                        paidDate = paidDate.ifBlank { FormatUtils.todayDate() },
                        method = method.ifBlank { "UPI" },
                        reference = reference.trim(),
                        updatedBy = actor,
                        updatedAt = stamp,
                    )
                )
            }
        }
    }

    suspend fun reverseFeePayment(
        enrolmentId: String,
        month: String,
        actor: String,
    ): Result<Unit> = runCatching {
        val pId = paymentDocId(enrolmentId, month)
        val existing = db.paymentDao().getById(pId) ?: return@runCatching
        db.paymentDao().upsert(
            existing.copy(
                paid = false,
                paidDate = null,
                method = null,
                reference = null,
                updatedBy = actor,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun markAdmissionFeePaid(
        enrolmentId: String,
        paidDate: String,
        method: String,
        reference: String,
        actor: String,
    ): Result<Unit> = runCatching {
        val enr = db.enrolmentDao().getById(enrolmentId) ?: error("Enrolment not found.")
        val dateVal = paidDate.ifBlank { FormatUtils.todayDate() }
        val monthVal = FormatUtils.monthOfDate(dateVal) ?: FormatUtils.currentMonth()
        db.enrolmentDao().upsert(
            enr.copy(
                admissionFeePaid = true,
                admissionFeePaidDate = dateVal,
                admissionFeePaidMonth = monthVal,
                admissionFeeMethod = method.ifBlank { "UPI" },
                admissionFeeReference = reference.trim(),
                updatedBy = actor,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun reverseAdmissionFeePayment(enrolmentId: String, actor: String): Result<Unit> = runCatching {
        val enr = db.enrolmentDao().getById(enrolmentId) ?: error("Enrolment not found.")
        db.enrolmentDao().upsert(
            enr.copy(
                admissionFeePaid = false,
                admissionFeePaidDate = null,
                admissionFeePaidMonth = null,
                admissionFeeMethod = null,
                admissionFeeReference = null,
                updatedBy = actor,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    // ---------- PAY TEACHERS ----------

    suspend fun recordTeacherPayment(
        teacherId: String,
        month: String,
        amount: Int,
        paidDate: String,
        method: String,
        reference: String,
        actor: String,
    ): Result<TeacherPaymentEntity> = runCatching {
        require(amount > 0) { "Payment amount must be greater than ₹0." }
        val payment = TeacherPaymentEntity(
            id = UUID.randomUUID().toString(),
            teacherId = teacherId,
            month = month,
            amount = amount,
            paidDate = paidDate.ifBlank { FormatUtils.todayDate() },
            method = method.ifBlank { "UPI" },
            reference = reference.trim(),
            cancelled = false,
            updatedBy = actor,
            updatedAt = System.currentTimeMillis(),
        )
        db.teacherPaymentDao().upsert(payment)
        payment
    }

    suspend fun cancelTeacherPaymentsForMonth(
        teacherId: String,
        month: String,
        actor: String,
    ): Result<Unit> = runCatching {
        val stamp = System.currentTimeMillis()
        db.withTransaction {
            db.teacherPaymentDao().getAll()
                .filter { it.teacherId == teacherId && it.month == month && !it.cancelled }
                .forEach { tp ->
                    db.teacherPaymentDao().upsert(tp.copy(cancelled = true, updatedBy = actor, updatedAt = stamp))
                }
        }
    }

    // ---------- EXPENSES ----------

    suspend fun saveExpense(
        existingId: String?,
        type: String,
        amount: Int,
        month: String,
        datePaid: String,
        details: String,
        actor: String,
    ): Result<ExpenseEntity> = runCatching {
        require(amount > 0) { "Expense amount must be greater than ₹0." }
        val entity = ExpenseEntity(
            id = existingId ?: UUID.randomUUID().toString(),
            type = type.ifBlank { "Other" },
            amount = amount,
            month = month,
            datePaid = datePaid.ifBlank { FormatUtils.todayDate() },
            details = details.trim(),
            deleted = false,
            updatedBy = actor,
            updatedAt = System.currentTimeMillis(),
        )
        db.expenseDao().upsert(entity)
        entity
    }

    suspend fun deleteExpense(expenseId: String, actor: AdminEntity): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can delete expenses." }
        val existing = db.expenseDao().getById(expenseId) ?: error("Expense not found.")
        db.expenseDao().upsert(
            existing.copy(deleted = true, updatedBy = "${actor.name} (${actor.phone})", updatedAt = System.currentTimeMillis())
        )
    }

    // ---------- BACKUP & CSV EXPORT ----------

    suspend fun exportBackupJson(actor: AdminEntity): Result<String> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can download a backup." }
        val root = JSONObject()
        root.put("app", "Gyan Mukut Institute Management")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("exportedBy", "${actor.name} (${actor.phone})")

        root.put("teachers", JSONArray().apply {
            db.teacherDao().getAll().forEach { t ->
                put(JSONObject().put("id", t.id).put("name", t.name).put("subjectsCsv", t.subjectsCsv)
                    .put("classesTaught", t.classesTaught).put("qualification", t.qualification)
                    .put("dob", t.dob).put("mobile", t.mobile).put("whatsapp", t.whatsapp)
                    .put("address", t.address).put("joiningDate", t.joiningDate).put("deleted", t.deleted)
                    .put("updatedBy", t.updatedBy).put("updatedAt", t.updatedAt))
            }
        })
        root.put("batches", JSONArray().apply {
            db.batchDao().getAll().forEach { b ->
                put(JSONObject().put("id", b.id).put("name", b.name).put("classLevel", b.classLevel)
                    .put("subject", b.subject).put("startMonth", b.startMonth).put("endMonth", b.endMonth ?: JSONObject.NULL)
                    .put("defaultFee", b.defaultFee).put("defaultTeacherAmount", b.defaultTeacherAmount)
                    .put("defaultAdmissionFee", b.defaultAdmissionFee).put("classDaysJson", b.classDaysJson)
                    .put("teacherHistoryJson", b.teacherHistoryJson).put("deleted", b.deleted)
                    .put("updatedBy", b.updatedBy).put("updatedAt", b.updatedAt))
            }
        })
        root.put("students", JSONArray().apply {
            db.studentDao().getAll().forEach { s ->
                put(JSONObject().put("id", s.id).put("name", s.name).put("fatherName", s.fatherName)
                    .put("motherName", s.motherName).put("mobile", s.mobile).put("whatsapp", s.whatsapp)
                    .put("whatsappSameAsMobile", s.whatsappSameAsMobile).put("classLevel", s.classLevel)
                    .put("schoolOrCollege", s.schoolOrCollege).put("address", s.address).put("dob", s.dob)
                    .put("subjectsWanted", s.subjectsWanted).put("admissionDate", s.admissionDate)
                    .put("deleted", s.deleted).put("deletedFromMonth", s.deletedFromMonth ?: JSONObject.NULL)
                    .put("updatedBy", s.updatedBy).put("updatedAt", s.updatedAt))
            }
        })
        root.put("enrolments", JSONArray().apply {
            db.enrolmentDao().getAll().forEach { e ->
                put(JSONObject().put("id", e.id).put("studentId", e.studentId).put("batchId", e.batchId)
                    .put("startMonth", e.startMonth).put("endMonth", e.endMonth ?: JSONObject.NULL)
                    .put("feeHistoryJson", e.feeHistoryJson).put("admissionFee", e.admissionFee)
                    .put("admissionFeePaid", e.admissionFeePaid)
                    .put("admissionFeePaidDate", e.admissionFeePaidDate ?: JSONObject.NULL)
                    .put("admissionFeePaidMonth", e.admissionFeePaidMonth ?: JSONObject.NULL)
                    .put("admissionFeeMethod", e.admissionFeeMethod ?: JSONObject.NULL)
                    .put("admissionFeeReference", e.admissionFeeReference ?: JSONObject.NULL)
                    .put("updatedBy", e.updatedBy).put("updatedAt", e.updatedAt))
            }
        })
        root.put("payments", JSONArray().apply {
            db.paymentDao().getAll().forEach { p ->
                put(JSONObject().put("id", p.id).put("enrolmentId", p.enrolmentId).put("studentId", p.studentId)
                    .put("batchId", p.batchId).put("month", p.month).put("amount", p.amount)
                    .put("teacherId", p.teacherId).put("teacherAmount", p.teacherAmount).put("paid", p.paid)
                    .put("paidDate", p.paidDate ?: JSONObject.NULL).put("method", p.method ?: JSONObject.NULL)
                    .put("reference", p.reference ?: JSONObject.NULL)
                    .put("updatedBy", p.updatedBy).put("updatedAt", p.updatedAt))
            }
        })
        root.put("teacherPayments", JSONArray().apply {
            db.teacherPaymentDao().getAll().forEach { tp ->
                put(JSONObject().put("id", tp.id).put("teacherId", tp.teacherId).put("month", tp.month)
                    .put("amount", tp.amount).put("paidDate", tp.paidDate).put("method", tp.method)
                    .put("reference", tp.reference).put("cancelled", tp.cancelled)
                    .put("updatedBy", tp.updatedBy).put("updatedAt", tp.updatedAt))
            }
        })
        root.put("expenses", JSONArray().apply {
            db.expenseDao().getAll().forEach { ex ->
                put(JSONObject().put("id", ex.id).put("type", ex.type).put("amount", ex.amount)
                    .put("month", ex.month).put("datePaid", ex.datePaid).put("details", ex.details)
                    .put("deleted", ex.deleted).put("updatedBy", ex.updatedBy).put("updatedAt", ex.updatedAt))
            }
        })
        root.put("admins", JSONArray().apply {
            db.adminDao().getAll().forEach { a ->
                put(JSONObject().put("phone", a.phone).put("name", a.name).put("email", a.email)
                    .put("teacherId", a.teacherId ?: JSONObject.NULL).put("role", a.role)
                    .put("pinHash", a.pinHash ?: JSONObject.NULL).put("active", a.active)
                    .put("updatedBy", a.updatedBy).put("updatedAt", a.updatedAt))
            }
        })
        root.toString(2)
    }

    suspend fun restoreBackupJson(json: String, actor: AdminEntity): Result<Unit> = runCatching {
        require(actor.role == ROLE_MAIN) { "Only the main admin can restore a backup." }
        val root = JSONObject(json)
        require(root.has("students") && root.has("batches") && root.has("teachers")) {
            "Invalid backup file format."
        }
        val teachers = root.optJSONArray("teachers").toList { o ->
            TeacherEntity(
                id = o.getString("id"), name = o.getString("name"), subjectsCsv = o.optString("subjectsCsv"),
                classesTaught = o.optString("classesTaught"), qualification = o.optString("qualification"),
                dob = o.optString("dob"), mobile = o.optString("mobile"), whatsapp = o.optString("whatsapp"),
                address = o.optString("address"), joiningDate = o.optString("joiningDate"),
                deleted = o.optBoolean("deleted"), updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        val batches = root.optJSONArray("batches").toList { o ->
            BatchEntity(
                id = o.getString("id"), name = o.getString("name"), classLevel = o.optString("classLevel"),
                subject = o.optString("subject"), startMonth = o.optString("startMonth"),
                endMonth = o.optNullableString("endMonth"), defaultFee = o.optInt("defaultFee"),
                defaultTeacherAmount = o.optInt("defaultTeacherAmount"), defaultAdmissionFee = o.optInt("defaultAdmissionFee"),
                classDaysJson = o.optString("classDaysJson", "[]"), teacherHistoryJson = o.optString("teacherHistoryJson", "[]"),
                deleted = o.optBoolean("deleted"), updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        val students = root.optJSONArray("students").toList { o ->
            StudentEntity(
                id = o.getString("id"), name = o.getString("name"), fatherName = o.optString("fatherName"),
                motherName = o.optString("motherName"), mobile = o.optString("mobile"), whatsapp = o.optString("whatsapp"),
                whatsappSameAsMobile = o.optBoolean("whatsappSameAsMobile", true), classLevel = o.optString("classLevel"),
                schoolOrCollege = o.optString("schoolOrCollege"), address = o.optString("address"), dob = o.optString("dob"),
                subjectsWanted = o.optString("subjectsWanted"), admissionDate = o.optString("admissionDate"),
                deleted = o.optBoolean("deleted"), deletedFromMonth = o.optNullableString("deletedFromMonth"),
                updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        val enrolments = root.optJSONArray("enrolments").toList { o ->
            EnrolmentEntity(
                id = o.getString("id"), studentId = o.getString("studentId"), batchId = o.getString("batchId"),
                startMonth = o.getString("startMonth"), endMonth = o.optNullableString("endMonth"),
                feeHistoryJson = o.optString("feeHistoryJson", "[]"), admissionFee = o.optInt("admissionFee"),
                admissionFeePaid = o.optBoolean("admissionFeePaid"),
                admissionFeePaidDate = o.optNullableString("admissionFeePaidDate"),
                admissionFeePaidMonth = o.optNullableString("admissionFeePaidMonth"),
                admissionFeeMethod = o.optNullableString("admissionFeeMethod"),
                admissionFeeReference = o.optNullableString("admissionFeeReference"),
                updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        val payments = root.optJSONArray("payments").toList { o ->
            PaymentEntity(
                id = o.getString("id"), enrolmentId = o.getString("enrolmentId"), studentId = o.getString("studentId"),
                batchId = o.getString("batchId"), month = o.getString("month"), amount = o.optInt("amount"),
                teacherId = o.optString("teacherId"), teacherAmount = o.optInt("teacherAmount"),
                paid = o.optBoolean("paid"), paidDate = o.optNullableString("paidDate"),
                method = o.optNullableString("method"), reference = o.optNullableString("reference"),
                updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        val teacherPayments = root.optJSONArray("teacherPayments").toList { o ->
            TeacherPaymentEntity(
                id = o.getString("id"), teacherId = o.getString("teacherId"), month = o.getString("month"),
                amount = o.optInt("amount"), paidDate = o.optString("paidDate"), method = o.optString("method"),
                reference = o.optString("reference"), cancelled = o.optBoolean("cancelled"),
                updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        val expenses = root.optJSONArray("expenses").toList { o ->
            ExpenseEntity(
                id = o.getString("id"), type = o.optString("type"), amount = o.optInt("amount"),
                month = o.optString("month"), datePaid = o.optString("datePaid"), details = o.optString("details"),
                deleted = o.optBoolean("deleted"), updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        val admins = root.optJSONArray("admins").toList { o ->
            AdminEntity(
                phone = o.getString("phone"), name = o.optString("name"), email = o.optString("email"),
                teacherId = o.optNullableString("teacherId"), role = o.optString("role", ROLE_SECONDARY),
                pinHash = o.optNullableString("pinHash"), active = o.optBoolean("active", true),
                updatedBy = o.optString("updatedBy"), updatedAt = o.optLong("updatedAt"),
            )
        }
        db.withTransaction {
            db.teacherDao().clearAll(); db.teacherDao().upsertAll(teachers)
            db.batchDao().clearAll(); db.batchDao().upsertAll(batches)
            db.studentDao().clearAll(); db.studentDao().upsertAll(students)
            db.enrolmentDao().clearAll(); db.enrolmentDao().upsertAll(enrolments)
            db.paymentDao().clearAll(); db.paymentDao().upsertAll(payments)
            db.teacherPaymentDao().clearAll(); db.teacherPaymentDao().upsertAll(teacherPayments)
            db.expenseDao().clearAll(); db.expenseDao().upsertAll(expenses)
            db.adminDao().clearAll(); db.adminDao().upsertAll(admins)
            ensureMainAdminSeeded()
        }
    }

    fun buildMonthlyReportCsv(year: Int, reports: List<MonthlyReport>): String = buildString {
        appendLine("Month,Students,Fees Received,Fees Due,Admission Fees,Teachers Earned,Teachers Paid,Still To Pay,Expenses,Institute Earned")
        var tFees = 0; var tDue = 0; var tAdm = 0; var tTEarn = 0; var tTPaid = 0; var tStill = 0; var tExp = 0; var tInst = 0
        reports.forEach { r ->
            tFees += r.feesReceived; tDue += r.feesDue; tAdm += r.admissionFeesReceived
            tTEarn += r.teachersEarned; tTPaid += r.teachersPaid; tStill += r.teachersStillToPay
            tExp += r.totalExpenses; tInst += r.instituteEarned
            appendLine("${FormatUtils.formatMonthLabel(r.month)},${r.activeStudentCount},${r.feesReceived},${r.feesDue},${r.admissionFeesReceived},${r.teachersEarned},${r.teachersPaid},${r.teachersStillToPay},${r.totalExpenses},${r.instituteEarned}")
        }
        appendLine("Total $year,,$tFees,$tDue,$tAdm,$tTEarn,$tTPaid,$tStill,$tExp,$tInst")
    }

    private fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) add(mapper(getJSONObject(i)))
        }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() && it != "null" }
}
