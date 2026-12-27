package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkedExamplesTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: InstituteRepository
    private lateinit var mainAdmin: AdminEntity

    @Before
    fun setUp() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = InstituteRepository(db)
        repo.ensureMainAdminSeeded()
        mainAdmin = repo.findAdminByPhone(MAIN_ADMIN_PHONE)!!
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun snapshot() = InstituteSnapshot(
        teachers = db.teacherDao().getAll(),
        batches = db.batchDao().getAll(),
        students = db.studentDao().getAll(),
        enrolments = db.enrolmentDao().getAll(),
        payments = db.paymentDao().getAll(),
        teacherPayments = db.teacherPaymentDao().getAll(),
        expenses = db.expenseDao().getAll(),
        admins = db.adminDao().getAll(),
    )

    @Test
    fun allEightWorkedExamples_matchExactAccountingRules() = runTest {
        val actor = "${mainAdmin.name} (${mainAdmin.phone})"
        val jan = "2026-01"
        val feb = "2026-02"
        val mar = "2026-03"
        val apr = "2026-04"
        val may = "2026-05"

        // Setup teachers: Asha & Bimal
        val asha = repo.saveTeacher(null, "Asha", "Physics", "11, 12", "M.Sc", "", "9876543210", "", "", "2026-01-01", actor).getOrThrow()
        val bimal = repo.saveTeacher(null, "Bimal", "Maths", "10, 12", "M.Sc", "", "9876543211", "", "", "2026-01-01", actor).getOrThrow()

        // Setup Batch A (fee 500, Asha gets 300, adm 200)
        val batchA = repo.saveNewBatch("Batch A", "12", "Physics", jan, asha.id, 500, PAY_TYPE_SHARE, 300, 0, 200, emptyList(), actor).getOrThrow()
        // Setup Batch B (fee 600, Bimal gets 400, no adm)
        val batchB = repo.saveNewBatch("Batch B", "12", "Maths", jan, bimal.id, 600, PAY_TYPE_SHARE, 400, 0, 0, emptyList(), actor).getOrThrow()
        // Setup Batch C (fee 400, Bimal fixed salary 2500, no adm)
        val batchC = repo.saveNewBatch("Batch C", "10", "Maths", jan, bimal.id, 400, PAY_TYPE_FIXED, 0, 2500, 0, emptyList(), actor).getOrThrow()

        // Example 1: Admit Riya to A and B from January
        val riya = repo.admitStudent(
            "Riya", "Mr. Sen", "", "9000000001", "", true, "12", "WBHS", "", "", "Physics, Maths", "2026-01-05",
            listOf(
                AdmissionBatchDraft(batchA.id, 500, 300, 200, false, jan),
                AdmissionBatchDraft(batchB.id, 600, 400, 0, false, jan),
            ),
            actor
        ).getOrThrow()

        val riyaEnrs = db.enrolmentDao().getByStudent(riya.id)
        val riyaA = riyaEnrs.first { it.batchId == batchA.id }
        val riyaB = riyaEnrs.first { it.batchId == batchB.id }

        val monthlyTotal = 500 + 600
        val teachersTotal = 300 + 400
        val instituteTotal = monthlyTotal - teachersTotal
        val admTotal = 200 + 0
        assertEquals(1100, monthlyTotal)
        assertEquals(700, teachersTotal)
        assertEquals(400, instituteTotal)
        assertEquals(200, admTotal)

        // Example 2: Admit Dev to C from January. Mark Riya's two Jan fees & admission fee Yes (in Jan). Leave Dev unpaid.
        repo.admitStudent(
            "Dev", "Mr. Das", "", "9000000002", "", true, "10", "WBHS", "", "", "Maths", "2026-01-06",
            listOf(AdmissionBatchDraft(batchC.id, 400, 0, 0, false, jan)),
            actor
        ).getOrThrow()
        repo.markFeePaid(listOf(riyaA.id, riyaB.id), jan, "2026-01-10", "UPI", "TXN1", actor).getOrThrow()
        repo.markAdmissionFeePaid(riyaA.id, "2026-01-10", "UPI", "ADM1", actor).getOrThrow()

        var snap = snapshot()
        val janReport2 = AccountingEngine.computeMonthlyReport(jan, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments, snap.teacherPayments, snap.expenses)
        val janTeachers2 = AccountingEngine.computeTeacherSummariesForMonth(jan, snap.teachers, snap.batches, snap.students, snap.enrolments, snap.payments, snap.teacherPayments)
        assertEquals(1100, janReport2.feesReceived)
        assertEquals(200, janReport2.admissionFeesReceived)
        assertEquals(300, janTeachers2.first { it.teacher.id == asha.id }.totalEarned)
        assertEquals(2900, janTeachers2.first { it.teacher.id == bimal.id }.totalEarned)
        assertEquals(-1900, janReport2.instituteEarned)

        // Example 3: Add January room rent of ₹1,000
        repo.saveExpense(null, "Room rent", 1000, jan, "2026-01-15", "January rent", actor).getOrThrow()
        snap = snapshot()
        val janReport3 = AccountingEngine.computeMonthlyReport(jan, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments, snap.teacherPayments, snap.expenses)
        assertEquals(-2900, janReport3.instituteEarned)

        // Example 4: Change Riya's batch A to fee 550 and teacher 330 from February
        repo.editEnrolmentFeeFromMonth(riyaA.id, feb, 550, 330, actor).getOrThrow()
        snap = snapshot()
        val janFeeA = AccountingEngine.buildFeeRowsForMonth(jan, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments)
            .first { it.enrolment.id == riyaA.id }
        assertEquals(500, janFeeA.fee)
        assertEquals(300, janFeeA.teacherAmount)
        val febFeeAUnpaid = AccountingEngine.buildFeeRowsForMonth(feb, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments)
            .first { it.enrolment.id == riyaA.id }
        assertEquals(550, febFeeAUnpaid.fee)
        assertEquals(330, febFeeAUnpaid.teacherAmount)

        // Example 5: Pay Asha ₹300 for January, then mark Riya's Jan Batch A fee No -> ₹300 paid too much; mark Yes again -> ₹0
        repo.recordTeacherPayment(asha.id, jan, 300, "2026-01-31", "UPI", "TP1", actor).getOrThrow()
        repo.reverseFeePayment(riyaA.id, jan, actor).getOrThrow()
        snap = snapshot()
        val ashaAfterReverse = AccountingEngine.computeTeacherSummariesForMonth(jan, snap.teachers, snap.batches, snap.students, snap.enrolments, snap.payments, snap.teacherPayments)
            .first { it.teacher.id == asha.id }
        assertEquals(-300, ashaAfterReverse.balance)

        repo.markFeePaid(listOf(riyaA.id), jan, "2026-01-31", "UPI", "TXN1B", actor).getOrThrow()
        snap = snapshot()
        val ashaAfterRepay = AccountingEngine.computeTeacherSummariesForMonth(jan, snap.teachers, snap.batches, snap.students, snap.enrolments, snap.payments, snap.teacherPayments)
            .first { it.teacher.id == asha.id }
        assertEquals(0, ashaAfterRepay.balance)

        // Example 6: Move batch A to Bimal from March. Asha still earns ₹330 when Feb fee is paid; Bimal earns ₹330 when Mar fee is paid.
        repo.updateBatch(batchA.id, "Batch A", "12", "Physics", bimal.id, 500, PAY_TYPE_SHARE, 300, 0, 200, emptyList(), mar, false, actor).getOrThrow()
        repo.markFeePaid(listOf(riyaA.id), feb, "2026-03-05", "UPI", "FEB-A", actor).getOrThrow()
        repo.markFeePaid(listOf(riyaA.id), mar, "2026-03-10", "UPI", "MAR-A", actor).getOrThrow()
        snap = snapshot()
        val febAsha = AccountingEngine.computeTeacherSummariesForMonth(feb, snap.teachers, snap.batches, snap.students, snap.enrolments, snap.payments, snap.teacherPayments)
            .first { it.teacher.id == asha.id }
        val marBimal = AccountingEngine.computeTeacherSummariesForMonth(mar, snap.teachers, snap.batches, snap.students, snap.enrolments, snap.payments, snap.teacherPayments)
            .first { it.teacher.id == bimal.id }
        assertEquals(330, febAsha.totalEarned)
        // Bimal in March: 330 (Riya Batch A) + 2500 (Batch C fixed salary because Dev enrolled) = 2830
        assertEquals(330, marBimal.batchEarnings.first { it.batch.id == batchA.id }.earnedAmount)
        assertEquals(2830, marBimal.totalEarned)

        // Example 7: Riya leaves batch B, not charged from April. March stays charged, April shows only batch A.
        repo.leaveBatchFromMonth(riyaB.id, apr, actor).getOrThrow()
        snap = snapshot()
        val marRiyaRows = AccountingEngine.buildFeeRowsForMonth(mar, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments)
            .filter { it.student.id == riya.id }
        val aprRiyaRows = AccountingEngine.buildFeeRowsForMonth(apr, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments)
            .filter { it.student.id == riya.id }
        assertTrue(marRiyaRows.any { it.batch.id == batchB.id })
        assertEquals(listOf(batchA.id), aprRiyaRows.map { it.batch.id })

        // Example 8: Delete batch A from May. Riya has no fee for A in May, earlier payments remain in reports.
        repo.deleteBatchFromMonth(batchA.id, may, mainAdmin).getOrThrow()
        snap = snapshot()
        val mayRiyaRows = AccountingEngine.buildFeeRowsForMonth(may, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments)
            .filter { it.student.id == riya.id }
        assertTrue(mayRiyaRows.isEmpty())

        val janAfterDel = AccountingEngine.computeMonthlyReport(jan, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments, snap.teacherPayments, snap.expenses)
        val febAfterDel = AccountingEngine.computeMonthlyReport(feb, snap.students, snap.teachers, snap.batches, snap.enrolments, snap.payments, snap.teacherPayments, snap.expenses)
        assertEquals(1100, janAfterDel.feesReceived)
        assertEquals(550, febAfterDel.feesReceived)
    }

    @Test
    fun formatRupees_usesIndianGrouping() {
        assertEquals("₹0", FormatUtils.formatRupees(0))
        assertEquals("₹500", FormatUtils.formatRupees(500))
        assertEquals("₹1,100", FormatUtils.formatRupees(1100))
        assertEquals("₹1,25,000", FormatUtils.formatRupees(125000))
        assertEquals("−₹1,900", FormatUtils.formatRupees(-1900))
    }

    @Test
    fun routineCsvParser_handlesMixedTimesDaysAndErrors() {
        val b1 = BatchEntity(
            id = "b1", name = "Physics Class 12", subject = "Physics", startMonth = "2026-01",
            defaultFee = 500, defaultTeacherAmount = 300,
        )
        val csv = """
            Batch,Day,Start,End,Room
            Physics Class 12,Monday,17:00,18:30,Room 1
            Physics Class 12,Thu,5:00 PM,6:30 PM,Room 1
            Unknown Batch,Wed,10:00,11:00,Room 2
            Physics Class 12,Fri,18:00,17:00,Room 1
        """.trimIndent()
        val preview = RoutineCsvParser.parseCsvText(csv, listOf(b1))
        assertEquals(1, preview.changes.size)
        assertEquals(2, preview.changes.first().newSlots.size)
        assertEquals("17:00", preview.changes.first().newSlots[0].startTime)
        assertEquals(2, preview.errors.size)
    }

    @Test
    fun teacherDelete_blockedWhileAssignedToRunningBatch() = runTest {
        val actor = "${mainAdmin.name} (${mainAdmin.phone})"
        val t = repo.saveTeacher(null, "Suman", "Chemistry", "11", "M.Sc", "", "9876543222", "", "", "2026-01-01", actor).getOrThrow()
        repo.saveNewBatch("Chem 11", "11", "Chemistry", FormatUtils.currentMonth(), t.id, 600, PAY_TYPE_SHARE, 360, 0, 0, emptyList(), actor).getOrThrow()
        val res = repo.deleteTeacher(t.id, mainAdmin)
        assertTrue(res.isFailure)
    }
}
