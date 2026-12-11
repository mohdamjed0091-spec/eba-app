package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.math.roundToLong

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        getConfiguredFirestore(context)
    )

    companion object {
        fun getConfiguredFirestore(context: Context): FirebaseFirestore {
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(databaseId)
            try {
                instance.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                            .build()
                    )
                    .build()
            } catch (_: IllegalStateException) {
                // Firestore instance was already initialized with settings; safe to reuse.
            }
            return instance
        }
    }

    private fun Throwable.isOfflineFirestoreError(): Boolean {
        val fsError = generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError?.code == FirebaseFirestoreException.Code.UNAVAILABLE) return true
        val msg = (fsError?.message ?: message).orEmpty()
        return msg.contains("offline", ignoreCase = true) ||
            msg.contains("unavailable", ignoreCase = true)
    }

    private suspend fun Query.getDefaultOrCache(): QuerySnapshot {
        return try {
            get(Source.DEFAULT).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isOfflineFirestoreError()) {
                get(Source.CACHE).await()
            } else {
                throw e
            }
        }
    }

    private suspend fun DocumentReference.getCacheFirstOrNull(): DocumentSnapshot? {
        return try {
            get(Source.CACHE).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Commits a Firestore WriteBatch so that:
     * - Online: waits for server acknowledgment (throws immediately on rule/validation errors).
     * - Offline / flaky mobile network: Firestore persists the batch immediately to local disk
     *   cache and updates UI listeners right away, then syncs automatically once internet returns
     *   without leaving buttons stuck spinning forever.
     */
    private suspend fun WriteBatch.commitOfflineSafe() {
        val task = commit()
        withTimeoutOrNull(3_500L) {
            task.await()
        }
    }

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user write." }
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeSettings(userId: String): Flow<ShopSettings> = flow {
        val path = "users/$userId/settings/shop"
        emitAll(
            userDoc(userId).collection("settings").document("shop")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        ShopSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: ShopSettings(userId = userId)
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeCategories(userId: String): Flow<List<ShopCategory>> = flow {
        val path = "users/$userId/categories"
        emitAll(
            userDoc(userId).collection("categories")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ShopCategory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ShopCategory> { it.sortOrder }
                            .thenBy { it.label.lowercase() }
                    )
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeExpenseCategories(userId: String): Flow<List<ExpenseCategoryItem>> = flow {
        val path = "users/$userId/expense_categories"
        emitAll(
            userDoc(userId).collection("expense_categories")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExpenseCategoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ExpenseCategoryItem> { it.sortOrder }
                            .thenBy { it.label.lowercase() }
                    )
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeProducts(userId: String): Flow<List<Product>> = flow {
        val path = "users/$userId/products"
        emitAll(
            userDoc(userId).collection("products")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Product::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeSales(userId: String): Flow<List<SaleRecord>> = flow {
        val path = "users/$userId/sales"
        emitAll(
            userDoc(userId).collection("sales")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SaleRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeExpenses(userId: String): Flow<List<ExpenseRecord>> = flow {
        val path = "users/$userId/expenses"
        emitAll(
            userDoc(userId).collection("expenses")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExpenseRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<ExpenseRecord> { it.expenseDate }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeStockTrips(userId: String): Flow<List<StockTrip>> = flow {
        val path = "users/$userId/stock_trips"
        emitAll(
            userDoc(userId).collection("stock_trips")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StockTrip::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.tripDate }
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeTripItems(userId: String, tripId: String): Flow<List<StockTripItem>> = flow {
        val path = "users/$userId/stock_trips/$tripId/items"
        emitAll(
            userDoc(userId).collection("stock_trips").document(tripId).collection("items")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StockTripItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeActivityLogs(userId: String): Flow<List<ActivityLog>> = flow {
        val path = "users/$userId/activity_logs"
        emitAll(
            userDoc(userId).collection("activity_logs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ActivityLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeCustomerRequests(userId: String): Flow<List<CustomerRequest>> = flow {
        val path = "users/$userId/customer_requests"
        emitAll(
            userDoc(userId).collection("customer_requests")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomerRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<CustomerRequest> { it.askCount }
                            .thenByDescending { it.updatedAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeCashClosings(userId: String): Flow<List<DailyCashClosing>> = flow {
        val path = "users/$userId/cash_closings"
        emitAll(
            userDoc(userId).collection("cash_closings")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DailyCashClosing::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.closingDate }
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(userId, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun resolveSalePaymentSplit(
        paymentMode: PaymentMode,
        totalRevenue: Long,
        cashAmount: Long?,
        upiAmount: Long?
    ): Triple<PaymentMode, Long, Long> {
        val total = totalRevenue.coerceIn(0L, 100_000_000L)
        return when (paymentMode) {
            PaymentMode.CASH -> Triple(PaymentMode.CASH, total, 0L)
            PaymentMode.UPI -> Triple(PaymentMode.UPI, 0L, total)
            PaymentMode.SPLIT -> {
                val c = (cashAmount ?: 0L).coerceIn(0L, total)
                val u = if (upiAmount != null && c + upiAmount == total) {
                    upiAmount.coerceIn(0L, total)
                } else {
                    (total - c).coerceIn(0L, total)
                }
                when {
                    c == total -> Triple(PaymentMode.CASH, total, 0L)
                    u == total -> Triple(PaymentMode.UPI, 0L, total)
                    else -> Triple(PaymentMode.SPLIT, c, u)
                }
            }
        }
    }

    private fun resolveExpensePaymentSplit(
        paymentMode: ExpensePaymentMode,
        totalAmount: Long,
        cashAmount: Long?,
        upiAmount: Long?
    ): Triple<ExpensePaymentMode, Long, Long> {
        val total = totalAmount.coerceIn(1L, 100_000_000L)
        return when (paymentMode) {
            ExpensePaymentMode.CASH -> Triple(ExpensePaymentMode.CASH, total, 0L)
            ExpensePaymentMode.UPI -> Triple(ExpensePaymentMode.UPI, 0L, total)
            ExpensePaymentMode.SPLIT -> {
                val c = (cashAmount ?: 0L).coerceIn(0L, total)
                val u = if (upiAmount != null && c + upiAmount == total) {
                    upiAmount.coerceIn(0L, total)
                } else {
                    (total - c).coerceIn(0L, total)
                }
                when {
                    c == total -> Triple(ExpensePaymentMode.CASH, total, 0L)
                    u == total -> Triple(ExpensePaymentMode.UPI, 0L, total)
                    else -> Triple(ExpensePaymentMode.SPLIT, c, u)
                }
            }
        }
    }

    private fun appendActivityLog(
        batch: com.google.firebase.firestore.WriteBatch,
        uid: String,
        actorName: String,
        actionType: String,
        title: String,
        details: String,
        amountDisplay: String,
        now: Any
    ) {
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val logRef = userDoc(uid).collection("activity_logs").document(logId)
        batch.set(
            logRef,
            mapOf(
                "userId" to uid,
                "actorName" to StaffMembers.normalize(actorName).take(60),
                "actionType" to actionType,
                "title" to title.trim().ifEmpty { "Shop activity" }.take(140),
                "details" to details.trim().take(240),
                "amountDisplay" to amountDisplay.trim().take(40),
                "createdAt" to now,
                "updatedAt" to now
            )
        )
    }

    private fun logStreamErrorIfSignedIn(
        uid: String,
        error: Throwable,
        op: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: error
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    suspend fun ensureInitialSeed(userId: String): Result<Unit> {
        val settingsPath = "users/$userId/settings/shop"
        return try {
            val uid = requireUserId(userId)
            val settingsRef = userDoc(uid).collection("settings").document("shop")
            val activeTripRef = userDoc(uid).collection("stock_trips").document("trip_current")

            // Fast path: if settings & active trip are already in local persistent cache and seeded,
            // skip all network .get() reads so cold start works seamlessly offline and online.
            val cachedSettings = settingsRef.getCacheFirstOrNull()
            if (cachedSettings != null &&
                cachedSettings.exists() &&
                cachedSettings.getBoolean("categoriesSeeded") == true &&
                cachedSettings.getBoolean("expenseCategoriesSeeded") == true
            ) {
                val cachedTrip = activeTripRef.getCacheFirstOrNull()
                if (cachedTrip != null && cachedTrip.exists()) {
                    return Result.success(Unit)
                }
            }

            // Try server/default lookup; if the device is currently offline, return silently without
            // throwing "Failed to get document because the client is offline" and without touching data.
            val existingSnap = try {
                settingsRef.get(Source.DEFAULT).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.isOfflineFirestoreError()) {
                    return Result.success(Unit)
                }
                throw e
            }

            if (!existingSnap.exists()) {
                // Only seed a brand-new account when confirmed from server (never overwrite while offline)
                if (existingSnap.metadata.isFromCache) {
                    return Result.success(Unit)
                }
                val now = FieldValue.serverTimestamp()
                val batch = db.batch()
                batch.set(
                    settingsRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to BrandDefaults.SHOP_DISPLAY_NAME,
                        "logoUrl" to BrandDefaults.LOGO_URL,
                        "wordmarkUrl" to BrandDefaults.WORDMARK_URL,
                        "logoShape" to "circle",
                        "logoZoom" to 1.0,
                        "logoPanX" to 0.0,
                        "logoPanY" to 0.0,
                        "logoBase64" to "",
                        "seeded" to true,
                        "categoriesSeeded" to true,
                        "expenseCategoriesSeeded" to true,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                ProductCategoryKeys.DEFAULT_SEEDS.forEach { seed ->
                    batch.set(
                        userDoc(uid).collection("categories").document(seed.docId),
                        mapOf(
                            "userId" to uid,
                            "key" to seed.key,
                            "label" to seed.label,
                            "sortOrder" to seed.sortOrder,
                            "createdAt" to now,
                            "updatedAt" to now
                        )
                    )
                }
                ExpenseCategoryKeys.DEFAULT_SEEDS.forEach { seed ->
                    batch.set(
                        userDoc(uid).collection("expense_categories").document(seed.docId),
                        mapOf(
                            "userId" to uid,
                            "key" to seed.key,
                            "label" to seed.label,
                            "sortOrder" to seed.sortOrder,
                            "createdAt" to now,
                            "updatedAt" to now
                        )
                    )
                }
                batch.set(
                    activeTripRef,
                    mapOf(
                        "userId" to uid,
                        "tripDate" to Formatters.todayIsoDate(),
                        "supplierNote" to "Market Trip",
                        "extraExpense" to 0L,
                        "status" to "active",
                        "summaryNote" to "",
                        "summaryTotal" to 0L,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                batch.commit().await()
                return Result.success(Unit)
            }

            // One-time migration for existing accounts: seed default product/expense categories once if never seeded yet.
            // Once seeded flags == true, user deletions of default categories are permanently respected.
            val categoriesAlreadySeeded = existingSnap.getBoolean("categoriesSeeded") == true
            val expenseCategoriesAlreadySeeded = existingSnap.getBoolean("expenseCategoriesSeeded") == true
            if (!categoriesAlreadySeeded || !expenseCategoriesAlreadySeeded) {
                val now = FieldValue.serverTimestamp()
                val batch = db.batch()
                val settingsPatch = mutableMapOf<String, Any>("updatedAt" to now)
                if (!categoriesAlreadySeeded) {
                    val existingCategories = userDoc(uid).collection("categories").getDefaultOrCache()
                    if (existingCategories.isEmpty) {
                        ProductCategoryKeys.DEFAULT_SEEDS.forEach { seed ->
                            batch.set(
                                userDoc(uid).collection("categories").document(seed.docId),
                                mapOf(
                                    "userId" to uid,
                                    "key" to seed.key,
                                    "label" to seed.label,
                                    "sortOrder" to seed.sortOrder,
                                    "createdAt" to now,
                                    "updatedAt" to now
                                )
                            )
                        }
                    }
                    settingsPatch["categoriesSeeded"] = true
                }
                if (!expenseCategoriesAlreadySeeded) {
                    val existingExpCategories = userDoc(uid).collection("expense_categories").getDefaultOrCache()
                    if (existingExpCategories.isEmpty) {
                        ExpenseCategoryKeys.DEFAULT_SEEDS.forEach { seed ->
                            batch.set(
                                userDoc(uid).collection("expense_categories").document(seed.docId),
                                mapOf(
                                    "userId" to uid,
                                    "key" to seed.key,
                                    "label" to seed.label,
                                    "sortOrder" to seed.sortOrder,
                                    "createdAt" to now,
                                    "updatedAt" to now
                                )
                            )
                        }
                    }
                    settingsPatch["expenseCategoriesSeeded"] = true
                }
                batch.update(settingsRef, settingsPatch)
                batch.commit().await()
            }

            // Ensure an active stock trip exists with ₹0 default extra expense if none exists yet
            val activeTripSnap = try {
                activeTripRef.get(Source.DEFAULT).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.isOfflineFirestoreError()) {
                    return Result.success(Unit)
                }
                throw e
            }
            if (!activeTripSnap.exists() && !activeTripSnap.metadata.isFromCache) {
                val now = FieldValue.serverTimestamp()
                activeTripRef.set(
                    mapOf(
                        "userId" to uid,
                        "tripDate" to Formatters.todayIsoDate(),
                        "supplierNote" to "Market Trip",
                        "extraExpense" to 0L,
                        "status" to "active",
                        "summaryNote" to "",
                        "summaryTotal" to 0L,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isOfflineFirestoreError()) {
                return Result.success(Unit)
            }
            handleFirestoreError(e, OperationType.WRITE, settingsPath)
            Result.failure(e)
        }
    }

    /**
     * Clears all ledger data (sales, products, expenses, stock trips + items,
     * customer requests, and activity logs) back to ₹0 while preserving the shop's
     * saved logo and store name in settings/shop.
     */
    suspend fun resetAllLedgerEntries(userId: String): Result<Unit> {
        val rootPath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val refsToDelete = mutableListOf<com.google.firebase.firestore.DocumentReference>()

            val topCollections = listOf(
                "sales",
                "expenses",
                "products",
                "customer_requests",
                "activity_logs",
                "cash_closings"
            )
            for (colName in topCollections) {
                val snap = userDoc(uid).collection(colName).getDefaultOrCache()
                snap.documents.forEach { refsToDelete.add(it.reference) }
            }

            val tripsSnap = userDoc(uid).collection("stock_trips").getDefaultOrCache()
            for (tripDoc in tripsSnap.documents) {
                val itemsSnap = tripDoc.reference.collection("items").getDefaultOrCache()
                itemsSnap.documents.forEach { refsToDelete.add(it.reference) }
                refsToDelete.add(tripDoc.reference)
            }

            // Delete in safe chunks well under Firestore's 500-op WriteBatch limit
            for (chunk in refsToDelete.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }

            // Recreate a clean empty active stock trip starting at ₹0
            val now = FieldValue.serverTimestamp()
            userDoc(uid).collection("stock_trips").document("trip_current")
                .set(
                    mapOf(
                        "userId" to uid,
                        "tripDate" to Formatters.todayIsoDate(),
                        "supplierNote" to "Market Trip",
                        "extraExpense" to 0L,
                        "status" to "active",
                        "summaryNote" to "",
                        "summaryTotal" to 0L,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
                .await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, rootPath)
            Result.failure(e)
        }
    }

    private fun normalizeIsoDate(raw: String): String {
        val trimmed = raw.trim()
        return if (Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(trimmed)) {
            trimmed
        } else {
            Formatters.todayIsoDate()
        }
    }

    suspend fun recordSale(
        userId: String,
        product: Product,
        quantity: Long,
        actorName: String,
        paymentMode: PaymentMode = PaymentMode.CASH,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        saleDate: String = Formatters.todayIsoDate(),
        deductStock: Boolean = true,
        overrideUnitSell: Long? = null,
        performedBy: String = actorName
    ): Result<Double> {
        val saleId = "sale_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/sales/$saleId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val staff = StaffMembers.normalize(performedBy)
            require(product.id.isNotBlank()) { "Product ID must not be blank" }
            val sellQty = if (deductStock) {
                quantity.coerceIn(1L, product.stock)
            } else {
                quantity.coerceIn(1L, 100_000L)
            }
            if (deductStock) {
                require(sellQty >= 1L && product.stock >= sellQty) { "Insufficient stock" }
            }

            val cleanDate = normalizeIsoDate(saleDate)
            val unitSell = (overrideUnitSell ?: product.sellPrice).coerceIn(0L, 1_000_000L)
            val exactUnitCost = product.effectiveUnitCost.coerceIn(0.0, 1_000_000.0)
            val roundedUnitCost = exactUnitCost.roundToLong().coerceIn(0L, 1_000_000L)
            val totalRevenue = (unitSell * sellQty).coerceIn(0L, 100_000_000L)
            val exactTotalProfit = Formatters.roundTo2Decimals(
                totalRevenue.toDouble() - (exactUnitCost * sellQty.toDouble())
            )
            val roundedTotalProfit = exactTotalProfit.roundToLong().coerceIn(-100_000_000L, 100_000_000L)
            val (resolvedMode, finalCash, finalUpi) = resolveSalePaymentSplit(
                paymentMode = paymentMode,
                totalRevenue = totalRevenue,
                cashAmount = cashAmount,
                upiAmount = upiAmount
            )
            val paymentSummary = when (resolvedMode) {
                PaymentMode.CASH -> "Cash"
                PaymentMode.UPI -> "UPI (Bank)"
                PaymentMode.SPLIT -> "Split (Cash ${Formatters.formatInr(finalCash)} + UPI ${Formatters.formatInr(finalUpi)})"
            }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            if (deductStock) {
                val newStock = (product.stock - sellQty).coerceAtLeast(0L)
                val newSoldMonth = (product.soldMonthCount + sellQty).coerceAtMost(1_000_000L)
                val prodRef = userDoc(uid).collection("products").document(product.id)
                batch.update(
                    prodRef,
                    mapOf(
                        "stock" to newStock,
                        "soldMonthCount" to newSoldMonth,
                        "updatedAt" to now
                    )
                )
            }
            val saleRef = userDoc(uid).collection("sales").document(saleId)
            batch.set(
                saleRef,
                mapOf(
                    "userId" to uid,
                    "productId" to product.id,
                    "productName" to product.name.take(120),
                    "quantity" to sellQty,
                    "unitCost" to roundedUnitCost,
                    "unitCostExact" to exactUnitCost,
                    "unitSell" to unitSell,
                    "totalRevenue" to totalRevenue,
                    "totalProfit" to roundedTotalProfit,
                    "saleDate" to cleanDate,
                    "performedBy" to staff,
                    "paymentMode" to resolvedMode.key,
                    "cashAmount" to finalCash,
                    "upiAmount" to finalUpi,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val datePrefix = if (cleanDate != Formatters.todayIsoDate()) "[${Formatters.formatShortDate(cleanDate)}] " else ""
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.SALE,
                title = "${datePrefix}Sold ${sellQty}× ${product.name}",
                details = "$paymentSummary • Revenue ${Formatters.formatInr(totalRevenue)} • Profit ${Formatters.formatSignedInrDecimal(exactTotalProfit)}",
                amountDisplay = "+${Formatters.formatInr(totalRevenue)}",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(exactTotalProfit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordCustomSale(
        userId: String,
        productName: String,
        quantity: Long,
        unitCostExact: Double,
        unitSell: Long,
        saleDate: String,
        performedBy: String,
        actorName: String,
        paymentMode: PaymentMode = PaymentMode.CASH,
        cashAmount: Long? = null,
        upiAmount: Long? = null
    ): Result<Double> {
        val saleId = "sale_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/sales/$saleId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val staff = StaffMembers.normalize(performedBy)
            val cleanName = productName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Item name cannot be empty" }
            val cleanQty = quantity.coerceIn(1L, 100_000L)
            val cleanSell = unitSell.coerceIn(0L, 1_000_000L)
            val cleanExactCost = Formatters.roundTo2Decimals(unitCostExact.coerceIn(0.0, 1_000_000.0))
            val roundedCost = cleanExactCost.roundToLong().coerceIn(0L, 1_000_000L)
            val cleanDate = normalizeIsoDate(saleDate)
            val totalRevenue = (cleanSell * cleanQty).coerceIn(0L, 100_000_000L)
            val exactProfit = Formatters.roundTo2Decimals(
                totalRevenue.toDouble() - (cleanExactCost * cleanQty.toDouble())
            )
            val roundedProfit = exactProfit.roundToLong().coerceIn(-100_000_000L, 100_000_000L)
            val (resolvedMode, finalCash, finalUpi) = resolveSalePaymentSplit(
                paymentMode = paymentMode,
                totalRevenue = totalRevenue,
                cashAmount = cashAmount,
                upiAmount = upiAmount
            )
            val paymentSummary = when (resolvedMode) {
                PaymentMode.CASH -> "Cash"
                PaymentMode.UPI -> "UPI (Bank)"
                PaymentMode.SPLIT -> "Split (Cash ${Formatters.formatInr(finalCash)} + UPI ${Formatters.formatInr(finalUpi)})"
            }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("sales").document(saleId),
                mapOf(
                    "userId" to uid,
                    "productId" to "custom_sale",
                    "productName" to cleanName,
                    "quantity" to cleanQty,
                    "unitCost" to roundedCost,
                    "unitCostExact" to cleanExactCost,
                    "unitSell" to cleanSell,
                    "totalRevenue" to totalRevenue,
                    "totalProfit" to roundedProfit,
                    "saleDate" to cleanDate,
                    "performedBy" to staff,
                    "paymentMode" to resolvedMode.key,
                    "cashAmount" to finalCash,
                    "upiAmount" to finalUpi,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val datePrefix = if (cleanDate != Formatters.todayIsoDate()) "[${Formatters.formatShortDate(cleanDate)}] " else ""
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.SALE,
                title = "${datePrefix}Added sale: ${cleanQty}× $cleanName",
                details = "$paymentSummary • Revenue ${Formatters.formatInr(totalRevenue)} • Profit ${Formatters.formatSignedInrDecimal(exactProfit)}",
                amountDisplay = "+${Formatters.formatInr(totalRevenue)}",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(exactProfit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordDayTotalSale(
        userId: String,
        saleDate: String,
        cashAmount: Long,
        upiAmount: Long,
        estimatedProfit: Long?,
        label: String,
        performedBy: String,
        actorName: String
    ): Result<Double> {
        val saleId = "sale_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/sales/$saleId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val staff = StaffMembers.normalize(performedBy)
            val cleanDate = normalizeIsoDate(saleDate)
            val cleanCash = cashAmount.coerceIn(0L, 100_000_000L)
            val cleanUpi = upiAmount.coerceIn(0L, 100_000_000L)
            val totalRevenue = (cleanCash + cleanUpi).coerceIn(0L, 100_000_000L)
            require(totalRevenue > 0L) { "Enter Cash or Bank/UPI amount above ₹0" }
            val cleanLabel = label.trim().ifEmpty { "Day Total Sale" }.take(120)

            val resolvedMode = when {
                cleanCash > 0L && cleanUpi > 0L -> PaymentMode.SPLIT
                cleanUpi > 0L -> PaymentMode.UPI
                else -> PaymentMode.CASH
            }
            val cleanProfit = (estimatedProfit ?: 0L).coerceIn(-100_000_000L, totalRevenue)
            val unitCost = (totalRevenue - cleanProfit).coerceIn(0L, 100_000_000L)
            val paymentSummary = when (resolvedMode) {
                PaymentMode.CASH -> "Cash ${Formatters.formatInr(cleanCash)}"
                PaymentMode.UPI -> "UPI / Bank ${Formatters.formatInr(cleanUpi)}"
                PaymentMode.SPLIT -> "Cash ${Formatters.formatInr(cleanCash)} + UPI ${Formatters.formatInr(cleanUpi)}"
            }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("sales").document(saleId),
                mapOf(
                    "userId" to uid,
                    "productId" to SpecialSaleIds.DAY_TOTAL_SALE,
                    "productName" to cleanLabel,
                    "quantity" to 1L,
                    "unitCost" to unitCost,
                    "unitCostExact" to unitCost.toDouble(),
                    "unitSell" to totalRevenue,
                    "totalRevenue" to totalRevenue,
                    "totalProfit" to cleanProfit,
                    "saleDate" to cleanDate,
                    "performedBy" to staff,
                    "paymentMode" to resolvedMode.key,
                    "cashAmount" to cleanCash,
                    "upiAmount" to cleanUpi,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val datePrefix = if (cleanDate != Formatters.todayIsoDate()) "[${Formatters.formatShortDate(cleanDate)}] " else ""
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.SALE,
                title = "${datePrefix}$cleanLabel",
                details = "$paymentSummary • Est. Profit ${Formatters.formatSignedInr(cleanProfit)} • Staff: $staff",
                amountDisplay = "+${Formatters.formatInr(totalRevenue)}",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(cleanProfit.toDouble())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addProduct(
        userId: String,
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        openingStock: Long,
        existingCount: Int,
        actorName: String,
        isPack: Boolean = false,
        unitsPerPack: Long = 1L,
        packCostPrice: Long = 0L
    ): Result<Unit> {
        val prodId = "prod_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/products/$prodId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Product name cannot be empty" }
            val cleanUnitsPerPack = if (isPack) unitsPerPack.coerceIn(2L, 100_000L) else 1L
            val cleanPackCost = if (isPack) packCostPrice.coerceIn(1L, 10_000_000L) else 0L
            val exactUnitCost = if (isPack) {
                Formatters.roundTo2Decimals(cleanPackCost.toDouble() / cleanUnitsPerPack.toDouble())
            } else {
                costPrice.coerceIn(0L, 1_000_000L).toDouble()
            }
            val cleanCost = exactUnitCost.roundToLong().coerceIn(0L, 1_000_000L)
            val cleanSell = sellPrice.coerceIn(1L, 1_000_000L)
            val cleanStock = openingStock.coerceIn(0L, 1_000_000L)
            val catKey = ProductCategoryKeys.normalizeCategoryKey(categoryKey)
            val sku = "EBA-NEW-${existingCount + 1}"
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("products").document(prodId),
                mapOf(
                    "userId" to uid,
                    "sku" to sku,
                    "name" to cleanName,
                    "category" to catKey,
                    "costPrice" to cleanCost,
                    "sellPrice" to cleanSell,
                    "stock" to cleanStock,
                    "soldMonthCount" to 0L,
                    "isPack" to isPack,
                    "unitsPerPack" to cleanUnitsPerPack,
                    "packCostPrice" to cleanPackCost,
                    "unitCostExact" to exactUnitCost,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val costDetail = if (isPack) {
                "Box ${Formatters.formatInr(cleanPackCost)} / $cleanUnitsPerPack pcs (${Formatters.formatInrDecimal(exactUnitCost)}/pc) • Sell ${Formatters.formatInr(cleanSell)}"
            } else {
                "$sku • Cost ${Formatters.formatInr(cleanCost)} / Sell ${Formatters.formatInr(cleanSell)}"
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.PRODUCT_ADD,
                title = "Added SKU: $cleanName",
                details = costDetail,
                amountDisplay = "+$cleanStock pcs",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun quickRestock(
        userId: String,
        product: Product,
        delta: Long = 10L,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/products/${product.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(product.id.isNotBlank()) { "Product ID must not be blank" }
            val updatedStock = (product.stock + delta).coerceIn(0L, 1_000_000L)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("products").document(product.id),
                mapOf(
                    "stock" to updatedStock,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.RESTOCK,
                title = "Quick restocked ${product.name}",
                details = "Stock ${product.stock} → $updatedStock (${product.sku})",
                amountDisplay = "+$delta units",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordExpense(
        userId: String,
        title: String,
        categoryKey: String,
        amount: Long,
        actorName: String,
        paymentMode: ExpensePaymentMode = ExpensePaymentMode.CASH,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        expenseDate: String = Formatters.todayIsoDate()
    ): Result<Unit> {
        val expId = "exp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/expenses/$expId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Expense title cannot be empty" }
            val cleanCategory = categoryKey.trim().ifEmpty { ExpenseCategoryKeys.FALLBACK }.take(60)
            val cleanAmount = amount.coerceIn(1L, 100_000_000L)
            val (resolvedMode, resolvedCash, resolvedUpi) = resolveExpensePaymentSplit(
                paymentMode = paymentMode,
                totalAmount = cleanAmount,
                cashAmount = cashAmount,
                upiAmount = upiAmount
            )
            val cleanDate = normalizeIsoDate(expenseDate)
            val timeLabel = if (cleanDate == Formatters.todayIsoDate()) {
                Formatters.currentTimeLabel()
            } else {
                Formatters.formatShortDate(cleanDate)
            }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("expenses").document(expId),
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "category" to cleanCategory,
                    "amount" to cleanAmount,
                    "timeLabel" to timeLabel.take(32),
                    "expenseDate" to cleanDate,
                    "performedBy" to actor,
                    "paymentMode" to resolvedMode.key,
                    "cashAmount" to resolvedCash,
                    "upiAmount" to resolvedUpi,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val datePrefix = if (cleanDate != Formatters.todayIsoDate()) "[${Formatters.formatShortDate(cleanDate)}] " else ""
            val payDetail = when (resolvedMode) {
                ExpensePaymentMode.CASH -> "Cash"
                ExpensePaymentMode.UPI -> "UPI / Bank"
                ExpensePaymentMode.SPLIT -> "Split (${Formatters.formatInr(resolvedCash)} Cash + ${Formatters.formatInr(resolvedUpi)} UPI)"
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.EXPENSE,
                title = "${datePrefix}Expense: $cleanTitle",
                details = "$payDetail • ${ExpenseCategoryKeys.fallbackDisplayLabel(cleanCategory)}",
                amountDisplay = "-${Formatters.formatInr(cleanAmount)}",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTripHeader(
        userId: String,
        tripId: String,
        tripDate: String,
        supplierNote: String,
        extraExpense: Long,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/stock_trips/$tripId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanDate = normalizeIsoDate(tripDate)
            val cleanSupplier = supplierNote.trim().ifEmpty { "Wholesale Market" }.take(120)
            val cleanExtra = extraExpense.coerceIn(0L, 10_000_000L)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("stock_trips").document(tripId),
                mapOf(
                    "tripDate" to cleanDate,
                    "supplierNote" to cleanSupplier,
                    "extraExpense" to cleanExtra,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.TRIP_EDIT,
                title = "Edited market trip details",
                details = "$cleanSupplier • Date $cleanDate • Travel ${Formatters.formatInr(cleanExtra)}",
                amountDisplay = "Edited",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addPastStockTrip(
        userId: String,
        tripDate: String,
        supplierNote: String,
        stockCost: Long,
        extraExpense: Long,
        summaryNote: String,
        actorName: String
    ): Result<Unit> {
        val tripId = "trip_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/stock_trips/$tripId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanDate = normalizeIsoDate(tripDate)
            val cleanSupplier = supplierNote.trim().ifEmpty { "Wholesale Market" }.take(120)
            val cleanStockCost = stockCost.coerceIn(0L, 90_000_000L)
            val cleanExtra = extraExpense.coerceIn(0L, 10_000_000L)
            val cleanTotal = (cleanStockCost + cleanExtra).coerceIn(0L, 100_000_000L)
            val cleanSummary = summaryNote.trim().take(200)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("stock_trips").document(tripId),
                mapOf(
                    "userId" to uid,
                    "tripDate" to cleanDate,
                    "supplierNote" to cleanSupplier,
                    "extraExpense" to cleanExtra,
                    "status" to "completed",
                    "summaryNote" to cleanSummary,
                    "summaryTotal" to cleanTotal,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.TRIP_ADD,
                title = "[${Formatters.formatShortDate(cleanDate)}] Past trip: $cleanSupplier",
                details = if (cleanSummary.isNotBlank()) cleanSummary else "Stock ${Formatters.formatInr(cleanStockCost)} + Extra ${Formatters.formatInr(cleanExtra)}",
                amountDisplay = Formatters.formatInr(cleanTotal),
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePastStockTrip(
        userId: String,
        trip: StockTrip,
        tripDate: String,
        supplierNote: String,
        stockCost: Long,
        extraExpense: Long,
        summaryNote: String,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/stock_trips/${trip.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(trip.id.isNotBlank()) { "Trip ID cannot be blank" }
            val cleanDate = normalizeIsoDate(tripDate)
            val cleanSupplier = supplierNote.trim().ifEmpty { "Wholesale Market" }.take(120)
            val cleanStockCost = stockCost.coerceIn(0L, 90_000_000L)
            val cleanExtra = extraExpense.coerceIn(0L, 10_000_000L)
            val cleanTotal = (cleanStockCost + cleanExtra).coerceIn(0L, 100_000_000L)
            val cleanSummary = summaryNote.trim().take(200)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("stock_trips").document(trip.id),
                mapOf(
                    "tripDate" to cleanDate,
                    "supplierNote" to cleanSupplier,
                    "extraExpense" to cleanExtra,
                    "summaryNote" to cleanSummary,
                    "summaryTotal" to cleanTotal,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.TRIP_EDIT,
                title = "Edited past trip: $cleanSupplier",
                details = "Date $cleanDate • Total ${Formatters.formatInr(cleanTotal)}",
                amountDisplay = Formatters.formatInr(cleanTotal),
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStockTrip(
        userId: String,
        trip: StockTrip,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/stock_trips/${trip.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(trip.id.isNotBlank()) { "Trip ID cannot be blank" }
            val now = FieldValue.serverTimestamp()

            val tripRef = userDoc(uid).collection("stock_trips").document(trip.id)
            val subItems = tripRef.collection("items").getDefaultOrCache()

            val batch = db.batch()
            subItems.documents.forEach { batch.delete(it.reference) }
            batch.delete(tripRef)
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.TRIP_DELETE,
                title = "Deleted market trip: ${trip.supplierNote}",
                details = "Date ${trip.tripDate} • ${Formatters.formatInr(trip.summaryTotal)}",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun archiveActiveTripAndReset(
        userId: String,
        activeTrip: StockTrip,
        activeItems: List<StockTripItem>,
        actorName: String
    ): Result<Unit> {
        val archivedId = "trip_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/stock_trips/$archivedId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val stockCost = activeItems.sumOf { it.lineTotal }
            val totalSpend = (stockCost + activeTrip.extraExpense).coerceIn(0L, 100_000_000L)
            val summaryText = if (activeItems.isEmpty()) {
                "Extra/Travel ${Formatters.formatInr(activeTrip.extraExpense)}"
            } else {
                val preview = activeItems.take(3).joinToString(", ") { "${it.quantity}× ${it.productName}" }
                val suffix = if (activeItems.size > 3) " +${activeItems.size - 3} more" else ""
                "$preview$suffix".take(200)
            }
            val now = FieldValue.serverTimestamp()

            val activeTripRef = userDoc(uid).collection("stock_trips").document(activeTrip.id.ifBlank { "trip_current" })
            val itemRefsToDelete = try {
                activeTripRef.collection("items").getDefaultOrCache().documents.map { it.reference }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                activeItems.filter { it.id.isNotBlank() }.map { activeTripRef.collection("items").document(it.id) }
            }

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("stock_trips").document(archivedId),
                mapOf(
                    "userId" to uid,
                    "tripDate" to normalizeIsoDate(activeTrip.tripDate),
                    "supplierNote" to activeTrip.supplierNote.trim().ifEmpty { "Wholesale Market" }.take(120),
                    "extraExpense" to activeTrip.extraExpense.coerceIn(0L, 10_000_000L),
                    "status" to "completed",
                    "summaryNote" to summaryText,
                    "summaryTotal" to totalSpend,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            itemRefsToDelete.forEach { batch.delete(it) }
            batch.update(
                activeTripRef,
                mapOf(
                    "tripDate" to Formatters.todayIsoDate(),
                    "supplierNote" to "Market Trip",
                    "extraExpense" to 0L,
                    "summaryNote" to "",
                    "summaryTotal" to 0L,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.TRIP_ADD,
                title = "Saved market trip to history",
                details = "${activeTrip.supplierNote} (${activeTrip.tripDate}) • ${Formatters.formatInr(totalSpend)}",
                amountDisplay = Formatters.formatInr(totalSpend),
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addExistingStockToTrip(
        userId: String,
        tripId: String,
        product: Product,
        quantity: Long,
        unitRate: Long,
        actorName: String,
        isPackEntry: Boolean = false
    ): Result<Unit> {
        val itemId = "titem_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/stock_trips/$tripId/items/$itemId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanQty = quantity.coerceIn(1L, 100_000L)
            val cleanRate = unitRate.coerceIn(1L, 1_000_000L)
            val now = FieldValue.serverTimestamp()

            val usePackMode = isPackEntry && product.hasPackPricing && product.unitsPerPack > 1L
            val piecesAdded = if (usePackMode) {
                (cleanQty * product.unitsPerPack).coerceIn(1L, 1_000_000L)
            } else {
                cleanQty
            }
            val newUnitCostExact = if (usePackMode) {
                Formatters.roundTo2Decimals(cleanRate.toDouble() / product.unitsPerPack.toDouble())
            } else {
                cleanRate.toDouble()
            }
            val newRoundedCost = newUnitCostExact.roundToLong().coerceIn(0L, 1_000_000L)
            val itemLabel = if (usePackMode) {
                "${product.name} (Box ×${product.unitsPerPack})".take(120)
            } else {
                product.name.take(120)
            }

            val batch = db.batch()
            val tripItemRef = userDoc(uid)
                .collection("stock_trips").document(tripId)
                .collection("items").document(itemId)
            batch.set(
                tripItemRef,
                mapOf(
                    "userId" to uid,
                    "productName" to itemLabel,
                    "quantity" to cleanQty,
                    "unitRate" to cleanRate,
                    "newSkuFlag" to false,
                    "performedBy" to actor,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val prodRef = userDoc(uid).collection("products").document(product.id)
            if (usePackMode) {
                batch.update(
                    prodRef,
                    mapOf(
                        "stock" to (product.stock + piecesAdded).coerceIn(0L, 1_000_000L),
                        "costPrice" to newRoundedCost,
                        "packCostPrice" to cleanRate,
                        "unitCostExact" to newUnitCostExact,
                        "updatedAt" to now
                    )
                )
            } else {
                batch.update(
                    prodRef,
                    mapOf(
                        "stock" to (product.stock + piecesAdded).coerceIn(0L, 1_000_000L),
                        "costPrice" to newRoundedCost,
                        "unitCostExact" to newUnitCostExact,
                        "packCostPrice" to product.packCostPrice,
                        "updatedAt" to now
                    )
                )
            }
            val logDetails = if (usePackMode) {
                "$cleanQty box × ${product.unitsPerPack} = +$piecesAdded pcs • Box ${Formatters.formatInr(cleanRate)} (${Formatters.formatInrDecimal(newUnitCostExact)}/pc)"
            } else {
                "Rate ${Formatters.formatInr(cleanRate)}/pc • Total ${Formatters.formatInr(cleanQty * cleanRate)}"
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.STOCK_IN,
                title = "Stocked ${if (usePackMode) "${cleanQty} box" else "${cleanQty}×"} ${product.name}",
                details = logDetails,
                amountDisplay = "+$piecesAdded pcs",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addNewSkuToTrip(
        userId: String,
        tripId: String,
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        quantity: Long,
        existingCount: Int,
        actorName: String,
        isPack: Boolean = false,
        unitsPerPack: Long = 1L,
        packCostPrice: Long = 0L
    ): Result<Unit> {
        val itemId = "titem_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val prodId = "prod_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/stock_trips/$tripId/items/$itemId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "SKU name cannot be empty" }
            val cleanUnitsPerPack = if (isPack) unitsPerPack.coerceIn(2L, 100_000L) else 1L
            val cleanPackCost = if (isPack) packCostPrice.coerceIn(1L, 10_000_000L) else 0L
            val exactUnitCost = if (isPack) {
                Formatters.roundTo2Decimals(cleanPackCost.toDouble() / cleanUnitsPerPack.toDouble())
            } else {
                costPrice.coerceIn(1L, 1_000_000L).toDouble()
            }
            val cleanCost = exactUnitCost.roundToLong().coerceIn(0L, 1_000_000L)
            val cleanSell = sellPrice.coerceIn(1L, 1_000_000L)
            val cleanTripQty = quantity.coerceIn(1L, 100_000L)
            val openingPieces = if (isPack) {
                (cleanTripQty * cleanUnitsPerPack).coerceIn(1L, 1_000_000L)
            } else {
                cleanTripQty
            }
            val tripRate = if (isPack) cleanPackCost.coerceIn(1L, 1_000_000L) else cleanCost.coerceAtLeast(1L)
            val tripItemLabel = if (isPack) "$cleanName (Box ×$cleanUnitsPerPack)".take(120) else cleanName
            val catKey = ProductCategoryKeys.normalizeCategoryKey(categoryKey)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            val prodRef = userDoc(uid).collection("products").document(prodId)
            batch.set(
                prodRef,
                mapOf(
                    "userId" to uid,
                    "sku" to "EBA-NEW-${existingCount + 1}",
                    "name" to cleanName,
                    "category" to catKey,
                    "costPrice" to cleanCost,
                    "sellPrice" to cleanSell,
                    "stock" to openingPieces,
                    "soldMonthCount" to 0L,
                    "isPack" to isPack,
                    "unitsPerPack" to cleanUnitsPerPack,
                    "packCostPrice" to cleanPackCost,
                    "unitCostExact" to exactUnitCost,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val tripItemRef = userDoc(uid)
                .collection("stock_trips").document(tripId)
                .collection("items").document(itemId)
            batch.set(
                tripItemRef,
                mapOf(
                    "userId" to uid,
                    "productName" to tripItemLabel,
                    "quantity" to cleanTripQty,
                    "unitRate" to tripRate,
                    "newSkuFlag" to true,
                    "performedBy" to actor,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val logDetails = if (isPack) {
                "$cleanTripQty box × $cleanUnitsPerPack = $openingPieces pcs • Box ${Formatters.formatInr(cleanPackCost)} (${Formatters.formatInrDecimal(exactUnitCost)}/pc) • Sell ${Formatters.formatInr(cleanSell)}"
            } else {
                "${openingPieces} pcs @ ${Formatters.formatInr(cleanCost)} • Sell ${Formatters.formatInr(cleanSell)}"
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.STOCK_IN,
                title = "New SKU in trip: $cleanName",
                details = logDetails,
                amountDisplay = "+$openingPieces pcs",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveShopSettings(
        userId: String,
        displayName: String,
        logoShape: String,
        logoZoom: Double,
        logoPanX: Double,
        logoPanY: Double,
        logoBase64: String,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/settings/shop"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanName = displayName.trim().ifEmpty { BrandDefaults.SHOP_DISPLAY_NAME }.take(80)
            val cleanShape = if (logoShape == "square") "square" else "circle"
            val cleanZoom = logoZoom.coerceIn(0.8, 2.2)
            val cleanPanX = logoPanX.coerceIn(-30.0, 30.0)
            val cleanPanY = logoPanY.coerceIn(-30.0, 30.0)
            val cleanLogoBase64 = if (logoBase64.length <= 150_000) logoBase64 else ""
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("settings").document("shop"),
                mapOf(
                    "displayName" to cleanName,
                    "logoShape" to cleanShape,
                    "logoZoom" to cleanZoom,
                    "logoPanX" to cleanPanX,
                    "logoPanY" to cleanPanY,
                    "logoBase64" to cleanLogoBase64,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.SETTINGS_EDIT,
                title = "Updated shop logo & branding",
                details = "$cleanName • ${cleanShape.replaceFirstChar { it.uppercase() }} frame (${String.format(java.util.Locale.US, "%.2f", cleanZoom)}×)",
                amountDisplay = "Saved",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAppUpdateConfig(
        userId: String,
        latestVersionCode: Long,
        latestVersionName: String,
        updateDownloadUrl: String,
        updateNotes: String,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/settings/shop"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanUrl = updateDownloadUrl.trim().take(600)
            if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
                return Result.failure(
                    IllegalArgumentException("Update link must start with https:// (e.g., Google Drive or Firebase App Distribution link).")
                )
            }
            val cleanCode = if (cleanUrl.isEmpty()) 0L else latestVersionCode.coerceIn(0L, 1_000_000L)
            val cleanVersionName = if (cleanUrl.isEmpty()) "" else latestVersionName.trim().take(40)
            val cleanNotes = if (cleanUrl.isEmpty()) "" else updateNotes.trim().take(240)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("settings").document("shop"),
                mapOf(
                    "latestVersionCode" to cleanCode,
                    "latestVersionName" to cleanVersionName,
                    "updateDownloadUrl" to cleanUrl,
                    "updateNotes" to cleanNotes,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.SETTINGS_EDIT,
                title = if (cleanUrl.isEmpty()) {
                    "Cleared app update banner"
                } else {
                    "Published app update ${cleanVersionName.ifBlank { if (cleanCode > 0L) "Build $cleanCode" else "link" }}"
                },
                details = if (cleanUrl.isEmpty()) {
                    "Update banner hidden on all shop phones"
                } else {
                    cleanNotes.ifBlank { "Update banner live on all shop phones" }.take(240)
                },
                amountDisplay = if (cleanUrl.isEmpty()) "Hidden" else cleanVersionName.ifBlank { "Live" }.take(40),
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSale(
        userId: String,
        sale: SaleRecord,
        newQuantity: Long,
        newUnitSell: Long,
        newPerformedBy: String,
        linkedProduct: Product?,
        actorName: String,
        paymentMode: PaymentMode = sale.effectivePaymentMode,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        newSaleDate: String = sale.saleDate,
        newProductName: String? = null,
        newUnitCostExact: Double? = null
    ): Result<Unit> {
        val path = "users/$userId/sales/${sale.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val staff = StaffMembers.normalize(newPerformedBy)
            require(sale.id.isNotBlank()) { "Sale ID must not be blank" }
            val cleanQty = newQuantity.coerceIn(1L, 100_000L)
            val cleanSell = newUnitSell.coerceIn(0L, 100_000_000L)
            val cleanDate = normalizeIsoDate(newSaleDate)
            val cleanName = (newProductName?.trim()?.ifEmpty { null } ?: sale.productName)
                .ifBlank { "Sale" }
                .take(120)
            val exactCost = Formatters.roundTo2Decimals(
                (newUnitCostExact ?: sale.effectiveUnitCost).coerceIn(0.0, 100_000_000.0)
            )
            val roundedCost = exactCost.roundToLong().coerceIn(0L, 100_000_000L)
            val newRevenue = (cleanQty * cleanSell).coerceIn(0L, 100_000_000L)
            val exactProfit = Formatters.roundTo2Decimals(
                newRevenue.toDouble() - (exactCost * cleanQty.toDouble())
            )
            val newProfit = exactProfit.roundToLong().coerceIn(-100_000_000L, 100_000_000L)
            val (resolvedMode, finalCash, finalUpi) = resolveSalePaymentSplit(
                paymentMode = paymentMode,
                totalRevenue = newRevenue,
                cashAmount = cashAmount ?: if (paymentMode == PaymentMode.SPLIT) sale.effectiveCashAmount.coerceAtMost(newRevenue) else null,
                upiAmount = upiAmount
            )
            val paymentSummary = when (resolvedMode) {
                PaymentMode.CASH -> "Cash"
                PaymentMode.UPI -> "UPI (Bank)"
                PaymentMode.SPLIT -> "Split (Cash ${Formatters.formatInr(finalCash)} + UPI ${Formatters.formatInr(finalUpi)})"
            }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("sales").document(sale.id),
                mapOf(
                    "productName" to cleanName,
                    "quantity" to cleanQty,
                    "unitCost" to roundedCost,
                    "unitSell" to cleanSell,
                    "totalRevenue" to newRevenue,
                    "totalProfit" to newProfit,
                    "saleDate" to cleanDate,
                    "unitCostExact" to exactCost,
                    "performedBy" to staff,
                    "paymentMode" to resolvedMode.key,
                    "cashAmount" to finalCash,
                    "upiAmount" to finalUpi,
                    "updatedAt" to now
                )
            )
            if (linkedProduct != null && linkedProduct.id.isNotBlank()) {
                val qtyDiff = cleanQty - sale.quantity
                val updatedStock = (linkedProduct.stock - qtyDiff).coerceIn(0L, 1_000_000L)
                val updatedSold = (linkedProduct.soldMonthCount + qtyDiff).coerceIn(0L, 1_000_000L)
                batch.update(
                    userDoc(uid).collection("products").document(linkedProduct.id),
                    mapOf(
                        "stock" to updatedStock,
                        "soldMonthCount" to updatedSold,
                        "updatedAt" to now
                    )
                )
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.SALE_EDIT,
                title = "Edited sale: $cleanName",
                details = if (sale.isDayTotalSale) {
                    "Date $cleanDate • $paymentSummary • Est. Profit ${Formatters.formatSignedInr(newProfit)} • Staff: $staff"
                } else {
                    "Date $cleanDate • Qty ${sale.quantity}→$cleanQty • $paymentSummary • Staff: $staff"
                },
                amountDisplay = Formatters.formatInr(newRevenue),
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSale(
        userId: String,
        sale: SaleRecord,
        linkedProduct: Product?,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/sales/${sale.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(sale.id.isNotBlank()) { "Sale ID must not be blank" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.delete(userDoc(uid).collection("sales").document(sale.id))
            if (linkedProduct != null && linkedProduct.id.isNotBlank()) {
                val restoredStock = (linkedProduct.stock + sale.quantity).coerceIn(0L, 1_000_000L)
                val reducedSold = (linkedProduct.soldMonthCount - sale.quantity).coerceIn(0L, 1_000_000L)
                batch.update(
                    userDoc(uid).collection("products").document(linkedProduct.id),
                    mapOf(
                        "stock" to restoredStock,
                        "soldMonthCount" to reducedSold,
                        "updatedAt" to now
                    )
                )
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.SALE_DELETE,
                title = "Deleted sale: ${sale.quantity}× ${sale.productName}",
                details = "Reverted ${Formatters.formatInr(sale.totalRevenue)} (${sale.saleDate})",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateExpense(
        userId: String,
        expense: ExpenseRecord,
        title: String,
        categoryKey: String,
        amount: Long,
        performedBy: String,
        actorName: String,
        paymentMode: ExpensePaymentMode = expense.effectivePaymentMode,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        expenseDate: String = expense.expenseDate
    ): Result<Unit> {
        val path = "users/$userId/expenses/${expense.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val staff = StaffMembers.normalize(performedBy)
            require(expense.id.isNotBlank()) { "Expense ID must not be blank" }
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Expense title cannot be empty" }
            val cleanCategory = categoryKey.trim().ifEmpty { ExpenseCategoryKeys.FALLBACK }.take(60)
            val cleanAmount = amount.coerceIn(1L, 100_000_000L)
            val (resolvedMode, resolvedCash, resolvedUpi) = resolveExpensePaymentSplit(
                paymentMode = paymentMode,
                totalAmount = cleanAmount,
                cashAmount = cashAmount ?: if (paymentMode == ExpensePaymentMode.SPLIT) expense.effectiveCashAmount else null,
                upiAmount = upiAmount ?: if (paymentMode == ExpensePaymentMode.SPLIT) expense.effectiveUpiAmount else null
            )
            val cleanDate = normalizeIsoDate(expenseDate)
            val nextTimeLabel = if (cleanDate != expense.expenseDate) {
                if (cleanDate == Formatters.todayIsoDate()) {
                    Formatters.currentTimeLabel()
                } else {
                    Formatters.formatShortDate(cleanDate)
                }
            } else {
                expense.timeLabel.ifBlank { Formatters.formatShortDate(cleanDate) }
            }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("expenses").document(expense.id),
                mapOf(
                    "title" to cleanTitle,
                    "category" to cleanCategory,
                    "amount" to cleanAmount,
                    "expenseDate" to cleanDate,
                    "timeLabel" to nextTimeLabel.take(32),
                    "performedBy" to staff,
                    "paymentMode" to resolvedMode.key,
                    "cashAmount" to resolvedCash,
                    "upiAmount" to resolvedUpi,
                    "updatedAt" to now
                )
            )
            val payDetail = when (resolvedMode) {
                ExpensePaymentMode.CASH -> "Cash"
                ExpensePaymentMode.UPI -> "UPI / Bank"
                ExpensePaymentMode.SPLIT -> "Split (${Formatters.formatInr(resolvedCash)} Cash + ${Formatters.formatInr(resolvedUpi)} UPI)"
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.EXPENSE_EDIT,
                title = "Edited expense: $cleanTitle",
                details = "Date $cleanDate • $payDetail • ${Formatters.formatInr(expense.amount)}→${Formatters.formatInr(cleanAmount)} • ${ExpenseCategoryKeys.fallbackDisplayLabel(cleanCategory)}",
                amountDisplay = "-${Formatters.formatInr(cleanAmount)}",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(
        userId: String,
        expense: ExpenseRecord,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/expenses/${expense.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(expense.id.isNotBlank()) { "Expense ID must not be blank" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.delete(userDoc(uid).collection("expenses").document(expense.id))
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.EXPENSE_DELETE,
                title = "Deleted expense: ${expense.title}",
                details = "Removed ${Formatters.formatInr(expense.amount)} (${expense.category} • ${expense.expenseDate})",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProduct(
        userId: String,
        product: Product,
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        stock: Long,
        actorName: String,
        isPack: Boolean = product.isPack,
        unitsPerPack: Long = product.unitsPerPack,
        packCostPrice: Long = product.packCostPrice
    ): Result<Unit> {
        val path = "users/$userId/products/${product.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(product.id.isNotBlank()) { "Product ID must not be blank" }
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Product name cannot be empty" }
            val cleanUnitsPerPack = if (isPack) unitsPerPack.coerceIn(2L, 100_000L) else 1L
            val cleanPackCost = if (isPack) packCostPrice.coerceIn(1L, 10_000_000L) else 0L
            val exactUnitCost = if (isPack) {
                Formatters.roundTo2Decimals(cleanPackCost.toDouble() / cleanUnitsPerPack.toDouble())
            } else {
                costPrice.coerceIn(0L, 1_000_000L).toDouble()
            }
            val cleanCost = exactUnitCost.roundToLong().coerceIn(0L, 1_000_000L)
            val cleanSell = sellPrice.coerceIn(1L, 1_000_000L)
            val cleanStock = stock.coerceIn(0L, 1_000_000L)
            val catKey = ProductCategoryKeys.normalizeCategoryKey(categoryKey)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("products").document(product.id),
                mapOf(
                    "name" to cleanName,
                    "category" to catKey,
                    "costPrice" to cleanCost,
                    "sellPrice" to cleanSell,
                    "stock" to cleanStock,
                    "isPack" to isPack,
                    "unitsPerPack" to cleanUnitsPerPack,
                    "packCostPrice" to cleanPackCost,
                    "unitCostExact" to exactUnitCost,
                    "updatedAt" to now
                )
            )
            val costDetail = if (isPack) {
                "Box ${Formatters.formatInr(cleanPackCost)} / $cleanUnitsPerPack pcs (${Formatters.formatInrDecimal(exactUnitCost)}/pc) • Sell ${Formatters.formatInr(cleanSell)} • Stock $cleanStock"
            } else {
                "Cost ${Formatters.formatInr(cleanCost)} / Sell ${Formatters.formatInr(cleanSell)} • Stock $cleanStock"
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.PRODUCT_EDIT,
                title = "Edited SKU: $cleanName",
                details = costDetail,
                amountDisplay = "Edited",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(
        userId: String,
        product: Product,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/products/${product.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(product.id.isNotBlank()) { "Product ID must not be blank" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.delete(userDoc(uid).collection("products").document(product.id))
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.PRODUCT_DELETE,
                title = "Deleted SKU: ${product.name}",
                details = "${product.sku} removed from catalog",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTripItem(
        userId: String,
        tripId: String,
        item: StockTripItem,
        productName: String,
        newQty: Long,
        newRate: Long,
        performedBy: String,
        matchedProduct: Product?,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/stock_trips/$tripId/items/${item.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val staff = StaffMembers.normalize(performedBy)
            require(item.id.isNotBlank()) { "Trip item ID must not be blank" }
            val cleanName = productName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Item name cannot be empty" }
            val cleanQty = newQty.coerceIn(1L, 100_000L)
            val cleanRate = newRate.coerceIn(1L, 1_000_000L)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("stock_trips").document(tripId)
                    .collection("items").document(item.id),
                mapOf(
                    "productName" to cleanName,
                    "quantity" to cleanQty,
                    "unitRate" to cleanRate,
                    "performedBy" to staff,
                    "updatedAt" to now
                )
            )
            if (matchedProduct != null && matchedProduct.id.isNotBlank()) {
                val delta = cleanQty - item.quantity
                val nextStock = (matchedProduct.stock + delta).coerceIn(0L, 1_000_000L)
                batch.update(
                    userDoc(uid).collection("products").document(matchedProduct.id),
                    mapOf(
                        "stock" to nextStock,
                        "costPrice" to cleanRate,
                        "updatedAt" to now
                    )
                )
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.STOCK_EDIT,
                title = "Edited stock entry: $cleanName",
                details = "Qty ${item.quantity}→$cleanQty @ ${Formatters.formatInr(cleanRate)} • Staff: $staff",
                amountDisplay = Formatters.formatInr(cleanQty * cleanRate),
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTripItem(
        userId: String,
        tripId: String,
        item: StockTripItem,
        matchedProduct: Product?,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/stock_trips/$tripId/items/${item.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(item.id.isNotBlank()) { "Trip item ID must not be blank" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.delete(
                userDoc(uid).collection("stock_trips").document(tripId)
                    .collection("items").document(item.id)
            )
            if (matchedProduct != null && matchedProduct.id.isNotBlank()) {
                val nextStock = (matchedProduct.stock - item.quantity).coerceIn(0L, 1_000_000L)
                batch.update(
                    userDoc(uid).collection("products").document(matchedProduct.id),
                    mapOf(
                        "stock" to nextStock,
                        "updatedAt" to now
                    )
                )
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.STOCK_DELETE,
                title = "Deleted stock entry: ${item.quantity}× ${item.productName}",
                details = "Removed ${Formatters.formatInr(item.lineTotal)} purchase line",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addCustomerRequest(
        userId: String,
        itemName: String,
        category: DemandCategory,
        askCount: Long,
        note: String,
        actorName: String
    ): Result<Unit> {
        val reqId = "req_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/customer_requests/$reqId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanName = itemName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Requested item name cannot be empty" }
            val cleanAsks = askCount.coerceIn(1L, 100_000L)
            val cleanNote = note.trim().take(200)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("customer_requests").document(reqId),
                mapOf(
                    "userId" to uid,
                    "itemName" to cleanName,
                    "category" to category.key,
                    "askCount" to cleanAsks,
                    "note" to cleanNote,
                    "status" to DemandStatus.NEEDED.key,
                    "performedBy" to actor,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.DEMAND_ADD,
                title = "Customer asked: $cleanName",
                details = "${category.label}${if (cleanNote.isNotBlank()) " • $cleanNote" else ""}",
                amountDisplay = "$cleanAsks asks",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementCustomerRequest(
        userId: String,
        request: CustomerRequest,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/customer_requests/${request.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(request.id.isNotBlank()) { "Request ID must not be blank" }
            val nextCount = (request.askCount + 1L).coerceIn(1L, 100_000L)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("customer_requests").document(request.id),
                mapOf(
                    "askCount" to nextCount,
                    "performedBy" to actor,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.DEMAND_EDIT,
                title = "+1 customer ask: ${request.itemName}",
                details = "Total requests now $nextCount",
                amountDisplay = "$nextCount asks",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerRequest(
        userId: String,
        request: CustomerRequest,
        itemName: String,
        category: DemandCategory,
        askCount: Long,
        note: String,
        status: DemandStatus,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/customer_requests/${request.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(request.id.isNotBlank()) { "Request ID must not be blank" }
            val cleanName = itemName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Requested item name cannot be empty" }
            val cleanAsks = askCount.coerceIn(1L, 100_000L)
            val cleanNote = note.trim().take(200)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("customer_requests").document(request.id),
                mapOf(
                    "itemName" to cleanName,
                    "category" to category.key,
                    "askCount" to cleanAsks,
                    "note" to cleanNote,
                    "status" to status.key,
                    "performedBy" to actor,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.DEMAND_EDIT,
                title = "Updated demand: $cleanName",
                details = "${status.label} • $cleanAsks asks",
                amountDisplay = status.label,
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomerRequest(
        userId: String,
        request: CustomerRequest,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/customer_requests/${request.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(request.id.isNotBlank()) { "Request ID must not be blank" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.delete(userDoc(uid).collection("customer_requests").document(request.id))
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.DEMAND_DELETE,
                title = "Removed demand: ${request.itemName}",
                details = "Was ${request.askCount} customer asks",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDailyCashClosing(
        userId: String,
        closingDate: String,
        openingCash: Long,
        cashTakenHome: Long,
        remainingCounterCash: Long,
        note: String,
        actorName: String,
        alreadyExists: Boolean? = null
    ): Result<Unit> {
        val cleanDate = if (Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(closingDate.trim())) {
            closingDate.trim()
        } else {
            Formatters.todayIsoDate()
        }
        val path = "users/$userId/cash_closings/$cleanDate"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            val cleanOpening = openingCash.coerceIn(0L, 100_000_000L)
            val cleanTakenHome = cashTakenHome.coerceIn(0L, 100_000_000L)
            val cleanRemaining = remainingCounterCash.coerceIn(-100_000_000L, 100_000_000L)
            val cleanNote = note.trim().take(200)
            val now = FieldValue.serverTimestamp()

            val docRef = userDoc(uid).collection("cash_closings").document(cleanDate)
            val exists = alreadyExists ?: run {
                val cached = docRef.getCacheFirstOrNull()
                if (cached != null) {
                    cached.exists()
                } else {
                    try {
                        docRef.get(Source.DEFAULT).await().exists()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e.isOfflineFirestoreError()) false else throw e
                    }
                }
            }

            val batch = db.batch()
            if (exists) {
                batch.update(
                    docRef,
                    mapOf(
                        "openingCash" to cleanOpening,
                        "cashTakenHome" to cleanTakenHome,
                        "remainingCounterCash" to cleanRemaining,
                        "note" to cleanNote,
                        "closedBy" to actor,
                        "updatedAt" to now
                    )
                )
            } else {
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "closingDate" to cleanDate,
                        "openingCash" to cleanOpening,
                        "cashTakenHome" to cleanTakenHome,
                        "remainingCounterCash" to cleanRemaining,
                        "note" to cleanNote,
                        "closedBy" to actor,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.CASH_CLOSING,
                title = "Shop cash closing ($cleanDate)",
                details = "Opening ${Formatters.formatInr(cleanOpening)} • Taken home ${Formatters.formatInr(cleanTakenHome)} • Counter left ${Formatters.formatInr(cleanRemaining)}",
                amountDisplay = Formatters.formatInr(cleanRemaining),
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addCategory(
        userId: String,
        label: String,
        existingKeys: Set<String>,
        nextSortOrder: Long,
        actorName: String
    ): Result<String> {
        val cleanLabel = label.trim().take(50)
        val slugBase = cleanLabel.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifEmpty { "category" }
        val baseKey = if (slugBase == ProductCategoryKeys.ALL) "cat_all_items" else slugBase
        val finalKey = if (baseKey !in existingKeys) {
            baseKey
        } else {
            "${baseKey.take(45)}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
        }
        val docId = "cat_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/categories/$docId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(cleanLabel.isNotEmpty()) { "Category name cannot be empty" }
            val safeSortOrder = nextSortOrder.coerceIn(0L, 100_000L)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("categories").document(docId),
                mapOf(
                    "userId" to uid,
                    "key" to finalKey,
                    "label" to cleanLabel,
                    "sortOrder" to safeSortOrder,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.CATEGORY_ADD,
                title = "Added category: $cleanLabel",
                details = "New product category label",
                amountDisplay = "+Category",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(finalKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameCategory(
        userId: String,
        category: ShopCategory,
        newLabel: String,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/categories/${category.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(category.id.isNotBlank()) { "Category ID cannot be blank" }
            val cleanLabel = newLabel.trim().take(50)
            require(cleanLabel.isNotEmpty()) { "Category name cannot be empty" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("categories").document(category.id),
                mapOf(
                    "label" to cleanLabel,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.CATEGORY_EDIT,
                title = "Renamed category: ${category.label} -> $cleanLabel",
                details = "Updated category label across catalog",
                amountDisplay = "Renamed",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(
        userId: String,
        category: ShopCategory,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/categories/${category.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(category.id.isNotBlank()) { "Category ID cannot be blank" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.delete(userDoc(uid).collection("categories").document(category.id))
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.CATEGORY_DELETE,
                title = "Deleted category: ${category.label}",
                details = "Removed category label (items stay under All items)",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addExpenseCategory(
        userId: String,
        label: String,
        existingKeys: Set<String>,
        nextSortOrder: Long,
        actorName: String
    ): Result<String> {
        val cleanLabel = label.trim().take(50)
        val slugBase = cleanLabel.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifEmpty { "expense_cat" }
        val baseKey = if (slugBase == "all") "exp_all_items" else slugBase
        val finalKey = if (baseKey !in existingKeys) {
            baseKey
        } else {
            "${baseKey.take(45)}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
        }
        val docId = "exp_cat_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/expense_categories/$docId"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(cleanLabel.isNotEmpty()) { "Expense category name cannot be empty" }
            val safeSortOrder = nextSortOrder.coerceIn(0L, 100_000L)
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                userDoc(uid).collection("expense_categories").document(docId),
                mapOf(
                    "userId" to uid,
                    "key" to finalKey,
                    "label" to cleanLabel,
                    "sortOrder" to safeSortOrder,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.CATEGORY_ADD,
                title = "Added expense category: $cleanLabel",
                details = "New expense category label",
                amountDisplay = "+Category",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(finalKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameExpenseCategory(
        userId: String,
        category: ExpenseCategoryItem,
        newLabel: String,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/expense_categories/${category.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(category.id.isNotBlank()) { "Category ID cannot be blank" }
            val cleanLabel = newLabel.trim().take(50)
            require(cleanLabel.isNotEmpty()) { "Category name cannot be empty" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("expense_categories").document(category.id),
                mapOf(
                    "label" to cleanLabel,
                    "updatedAt" to now
                )
            )
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.CATEGORY_EDIT,
                title = "Renamed expense category: ${category.label} -> $cleanLabel",
                details = "Updated expense category label",
                amountDisplay = "Renamed",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpenseCategory(
        userId: String,
        category: ExpenseCategoryItem,
        actorName: String
    ): Result<Unit> {
        val path = "users/$userId/expense_categories/${category.id}"
        return try {
            val uid = requireUserId(userId)
            val actor = StaffMembers.normalize(actorName)
            require(category.id.isNotBlank()) { "Category ID cannot be blank" }
            val now = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.delete(userDoc(uid).collection("expense_categories").document(category.id))
            appendActivityLog(
                batch = batch,
                uid = uid,
                actorName = actor,
                actionType = ActivityActionType.CATEGORY_DELETE,
                title = "Deleted expense category: ${category.label}",
                details = "Removed expense category label (past expenses stay intact)",
                amountDisplay = "Deleted",
                now = now
            )
            batch.commitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
