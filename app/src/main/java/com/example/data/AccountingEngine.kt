package com.example.data

/**
 * Pure, deterministic accounting engine implementing ALL 13 Accounting Rules
 * of Gyan Mukut Institute Management.
 */
data class FeeChargeRow(
    val enrolment: EnrolmentEntity,
    val student: StudentEntity,
    val batch: BatchEntity,
    val month: String,
    val fee: Int,
    val teacherId: String,
    val teacherName: String,
    val teacherAmount: Int,      // Per-student share earned if paid (0 for FIXED salary batch)
    val instituteAmount: Int,    // fee - teacherAmount
    val isFixedSalaryBatch: Boolean,
    val paid: Boolean,
    val paidDate: String?,
    val method: String?,
    val reference: String?,
)

data class TeacherBatchEarning(
    val batch: BatchEntity,
    val studentCount: Int,
    val paidStudentCount: Int,
    val feesReceived: Int,
    val payType: String,         // PAY_TYPE_SHARE or PAY_TYPE_FIXED
    val fixedSalary: Int,
    val earnedAmount: Int,
    val expectedAmount: Int,
)

data class TeacherMonthlySummary(
    val teacher: TeacherEntity,
    val month: String,
    val batchEarnings: List<TeacherBatchEarning>,
    val totalEarned: Int,
    val totalExpected: Int,
    val alreadyPaid: Int,
    val balance: Int,            // totalEarned - alreadyPaid (negative => paid too much!)
)

data class MonthlyReport(
    val month: String,
    val activeStudentCount: Int,
    val feesReceived: Int,
    val feesDue: Int,
    val admissionFeesReceived: Int,
    val teachersEarned: Int,
    val teachersPaid: Int,
    val teachersStillToPay: Int,
    val expensesByType: Map<String, Int>,
    val totalExpenses: Int,
    val instituteEarned: Int,    // feesReceived + admissionFeesReceived - teachersEarned - totalExpenses
)

data class ScheduleConflict(
    val type: String,            // "Teacher" or "Room"
    val label: String,
    val batchAName: String,
    val batchBName: String,
    val day: String,
    val timeRange: String,
)

object AccountingEngine {

    /**
     * Rule 4: Latest history entry with fromMonth <= targetMonth.
     */
    fun teacherHistoryForMonth(batch: BatchEntity, month: String): BatchTeacherHistory? {
        val history = batch.teacherHistory()
        return history.filter { it.fromMonth <= month }.maxByOrNull { it.fromMonth }
    }

    /**
     * Rule 4: Latest fee history entry with fromMonth <= targetMonth.
     */
    fun feeHistoryForMonth(enrolment: EnrolmentEntity, month: String): EnrolmentFeeHistory? {
        val history = enrolment.feeHistory()
        return history.filter { it.fromMonth <= month }.maxByOrNull { it.fromMonth }
    }

    /**
     * Rule 6 & Rule 11: Student is charged from startMonth up to, but NOT including, endMonth
     * (and never after batch endMonth or before batch startMonth).
     */
    fun isEnrolmentActiveInMonth(
        enrolment: EnrolmentEntity,
        batch: BatchEntity?,
        month: String,
    ): Boolean {
        if (month < enrolment.startMonth) return false
        if (enrolment.endMonth != null && month >= enrolment.endMonth) return false
        if (batch != null) {
            if (month < batch.startMonth) return false
            if (batch.endMonth != null && month >= batch.endMonth) return false
        }
        return true
    }

