package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RobeWaterRepository
import com.example.model.BillingRecord
import com.example.model.MaintenanceRequest
import com.example.model.MeterReadingSubmission
import com.example.model.RequestCategory
import com.example.model.RequestStatus
import com.example.model.RequestUrgency
import com.example.model.StaffDirectoryEntry
import com.example.model.TariffSettings
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.util.Formatters
import com.example.util.ImageCompression
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val VM_TAG = "MainViewModel"
private const val STOP_TIMEOUT_MS = 5000L

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: RobeWaterRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _selectedPreviewRole = MutableStateFlow<UserRole?>(null)
    val selectedPreviewRole: StateFlow<UserRole?> = _selectedPreviewRole.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiStateFlow("Failed to load account profile")

    // Effective workspace role: locked to user's actual role unless Admin chooses a preview view
    val effectiveRole: StateFlow<UserRole> = combine(
        userProfileState,
        _selectedPreviewRole,
    ) { profileState, preview ->
        val actual = (profileState as? UiState.Success)?.data?.userRole ?: UserRole.CUSTOMER
        if (actual == UserRole.ADMIN && preview != null) preview else actual
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UserRole.CUSTOMER)

    val tariffSettingsState: StateFlow<UiState<TariffSettings>> =
        repository.observeTariffSettings(currentUserId)
            .toUiStateFlow("Failed to load tariff settings")

    // Role-gated realtime streams so unauthorized queries never execute
    val customerRequestsState: StateFlow<UiState<List<MaintenanceRequest>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.CUSTOMER) {
                repository.observeCustomerRequests(currentUserId)
                    .toUiStateInner("Failed to load your requests")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val assignedRequestsState: StateFlow<UiState<List<MaintenanceRequest>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.MAINTENANCE_EMPLOYEE) {
                repository.observeAssignedRequests(currentUserId)
                    .toUiStateInner("Failed to load assigned tasks")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val allRequestsState: StateFlow<UiState<List<MaintenanceRequest>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.MANAGER || role == UserRole.ADMIN) {
                repository.observeAllRequests(currentUserId)
                    .toUiStateInner("Failed to load maintenance queue")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val customerReadingsState: StateFlow<UiState<List<MeterReadingSubmission>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.CUSTOMER) {
                repository.observeCustomerMeterReadings(currentUserId)
                    .toUiStateInner("Failed to load meter submissions")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val allReadingsState: StateFlow<UiState<List<MeterReadingSubmission>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.BILL_OFFICER || role == UserRole.MANAGER || role == UserRole.ADMIN) {
                repository.observeAllMeterReadings(currentUserId)
                    .toUiStateInner("Failed to load meter reading queue")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val customerBillsState: StateFlow<UiState<List<BillingRecord>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.CUSTOMER) {
                repository.observeCustomerBills(currentUserId)
                    .toUiStateInner("Failed to load billing records")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val allBillsState: StateFlow<UiState<List<BillingRecord>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.BILL_OFFICER || role == UserRole.MANAGER || role == UserRole.ADMIN) {
                repository.observeAllBills(currentUserId)
                    .toUiStateInner("Failed to load billing ledger")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val staffDirectoryState: StateFlow<UiState<List<StaffDirectoryEntry>>> =
        effectiveRole.flatMapLatest { role ->
            if (role == UserRole.MANAGER || role == UserRole.ADMIN) {
                repository.observeStaffDirectory(currentUserId)
                    .toUiStateInner("Failed to load staff directory")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val allUsersState: StateFlow<UiState<List<UserProfile>>> =
        userProfileState.flatMapLatest { state ->
            val actualRole = (state as? UiState.Success)?.data?.userRole
            if (actualRole == UserRole.ADMIN) {
                repository.observeAllUsers(currentUserId)
                    .toUiStateInner("Failed to load application users")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    init {
        val currentUser = Firebase.auth.currentUser
        if (currentUser != null && currentUser.uid == currentUserId) {
            viewModelScope.launch {
                repository.ensureUserProfile(currentUser).onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Account setup error."
                }
            }
        }
    }

    fun setAdminPreviewRole(role: UserRole) {
        _selectedPreviewRole.value = role
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun postFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun updateProfile(
        fullName: String,
        phone: String,
        kebeleAddress: String,
        customerNumber: String,
        meterNumber: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Profile updated successfully.", onComplete) {
            repository.updateOwnProfile(
                userId = currentUserId,
                fullName = fullName,
                phone = phone,
                kebeleAddress = kebeleAddress,
                customerNumber = customerNumber,
                meterNumber = meterNumber,
            )
        }
    }

    fun submitMaintenanceRequest(
        customerName: String,
        customerPhone: String,
        kebeleAddress: String,
        meterNumber: String,
        category: RequestCategory,
        urgency: RequestUrgency,
        title: String,
        description: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Maintenance request submitted to RWSSO.", onComplete) {
            repository.submitMaintenanceRequest(
                customerName = customerName,
                customerPhone = customerPhone,
                kebeleAddress = kebeleAddress,
                meterNumber = meterNumber,
                category = category,
                urgency = urgency,
                title = title,
                description = description,
            )
        }
    }

    fun deletePendingRequest(requestId: String) {
        launchMutation("Pending request removed.") {
            repository.deleteMaintenanceRequest(requestId)
        }
    }

    fun submitMeterPhotoFromUri(
        context: Context,
        imageUri: Uri,
        customerName: String,
        customerNumber: String,
        meterNumber: String,
        customerNote: String,
        resubmitReadingId: String? = null,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val compressed = ImageCompression.compressUriToBase64(context, imageUri)
                val base64 = compressed.getOrElse { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Could not process photo."
                    return@launch
                }
                val result = if (resubmitReadingId != null) {
                    repository.resubmitMeterReadingPhoto(
                        readingId = resubmitReadingId,
                        meterNumber = meterNumber,
                        photoBase64 = base64,
                        customerNote = customerNote,
                    )
                } else {
                    repository.submitMeterReadingPhoto(
                        customerName = customerName,
                        customerNumber = customerNumber,
                        meterNumber = meterNumber,
                        photoBase64 = base64,
                        customerNote = customerNote,
                    )
                }
                result.onSuccess {
                    _feedbackMessage.value = if (resubmitReadingId != null) {
                        "Updated meter photo submitted for review."
                    } else {
                        "Meter reading photo submitted to Bill Officer."
                    }
                    onComplete()
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Photo submission failed."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun assignMaintenanceRequest(
        requestId: String,
        employeeId: String,
        employeeName: String,
        managerNotes: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Request assigned to $employeeName.", onComplete) {
            repository.assignMaintenanceRequest(
                requestId = requestId,
                employeeId = employeeId,
                employeeName = employeeName,
                managerNotes = managerNotes,
            )
        }
    }

    fun updateMaintenanceStatus(
        requestId: String,
        newStatus: RequestStatus,
        resolutionNotes: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Request status updated to ${newStatus.label}.", onComplete) {
            repository.updateMaintenanceStatus(
                requestId = requestId,
                newStatus = newStatus,
                resolutionNotes = resolutionNotes,
            )
        }
    }

    fun requestClearerMeterPhoto(
        readingId: String,
        comment: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Requested clearer meter photo from customer.", onComplete) {
            repository.requestClearerMeterPhoto(readingId = readingId, comment = comment)
        }
    }

    fun createBillFromReading(
        reading: MeterReadingSubmission,
        issuedByName: String,
        billingPeriod: String,
        previousReading: Double,
        currentReading: Double,
        ratePerCubicMeter: Double,
        serviceCharge: Double,
        dueDateLabel: String,
        notes: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Water bill calculated and recorded.", onComplete) {
            repository.createBillFromReading(
                reading = reading,
                issuedByName = issuedByName,
                billingPeriod = billingPeriod,
                previousReading = previousReading,
                currentReading = currentReading,
                ratePerCubicMeter = ratePerCubicMeter,
                serviceCharge = serviceCharge,
                dueDateLabel = dueDateLabel,
                notes = notes,
            )
        }
    }

    fun markBillAsPaid(
        billId: String,
        paymentReference: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Office payment recorded.", onComplete) {
            repository.markBillAsPaid(
                billId = billId,
                paymentReference = paymentReference,
                paidAtLabel = Formatters.todayIso(),
            )
        }
    }

    fun adminUpdateUserRoleAndStatus(
        targetUser: UserProfile,
        newRole: UserRole,
        active: Boolean,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("Updated ${targetUser.fullName} to ${newRole.label}.", onComplete) {
            repository.adminUpdateUserRoleAndStatus(
                targetUser = targetUser,
                newRole = newRole,
                active = active,
            )
        }
    }

    fun updateTariffSettings(
        ratePerCubicMeter: Double,
        fixedServiceCharge: Double,
        officePhone: String,
        officeHours: String,
        announcement: String,
        onComplete: () -> Unit = {},
    ) {
        launchMutation("RWSSO tariff and office settings saved.", onComplete) {
            repository.updateTariffSettings(
                ratePerCubicMeter = ratePerCubicMeter,
                fixedServiceCharge = fixedServiceCharge,
                officePhone = officePhone,
                officeHours = officeHours,
                announcement = announcement,
            )
        }
    }

    private fun launchMutation(
        successMsg: String,
        onComplete: () -> Unit = {},
        block: suspend () -> Result<Unit>,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                block()
                    .onSuccess {
                        _feedbackMessage.value = successMsg
                        onComplete()
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Operation failed."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun <T> Flow<T>.toUiStateInner(fallbackError: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }

    private fun <T> Flow<T>.toUiStateFlow(fallbackError: String): StateFlow<UiState<T>> =
        toUiStateInner(fallbackError)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )
}
