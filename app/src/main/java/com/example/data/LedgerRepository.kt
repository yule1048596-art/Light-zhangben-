package com.example.data

import android.content.Context
import com.example.R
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

class LedgerRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    internal fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("请先使用 Google 账号登录")
        }
        return uid
    }

    internal fun currentUidOrNull(): String? = auth.currentUser?.uid

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/transactions"
        emitAll(
            db.collection("users").document(userId).collection("transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TransactionRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<TransactionRecord> { it.occurredAtMillis }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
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

    fun observeBudgets(userId: String): Flow<List<MonthlyBudgetRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/budgets"
        emitAll(
            db.collection("users").document(userId).collection("budgets")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MonthlyBudgetRecord::class.java,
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

    suspend fun addTransaction(
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        note: String,
        accountName: String,
        occurredAtMillis: Long,
        toAccountName: String? = null,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            val sanitizedNote = note.trim().take(120)
            val sanitizedAccount = accountName.trim().ifEmpty { "微信支付" }.take(30)
            val sanitizedToAccount = toAccountName?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
            val sanitizedCategory = if (type == TransactionType.TRANSFER) "transfer" else categoryId.trim().take(40)
            val clampedMillis = occurredAtMillis.coerceIn(946_684_800_000L, 4_102_444_800_000L)
            val yearMonth = LedgerDateUtils.yearMonthFromMillis(clampedMillis)

            require(amountCents in 1L..100_000_000_000L) { "金额必须大于 0" }
            require(sanitizedCategory.isNotEmpty()) { "请选择有效分类" }
            if (type == TransactionType.TRANSFER) {
                require(!sanitizedToAccount.isNullOrEmpty() && sanitizedToAccount != sanitizedAccount) {
                    "转出与转入账户不能相同"
                }
            }

            val docRef = db.collection("users").document(uid)
                .collection("transactions").document()
            docPath = docRef.path

            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("type", type.name)
                put("amountCents", amountCents)
                put("categoryId", sanitizedCategory)
                put("note", sanitizedNote)
                put("accountName", sanitizedAccount)
                if (sanitizedToAccount != null) {
                    put("toAccountName", sanitizedToAccount)
                }
                put("occurredAtMillis", clampedMillis)
                put("yearMonth", yearMonth)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(
        transactionId: String,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        note: String,
        accountName: String,
        occurredAtMillis: Long,
        toAccountName: String? = null,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$transactionId"
        return try {
            val uid = requireUserId()
            require(transactionId.isNotBlank()) { "账单 ID 不能为空" }
            val sanitizedNote = note.trim().take(120)
            val sanitizedAccount = accountName.trim().ifEmpty { "微信支付" }.take(30)
            val sanitizedToAccount = toAccountName?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
            val sanitizedCategory = if (type == TransactionType.TRANSFER) "transfer" else categoryId.trim().take(40)
            val clampedMillis = occurredAtMillis.coerceIn(946_684_800_000L, 4_102_444_800_000L)
            val yearMonth = LedgerDateUtils.yearMonthFromMillis(clampedMillis)

            require(amountCents in 1L..100_000_000_000L) { "金额必须大于 0" }
            require(sanitizedCategory.isNotEmpty()) { "请选择有效分类" }
            if (type == TransactionType.TRANSFER) {
                require(!sanitizedToAccount.isNullOrEmpty() && sanitizedToAccount != sanitizedAccount) {
                    "转出与转入账户不能相同"
                }
            }

            val docRef = db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
            docPath = docRef.path

            val updates = buildMap<String, Any> {
                put("type", type.name)
                put("amountCents", amountCents)
                put("categoryId", sanitizedCategory)
                put("note", sanitizedNote)
                put("accountName", sanitizedAccount)
                if (type == TransactionType.TRANSFER && sanitizedToAccount != null) {
                    put("toAccountName", sanitizedToAccount)
                } else {
                    put("toAccountName", FieldValue.delete())
                }
                put("occurredAtMillis", clampedMillis)
                put("yearMonth", yearMonth)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(transactionId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$transactionId"
        return try {
            val uid = requireUserId()
            require(transactionId.isNotBlank()) { "账单 ID 不能为空" }
            val docRef = db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveMonthlyBudget(yearMonth: String, limitCents: Long): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budgets/$yearMonth"
        return try {
            val uid = requireUserId()
            require(Regex("^[0-9]{4}-[0-9]{2}$").matches(yearMonth)) { "月份格式不正确" }
            require(limitCents in 1L..100_000_000_000L) { "预算金额必须大于 0" }

            val docRef = db.collection("users").document(uid)
                .collection("budgets").document(yearMonth)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "limitCents" to limitCents,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "yearMonth" to yearMonth,
                        "limitCents" to limitCents,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMonthlyBudget(yearMonth: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budgets/$yearMonth"
        return try {
            val uid = requireUserId()
            require(Regex("^[0-9]{4}-[0-9]{2}$").matches(yearMonth)) { "月份格式不正确" }
            val docRef = db.collection("users").document(uid)
                .collection("budgets").document(yearMonth)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