    /**
     * Build the exact student-batch fee rows for a given month.
     * Rule 3: When a payment is marked Yes (paid=true), use its saved snapshot!
     *         Later edits never change a paid record.
     */
    fun buildFeeRowsForMonth(
        month: String,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>,
        batches: List<BatchEntity>,
        enrolments: List<EnrolmentEntity>,
        payments: List<PaymentEntity>,
    ): List<FeeChargeRow> {
        val studentMap = students.associateBy { it.id }
        val teacherMap = teachers.associateBy { it.id }
        val batchMap = batches.associateBy { it.id }
        val paymentMap = payments.filter { it.month == month }.associateBy { it.enrolmentId }

        val rows = mutableListOf<FeeChargeRow>()
        for (enr in enrolments) {
            val student = studentMap[enr.studentId] ?: continue
            val batch = batchMap[enr.batchId] ?: continue
            val existingPayment = paymentMap[enr.id]
            val isPaid = existingPayment?.paid == true
            val isActive = isEnrolmentActiveInMonth(enr, batch, month)

            // Include if active in this month OR if there is a past paid record for this month (Rule 8 / Ex 8)
            if (!isActive && !isPaid) continue

            val batchHist = teacherHistoryForMonth(batch, month)
            val isFixed = batchHist?.payType == PAY_TYPE_FIXED

            if (isPaid && existingPayment != null) {
                // Rule 3: Snapshot saved with the payment is immutable
                val tId = existingPayment.teacherId
                val tName = teacherMap[tId]?.name ?: "Teacher"
                val tAmt = existingPayment.teacherAmount
                val feeAmt = existingPayment.amount
                rows.add(
                    FeeChargeRow(
                        enrolment = enr,
                        student = student,
                        batch = batch,
                        month = month,
                        fee = feeAmt,
                        teacherId = tId,
                        teacherName = tName,
                        teacherAmount = tAmt,
                        instituteAmount = feeAmt - tAmt,
                        isFixedSalaryBatch = isFixed,
                        paid = true,
                        paidDate = existingPayment.paidDate,
                        method = existingPayment.method,
                        reference = existingPayment.reference,
                    )
                )
            } else {
                // Unpaid row uses latest history entry effective for this month (Rule 4)
                val feeHist = feeHistoryForMonth(enr, month)
                val feeAmt = (feeHist?.fee ?: batch.defaultFee).coerceAtLeast(0)
                val rawShare = (feeHist?.teacherAmount ?: batch.defaultTeacherAmount).coerceIn(0, feeAmt)
                val tId = batchHist?.teacherId ?: ""
                val tName = teacherMap[tId]?.name ?: "Unassigned"
                // Rule 5: Fixed salary batch adds NO per-student share
                val effectiveTeacherAmt = if (isFixed) 0 else rawShare
                rows.add(
                    FeeChargeRow(
                        enrolment = enr,
                        student = student,
                        batch = batch,
                        month = month,
                        fee = feeAmt,
                        teacherId = tId,
                        teacherName = tName,
                        teacherAmount = effectiveTeacherAmt,
                        instituteAmount = feeAmt - effectiveTeacherAmt,
                        isFixedSalaryBatch = isFixed,
                        paid = false,
                        paidDate = null,
                        method = null,
                        reference = null,
                    )
                )
            }
        }
        return rows.sortedWith(compareBy({ it.student.name.lowercase() }, { it.batch.name.lowercase() }))
    }

    /**
     * Rule 8: Admission fees received in a specific month (100% goes to the institute).
     */
    fun admissionFeesReceivedInMonth(
        month: String,
        enrolments: List<EnrolmentEntity>,
    ): Int = enrolments
        .filter { it.admissionFee > 0 && it.admissionFeePaid && it.admissionFeePaidMonth == month }
        .sumOf { it.admissionFee }

