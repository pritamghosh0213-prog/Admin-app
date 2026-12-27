package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

// Constants
const val MAIN_ADMIN_PHONE = "8777498157"
const val MAIN_ADMIN_EMAIL = "pritamghosh0213@gmail.com"
const val MAIN_ADMIN_DEFAULT_NAME = "Main Admin"

val PAYMENT_METHODS = listOf("UPI", "Cash", "Bank Transfer")

val EXPENSE_TYPES = listOf(
    "Room rent",
    "Electricity bill",
    "Internet and phone",
    "Printing and stationery",
    "Staff salary",
    "Publicity",
    "Repairs",
    "Other",
)

val WEEK_DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

const val PAY_TYPE_SHARE = "SHARE"
const val PAY_TYPE_FIXED = "FIXED"

const val ROLE_MAIN = "MAIN"
const val ROLE_SECONDARY = "SECONDARY"

// Embedded History & Schedule Models
data class ClassSlot(
    val day: String,        // "Mon".."Sun"
    val startTime: String,  // "HH:mm" 24-hour canonical format
    val endTime: String,    // "HH:mm" 24-hour canonical format
    val room: String,
)

data class BatchTeacherHistory(
    val fromMonth: String,      // "YYYY-MM"
    val teacherId: String,
    val payType: String,        // PAY_TYPE_SHARE or PAY_TYPE_FIXED
    val fixedSalary: Int = 0,   // whole rupees
)

data class EnrolmentFeeHistory(
    val fromMonth: String,      // "YYYY-MM"
    val fee: Int,               // whole rupees
    val teacherAmount: Int,     // whole rupees (0..fee)
)

// Room Entities
@Entity(tableName = "teachers")
data class TeacherEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subjectsCsv: String,
    val classesTaught: String = "",
    val qualification: String = "",
    val dob: String = "",
    val mobile: String,
    val whatsapp: String = "",
    val address: String = "",
    val joiningDate: String = "",
    val deleted: Boolean = false,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun subjectsList(): List<String> =
        subjectsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(tableName = "batches")
data class BatchEntity(
    @PrimaryKey val id: String,
    val name: String,
    val classLevel: String = "",
    val subject: String,
    val startMonth: String,
    val endMonth: String? = null,
    val defaultFee: Int,
    val defaultTeacherAmount: Int,
    val defaultAdmissionFee: Int = 0,
    val classDaysJson: String = "[]",
    val teacherHistoryJson: String = "[]",
    val deleted: Boolean = false,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun classSlots(): List<ClassSlot> = JsonCoders.decodeSlots(classDaysJson)
    fun teacherHistory(): List<BatchTeacherHistory> = JsonCoders.decodeTeacherHistory(teacherHistoryJson)
}

@Entity(tableName = "students")
data class StudentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val fatherName: String = "",
    val motherName: String = "",
    val mobile: String,
    val whatsapp: String = "",
    val whatsappSameAsMobile: Boolean = true,
    val classLevel: String = "",
    val schoolOrCollege: String = "",
    val address: String = "",
    val dob: String = "",
    val subjectsWanted: String = "",
    val admissionDate: String,
    val deleted: Boolean = false,
    val deletedFromMonth: String? = null,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "enrolments")
data class EnrolmentEntity(
    @PrimaryKey val id: String,
    val studentId: String,
    val batchId: String,
    val startMonth: String,
    val endMonth: String? = null,
    val feeHistoryJson: String = "[]",
    val admissionFee: Int = 0,
    val admissionFeePaid: Boolean = false,
    val admissionFeePaidDate: String? = null,
    val admissionFeePaidMonth: String? = null,
    val admissionFeeMethod: String? = null,
    val admissionFeeReference: String? = null,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun feeHistory(): List<EnrolmentFeeHistory> = JsonCoders.decodeFeeHistory(feeHistoryJson)
}

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey val id: String, // EXACTLY "${enrolmentId}_${month}"
    val enrolmentId: String,
    val studentId: String,
    val batchId: String,
    val month: String,
    val amount: Int,
    val teacherId: String,
    val teacherAmount: Int,
    val paid: Boolean = true,
    val paidDate: String? = null,
    val method: String? = null,
    val reference: String? = null,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "teacher_payments")
data class TeacherPaymentEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val month: String,
    val amount: Int,
    val paidDate: String,
    val method: String,
    val reference: String = "",
    val cancelled: Boolean = false,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amount: Int,
    val month: String,
    val datePaid: String,
    val details: String = "",
    val deleted: Boolean = false,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "admins")
data class AdminEntity(
    @PrimaryKey val phone: String,
    val name: String,
    val email: String = "",
    val teacherId: String? = null,
    val role: String = ROLE_SECONDARY,
    val pinHash: String? = null,
    val active: Boolean = true,
    val updatedBy: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

// Pure JSON coders (no extra reflection deps, safe under R8/Proguard and JVM unit tests)
object JsonCoders {
    fun encodeSlots(slots: List<ClassSlot>): String {
        val arr = JSONArray()
        slots.forEach { s ->
            arr.put(
                JSONObject()
                    .put("day", s.day)
                    .put("startTime", s.startTime)
                    .put("endTime", s.endTime)
                    .put("room", s.room)
            )
        }
        return arr.toString()
    }

    fun decodeSlots(json: String): List<ClassSlot> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    ClassSlot(
                        day = o.optString("day"),
                        startTime = o.optString("startTime"),
                        endTime = o.optString("endTime"),
                        room = o.optString("room"),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeTeacherHistory(items: List<BatchTeacherHistory>): String {
        val sorted = items.sortedBy { it.fromMonth }
        val arr = JSONArray()
        sorted.forEach { h ->
            arr.put(
                JSONObject()
                    .put("fromMonth", h.fromMonth)
                    .put("teacherId", h.teacherId)
                    .put("payType", h.payType)
                    .put("fixedSalary", h.fixedSalary)
            )
        }
        return arr.toString()
    }

    fun decodeTeacherHistory(json: String): List<BatchTeacherHistory> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    BatchTeacherHistory(
                        fromMonth = o.optString("fromMonth"),
                        teacherId = o.optString("teacherId"),
                        payType = o.optString("payType", PAY_TYPE_SHARE),
                        fixedSalary = o.optInt("fixedSalary", 0),
                    )
                )
            }
        }.sortedBy { it.fromMonth }
    }.getOrDefault(emptyList())

    fun encodeFeeHistory(items: List<EnrolmentFeeHistory>): String {
        val sorted = items.sortedBy { it.fromMonth }
        val arr = JSONArray()
        sorted.forEach { h ->
            arr.put(
                JSONObject()
                    .put("fromMonth", h.fromMonth)
                    .put("fee", h.fee)
                    .put("teacherAmount", h.teacherAmount)
            )
        }
        return arr.toString()
    }

    fun decodeFeeHistory(json: String): List<EnrolmentFeeHistory> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    EnrolmentFeeHistory(
                        fromMonth = o.optString("fromMonth"),
                        fee = o.optInt("fee", 0),
                        teacherAmount = o.optInt("teacherAmount", 0),
                    )
                )
            }
        }.sortedBy { it.fromMonth }
    }.getOrDefault(emptyList())
}

fun paymentDocId(enrolmentId: String, month: String): String = "${enrolmentId}_${month}"
