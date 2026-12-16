package com.example.data

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.AttendanceEntity
import com.example.data.local.StudentEntity
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.Student
import com.example.util.ImportedStudentRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class AttendanceRepository(private val database: AppDatabase) {

    private val dao = database.attendanceDao()

    fun observeStudents(): Flow<List<Student>> =
        dao.observeStudents().map { list ->
            list.map {
                Student(
                    id = it.id,
                    firstName = it.firstName,
                    lastName = it.lastName,
                    grade = it.grade,
                    className = it.className
                )
            }
        }

    fun observeAllAttendance(): Flow<List<AttendanceRecord>> =
        dao.observeAllAttendance().map { list ->
            list.map {
                AttendanceRecord(
                    id = it.id,
                    studentId = it.studentId,
                    dateKey = it.dateKey,
                    p1 = it.p1,
                    p2 = it.p2,
                    p3 = it.p3,
                    p4 = it.p4
                )
            }
        }

    suspend fun addStudent(
        firstName: String,
        lastName: String,
        grade: String,
        className: String
    ): Result<Unit> {
        val cleanFirst = firstName.trim().take(80)
        val cleanLast = lastName.trim().take(80)
        val cleanGrade = grade.trim().take(50)
        val cleanClass = className.trim().take(50)
        return try {
            require(cleanFirst.isNotEmpty() && cleanLast.isNotEmpty()) {
                "نام و نام خانوادگی نمی‌تواند خالی باشد."
            }
            require(cleanGrade.isNotEmpty() && cleanClass.isNotEmpty()) {
                "پایه و کلاس نمی‌تواند خالی باشد."
            }
            val now = System.currentTimeMillis()
            val newId = "st_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            dao.upsertStudent(
                StudentEntity(
                    id = newId,
                    firstName = cleanFirst,
                    lastName = cleanLast,
                    grade = cleanGrade,
                    className = cleanClass,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importStudentsBatch(
        rows: List<ImportedStudentRow>,
        replaceExisting: Boolean
    ): Result<Int> {
        return try {
            require(rows.isNotEmpty()) { "فهرست دانش‌آموزان خالی است." }
            val now = System.currentTimeMillis()
            val entities = rows.mapNotNull { row ->
                val cleanFirst = row.firstName.trim().take(80)
                val cleanLast = row.lastName.trim().take(80)
                val cleanGrade = row.grade.trim().ifBlank { "نامشخص" }.take(50)
                val cleanClass = row.className.trim().ifBlank { "عمومی" }.take(50)
                if (cleanFirst.isNotEmpty() && cleanLast.isNotEmpty()) {
                    StudentEntity(
                        id = "st_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                        firstName = cleanFirst,
                        lastName = cleanLast,
                        grade = cleanGrade,
                        className = cleanClass,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                } else null
            }

            database.withTransaction {
                if (replaceExisting) {
                    dao.deleteAllStudents()
                }
                if (entities.isNotEmpty()) {
                    dao.upsertStudents(entities)
                }
            }
            Result.success(entities.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateStudent(
        studentId: String,
        firstName: String,
        lastName: String,
        grade: String,
        className: String
    ): Result<Unit> {
        val cleanFirst = firstName.trim().take(80)
        val cleanLast = lastName.trim().take(80)
        val cleanGrade = grade.trim().take(50)
        val cleanClass = className.trim().take(50)
        return try {
            require(studentId.isNotBlank()) { "شناسه دانش‌آموز نامعتبر است." }
            require(cleanFirst.isNotEmpty() && cleanLast.isNotEmpty()) {
                "نام و نام خانوادگی نمی‌تواند خالی باشد."
            }
            require(cleanGrade.isNotEmpty() && cleanClass.isNotEmpty()) {
                "پایه و کلاس نمی‌تواند خالی باشد."
            }
            dao.updateStudent(
                studentId = studentId,
                firstName = cleanFirst,
                lastName = cleanLast,
                grade = cleanGrade,
                className = cleanClass,
                updatedAtMillis = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(studentId: String): Result<Unit> {
        return try {
            require(studentId.isNotBlank()) { "شناسه دانش‌آموز نامعتبر است." }
            dao.deleteStudentById(studentId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setAttendanceRecord(
        studentId: String,
        dateKey: String,
        p1: AttendanceStatus,
        p2: AttendanceStatus,
        p3: AttendanceStatus,
        p4: AttendanceStatus
    ): Result<Unit> {
        return try {
            val recordId = "${dateKey}_${studentId}"
            dao.upsertAttendance(
                AttendanceEntity(
                    id = recordId,
                    studentId = studentId,
                    dateKey = dateKey,
                    p1 = p1.name,
                    p2 = p2.name,
                    p3 = p3.name,
                    p4 = p4.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markStudentsForDayBatch(
        students: List<Student>,
        dateKey: String,
        targetStatus: AttendanceStatus
    ): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val entities = students.map { student ->
                AttendanceEntity(
                    id = "${dateKey}_${student.id}",
                    studentId = student.id,
                    dateKey = dateKey,
                    p1 = targetStatus.name,
                    p2 = targetStatus.name,
                    p3 = targetStatus.name,
                    p4 = targetStatus.name,
                    updatedAtMillis = now
                )
            }
            dao.upsertAttendances(entities)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