    /**
     * Unpaid admission fees whose enrolment started on or before the selected month
     * (so admins can mark them paid from Receive Fees screen).
     */
    fun unpaidAdmissionsVisibleForMonth(
        month: String,
        students: List<StudentEntity>,
        batches: List<BatchEntity>,
        enrolments: List<EnrolmentEntity>,
    ): List<Triple<EnrolmentEntity, StudentEntity, BatchEntity>> {
        val studentMap = students.associateBy { it.id }
        val batchMap = batches.associateBy { it.id }
        return enrolments
            .filter { it.admissionFee > 0 && !it.admissionFeePaid && it.startMonth <= month }
            .mapNotNull { enr ->
                val s = studentMap[enr.studentId] ?: return@mapNotNull null
                val b = batchMap[enr.batchId] ?: return@mapNotNull null
                // Hide deleted student's unpaid admission fee if not yet paid after deletion
                if (s.deleted && s.deletedFromMonth != null && month >= s.deletedFromMonth) return@mapNotNull null
                Triple(enr, s, b)
            }
            .sortedWith(compareBy({ it.second.name.lowercase() }, { it.third.name.lowercase() }))
    }

    /**
     * Compute teacher earnings, expected amounts, paid amount, and balance for a month.
     * - Rule 2: Share earned ONLY when student's fee for that month is marked Yes.
     * - Rule 3: Share uses the teacher & teacherAmount snapshot saved on the payment.
     * - Rule 5: Fixed salary counts in full for each month in which the batch has >= 1 student.
     */
    fun computeTeacherSummariesForMonth(
        month: String,
        teachers: List<TeacherEntity>,
        batches: List<BatchEntity>,
        students: List<StudentEntity>,
        enrolments: List<EnrolmentEntity>,
        payments: List<PaymentEntity>,
        teacherPayments: List<TeacherPaymentEntity>,
    ): List<TeacherMonthlySummary> {
        val feeRows = buildFeeRowsForMonth(month, students, teachers, batches, enrolments, payments)
        val rowsByBatch = feeRows.groupBy { it.batch.id }

        val paidByTeacher = teacherPayments
            .filter { it.month == month && !it.cancelled }
            .groupBy { it.teacherId }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val summaries = mutableListOf<TeacherMonthlySummary>()
        for (teacher in teachers) {
            val batchEarnings = mutableListOf<TeacherBatchEarning>()
            for (batch in batches) {
                val bHist = teacherHistoryForMonth(batch, month)
                val rowsForBatch = rowsByBatch[batch.id].orEmpty()
                val paidRowsForThisTeacher = rowsForBatch.filter { it.paid && it.teacherId == teacher.id }
                val isAssignedForMonth = bHist?.teacherId == teacher.id
                val activeCount = rowsForBatch.size

                if (!isAssignedForMonth && paidRowsForThisTeacher.isEmpty()) continue
                if (activeCount == 0 && paidRowsForThisTeacher.isEmpty() && batch.deleted) continue

                val isFixed = isAssignedForMonth && bHist?.payType == PAY_TYPE_FIXED
                val fixedSalary = if (isFixed && activeCount > 0) bHist?.fixedSalary ?: 0 else 0
                val earned = if (isFixed) {
                    // Rule 5: Fixed salary counts in full if batch has >= 1 student; NO share added
                    fixedSalary
                } else {
                    // Rule 2 & 3: Share from paid rows attributed to this teacher via snapshot
                    paidRowsForThisTeacher.sumOf { it.teacherAmount }
                }
                val expected = if (isFixed) {
                    fixedSalary
                } else {
                    val paidMine = paidRowsForThisTeacher.sumOf { it.teacherAmount }
                    val unpaidMine = if (isAssignedForMonth) {
                        rowsForBatch.filter { !it.paid }.sumOf { it.teacherAmount }
                    } else 0
                    paidMine + unpaidMine
                }
                val feesReceived = if (isAssignedForMonth) {
                    rowsForBatch.filter { it.paid }.sumOf { it.fee }
                } else {
                    paidRowsForThisTeacher.sumOf { it.fee }
                }
                val paidCount = if (isAssignedForMonth) {
                    rowsForBatch.count { it.paid }
                } else {
                    paidRowsForThisTeacher.size
                }

                if (activeCount > 0 || earned > 0 || feesReceived > 0 || (!batch.deleted && isAssignedForMonth)) {
                    batchEarnings.add(
                        TeacherBatchEarning(
                            batch = batch,
                            studentCount = activeCount,
                            paidStudentCount = paidCount,
                            feesReceived = feesReceived,
                            payType = if (isFixed) PAY_TYPE_FIXED else PAY_TYPE_SHARE,
                            fixedSalary = fixedSalary,
                            earnedAmount = earned,
                            expectedAmount = expected,
                        )
                    )
                }
            }

            val totalEarned = batchEarnings.sumOf { it.earnedAmount }
            val totalExpected = batchEarnings.sumOf { it.expectedAmount }
            val alreadyPaid = paidByTeacher[teacher.id] ?: 0
            val balance = totalEarned - alreadyPaid

            // Show non-deleted teachers OR deleted teachers who still have earnings/payments for this month
            if (!teacher.deleted || totalEarned != 0 || alreadyPaid != 0 || batchEarnings.isNotEmpty()) {
                summaries.add(
                    TeacherMonthlySummary(
                        teacher = teacher,
                        month = month,
                        batchEarnings = batchEarnings.sortedBy { it.batch.name.lowercase() },
                        totalEarned = totalEarned,
                        totalExpected = totalExpected,
                        alreadyPaid = alreadyPaid,
                        balance = balance,
                    )
                )
            }
        }
        return summaries.sortedBy { it.teacher.name.lowercase() }
    }

