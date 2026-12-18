package com.example.data

import android.content.Context
import com.example.R
import com.example.model.BillingRecord
import com.example.model.MaintenanceRequest
import com.example.model.MeterReadingStatus
import com.example.model.MeterReadingSubmission
import com.example.model.PaymentStatus
import com.example.model.RequestCategory
import com.example.model.RequestStatus
import com.example.model.RequestUrgency
import com.example.model.StaffDirectoryEntry
import com.example.model.TariffSettings
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val BOOTSTRAP_ADMIN_EMAIL = "abdetabayissa80@gmail.com"

class RobeWaterRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("You must sign in with Google before accessing RWSSO services.")

    // --- User Profile & Admin User Management ---

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch." }
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Failed to read user profile.")
                return Result.success(existing)
            }

            val isBootstrapAdmin =
                user.email?.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) == true &&
                    user.isEmailVerified
            val assignedRole = if (isBootstrapAdmin) UserRole.ADMIN else UserRole.CUSTOMER
            val displayName = user.displayName?.takeIf { it.isNotBlank() }?.take(100)
                ?: user.email?.substringBefore('@')?.take(100)
                ?: "RWSSO User"
            val email = (user.email ?: "").take(120)

            val payload = mapOf(
                "userId" to uid,
                "fullName" to displayName,
                "email" to email,
                "phone" to "",
                "kebeleAddress" to "",
                "customerNumber" to "",
                "meterNumber" to "",
                "role" to assignedRole.name,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userRef.set(payload).await()

            if (isBootstrapAdmin) {
                val staffPayload = mapOf(
                    "userId" to uid,
                    "fullName" to displayName,
                    "role" to assignedRole.name,
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                db.collection("staff_directory").document(uid).set(staffPayload).await()
            }

            val created = userRef.get().await()
                .toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(
                    id = uid,
                    userId = uid,
                    fullName = displayName,
                    email = email,
                    role = assignedRole.name,
                    active = true,
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId"
        db.collection("users").document(userId)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.GET, path, userId)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun updateOwnProfile(
        userId: String,
        fullName: String,
        phone: String,
        kebeleAddress: String,
        customerNumber: String,
        meterNumber: String,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cannot edit another user's profile." }
            val cleanName = fullName.trim()
            require(cleanName.length in 1..100) { "Full name must be between 1 and 100 characters." }
            require(phone.trim().length <= 30) { "Phone number cannot exceed 30 characters." }
            require(kebeleAddress.trim().length <= 150) { "Kebele address cannot exceed 150 characters." }
            require(customerNumber.trim().length <= 40) { "Customer number cannot exceed 40 characters." }
            require(meterNumber.trim().length <= 40) { "Meter number cannot exceed 40 characters." }

            db.collection("users").document(uid).update(
                mapOf(
                    "fullName" to cleanName,
                    "phone" to phone.trim(),
                    "kebeleAddress" to kebeleAddress.trim(),
                    "customerNumber" to customerNumber.trim(),
                    "meterNumber" to meterNumber.trim(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    fun observeAllUsers(currentUserId: String): Flow<List<UserProfile>> = flow {
        require(currentUserId.isNotBlank())
        val path = "users"
        db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.fullName.lowercase() }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, currentUserId)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeStaffDirectory(currentUserId: String): Flow<List<StaffDirectoryEntry>> = flow {
        require(currentUserId.isNotBlank())
        val path = "staff_directory"
        db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(StaffDirectoryEntry::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.fullName.lowercase() }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, currentUserId)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun adminUpdateUserRoleAndStatus(
        targetUser: UserProfile,
        newRole: UserRole,
        active: Boolean,
    ): Result<Unit> {
        val path = "users/${targetUser.userId}"
        return try {
            requireUserId()
            require(targetUser.userId.isNotBlank()) { "Target user ID is missing." }

            val batch = db.batch()
            val userRef = db.collection("users").document(targetUser.userId)
            batch.update(
                userRef,
                mapOf(
                    "role" to newRole.name,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            val staffRef = db.collection("staff_directory").document(targetUser.userId)
            if (newRole == UserRole.CUSTOMER) {
                batch.delete(staffRef)
            } else {
                batch.set(
                    staffRef,
                    mapOf(
                        "userId" to targetUser.userId,
                        "fullName" to targetUser.fullName.ifBlank { "RWSSO Staff" }.take(100),
                        "role" to newRole.name,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Maintenance Requests & Complaints ---

    fun observeCustomerRequests(customerId: String): Flow<List<MaintenanceRequest>> = flow {
        require(customerId.isNotBlank())
        val path = "maintenance_requests"
        db.collection(path)
            .whereEqualTo("customerId", customerId)
            .snapshots()
            .map { snap ->
                snap.toObjects(MaintenanceRequest::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, customerId)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeAssignedRequests(employeeId: String): Flow<List<MaintenanceRequest>> = flow {
        require(employeeId.isNotBlank())
        val path = "maintenance_requests"
        db.collection(path)
            .whereEqualTo("assignedEmployeeId", employeeId)
            .snapshots()
            .map { snap ->
                snap.toObjects(MaintenanceRequest::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, employeeId)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeAllRequests(currentUserId: String): Flow<List<MaintenanceRequest>> = flow {
        require(currentUserId.isNotBlank())
        val path = "maintenance_requests"
        db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(MaintenanceRequest::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, currentUserId)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun submitMaintenanceRequest(
        customerName: String,
        customerPhone: String,
        kebeleAddress: String,
        meterNumber: String,
        category: RequestCategory,
        urgency: RequestUrgency,
        title: String,
        description: String,
    ): Result<Unit> {
        var docPath = "maintenance_requests"
        return try {
            val uid = requireUserId()
            val cleanName = customerName.trim()
            val cleanAddress = kebeleAddress.trim()
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            require(cleanName.length in 1..100) { "Customer name is required." }
            require(cleanAddress.length in 1..150) { "Kebele / location address is required." }
            require(cleanTitle.length in 3..120) { "Title must be between 3 and 120 characters." }
            require(cleanDesc.length in 5..1000) { "Description must be between 5 and 1000 characters." }
            require(customerPhone.trim().length <= 30) { "Phone number is too long." }
            require(meterNumber.trim().length <= 40) { "Meter number is too long." }

            val docRef = db.collection("maintenance_requests").document()
            docPath = docRef.path
            val payload = mapOf(
                "customerId" to uid,
                "customerName" to cleanName,
                "customerPhone" to customerPhone.trim(),
                "kebeleAddress" to cleanAddress,
                "meterNumber" to meterNumber.trim(),
                "category" to category.name,
                "urgency" to urgency.name,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "status" to RequestStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun assignMaintenanceRequest(
        requestId: String,
        employeeId: String,
        employeeName: String,
        managerNotes: String,
    ): Result<Unit> {
        val path = "maintenance_requests/$requestId"
        return try {
            val uid = requireUserId()
            require(requestId.isNotBlank()) { "Request ID is missing." }
            require(employeeId.isNotBlank()) { "Please select a maintenance employee." }
            require(employeeName.trim().length in 1..100) { "Employee name is required." }
            require(managerNotes.trim().length <= 500) { "Notes cannot exceed 500 characters." }

            val updates = mapOf(
                "assignedEmployeeId" to employeeId,
                "assignedEmployeeName" to employeeName.trim(),
                "assignedById" to uid,
                "managerNotes" to managerNotes.trim().ifBlank { null },
                "status" to RequestStatus.ASSIGNED.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.collection("maintenance_requests").document(requestId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMaintenanceStatus(
        requestId: String,
        newStatus: RequestStatus,
        resolutionNotes: String,
    ): Result<Unit> {
        val path = "maintenance_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID is missing." }
            require(newStatus == RequestStatus.IN_PROGRESS || newStatus == RequestStatus.COMPLETED) {
                "Invalid status transition."
            }
            require(resolutionNotes.trim().length <= 1000) { "Resolution notes cannot exceed 1000 characters." }

            val updates = mapOf(
                "status" to newStatus.name,
                "resolutionNotes" to resolutionNotes.trim().ifBlank { null },
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.collection("maintenance_requests").document(requestId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMaintenanceRequest(requestId: String): Result<Unit> {
        val path = "maintenance_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank())
            db.collection("maintenance_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Water Meter Reading Photo Submissions ---

    fun observeCustomerMeterReadings(customerId: String): Flow<List<MeterReadingSubmission>> = flow {
        require(customerId.isNotBlank())
        val path = "meter_readings"
        db.collection(path)
            .whereEqualTo("customerId", customerId)
            .snapshots()
            .map { snap ->
                snap.toObjects(MeterReadingSubmission::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, customerId)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeAllMeterReadings(currentUserId: String): Flow<List<MeterReadingSubmission>> = flow {
        require(currentUserId.isNotBlank())
        val path = "meter_readings"
        db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(MeterReadingSubmission::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, currentUserId)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun submitMeterReadingPhoto(
        customerName: String,
        customerNumber: String,
        meterNumber: String,
        photoBase64: String,
        customerNote: String,
    ): Result<Unit> {
        var docPath = "meter_readings"
        return try {
            val uid = requireUserId()
            val cleanName = customerName.trim()
            val cleanMeter = meterNumber.trim()
            require(cleanName.length in 1..100) { "Customer name is required." }
            require(cleanMeter.length in 1..40) { "Water meter number is required." }
            require(photoBase64.length in 10..400_000) { "Please capture or select a valid meter photo." }
            require(customerNote.trim().length <= 300) { "Note cannot exceed 300 characters." }

            val docRef = db.collection("meter_readings").document()
            docPath = docRef.path
            val payload = mapOf(
                "customerId" to uid,
                "customerName" to cleanName,
                "customerNumber" to customerNumber.trim(),
                "meterNumber" to cleanMeter,
                "photoBase64" to photoBase64,
                "customerNote" to customerNote.trim().ifBlank { null },
                "status" to MeterReadingStatus.PENDING_REVIEW.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resubmitMeterReadingPhoto(
        readingId: String,
        meterNumber: String,
        photoBase64: String,
        customerNote: String,
    ): Result<Unit> {
        val path = "meter_readings/$readingId"
        return try {
            requireUserId()
            require(readingId.isNotBlank())
            require(meterNumber.trim().length in 1..40) { "Meter number is required." }
            require(photoBase64.length in 10..400_000) { "Valid meter photo is required." }

            val updates = mapOf(
                "meterNumber" to meterNumber.trim(),
                "photoBase64" to photoBase64,
                "customerNote" to customerNote.trim().ifBlank { null },
                "status" to MeterReadingStatus.PENDING_REVIEW.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.collection("meter_readings").document(readingId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun requestClearerMeterPhoto(
        readingId: String,
        comment: String,
    ): Result<Unit> {
        val path = "meter_readings/$readingId"
        return try {
            val uid = requireUserId()
            val cleanComment = comment.trim()
            require(readingId.isNotBlank())
            require(cleanComment.length in 3..300) { "Please provide a clear reason for requesting a new photo." }

            db.collection("meter_readings").document(readingId).update(
                mapOf(
                    "status" to MeterReadingStatus.RESUBMIT_REQUESTED.name,
                    "officerComment" to cleanComment,
                    "reviewedById" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    // --- Billing Records (Bill Officer examines photo & calculates bill) ---

    fun observeCustomerBills(customerId: String): Flow<List<BillingRecord>> = flow {
        require(customerId.isNotBlank())
        val path = "bills"
        db.collection(path)
            .whereEqualTo("customerId", customerId)
            .snapshots()
            .map { snap ->
                snap.toObjects(BillingRecord::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, customerId)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeAllBills(currentUserId: String): Flow<List<BillingRecord>> = flow {
        require(currentUserId.isNotBlank())
        val path = "bills"
        db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(BillingRecord::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.LIST, path, currentUserId)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun createBillFromReading(
        reading: MeterReadingSubmission,
        issuedByName: String,
        billingPeriod: String,
        previousReading: Double,
        currentReading: Double,
        ratePerCubicMeter: Double,
        serviceCharge: Double,
        dueDateLabel: String,
        notes: String,
    ): Result<Unit> {
        var docPath = "bills"
        return try {
            val uid = requireUserId()
            require(billingPeriod.trim().length in 2..50) { "Billing period is required (2-50 chars)." }
            require(previousReading >= 0.0) { "Previous reading cannot be negative." }
            require(currentReading >= previousReading) { "Current reading must be >= previous reading." }
            require(ratePerCubicMeter > 0.0) { "Rate per m³ must be greater than zero." }
            require(serviceCharge >= 0.0) { "Service charge cannot be negative." }
            require(dueDateLabel.trim().length in 1..40) { "Due date is required." }

            val consumption = (currentReading - previousReading).coerceAtLeast(0.0)
            val totalEtb = (consumption * ratePerCubicMeter) + serviceCharge

            val billRef = db.collection("bills").document()
            docPath = billRef.path

            val billPayload = mapOf(
                "customerId" to reading.customerId,
                "customerName" to reading.customerName,
                "customerNumber" to reading.customerNumber,
                "meterNumber" to reading.meterNumber,
                "readingId" to reading.id,
                "billingPeriod" to billingPeriod.trim(),
                "previousReading" to previousReading,
                "currentReading" to currentReading,
                "consumptionCubicMeters" to consumption,
                "ratePerCubicMeter" to ratePerCubicMeter,
                "serviceCharge" to serviceCharge,
                "totalAmountEtb" to totalEtb,
                "paymentStatus" to PaymentStatus.UNPAID.name,
                "dueDateLabel" to dueDateLabel.trim(),
                "issuedById" to uid,
                "issuedByName" to issuedByName.trim().ifBlank { "Bill Officer" }.take(100),
                "notes" to notes.trim().ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(billRef, billPayload)
            batch.update(
                db.collection("meter_readings").document(reading.id),
                mapOf(
                    "status" to MeterReadingStatus.BILLED.name,
                    "recordedReadingValue" to currentReading,
                    "officerComment" to notes.trim().ifBlank { "Meter verified and bill calculated." },
                    "reviewedById" to uid,
                    "billId" to billRef.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markBillAsPaid(
        billId: String,
        paymentReference: String,
        paidAtLabel: String,
    ): Result<Unit> {
        val path = "bills/$billId"
        return try {
            requireUserId()
            require(billId.isNotBlank())
            val cleanRef = paymentReference.trim()
            require(cleanRef.length in 2..80) { "Enter office receipt reference (2-80 chars)." }
            require(paidAtLabel.trim().length in 1..40) { "Payment date is required." }

            db.collection("bills").document(billId).update(
                mapOf(
                    "paymentStatus" to PaymentStatus.PAID.name,
                    "paymentReference" to cleanRef,
                    "paidAtLabel" to paidAtLabel.trim(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    // --- System Tariff & Office Settings ---

    fun observeTariffSettings(currentUserId: String): Flow<TariffSettings> = flow {
        require(currentUserId.isNotBlank())
        val path = "settings/tariff"
        db.collection("settings").document("tariff")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(TariffSettings::class.java, ServerTimestampBehavior.ESTIMATE)
                        ?: TariffSettings()
                } else {
                    TariffSettings()
                }
            }
            .catch { error ->
                logFlowErrorIfActive(error, OperationType.GET, path, currentUserId)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun updateTariffSettings(
        ratePerCubicMeter: Double,
        fixedServiceCharge: Double,
        officePhone: String,
        officeHours: String,
        announcement: String,
    ): Result<Unit> {
        val path = "settings/tariff"
        return try {
            requireUserId()
            require(ratePerCubicMeter > 0.0 && ratePerCubicMeter <= 10000.0) {
                "Rate per m³ must be between 0.01 and 10,000 ETB."
            }
            require(fixedServiceCharge in 0.0..10000.0) {
                "Service charge must be between 0 and 10,000 ETB."
            }
            require(officePhone.trim().length <= 30) { "Office phone is too long." }
            require(officeHours.trim().length <= 100) { "Office hours text is too long." }
            require(announcement.trim().length <= 300) { "Announcement cannot exceed 300 characters." }

            db.collection("settings").document("tariff").set(
                mapOf(
                    "ratePerCubicMeter" to ratePerCubicMeter,
                    "fixedServiceCharge" to fixedServiceCharge,
                    "officePhone" to officePhone.trim(),
                    "officeHours" to officeHours.trim(),
                    "announcement" to announcement.trim(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun logFlowErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
