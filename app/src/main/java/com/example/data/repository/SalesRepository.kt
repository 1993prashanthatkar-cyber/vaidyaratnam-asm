package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.ASM_ADMIN_NAME
import com.example.data.model.AppSettingsConfig
import com.example.data.model.CompanyPurchaseBill
import com.example.data.model.DailyReport
import com.example.data.model.Doctor
import com.example.data.model.DoctorVisit
import com.example.data.model.MainStockItem
import com.example.data.model.MonthlyTarget
import com.example.data.model.MrAccountConfig
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ProductPackVariant
import com.example.data.model.PurchaseBillMetadata
import com.example.data.model.Stockist
import com.example.data.model.StockistProductStock
import com.example.data.model.TourProgramme
import com.example.data.model.TourProgrammeEntry
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.PobLineItem
import com.example.data.model.PobOrder
import com.example.data.model.PriceListItem
import com.example.data.model.PurchaseBillItem
import com.example.data.model.ReconciliationItem
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.StockLedgerEntry
import com.example.data.model.StockReconciliation
import com.example.data.model.StockStatementItem
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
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
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed interface ProfileResolution {
    data class Ready(val profile: UserProfile) : ProfileResolution
    data class NeedsMrSelection(
        val availableMrs: List<MrStaff>,
        val mrAccounts: List<MrAccountConfig>
    ) : ProfileResolution
    data class Unauthorized(
        val email: String,
        val reason: String
    ) : ProfileResolution
}

interface SalesGateway {
    suspend fun loadOrProvisionUserProfile(): Result<ProfileResolution>
    suspend fun registerMrProfile(mrStaff: MrStaff): Result<UserProfile>
    fun observeUsers(isAdmin: Boolean, userId: String): Flow<List<UserProfile>>
    fun observeMrAccounts(isAdmin: Boolean, userMrId: String): Flow<List<MrAccountConfig>>
    suspend fun saveMrAccountConfig(
        mrStaff: MrStaff,
        assignedEmail: String,
        defaultMonthlyTarget: Double,
        defaultPobTarget: Double
    ): Result<Unit>
    fun observeDailyReports(isAdmin: Boolean, userMrId: String): Flow<List<DailyReport>>
    fun observeDoctors(isAdmin: Boolean, userMrId: String): Flow<List<Doctor>>
    fun observeDoctorVisits(isAdmin: Boolean, userMrId: String): Flow<List<DoctorVisit>>
    fun observePobOrders(isAdmin: Boolean, userMrId: String): Flow<List<PobOrder>>
    fun observeMonthlyTargets(isAdmin: Boolean, userMrId: String): Flow<List<MonthlyTarget>>
    suspend fun saveDailyReport(
        existingId: String?,
        mrStaff: MrStaff,
        reportDate: String,
        route: String,
        doctorCalls: Long,
        retailCalls: Long,
        pobAmount: Double,
        secondarySales: Double,
        remarks: String,
        clientDocId: String? = null,
        status: String = "DRAFT",
        selectedDoctorIds: List<String> = emptyList()
    ): Result<Unit>
    suspend fun deleteDailyReport(reportId: String): Result<Unit>
    suspend fun reopenDailyReport(reportId: String): Result<Unit> = Result.failure(UnsupportedOperationException("Reopen is not supported by this gateway."))
    suspend fun saveDoctor(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        location: String,
        specialty: String,
        phone: String,
        clientDocId: String? = null
    ): Result<Unit>
    suspend fun deleteDoctor(doctorId: String): Result<Unit>
    suspend fun logDoctorVisit(
        doctor: Doctor,
        visitDate: String,
        remarks: String,
        productsDetailed: String,
        clientDocId: String? = null
    ): Result<Unit>
    suspend fun deleteDoctorVisit(visitId: String): Result<Unit>
    suspend fun savePobOrder(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        items: List<PobLineItem>,
        remarks: String,
        clientDocId: String? = null
    ): Result<Unit>
    suspend fun deletePobOrder(orderId: String): Result<Unit>
    suspend fun saveMonthlyTarget(
        mrStaff: MrStaff,
        monthKey: String,
        secondarySalesTarget: Double,
        pobTarget: Double
    ): Result<Unit>

    // Smart Image Scanner
    fun observeScannedPriceLists(isAdmin: Boolean, userMrId: String): Flow<List<ScannedPriceList>>
    fun observeScannedStockStatements(isAdmin: Boolean, userMrId: String): Flow<List<ScannedStockStatement>>
    fun observeScannedOrderDocuments(isAdmin: Boolean, userMrId: String): Flow<List<ScannedOrderDocument>>

    suspend fun saveScannedPriceList(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        effectiveDate: String,
        title: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PriceListItem>,
        remarks: String,
        allowDuplicate: Boolean = false,
        clientDocId: String? = null
    ): Result<Unit>

    suspend fun deleteScannedPriceList(listId: String): Result<Unit>

    suspend fun saveScannedStockStatement(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<StockStatementItem>,
        remarks: String,
        allowDuplicate: Boolean = false,
        clientDocId: String? = null
    ): Result<Unit>

    suspend fun deleteScannedStockStatement(statementId: String): Result<Unit>

    suspend fun saveScannedOrderWithPob(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        orderDate: String,
        partyName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<ScannedOrderItem>,
        remarks: String,
        allowDuplicate: Boolean = false,
        clientDocId: String? = null
    ): Result<String>

    suspend fun deleteScannedOrderDocument(scanOrderId: String): Result<Unit>

    // Automatic Inventory Management
    fun observeMainStock(): Flow<List<MainStockItem>> = emptyFlow()
    fun observeStockLedger(isAdmin: Boolean, userMrId: String): Flow<List<StockLedgerEntry>> = emptyFlow()
    fun observePurchaseBills(isAdmin: Boolean): Flow<List<CompanyPurchaseBill>> = emptyFlow()
    fun observeStockReconciliations(isAdmin: Boolean): Flow<List<StockReconciliation>> = emptyFlow()

    suspend fun cancelPobOrder(orderId: String, reason: String): Result<Unit> = Result.success(Unit)
    suspend fun initializeCatalogOpeningStock(defaultOpeningQty: Long = 0L): Result<Int> = Result.success(0)
    suspend fun upsertMainStockOpening(
        productCode: String,
        productName: String,
        category: String,
        packSize: String,
        stockQty: Long,
        lowStockThreshold: Long,
        unitMrp: Double,
        unitPtr: Double,
        remarks: String
    ): Result<Unit> = Result.success(Unit)