    /**
     * Rule 9: Institute earned = fees for the month + admission fees received in the month
     *                            − teachers' earnings for the month − expenses for the month.
     */
    fun computeMonthlyReport(
        month: String,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>,
        batches: List<BatchEntity>,
        enrolments: List<EnrolmentEntity>,
        payments: List<PaymentEntity>,
        teacherPayments: List<TeacherPaymentEntity>,
        expenses: List<ExpenseEntity>,
    ): MonthlyReport {
        val feeRows = buildFeeRowsForMonth(month, students, teachers, batches, enrolments, payments)
        val activeStudentIds = feeRows.map { it.student.id }.toSet()
        val feesReceived = feeRows.filter { it.paid }.sumOf { it.fee }
        val feesDue = feeRows.filter { !it.paid }.sumOf { it.fee }
        val admissionFeesReceived = admissionFeesReceivedInMonth(month, enrolments)

        val teacherSummaries = computeTeacherSummariesForMonth(
            month, teachers, batches, students, enrolments, payments, teacherPayments
        )
        val teachersEarned = teacherSummaries.sumOf { it.totalEarned }
        val teachersPaid = teacherSummaries.sumOf { it.alreadyPaid }
        val teachersStillToPay = teachersEarned - teachersPaid

        val monthExpenses = expenses.filter { !it.deleted && it.month == month }
        val expensesByType = linkedMapOf<String, Int>()
        for (t in EXPENSE_TYPES) {
            val sum = monthExpenses.filter { it.type == t }.sumOf { it.amount }
            if (sum > 0) expensesByType[t] = sum
        }
        // Include any custom type if present
        monthExpenses.filter { it.type !in EXPENSE_TYPES }
            .groupBy { it.type }
            .forEach { (k, v) -> expensesByType[k] = v.sumOf { it.amount } }
        val totalExpenses = monthExpenses.sumOf { it.amount }

        val instituteEarned = feesReceived + admissionFeesReceived - teachersEarned - totalExpenses

        return MonthlyReport(
            month = month,
            activeStudentCount = activeStudentIds.size,
            feesReceived = feesReceived,
            feesDue = feesDue,
            admissionFeesReceived = admissionFeesReceived,
            teachersEarned = teachersEarned,
            teachersPaid = teachersPaid,
            teachersStillToPay = teachersStillToPay,
            expensesByType = expensesByType,
            totalExpenses = totalExpenses,
            instituteEarned = instituteEarned,
        )
    }

