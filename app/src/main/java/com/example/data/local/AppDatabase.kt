package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "students")
data class StudentEntity(
    @PrimaryKey val id: String,
    val firstName: String,
    val lastName: String,
    val grade: String,
    val className: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "attendance_records",
    foreignKeys = [
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["studentId"]),
        Index(value = ["dateKey"])
    ]
)
data class AttendanceEntity(
    @PrimaryKey val id: String,
    val studentId: String,
    val dateKey: String,
    val p1: String,
    val p2: String,
    val p3: String,
    val p4: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface AttendanceDao {

    @Query("SELECT * FROM students ORDER BY grade ASC, className ASC, lastName ASC, firstName ASC")
    fun observeStudents(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM attendance_records")
    fun observeAllAttendance(): Flow<List<AttendanceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudent(student: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudents(students: List<StudentEntity>)

    @Query("UPDATE students SET firstName = :firstName, lastName = :lastName, grade = :grade, className = :className, updatedAtMillis = :updatedAtMillis WHERE id = :studentId")
    suspend fun updateStudent(
        studentId: String,
        firstName: String,
        lastName: String,
        grade: String,
        className: String,
        updatedAtMillis: Long
    )

    @Query("DELETE FROM students WHERE id = :studentId")
    suspend fun deleteStudentById(studentId: String)

    @Query("DELETE FROM students")
    suspend fun deleteAllStudents()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendance(record: AttendanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendances(records: List<AttendanceEntity>)
}

@Database(
    entities = [StudentEntity::class, AttendanceEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun attendanceDao(): AttendanceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hozoor_ghiab.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