    suspend fun uploadCompanyPurchaseBill(
        uploadedByName: String,
        uploadedByEmail: String,
        billDate: String,
        supplierName: String,
        invoiceNumber: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PurchaseBillItem>,
        remarks: String,
        allowDuplicate: Boolean = false,
        clientDocId: String? = null
    ): Result<String> = Result.success("")

    suspend fun approveCompanyPurchaseBill(billId: String): Result<Unit> = Result.success(Unit)
    suspend fun rejectCompanyPurchaseBill(billId: String, reason: String): Result<Unit> = Result.success(Unit)

    suspend fun uploadStockReconciliation(
        uploadedByName: String,
        uploadedByEmail: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        physicalItems: List<ReconciliationItem>,
        remarks: String,
        allowDuplicate: Boolean = false,
        clientDocId: String? = null
    ): Result<String> = Result.success("")

    suspend fun approveStockReconciliation(recId: String): Result<Unit> = Result.success(Unit)
    suspend fun rejectStockReconciliation(recId: String, reason: String): Result<Unit> = Result.success(Unit)

    // Enterprise 15-Section Management System
    fun observeStockists(isAdmin: Boolean, userMrId: String): Flow<List<Stockist>> = emptyFlow()
    fun observeProductMaster(): Flow<List<ProductPackVariant>> = emptyFlow()
    fun observeStockistStocks(isAdmin: Boolean, userMrId: String): Flow<List<StockistProductStock>> = emptyFlow()
    fun observePrimaryOrders(isAdmin: Boolean, userMrId: String): Flow<List<PrimaryOrder>> = emptyFlow()
    fun observeTourProgrammes(isAdmin: Boolean, userMrId: String): Flow<List<TourProgramme>> = emptyFlow()
    fun observeAppSettings(): Flow<AppSettingsConfig> = flow { emit(AppSettingsConfig()) }

    suspend fun savePobOrderWithStockist(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        stockistId: String,
        stockistName: String,
        items: List<PobLineItem>,
        remarks: String,
        clientDocId: String? = null
    ): Result<Unit> = savePobOrder(existingId, mrStaff, orderDate, partyName, items, remarks, clientDocId)

    suspend fun saveStockist(
        existingId: String?,
        mrStaff: MrStaff,
        stockistName: String,
        ownerName: String,
        mobile: String,
        address: String,
        status: String,
        monthKey: String
    ): Result<String> = Result.success("")

    suspend fun saveProductPackVariant(variant: ProductPackVariant): Result<String> = Result.success("")

    suspend fun upsertStockistProductStock(
        stockist: Stockist,
        variant: ProductPackVariant,
        monthKey: String,
        openingQty: Long,
        openingValue: Double,
        primaryPurchaseQty: Long,
        primaryPurchaseValue: Double,
        secondarySalesQty: Long,
        secondarySalesValue: Double,
        pobQty: Long = 0L,
        pobValue: Double = 0.0,
        lastSaleDate: String = "",
        carriedForwardFromMonth: String = ""
    ): Result<String> = Result.success("")

    suspend fun carryForwardClosingToNextOpening(
        stockist: Stockist,
        targetMonthKey: String
    ): Result<Int> = Result.success(0)

    suspend fun savePrimaryOrder(
        mrStaff: MrStaff,
        stockist: Stockist,
        orderDate: String,
        items: List<PrimaryOrderItem>,
        remarks: String,
        sourceDocumentHash: String = "",
        billMetadata: PurchaseBillMetadata = PurchaseBillMetadata()
    ): Result<String> = Result.success("")

    suspend fun saveDoctorExtended(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        clinicName: String,
        specialty: String,
        phone: String,
        address: String,
        city: String,
        area: String,
        route: String,
        gpsLat: Double,
        gpsLng: Double,
        isAdmin: Boolean
    ): Result<String> = Result.success("")

    suspend fun approveOrRejectDoctor(
        doctorId: String,
        approve: Boolean,
        rejectionReason: String = ""
    ): Result<Unit> = Result.success(Unit)

    suspend fun logDoctorVisitWithGps(
        doctor: Doctor,
        visitDate: String,
        checkInTime: String,
        route: String,
        remarks: String,
        productsDetailed: String,
        gpsLat: Double,
        gpsLng: Double,
        gpsAccuracyMeters: Double,
        distanceFromDoctorMeters: Double,
        verificationStatus: String,
        exceptionReason: String
    ): Result<Unit> = Result.success(Unit)

    suspend fun decideVisitException(
        visitId: String,
        doctorId: String,
        visitDate: String,
        approve: Boolean
    ): Result<Unit> = Result.success(Unit)

    suspend fun saveTourProgramme(
        existingId: String?,
        mrStaff: MrStaff,
        monthKey: String,
        hq: String,
        title: String,
        entries: List<TourProgrammeEntry>,
        pdfFileName: String,
        pdfLocalPath: String,
        pdfHash: String,
        remarks: String,
        isAdmin: Boolean
    ): Result<String> = Result.success("")

    suspend fun approveOrRejectTourProgramme(
        programmeId: String,
        approve: Boolean,
        approverName: String,
        rejectionReason: String = ""
    ): Result<Unit> = Result.success(Unit)

    suspend fun saveAppSettings(
        geofenceRadiusMeters: Double,
        doctorReminderDays: Long,
        nonMovingThresholdDays: Long,
        updatedByName: String
    ): Result<Unit> = Result.success(Unit)
}

class SalesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : SalesGateway {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val scannerDelegate = ScannerRepositoryDelegate(db, auth)
    private val inventoryDelegate = InventoryRepositoryDelegate(db, auth)
    private val enterpriseDelegate = EnterpriseRepositoryDelegate(db, auth)