    /**
     * Compute total unpaid fee + unpaid admission fee due for a single student up to [upToMonth].
     */
    fun computeStudentTotalDue(
        student: StudentEntity,
        upToMonth: String,
        batches: List<BatchEntity>,
        teachers: List<TeacherEntity>,
        enrolments: List<EnrolmentEntity>,
        payments: List<PaymentEntity>,
    ): Int {
        val batchMap = batches.associateBy { it.id }
        val studentEnrolments = enrolments.filter { it.studentId == student.id }
        val paidIds = payments.filter { it.paid && it.studentId == student.id }.map { it.id }.toSet()

        var totalDue = 0
        for (enr in studentEnrolments) {
            val batch = batchMap[enr.batchId]
            val start = enr.startMonth
            val effectiveEnd = listOfNotNull(
                enr.endMonth?.let { FormatUtils.prevMonth(it) },
                batch?.endMonth?.let { FormatUtils.prevMonth(it) },
                upToMonth,
            ).minOrNull() ?: upToMonth

            for (m in FormatUtils.monthsRangeInclusive(start, effectiveEnd)) {
                if (isEnrolmentActiveInMonth(enr, batch, m)) {
                    val pId = paymentDocId(enr.id, m)
                    if (pId !in paidIds) {
                        val fh = feeHistoryForMonth(enr, m)
                        totalDue += fh?.fee ?: batch?.defaultFee ?: 0
                    }
                }
            }
            if (enr.admissionFee > 0 && !enr.admissionFeePaid && enr.startMonth <= upToMonth) {
                totalDue += enr.admissionFee
            }
        }
        return totalDue
    }

    /**
     * Detect teacher or room overlapping times on the same day across running batches.
     * Warn, do NOT block!
     */
    fun detectScheduleConflicts(
        batches: List<BatchEntity>,
        teachers: List<TeacherEntity>,
        referenceMonth: String = FormatUtils.currentMonth(),
    ): List<ScheduleConflict> {
        val running = batches.filter { !it.deleted && (it.endMonth == null || it.endMonth > referenceMonth) }
        val teacherMap = teachers.associateBy { it.id }
        val conflicts = mutableListOf<ScheduleConflict>()
        for (i in running.indices) {
            val bA = running[i]
            val tA = teacherHistoryForMonth(bA, referenceMonth)?.teacherId
            val slotsA = bA.classSlots()
            for (j in i + 1 until running.size) {
                val bB = running[j]
                val tB = teacherHistoryForMonth(bB, referenceMonth)?.teacherId
                val slotsB = bB.classSlots()
                for (sA in slotsA) {
                    val startA = FormatUtils.timeToMinutes(sA.startTime) ?: continue
                    val endA = FormatUtils.timeToMinutes(sA.endTime) ?: continue
                    for (sB in slotsB) {
                        if (!sA.day.equals(sB.day, ignoreCase = true)) continue
                        val startB = FormatUtils.timeToMinutes(sB.startTime) ?: continue
                        val endB = FormatUtils.timeToMinutes(sB.endTime) ?: continue
                        val overlaps = startA < endB && startB < endA
                        if (!overlaps) continue
                        val rangeStr = "${FormatUtils.formatTime12Hour(sA.startTime)}–${FormatUtils.formatTime12Hour(sA.endTime)}"
                        if (!tA.isNullOrBlank() && tA == tB) {
                            conflicts.add(
                                ScheduleConflict(
                                    type = "Teacher",
                                    label = teacherMap[tA]?.name ?: "Teacher",
                                    batchAName = bA.name,
                                    batchBName = bB.name,
                                    day = sA.day,
                                    timeRange = rangeStr,
                                )
                            )
                        }
                        if (sA.room.isNotBlank() && sA.room.equals(sB.room.trim(), ignoreCase = true)) {
                            conflicts.add(
                                ScheduleConflict(
                                    type = "Room",
                                    label = sA.room,
                                    batchAName = bA.name,
                                    batchBName = bB.name,
                                    day = sA.day,
                                    timeRange = rangeStr,
                                )
                            )
                        }
                    }
                }
            }
        }
        return conflicts.distinct()
    }
}
