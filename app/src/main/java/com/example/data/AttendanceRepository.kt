package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.Student
import com.example.util.ImportedStudentRow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AttendanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("ابتدا باید با حساب گوگل وارد شوید.")
    }

    private fun studentsCollection(uid: String) =
        db.collection("users").document(uid).collection("students")

    private fun attendanceCollection(uid: String) =
        db.collection("users").document(uid).collection("attendance")

    fun observeStudents(userId: String): Flow<List<Student>> = flow {
        val path = "users/$userId/students"
        emitAll(
            studentsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Student::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<Student> { it.grade }.thenBy { it.className }.thenBy { it.lastName }.thenBy { it.firstName })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllAttendance(userId: String): Flow<List<AttendanceRecord>> = flow {
        val path = "users/$userId/attendance"
        emitAll(
            attendanceCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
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

        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students"
        return try {
            require(cleanFirst.isNotEmpty() && cleanLast.isNotEmpty()) {
                "نام و نام خانوادگی نمی‌تواند خالی باشد."
            }
            require(cleanGrade.isNotEmpty() && cleanClass.isNotEmpty()) {
                "پایه و کلاس نمی‌تواند خالی باشد."
            }
            val uid = requireUserId()
            val newId = "st_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val docRef = studentsCollection(uid).document(newId)
            path = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "firstName" to cleanFirst,
                "lastName" to cleanLast,
                "grade" to cleanGrade,
                "className" to cleanClass,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun importStudentsBatch(
        rows: List<ImportedStudentRow>,
        replaceExisting: Boolean,
        existingStudents: List<Student>
    ): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students"
        return try {
            val uid = requireUserId()
            require(rows.isNotEmpty()) { "فهرست دانش‌آموزان خالی است." }

            // Firestore WriteBatch supports up to 500 ops; chunk safely at 400
            if (replaceExisting && existingStudents.isNotEmpty()) {
                existingStudents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { st ->
                        batch.delete(studentsCollection(uid).document(st.id))
                    }
                    batch.commit().await()
                }
            }

            var addedCount = 0
            rows.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val cleanFirst = row.firstName.trim().take(80)
                    val cleanLast = row.lastName.trim().take(80)
                    val cleanGrade = row.grade.trim().ifBlank { "نامشخص" }.take(50)
                    val cleanClass = row.className.trim().ifBlank { "عمومی" }.take(50)
                    if (cleanFirst.isNotEmpty() && cleanLast.isNotEmpty()) {
                        val newId = "st_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                        val docRef = studentsCollection(uid).document(newId)
                        path = docRef.path
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "firstName" to cleanFirst,
                                "lastName" to cleanLast,
                                "grade" to cleanGrade,
                                "className" to cleanClass,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        addedCount++
                    }
                }
                batch.commit().await()
            }
            Result.success(addedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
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
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students/$studentId"
        return try {
            require(studentId.isNotBlank()) { "شناسه دانش‌آموز نامعتبر است." }
            require(cleanFirst.isNotEmpty() && cleanLast.isNotEmpty()) {
                "نام و نام خانوادگی نمی‌تواند خالی باشد."
            }
            require(cleanGrade.isNotEmpty() && cleanClass.isNotEmpty()) {
                "پایه و کلاس نمی‌تواند خالی باشد."
            }
            val uid = requireUserId()
            val docRef = studentsCollection(uid).document(studentId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "firstName" to cleanFirst,
                    "lastName" to cleanLast,
                    "grade" to cleanGrade,
                    "className" to cleanClass,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(
        studentId: String,
        relatedAttendanceIds: List<String>
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students/$studentId"
        return try {
            require(studentId.isNotBlank()) { "شناسه دانش‌آموز نامعتبر است." }
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(studentsCollection(uid).document(studentId))
            relatedAttendanceIds.take(390).forEach { recId ->
                batch.delete(attendanceCollection(uid).document(recId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun setAttendanceRecord(
        studentId: String,
        dateKey: String,
        p1: AttendanceStatus,
        p2: AttendanceStatus,
        p3: AttendanceStatus,
        p4: AttendanceStatus,
        existingRecord: AttendanceRecord?
    ): Result<Unit> {
        val recordId = "${dateKey}_${studentId}"
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendance/$recordId"
        return try {
            require(studentId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "شناسه دانش‌آموز نامعتبر است." }
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "فرمت تاریخ نامعتبر است." }
            val uid = requireUserId()
            val docRef = attendanceCollection(uid).document(recordId)
            path = docRef.path

            if (existingRecord != null && existingRecord.createdAt != null) {
                docRef.update(
                    mapOf(
                        "p1" to p1.name,
                        "p2" to p2.name,
                        "p3" to p3.name,
                        "p4" to p4.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "studentId" to studentId,
                        "dateKey" to dateKey,
                        "p1" to p1.name,
                        "p2" to p2.name,
                        "p3" to p3.name,
                        "p4" to p4.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markStudentsForDayBatch(
        students: List<Student>,
        dateKey: String,
        targetStatus: AttendanceStatus,
        existingRecordsByStudentId: Map<String, AttendanceRecord>
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendance"
        return try {
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "فرمت تاریخ نامعتبر است." }
            val uid = requireUserId()
            students.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { student ->
                    val recordId = "${dateKey}_${student.id}"
                    val docRef = attendanceCollection(uid).document(recordId)
                    path = docRef.path
                    val existing = existingRecordsByStudentId[student.id]
                    if (existing != null && existing.createdAt != null) {
                        batch.update(
                            docRef,
                            mapOf(
                                "p1" to targetStatus.name,
                                "p2" to targetStatus.name,
                                "p3" to targetStatus.name,
                                "p4" to targetStatus.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "studentId" to student.id,
                                "dateKey" to dateKey,
                                "p1" to targetStatus.name,
                                "p2" to targetStatus.name,
                                "p3" to targetStatus.name,
                                "p4" to targetStatus.name,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
