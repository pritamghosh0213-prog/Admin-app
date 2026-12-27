package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TeacherDao {
    @Query("SELECT * FROM teachers ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TeacherEntity>>

    @Query("SELECT * FROM teachers")
    suspend fun getAll(): List<TeacherEntity>

    @Query("SELECT * FROM teachers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TeacherEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TeacherEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TeacherEntity>)

    @Query("DELETE FROM teachers")
    suspend fun clearAll()
}

@Dao
interface BatchDao {
    @Query("SELECT * FROM batches ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<BatchEntity>>

    @Query("SELECT * FROM batches")
    suspend fun getAll(): List<BatchEntity>

    @Query("SELECT * FROM batches WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: BatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<BatchEntity>)

    @Query("DELETE FROM batches")
    suspend fun clearAll()
}

@Dao
interface StudentDao {
    @Query("SELECT * FROM students ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students")
    suspend fun getAll(): List<StudentEntity>

    @Query("SELECT * FROM students WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<StudentEntity>)

    @Query("DELETE FROM students")
    suspend fun clearAll()
}

@Dao
interface EnrolmentDao {
    @Query("SELECT * FROM enrolments")
    fun observeAll(): Flow<List<EnrolmentEntity>>

    @Query("SELECT * FROM enrolments")
    suspend fun getAll(): List<EnrolmentEntity>

    @Query("SELECT * FROM enrolments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EnrolmentEntity?

    @Query("SELECT * FROM enrolments WHERE studentId = :studentId")
    suspend fun getByStudent(studentId: String): List<EnrolmentEntity>

    @Query("SELECT * FROM enrolments WHERE batchId = :batchId")
    suspend fun getByBatch(batchId: String): List<EnrolmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: EnrolmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<EnrolmentEntity>)

    @Query("DELETE FROM enrolments")
    suspend fun clearAll()
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments")
    fun observeAll(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments")
    suspend fun getAll(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PaymentEntity>)

    @Query("DELETE FROM payments")
    suspend fun clearAll()
}

@Dao
interface TeacherPaymentDao {
    @Query("SELECT * FROM teacher_payments ORDER BY paidDate DESC, updatedAt DESC")
    fun observeAll(): Flow<List<TeacherPaymentEntity>>

    @Query("SELECT * FROM teacher_payments")
    suspend fun getAll(): List<TeacherPaymentEntity>

    @Query("SELECT * FROM teacher_payments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TeacherPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TeacherPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TeacherPaymentEntity>)

    @Query("DELETE FROM teacher_payments")
    suspend fun clearAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY datePaid DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ExpenseEntity>)

    @Query("DELETE FROM expenses")
    suspend fun clearAll()
}

@Dao
interface AdminDao {
    @Query("SELECT * FROM admins ORDER BY role ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AdminEntity>>

    @Query("SELECT * FROM admins")
    suspend fun getAll(): List<AdminEntity>

    @Query("SELECT * FROM admins WHERE phone = :phone LIMIT 1")
    suspend fun getByPhone(phone: String): AdminEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AdminEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AdminEntity>)

    @Query("DELETE FROM admins")
    suspend fun clearAll()
}

@Database(
    entities = [
        TeacherEntity::class,
        BatchEntity::class,
        StudentEntity::class,
        EnrolmentEntity::class,
        PaymentEntity::class,
        TeacherPaymentEntity::class,
        ExpenseEntity::class,
        AdminEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun teacherDao(): TeacherDao
    abstract fun batchDao(): BatchDao
    abstract fun studentDao(): StudentDao
    abstract fun enrolmentDao(): EnrolmentDao
    abstract fun paymentDao(): PaymentDao
    abstract fun teacherPaymentDao(): TeacherPaymentDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun adminDao(): AdminDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gyan_mukut_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