    private fun resolveNewDocRef(collectionName: String, clientDocId: String?) =
        if (!clientDocId.isNullOrBlank() &&
            clientDocId.length in 1..128 &&
            clientDocId.matches(VALID_DOC_ID_REGEX)
        ) {
            db.collection(collectionName).document(clientDocId)
        } else {
            db.collection(collectionName).document()
        }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private suspend fun fetchMrAccountConfig(mrStaff: MrStaff): MrAccountConfig? {
        val snap = db.collection("mr_accounts").document(mrStaff.id).get().await()
        return if (snap.exists()) {
            snap.toObject(MrAccountConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else {
            null
        }
    }

    private suspend fun fetchAllMrAccountConfigs(): List<MrAccountConfig> =
        MrStaff.entries.mapNotNull { mr ->
            fetchMrAccountConfig(mr) ?: MrAccountConfig(
                id = mr.id,
                mrId = mr.id,
                mrName = mr.displayName,
                territory = mr.territory,
                assignedEmail = "",
                claimedUid = "",
                defaultMonthlyTarget = mr.defaultMonthlyTarget,
                defaultPobTarget = mr.defaultPobTarget
            )
        }

    private fun isUserAuthorizedForMrAccount(
        account: MrAccountConfig?,
        uid: String,
        normalizedEmail: String
    ): Boolean {
        if (account == null) return true
        val emailOk = account.assignedEmail.isBlank() ||
            account.assignedEmail.equals(normalizedEmail, ignoreCase = true)
        val uidOk = account.claimedUid.isBlank() || account.claimedUid == uid
        return emailOk && uidOk
    }

    private suspend fun ensureMrProfileAndClaim(
        uid: String,
        email: String,
        mrStaff: MrStaff,
        existingAccount: MrAccountConfig?
    ): UserProfile {
        val normalizedEmail = email.trim().lowercase()
        val userRef = db.collection("users").document(uid)
        val mrAccountRef = db.collection("mr_accounts").document(mrStaff.id)
        val batch = db.batch()
        val userSnap = userRef.get().await()
        if (userSnap.exists()) {
            val existingRole = userSnap.getString("role")
            val existingMrId = userSnap.getString("mrId")
            require(existingRole == "MR" && existingMrId == mrStaff.id) {
                "Existing user profile is locked to $existingMrId ($existingRole) and cannot be reassigned without ASM Admin."
            }
            if (userSnap.getTimestamp("createdAt") != null) {
                batch.update(
                    userRef,
                    mapOf(
                        "name" to mrStaff.displayName,
                        "email" to normalizedEmail,
                        "role" to "MR",
                        "mrId" to mrStaff.id,
                        "territory" to mrStaff.territory,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "name" to mrStaff.displayName,
                        "email" to normalizedEmail,
                        "role" to "MR",
                        "mrId" to mrStaff.id,
                        "territory" to mrStaff.territory,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        } else {
            val userPayload = mapOf(
                "userId" to uid,
                "name" to mrStaff.displayName,
                "email" to normalizedEmail,
                "role" to "MR",
                "mrId" to mrStaff.id,
                "territory" to mrStaff.territory,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(userRef, userPayload)
        }

        val accountSnap = mrAccountRef.get().await()
        if (accountSnap.exists()) {
            batch.update(
                mrAccountRef,
                mapOf(
                    "assignedEmail" to normalizedEmail,
                    "claimedUid" to uid,
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } else {
            batch.set(
                mrAccountRef,
                mapOf(
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "territory" to mrStaff.territory,
                    "assignedEmail" to normalizedEmail,
                    "claimedUid" to uid,
                    "defaultMonthlyTarget" to (existingAccount?.defaultMonthlyTarget ?: mrStaff.defaultMonthlyTarget),
                    "defaultPobTarget" to (existingAccount?.defaultPobTarget ?: mrStaff.defaultPobTarget),
                    "updatedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()

        return userRef.get().await()
            .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: UserProfile(
                id = uid,
                userId = uid,
                name = mrStaff.displayName,
                email = normalizedEmail,
                role = "MR",
                mrId = mrStaff.id,
                territory = mrStaff.territory
            )
    }

    override suspend fun loadOrProvisionUserProfile(): Result<ProfileResolution> =
        try {
            val uid = requireUserId()
            val user = auth.currentUser!!
            // Refresh the Firebase Auth user and ID token before Firestore authorization.
            // This ensures the email_verified claim used by Firestore Rules is current.
            user.reload().await()
            user.getIdToken(true).await()
            val email = user.email.orEmpty().trim()
            val normalizedEmail = email.lowercase()
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()

            // Always guarantee ASM Admin gets ASM workspace while preserving createdAt
            // The ASM administrator account is bound to this Firebase Auth UID.
            // This avoids blocking the known admin account if the email_verified claim is stale.
            if (uid == "0JrrGjMFkMZvbS3HREGsNAJh3Pr2" || (normalizedEmail == ASM_ADMIN_EMAIL.lowercase() && user.isEmailVerified)) {
                if (snap.exists()) {
                    val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (existing != null &&
                        UserRole.fromString(existing.role) == UserRole.ASM &&
                        existing.mrId == "asm_prashant" &&
                        existing.email.equals(normalizedEmail, ignoreCase = true)
                    ) {
                        return Result.success(ProfileResolution.Ready(existing))
                    }
                    if (snap.getTimestamp("createdAt") != null) {
                        docRef.update(
                            mapOf(
                                "name" to ASM_ADMIN_NAME,
                                "email" to normalizedEmail,
                                "role" to "ASM",
                                "mrId" to "asm_prashant",
                                "territory" to "Maharashtra Division",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        docRef.set(
                            mapOf(
                                "userId" to uid,
                                "name" to ASM_ADMIN_NAME,
                                "email" to normalizedEmail,
                                "role" to "ASM",
                                "mrId" to "asm_prashant",
                                "territory" to "Maharashtra Division",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } else {
                    val payload = mapOf(
                        "userId" to uid,
                        "name" to ASM_ADMIN_NAME,
                        "email" to normalizedEmail,
                        "role" to "ASM",
                        "mrId" to "asm_prashant",
                        "territory" to "Maharashtra Division",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.set(payload).await()
                }
                val resolved = docRef.get().await()
                    .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(
                        id = uid,
                        userId = uid,
                        name = ASM_ADMIN_NAME,
                        email = normalizedEmail,
                        role = "ASM",
                        mrId = "asm_prashant",
                        territory = "Maharashtra Division"
                    )
                return Result.success(ProfileResolution.Ready(resolved))
            }

            // Check configured MR account bindings
            val dayanandAcc = fetchMrAccountConfig(MrStaff.DAYANAND)
            val sureshAcc = fetchMrAccountConfig(MrStaff.SURESH)
            val allAccounts = listOfNotNull(
                dayanandAcc ?: MrAccountConfig(
                    id = MrStaff.DAYANAND.id,
                    mrId = MrStaff.DAYANAND.id,
                    mrName = MrStaff.DAYANAND.displayName,
                    territory = MrStaff.DAYANAND.territory,
                    defaultMonthlyTarget = MrStaff.DAYANAND.defaultMonthlyTarget,
                    defaultPobTarget = MrStaff.DAYANAND.defaultPobTarget
                ),
                sureshAcc ?: MrAccountConfig(
                    id = MrStaff.SURESH.id,
                    mrId = MrStaff.SURESH.id,
                    mrName = MrStaff.SURESH.displayName,
                    territory = MrStaff.SURESH.territory,
                    defaultMonthlyTarget = MrStaff.SURESH.defaultMonthlyTarget,
                    defaultPobTarget = MrStaff.SURESH.defaultPobTarget
                )
            )

            // If user already has an MR profile, verify role + mrId + slot binding strictly
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) {
                    if (existing.role != "MR" ||
                        (existing.mrId != MrStaff.DAYANAND.id && existing.mrId != MrStaff.SURESH.id)
                    ) {
                        return Result.success(
                            ProfileResolution.Unauthorized(
                                email = email,
                                reason = "Your profile role (${existing.role}) is not authorized for this account. Contact ASM $ASM_ADMIN_NAME."
                            )
                        )
                    }
                    val mr = MrStaff.fromId(existing.mrId)
                    val slotAcc = if (mr == MrStaff.DAYANAND) dayanandAcc else sureshAcc
                    val otherMr = if (mr == MrStaff.DAYANAND) MrStaff.SURESH else MrStaff.DAYANAND
                    val otherAcc = if (otherMr == MrStaff.DAYANAND) dayanandAcc else sureshAcc

                    if (!isUserAuthorizedForMrAccount(slotAcc, uid, normalizedEmail)) {
                        return Result.success(
                            ProfileResolution.Unauthorized(
                                email = email,
                                reason = "This ${mr.displayName} account is assigned to a different Google account. Contact ASM $ASM_ADMIN_NAME."
                            )
                        )
                    }
                    if (otherAcc != null &&
                        (otherAcc.claimedUid == uid ||
                            (normalizedEmail.isNotBlank() && otherAcc.assignedEmail.equals(normalizedEmail, ignoreCase = true)))
                    ) {
                        return Result.success(
                            ProfileResolution.Unauthorized(
                                email = email,
                                reason = "This Google account is assigned to ${otherMr.displayName}, not ${mr.displayName}. Contact ASM $ASM_ADMIN_NAME."
                            )
                        )
                    }

                    // Keep /users/{uid}.email synchronized without touching createdAt or role
                    if (normalizedEmail.isNotBlank() && !existing.email.equals(normalizedEmail, ignoreCase = true)) {
                        runCatching {
                            docRef.update(
                                mapOf(
                                    "email" to normalizedEmail,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }

                    // Backfill /mr_accounts/{mrId} safely if missing or unlinked for legacy MR users
                    if (user.isEmailVerified && normalizedEmail.isNotBlank()) {
                        if (slotAcc == null) {
                            runCatching {
                                db.collection("mr_accounts").document(mr.id).set(
                                    mapOf(
                                        "mrId" to mr.id,
                                        "mrName" to mr.displayName,
                                        "territory" to mr.territory,
                                        "assignedEmail" to normalizedEmail,
                                        "claimedUid" to uid,
                                        "defaultMonthlyTarget" to mr.defaultMonthlyTarget,
                                        "defaultPobTarget" to mr.defaultPobTarget,
                                        "updatedByUid" to uid,
                                        "createdAt" to FieldValue.serverTimestamp(),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        } else if (slotAcc.claimedUid.isBlank() || slotAcc.assignedEmail.isBlank()) {
                            runCatching {
                                db.collection("mr_accounts").document(mr.id).update(
                                    mapOf(
                                        "assignedEmail" to normalizedEmail,
                                        "claimedUid" to uid,
                                        "updatedByUid" to uid,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        }
                    }
                    return Result.success(ProfileResolution.Ready(existing))
                }
            }

            // New user: check if their verified email matches an ASM-assigned MR slot
            if (user.isEmailVerified && normalizedEmail.isNotBlank()) {
                val preAssignedMr = when {
                    dayanandAcc?.assignedEmail?.equals(normalizedEmail, ignoreCase = true) == true ->
                        MrStaff.DAYANAND to dayanandAcc
                    sureshAcc?.assignedEmail?.equals(normalizedEmail, ignoreCase = true) == true ->
                        MrStaff.SURESH to sureshAcc
                    else -> null
                }
                if (preAssignedMr != null) {
                    val (mr, slotAcc) = preAssignedMr
                    if (slotAcc.claimedUid.isNotBlank() && slotAcc.claimedUid != uid) {
                        return Result.success(
                            ProfileResolution.Unauthorized(
                                email = email,
                                reason = "${mr.displayName}'s login is already bound to another device/account. Ask ASM $ASM_ADMIN_NAME to reset it."
                            )
                        )
                    }
                    val provisioned = ensureMrProfileAndClaim(uid, normalizedEmail, mr, slotAcc)
                    return Result.success(ProfileResolution.Ready(provisioned))
                }
            }

            // Otherwise, see which MR slots are still unclaimed/unassigned
            val availableMrs = MrStaff.entries.filter { mr ->
                val acc = if (mr == MrStaff.DAYANAND) dayanandAcc else sureshAcc
                acc == null || (acc.assignedEmail.isBlank() && acc.claimedUid.isBlank())
            }

            if (availableMrs.isEmpty()) {
                Result.success(
                    ProfileResolution.Unauthorized(
                        email = email,
                        reason = "All MR and ASM accounts are already assigned to authorized Google emails. Please sign in with the Google account configured by $ASM_ADMIN_NAME."
                    )
                )
            } else {
                Result.success(ProfileResolution.NeedsMrSelection(availableMrs, allAccounts))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }

    override suspend fun registerMrProfile(mrStaff: MrStaff): Result<UserProfile> =
        try {
            val uid = requireUserId()
            val user = auth.currentUser!!
            val email = user.email.orEmpty().trim()
            val normalizedEmail = email.lowercase()
            require(normalizedEmail != ASM_ADMIN_EMAIL.lowercase()) {
                "ASM Admin account cannot be registered as an MR."
            }
            require(user.isEmailVerified && normalizedEmail.isNotBlank()) {
                "A verified Google email is required to register an MR account."
            }

            val slotAcc = fetchMrAccountConfig(mrStaff)
            require(isUserAuthorizedForMrAccount(slotAcc, uid, normalizedEmail)) {
                "${mrStaff.displayName} is already assigned to another Google account."
            }
            val otherMr = if (mrStaff == MrStaff.DAYANAND) MrStaff.SURESH else MrStaff.DAYANAND
            val otherAcc = fetchMrAccountConfig(otherMr)
            require(
                otherAcc == null ||
                    (otherAcc.claimedUid != uid && !otherAcc.assignedEmail.equals(normalizedEmail, ignoreCase = true))
            ) {
                "This Google account is already bound to ${otherMr.displayName}. Each MR must use a separate Google account."
            }

            val created = ensureMrProfileAndClaim(uid, normalizedEmail, mrStaff, slotAcc)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }

    override fun observeUsers(isAdmin: Boolean, userId: String): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val query = if (isAdmin) {
            db.collection("users")
        } else {
            db.collection("users").whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, "users")
                    }
                    throw error
                }
        )
    }

    override fun observeMrAccounts(isAdmin: Boolean, userMrId: String): Flow<List<MrAccountConfig>> =
        observeCollection("mr_accounts", isAdmin, userMrId, MrAccountConfig::class.java)

    override suspend fun saveMrAccountConfig(
        mrStaff: MrStaff,
        assignedEmail: String,
        defaultMonthlyTarget: Double,
        defaultPobTarget: Double
    ): Result<Unit> {
        val path = "mr_accounts/${mrStaff.id}"
        return try {
            val uid = requireUserId()
            val cleanEmail = assignedEmail.trim().lowercase().take(150)
            require(cleanEmail != ASM_ADMIN_EMAIL.lowercase()) {
                "MR email cannot be the same as ASM Admin ($ASM_ADMIN_EMAIL)."
            }
            if (cleanEmail.isNotEmpty()) {
                require(cleanEmail.contains("@") && cleanEmail.contains(".")) {
                    "Enter a valid Google email address or leave blank."
                }
            }
            val otherMr = if (mrStaff == MrStaff.DAYANAND) MrStaff.SURESH else MrStaff.DAYANAND
            val otherAcc = fetchMrAccountConfig(otherMr)
            if (cleanEmail.isNotEmpty() && otherAcc != null && otherAcc.assignedEmail.equals(cleanEmail, ignoreCase = true)) {
                throw IllegalArgumentException("${otherMr.displayName} is already assigned to $cleanEmail. Use separate Google emails for each MR.")
            }

            val safeSec = defaultMonthlyTarget.coerceIn(0.0, 50_000_000.0)
            val safePob = defaultPobTarget.coerceIn(0.0, 50_000_000.0)
            val docRef = db.collection("mr_accounts").document(mrStaff.id)
            val existingSnap = docRef.get().await()
            val existing = existingSnap.toObject(MrAccountConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val preservedClaimedUid = if (existing != null &&
                cleanEmail.isNotEmpty() &&
                existing.assignedEmail.equals(cleanEmail, ignoreCase = true)
            ) {
                existing.claimedUid
            } else {
                ""
            }

            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "mrName" to mrStaff.displayName,
                        "territory" to mrStaff.territory,
                        "assignedEmail" to cleanEmail,
                        "claimedUid" to preservedClaimedUid,
                        "defaultMonthlyTarget" to safeSec,
                        "defaultPobTarget" to safePob,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "territory" to mrStaff.territory,
                        "assignedEmail" to cleanEmail,
                        "claimedUid" to preservedClaimedUid,
                        "defaultMonthlyTarget" to safeSec,
                        "defaultPobTarget" to safePob,
                        "updatedByUid" to uid,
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

    private fun <T> observeCollection(
        collectionName: String,
        isAdmin: Boolean,
        userMrId: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val query = if (isAdmin) {
            db.collection(collectionName)
        } else {
            db.collection(collectionName).whereEqualTo("mrId", userMrId)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionName)
                    }
                    throw error
                }
        )
    }

    override fun observeDailyReports(isAdmin: Boolean, userMrId: String): Flow<List<DailyReport>> =
        observeCollection("daily_reports", isAdmin, userMrId, DailyReport::class.java)

    override fun observeDoctors(isAdmin: Boolean, userMrId: String): Flow<List<Doctor>> =
        observeCollection("doctors", isAdmin, userMrId, Doctor::class.java)

    override fun observeDoctorVisits(isAdmin: Boolean, userMrId: String): Flow<List<DoctorVisit>> =
        observeCollection("doctor_visits", isAdmin, userMrId, DoctorVisit::class.java)

    override fun observePobOrders(isAdmin: Boolean, userMrId: String): Flow<List<PobOrder>> =
        observeCollection("pob_orders", isAdmin, userMrId, PobOrder::class.java)

    override fun observeMonthlyTargets(isAdmin: Boolean, userMrId: String): Flow<List<MonthlyTarget>> =
        observeCollection("monthly_targets", isAdmin, userMrId, MonthlyTarget::class.java)

    // --- Daily Report CRUD ---

    override suspend fun saveDailyReport(
        existingId: String?,
        mrStaff: MrStaff,
        reportDate: String,
        route: String,
        doctorCalls: Long,
        retailCalls: Long,
        pobAmount: Double,
        secondarySales: Double,
        remarks: String,
        clientDocId: String?,
        status: String,
        selectedDoctorIds: List<String>
    ): Result<Unit> {
        val path = if (existingId.isNullOrBlank()) "daily_reports" else "daily_reports/$existingId"
        return try {
            val uid = requireUserId()
            val cleanDate = reportDate.trim()
            require(cleanDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Date must be YYYY-MM-DD" }
            val monthKey = cleanDate.substring(0, 7)
            val cleanRoute = route.trim().take(200)
            require(cleanRoute.isNotEmpty()) { "Route is required" }
            val cleanRemarks = remarks.trim().take(500)
            val safeDocCalls = doctorCalls.coerceIn(0L, 500L)
            val safeRetCalls = retailCalls.coerceIn(0L, 500L)
            val safePob = pobAmount.coerceIn(0.0, 10_000_000.0)
            val safeSecSales = secondarySales.coerceIn(0.0, 10_000_000.0)
            val cleanStatus = status.uppercase()
            require(cleanStatus in setOf("DRAFT", "CLOSED")) { "Invalid daily report status." }

            if (existingId.isNullOrBlank()) {
                val docRef = resolveNewDocRef("daily_reports", clientDocId)
                val payload = mapOf(
                    "ownerUid" to uid,
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "reportDate" to cleanDate,
                    "monthKey" to monthKey,
                    "route" to cleanRoute,
                    "selectedDoctorIds" to selectedDoctorIds.distinct().filter { it.isNotBlank() },
                    "doctorCalls" to safeDocCalls,
                    "retailCalls" to safeRetCalls,
                    "pobAmount" to safePob,
                    "secondarySales" to safeSecSales,
                    "remarks" to cleanRemarks,
                    "status" to cleanStatus,
                    "closedByUid" to if (cleanStatus == "CLOSED") uid else "",
                    "closedAt" to if (cleanStatus == "CLOSED") FieldValue.serverTimestamp() else null,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = db.collection("daily_reports").document(existingId)
                val current = docRef.get().await()
                require(current.exists()) { "Daily report not found." }
                require(!current.getString("status").equals("CLOSED", ignoreCase = true)) {
                    "This day is closed. Ask ASM to reopen it before editing."
                }
                val updates = mapOf(
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "reportDate" to cleanDate,
                    "monthKey" to monthKey,
                    "route" to cleanRoute,
                    "doctorCalls" to safeDocCalls,
                    "retailCalls" to safeRetCalls,
                    "pobAmount" to safePob,
                    "secondarySales" to safeSecSales,
                    "remarks" to cleanRemarks,
                    "status" to cleanStatus,
                    "closedByUid" to if (cleanStatus == "CLOSED") uid else "",
                    "closedAt" to if (cleanStatus == "CLOSED") FieldValue.serverTimestamp() else null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDailyReport(reportId: String): Result<Unit> =
        try {
            requireUserId()
            require(reportId.isNotBlank()) { "Report ID cannot be blank" }
            db.collection("daily_reports").document(reportId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "daily_reports/$reportId")
            Result.failure(e)
        }

    override suspend fun reopenDailyReport(reportId: String): Result<Unit> =
        try {
            val uid = requireUserId()
            require(reportId.isNotBlank()) { "Report ID cannot be blank" }
            val ref = db.collection("daily_reports").document(reportId)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                require(snap.exists()) { "Daily report not found." }
                require(snap.getString("status").equals("CLOSED", ignoreCase = true)) {
                    "Only a closed report can be reopened."
                }
                tx.update(
                    ref,
                    mapOf(
                        "status" to "DRAFT",
                        "closedByUid" to "",
                        "closedAt" to null,
                        "reopenedByUid" to uid,
                        "reopenedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "daily_reports/$reportId")
            Result.failure(e)
        }

    // --- Doctor CRM & Visit CRUD ---

    override suspend fun saveDoctor(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        location: String,
        specialty: String,
        phone: String,
        clientDocId: String?
    ): Result<Unit> {
        val path = if (existingId.isNullOrBlank()) "doctors" else "doctors/$existingId"
        return try {
            val uid = requireUserId()
            val cleanName = doctorName.trim().take(120)
            val cleanLocation = location.trim().take(150)
            val cleanSpecialty = specialty.trim().take(100)
            val cleanPhone = phone.trim().take(20)
            require(cleanName.length >= 2) { "Doctor name must be at least 2 characters" }
            require(cleanLocation.length >= 2) { "Location must be at least 2 characters" }
            require(cleanSpecialty.length >= 2) { "Specialty is required" }

            if (existingId.isNullOrBlank()) {
                val docRef = resolveNewDocRef("doctors", clientDocId)
                val payload = mapOf(
                    "ownerUid" to uid,
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "doctorName" to cleanName,
                    "location" to cleanLocation,
                    "specialty" to cleanSpecialty,
                    "phone" to cleanPhone,
                    "totalVisits" to 0L,
                    "lastVisitDate" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = db.collection("doctors").document(existingId)
                val updates = mapOf(
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "doctorName" to cleanName,
                    "location" to cleanLocation,
                    "specialty" to cleanSpecialty,
                    "phone" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDoctor(doctorId: String): Result<Unit> =
        try {
            requireUserId()
            require(doctorId.isNotBlank()) { "Doctor ID cannot be blank" }
            db.collection("doctors").document(doctorId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "doctors/$doctorId")
            Result.failure(e)
        }

    override suspend fun logDoctorVisit(
        doctor: Doctor,
        visitDate: String,
        remarks: String,
        productsDetailed: String,
        clientDocId: String?
    ): Result<Unit> =
        try {
            val uid = requireUserId()
            require(doctor.id.isNotBlank()) { "Doctor ID must not be blank" }
            val cleanDate = visitDate.trim()
            require(cleanDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Visit date must be YYYY-MM-DD" }
            val cleanRemarks = remarks.trim().take(500)
            require(cleanRemarks.isNotEmpty()) { "Visit remarks are required" }
            val cleanProducts = productsDetailed.trim().take(300)

            val visitRef = resolveNewDocRef("doctor_visits", clientDocId)
            val doctorRef = db.collection("doctors").document(doctor.id)

            val visitPayload = mapOf(
                "ownerUid" to uid,
                "mrId" to doctor.mrId,
                "mrName" to doctor.mrName,
                "doctorId" to doctor.id,
                "doctorName" to doctor.doctorName,
                "visitDate" to cleanDate,
                "remarks" to cleanRemarks,
                "productsDetailed" to cleanProducts,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(visitRef, visitPayload)
            batch.update(
                doctorRef,
                mapOf(
                    "totalVisits" to FieldValue.increment(1L),
                    "lastVisitDate" to cleanDate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "doctor_visits")
            Result.failure(e)
        }

    override suspend fun deleteDoctorVisit(visitId: String): Result<Unit> =
        try {
            requireUserId()
            require(visitId.isNotBlank()) { "Visit ID cannot be blank" }
            db.collection("doctor_visits").document(visitId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "doctor_visits/$visitId")
            Result.failure(e)
        }

    // --- POB Order CRUD (with 20% discount & atomic Main Stock deduction/reversal) ---

    override suspend fun savePobOrder(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        items: List<PobLineItem>,
        remarks: String,
        clientDocId: String?
    ): Result<Unit> =
        inventoryDelegate.savePobOrderTransactional(
            existingId = existingId,
            mrStaff = mrStaff,
            orderDate = orderDate,
            partyName = partyName,
            items = items,
            remarks = remarks,
            clientDocId = clientDocId
        ).map { Unit }

    override suspend fun deletePobOrder(orderId: String): Result<Unit> =
        inventoryDelegate.deletePobOrderSafely(orderId)

    override suspend fun cancelPobOrder(orderId: String, reason: String): Result<Unit> =
        inventoryDelegate.cancelPobOrder(orderId, reason)

    // --- Monthly Targets ---

    override suspend fun saveMonthlyTarget(
        mrStaff: MrStaff,
        monthKey: String,
        secondarySalesTarget: Double,
        pobTarget: Double
    ): Result<Unit> {
        val docId = "${mrStaff.id}_$monthKey"
        val path = "monthly_targets/$docId"
        return try {
            val uid = requireUserId()
            require(monthKey.matches(Regex("^\\d{4}-\\d{2}$"))) { "Invalid month format" }
            val safeSec = secondarySalesTarget.coerceIn(0.0, 50_000_000.0)
            val safePob = pobTarget.coerceIn(0.0, 50_000_000.0)
            val docRef = db.collection("monthly_targets").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "monthKey" to monthKey,
                        "secondarySalesTarget" to safeSec,
                        "pobTarget" to safePob,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "monthKey" to monthKey,
                        "secondarySalesTarget" to safeSec,
                        "pobTarget" to safePob,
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

    // --- Smart Image Scanner Delegation ---

    override fun observeScannedPriceLists(isAdmin: Boolean, userMrId: String): Flow<List<ScannedPriceList>> =
        scannerDelegate.observePriceLists(isAdmin, userMrId)

    override fun observeScannedStockStatements(isAdmin: Boolean, userMrId: String): Flow<List<ScannedStockStatement>> =
        scannerDelegate.observeStockStatements(isAdmin, userMrId)

    override fun observeScannedOrderDocuments(isAdmin: Boolean, userMrId: String): Flow<List<ScannedOrderDocument>> =
        scannerDelegate.observeOrderDocuments(isAdmin, userMrId)

    override suspend fun saveScannedPriceList(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        effectiveDate: String,
        title: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PriceListItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<Unit> = scannerDelegate.saveScannedPriceList(
        mrStaff = mrStaff,
        uploadedByName = uploadedByName,
        uploadedByEmail = uploadedByEmail,
        uploadDate = uploadDate,
        effectiveDate = effectiveDate,
        title = title,
        sourceFileName = sourceFileName,
        sourceMimeType = sourceMimeType,
        documentHash = documentHash,
        items = items,
        remarks = remarks,
        allowDuplicate = allowDuplicate,
        clientDocId = clientDocId
    )

    override suspend fun deleteScannedPriceList(listId: String): Result<Unit> =
        scannerDelegate.deleteScannedPriceList(listId)

    override suspend fun saveScannedStockStatement(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<StockStatementItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<Unit> = scannerDelegate.saveScannedStockStatement(
        mrStaff = mrStaff,
        uploadedByName = uploadedByName,
        uploadedByEmail = uploadedByEmail,
        uploadDate = uploadDate,
        statementDate = statementDate,
        stockistName = stockistName,
        sourceFileName = sourceFileName,
        sourceMimeType = sourceMimeType,
        documentHash = documentHash,
        items = items,
        remarks = remarks,
        allowDuplicate = allowDuplicate,
        clientDocId = clientDocId
    )

    override suspend fun deleteScannedStockStatement(statementId: String): Result<Unit> =
        scannerDelegate.deleteScannedStockStatement(statementId)

    override suspend fun saveScannedOrderWithPob(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        orderDate: String,
        partyName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<ScannedOrderItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<String> = inventoryDelegate.saveScannedOrderWithPobTransactional(
        mrStaff = mrStaff,
        uploadedByName = uploadedByName,
        uploadedByEmail = uploadedByEmail,
        uploadDate = uploadDate,
        orderDate = orderDate,
        partyName = partyName,
        sourceFileName = sourceFileName,
        sourceMimeType = sourceMimeType,
        documentHash = documentHash,
        items = items,
        remarks = remarks,
        allowDuplicate = allowDuplicate,
        clientDocId = clientDocId
    )

    override suspend fun deleteScannedOrderDocument(scanOrderId: String): Result<Unit> =
        scannerDelegate.deleteScannedOrderDocument(scanOrderId)

    // --- Automatic Inventory Management Delegation ---

    override fun observeMainStock(): Flow<List<MainStockItem>> =
        inventoryDelegate.observeMainStock()

    override fun observeStockLedger(isAdmin: Boolean, userMrId: String): Flow<List<StockLedgerEntry>> =
        inventoryDelegate.observeStockLedger(isAdmin, userMrId)

    override fun observePurchaseBills(isAdmin: Boolean): Flow<List<CompanyPurchaseBill>> =
        inventoryDelegate.observePurchaseBills(isAdmin)

    override fun observeStockReconciliations(isAdmin: Boolean): Flow<List<StockReconciliation>> =
        inventoryDelegate.observeStockReconciliations(isAdmin)

    override suspend fun initializeCatalogOpeningStock(defaultOpeningQty: Long): Result<Int> =
        inventoryDelegate.initializeCatalogOpeningStock(defaultOpeningQty)

    override suspend fun upsertMainStockOpening(
        productCode: String,
        productName: String,
        category: String,
        packSize: String,
        stockQty: Long,
        lowStockThreshold: Long,
        unitMrp: Double,
        unitPtr: Double,
        remarks: String
    ): Result<Unit> = inventoryDelegate.upsertMainStockOpening(
        productCode = productCode,
        productName = productName,
        category = category,
        packSize = packSize,
        stockQty = stockQty,
        lowStockThreshold = lowStockThreshold,
        unitMrp = unitMrp,
        unitPtr = unitPtr,
        remarks = remarks
    )

    override suspend fun uploadCompanyPurchaseBill(
        uploadedByName: String,
        uploadedByEmail: String,
        billDate: String,
        supplierName: String,
        invoiceNumber: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PurchaseBillItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<String> = inventoryDelegate.uploadCompanyPurchaseBill(
        uploadedByName = uploadedByName,
        uploadedByEmail = uploadedByEmail,
        billDate = billDate,
        supplierName = supplierName,
        invoiceNumber = invoiceNumber,
        sourceFileName = sourceFileName,
        sourceMimeType = sourceMimeType,
        documentHash = documentHash,
        items = items,
        remarks = remarks,
        allowDuplicate = allowDuplicate,
        clientDocId = clientDocId
    )

    override suspend fun approveCompanyPurchaseBill(billId: String): Result<Unit> =
        inventoryDelegate.approveCompanyPurchaseBill(billId)

    override suspend fun rejectCompanyPurchaseBill(billId: String, reason: String): Result<Unit> =
        inventoryDelegate.rejectCompanyPurchaseBill(billId, reason)

    override suspend fun uploadStockReconciliation(
        uploadedByName: String,
        uploadedByEmail: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        physicalItems: List<ReconciliationItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<String> = inventoryDelegate.uploadStockReconciliation(
        uploadedByName = uploadedByName,
        uploadedByEmail = uploadedByEmail,
        statementDate = statementDate,
        stockistName = stockistName,
        sourceFileName = sourceFileName,
        sourceMimeType = sourceMimeType,
        documentHash = documentHash,
        physicalItems = physicalItems,
        remarks = remarks,
        allowDuplicate = allowDuplicate,
        clientDocId = clientDocId
    )

    override suspend fun approveStockReconciliation(recId: String): Result<Unit> =
        inventoryDelegate.approveStockReconciliation(recId)

    override suspend fun rejectStockReconciliation(recId: String, reason: String): Result<Unit> =
        inventoryDelegate.rejectStockReconciliation(recId, reason)

    // --- Enterprise 15-Section Management System Delegation ---

    override fun observeStockists(isAdmin: Boolean, userMrId: String): Flow<List<Stockist>> =
        enterpriseDelegate.observeStockists(isAdmin, userMrId)

    override fun observeProductMaster(): Flow<List<ProductPackVariant>> =
        enterpriseDelegate.observeProductMaster()

    override fun observeStockistStocks(isAdmin: Boolean, userMrId: String): Flow<List<StockistProductStock>> =
        enterpriseDelegate.observeStockistStocks(isAdmin, userMrId)

    override fun observePrimaryOrders(isAdmin: Boolean, userMrId: String): Flow<List<PrimaryOrder>> =
        enterpriseDelegate.observePrimaryOrders(isAdmin, userMrId)

    override fun observeTourProgrammes(isAdmin: Boolean, userMrId: String): Flow<List<TourProgramme>> =
        enterpriseDelegate.observeTourProgrammes(isAdmin, userMrId)

    override fun observeAppSettings(): Flow<AppSettingsConfig> =
        enterpriseDelegate.observeAppSettings()

    override suspend fun savePobOrderWithStockist(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        stockistId: String,
        stockistName: String,
        items: List<PobLineItem>,
        remarks: String,
        clientDocId: String?
    ): Result<Unit> = inventoryDelegate.savePobOrderTransactional(
        existingId = existingId,
        mrStaff = mrStaff,
        orderDate = orderDate,
        partyName = partyName,
        items = items,
        remarks = remarks,
        clientDocId = clientDocId,
        stockistId = stockistId,
        stockistName = stockistName
    ).map { Unit }

    override suspend fun saveStockist(
        existingId: String?,
        mrStaff: MrStaff,
        stockistName: String,
        ownerName: String,
        mobile: String,
        address: String,
        status: String,
        monthKey: String
    ): Result<String> = enterpriseDelegate.saveStockist(
        existingId, mrStaff, stockistName, ownerName, mobile, address, status, monthKey
    )

    override suspend fun saveProductPackVariant(variant: ProductPackVariant): Result<String> =
        enterpriseDelegate.saveProductPackVariant(variant)

    override suspend fun upsertStockistProductStock(
        stockist: Stockist,
        variant: ProductPackVariant,
        monthKey: String,
        openingQty: Long,
        openingValue: Double,
        primaryPurchaseQty: Long,
        primaryPurchaseValue: Double,
        secondarySalesQty: Long,
        secondarySalesValue: Double,
        pobQty: Long,
        pobValue: Double,
        lastSaleDate: String,
        carriedForwardFromMonth: String
    ): Result<String> = enterpriseDelegate.upsertStockistProductStock(
        stockist, variant, monthKey, openingQty, openingValue, primaryPurchaseQty, primaryPurchaseValue,
        secondarySalesQty, secondarySalesValue, pobQty, pobValue, lastSaleDate, carriedForwardFromMonth
    )

    override suspend fun carryForwardClosingToNextOpening(
        stockist: Stockist,
        targetMonthKey: String
    ): Result<Int> = enterpriseDelegate.carryForwardClosingToNextOpening(stockist, targetMonthKey)

    override suspend fun savePrimaryOrder(
        mrStaff: MrStaff,
        stockist: Stockist,
        orderDate: String,
        items: List<PrimaryOrderItem>,
        remarks: String,
        sourceDocumentHash: String,
        billMetadata: PurchaseBillMetadata
    ): Result<String> = enterpriseDelegate.savePrimaryOrder(
        mrStaff, stockist, orderDate, items, remarks, sourceDocumentHash, billMetadata
    )

    override suspend fun saveDoctorExtended(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        clinicName: String,
        specialty: String,
        phone: String,
        address: String,
        city: String,
        area: String,
        route: String,
        gpsLat: Double,
        gpsLng: Double,
        isAdmin: Boolean
    ): Result<String> = enterpriseDelegate.saveDoctorExtended(
        existingId, mrStaff, doctorName, clinicName, specialty, phone, address, city, area, route, gpsLat, gpsLng, isAdmin
    )

    override suspend fun approveOrRejectDoctor(
        doctorId: String,
        approve: Boolean,
        rejectionReason: String
    ): Result<Unit> = enterpriseDelegate.approveOrRejectDoctor(doctorId, approve, rejectionReason)

    override suspend fun logDoctorVisitWithGps(
        doctor: Doctor,
        visitDate: String,
        checkInTime: String,
        route: String,
        remarks: String,
        productsDetailed: String,
        gpsLat: Double,
        gpsLng: Double,
        gpsAccuracyMeters: Double,
        distanceFromDoctorMeters: Double,
        verificationStatus: String,
        exceptionReason: String
    ): Result<Unit> = enterpriseDelegate.logDoctorVisitWithGps(
        doctor, visitDate, checkInTime, route, remarks, productsDetailed,
        gpsLat, gpsLng, gpsAccuracyMeters, distanceFromDoctorMeters, verificationStatus, exceptionReason
    )

    override suspend fun decideVisitException(
        visitId: String,
        doctorId: String,
        visitDate: String,
        approve: Boolean
    ): Result<Unit> = enterpriseDelegate.decideVisitException(visitId, doctorId, visitDate, approve)

    override suspend fun saveTourProgramme(
        existingId: String?,
        mrStaff: MrStaff,
        monthKey: String,
        hq: String,
        title: String,
        entries: List<TourProgrammeEntry>,
        pdfFileName: String,
        pdfLocalPath: String,
        pdfHash: String,
        remarks: String,
        isAdmin: Boolean
    ): Result<String> = enterpriseDelegate.saveTourProgramme(
        existingId, mrStaff, monthKey, hq, title, entries, pdfFileName, pdfLocalPath, pdfHash, remarks, isAdmin
    )

    override suspend fun approveOrRejectTourProgramme(
        programmeId: String,
        approve: Boolean,
        approverName: String,
        rejectionReason: String
    ): Result<Unit> = enterpriseDelegate.approveOrRejectTourProgramme(programmeId, approve, approverName, rejectionReason)

    override suspend fun saveAppSettings(
        geofenceRadiusMeters: Double,
        doctorReminderDays: Long,
        nonMovingThresholdDays: Long,
        updatedByName: String
    ): Result<Unit> = enterpriseDelegate.saveAppSettings(geofenceRadiusMeters, doctorReminderDays, nonMovingThresholdDays, updatedByName)

    companion object {
        private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
