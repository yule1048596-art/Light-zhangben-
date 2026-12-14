package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val YEAR_MONTH_REGEX = Regex("^[0-9]{4}-[0-9]{2}$")
private val COLOR_HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

class LedgerExtendedRepository(
    private val baseRepo: LedgerRepository,
) {
    private val db get() = baseRepo.db

    // ---- Observe Streams ----

    fun observeCategoryBudgets(userId: String): Flow<List<CategoryBudgetRecord>> =
        observeUserSubcollection(userId, "category_budgets", CategoryBudgetRecord::class.java)

    fun observeCustomCategories(userId: String): Flow<List<CustomCategoryRecord>> =
        observeUserSubcollection(userId, "custom_categories", CustomCategoryRecord::class.java)

    fun observeAccounts(userId: String): Flow<List<AccountRecord>> =
        observeUserSubcollection(userId, "accounts", AccountRecord::class.java)

    fun observeRecurringRules(userId: String): Flow<List<RecurringRuleRecord>> =
        observeUserSubcollection(userId, "recurring_rules", RecurringRuleRecord::class.java)

    private fun <T> observeUserSubcollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>,
    ): Flow<List<T>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/$collectionName"
        emitAll(
            db.collection("users").document(userId).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && baseRepo.currentUidOrNull() == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // ---- Category Budgets ----

    suspend fun saveCategoryBudget(
        yearMonth: String,
        categoryId: String,
        limitCents: Long,
    ): Result<Unit> {
        val sanitizedCat = categoryId.trim().take(40)
        val docId = "${yearMonth}_${sanitizedCat}"
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/category_budgets/$docId"
        return try {
            val uid = baseRepo.requireUserId()
            require(YEAR_MONTH_REGEX.matches(yearMonth)) { "月份格式不正确" }
            require(sanitizedCat.isNotEmpty() && Regex("^[a-zA-Z0-9_\\-]+$").matches(sanitizedCat)) {
                "分类标识无效"
            }
            require(limitCents in 1L..100_000_000_000L) { "预算金额必须大于 0" }

            val docRef = db.collection("users").document(uid)
                .collection("category_budgets").document(docId)
            docPath = docRef.path

            val snap = docRef.get().await()
            if (snap.exists()) {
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
                        "categoryId" to sanitizedCat,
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

    suspend fun deleteCategoryBudget(docId: String): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/category_budgets/$docId"
        return try {
            val uid = baseRepo.requireUserId()
            require(docId.isNotBlank()) { "预算 ID 不能为空" }
            val docRef = db.collection("users").document(uid)
                .collection("category_budgets").document(docId)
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

    // ---- Custom Categories ----

    suspend fun saveCustomCategory(
        existingId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String,
    ): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/custom_categories"
        return try {
            val uid = baseRepo.requireUserId()
            val sanitizedName = name.trim().take(20)
            val sanitizedIcon = iconKey.trim().ifEmpty { "coffee" }.take(32)
            val sanitizedColor = if (COLOR_HEX_REGEX.matches(colorHex)) colorHex else "#145A4A"
            require(sanitizedName.isNotEmpty()) { "请输入分类名称" }
            require(type == TransactionType.EXPENSE || type == TransactionType.INCOME) { "分类仅支持支出或收入" }

            val col = db.collection("users").document(uid).collection("custom_categories")
            if (existingId.isNullOrBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to sanitizedName,
                        "type" to type.name,
                        "iconKey" to sanitizedIcon,
                        "colorHex" to sanitizedColor,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val docRef = col.document(existingId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "name" to sanitizedName,
                        "iconKey" to sanitizedIcon,
                        "colorHex" to sanitizedColor,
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

    suspend fun deleteCustomCategory(categoryId: String): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/custom_categories/$categoryId"
        return try {
            val uid = baseRepo.requireUserId()
            require(categoryId.isNotBlank()) { "分类 ID 不能为空" }
            val docRef = db.collection("users").document(uid)
                .collection("custom_categories").document(categoryId)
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

    // ---- Accounts ----

    suspend fun saveAccount(
        existingDocId: String?,
        name: String,
        accountType: AccountType,
        initialBalanceCents: Long,
        colorHex: String,
    ): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/accounts"
        return try {
            val uid = baseRepo.requireUserId()
            val sanitizedName = name.trim().take(30)
            val sanitizedColor = if (COLOR_HEX_REGEX.matches(colorHex)) colorHex else "#145A4A"
            require(sanitizedName.isNotEmpty()) { "请输入账户名称" }
            require(initialBalanceCents in -100_000_000_000L..100_000_000_000L) { "余额超出范围" }

            val col = db.collection("users").document(uid).collection("accounts")
            val docRef = if (existingDocId.isNullOrBlank()) col.document() else col.document(existingDocId)
            docPath = docRef.path

            val exists = if (existingDocId.isNullOrBlank()) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "name" to sanitizedName,
                        "accountType" to accountType.name,
                        "initialBalanceCents" to initialBalanceCents,
                        "colorHex" to sanitizedColor,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to sanitizedName,
                        "accountType" to accountType.name,
                        "initialBalanceCents" to initialBalanceCents,
                        "colorHex" to sanitizedColor,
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

    suspend fun deleteAccount(accountId: String): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/accounts/$accountId"
        return try {
            val uid = baseRepo.requireUserId()
            require(accountId.isNotBlank()) { "账户 ID 不能为空" }
            val docRef = db.collection("users").document(uid)
                .collection("accounts").document(accountId)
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

    // ---- Recurring Rules ----

    suspend fun saveRecurringRule(
        existingId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        accountName: String,
        note: String,
        frequency: RecurringFrequency,
        dayOfPeriod: Int,
        active: Boolean,
        lastPostedPeriod: String = "",
    ): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/recurring_rules"
        return try {
            val uid = baseRepo.requireUserId()
            val sanitizedTitle = title.trim().take(40)
            val sanitizedCat = categoryId.trim().take(40)
            val sanitizedAccount = accountName.trim().ifEmpty { "银行卡" }.take(30)
            val sanitizedNote = note.trim().take(120)
            val clampedDay = when (frequency) {
                RecurringFrequency.MONTHLY -> dayOfPeriod.coerceIn(1, 31).toLong()
                RecurringFrequency.WEEKLY -> dayOfPeriod.coerceIn(1, 7).toLong()
            }
            require(sanitizedTitle.isNotEmpty()) { "请输入固定账单名称" }
            require(type == TransactionType.EXPENSE || type == TransactionType.INCOME) { "周期账单仅支持支出或收入" }
            require(amountCents in 1L..100_000_000_000L) { "金额必须大于 0" }
            require(sanitizedCat.isNotEmpty()) { "请选择分类" }

            val col = db.collection("users").document(uid).collection("recurring_rules")
            if (existingId.isNullOrBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to sanitizedTitle,
                        "type" to type.name,
                        "amountCents" to amountCents,
                        "categoryId" to sanitizedCat,
                        "accountName" to sanitizedAccount,
                        "note" to sanitizedNote,
                        "frequency" to frequency.name,
                        "dayOfPeriod" to clampedDay,
                        "active" to active,
                        "lastPostedPeriod" to lastPostedPeriod.take(16),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val docRef = col.document(existingId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "title" to sanitizedTitle,
                        "type" to type.name,
                        "amountCents" to amountCents,
                        "categoryId" to sanitizedCat,
                        "accountName" to sanitizedAccount,
                        "note" to sanitizedNote,
                        "frequency" to frequency.name,
                        "dayOfPeriod" to clampedDay,
                        "active" to active,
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

    suspend fun setRecurringRuleActive(ruleId: String, active: Boolean): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/recurring_rules/$ruleId"
        return try {
            val uid = baseRepo.requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("recurring_rules").document(ruleId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markRecurringRulePosted(ruleId: String, periodKey: String): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/recurring_rules/$ruleId"
        return try {
            val uid = baseRepo.requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("recurring_rules").document(ruleId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "lastPostedPeriod" to periodKey.take(16),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecurringRule(ruleId: String): Result<Unit> {
        var docPath = "users/${baseRepo.currentUidOrNull() ?: "unauthenticated"}/recurring_rules/$ruleId"
        return try {
            val uid = baseRepo.requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("recurring_rules").document(ruleId)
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
