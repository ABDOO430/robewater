package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val label: String, val shortLabel: String) {
    CUSTOMER("Customer", "Customer"),
    BILL_OFFICER("Bill Officer", "Bill Officer"),
    MAINTENANCE_EMPLOYEE("Maintenance Staff", "Maintenance"),
    MANAGER("Manager", "Manager"),
    ADMIN("System Admin", "Admin");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class RequestCategory(val label: String) {
    PIPE_LEAK("Pipe Leak"),
    BURST_MAIN("Burst Main Line"),
    NO_WATER("No Water Supply"),
    LOW_PRESSURE("Low Pressure"),
    METER_FAULT("Damaged / Faulty Meter"),
    WATER_QUALITY("Water Quality Issue"),
    BILLING_DISPUTE("Billing Inquiry"),
    OTHER("Other Service Issue");

    companion object {
        fun fromRaw(raw: String?): RequestCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class RequestUrgency(val label: String) {
    LOW("Low"),
    NORMAL("Normal"),
    HIGH("High"),
    EMERGENCY("Emergency");

    companion object {
        fun fromRaw(raw: String?): RequestUrgency =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

enum class RequestStatus(val label: String) {
    PENDING("Pending"),
    ASSIGNED("Assigned"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed");

    companion object {
        fun fromRaw(raw: String?): RequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class MeterReadingStatus(val label: String) {
    PENDING_REVIEW("Pending Review"),
    BILLED("Billed"),
    RESUBMIT_REQUESTED("New Photo Requested");

    companion object {
        fun fromRaw(raw: String?): MeterReadingStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_REVIEW
    }
}

enum class PaymentStatus(val label: String) {
    UNPAID("Unpaid"),
    PAID("Paid");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val kebeleAddress: String = "",
    val customerNumber: String = "",
    val meterNumber: String = "",
    val role: String = UserRole.CUSTOMER.name,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val userRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class StaffDirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val role: String = UserRole.MAINTENANCE_EMPLOYEE.name,
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val userRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class MaintenanceRequest(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val kebeleAddress: String = "",
    val meterNumber: String = "",
    val category: String = RequestCategory.PIPE_LEAK.name,
    val urgency: String = RequestUrgency.NORMAL.name,
    val title: String = "",
    val description: String = "",
    val status: String = RequestStatus.PENDING.name,
    val assignedEmployeeId: String? = null,
    val assignedEmployeeName: String? = null,
    val assignedById: String? = null,
    val managerNotes: String? = null,
    val resolutionNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val requestCategory: RequestCategory get() = RequestCategory.fromRaw(category)
    val requestUrgency: RequestUrgency get() = RequestUrgency.fromRaw(urgency)
    val requestStatus: RequestStatus get() = RequestStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class MeterReadingSubmission(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerNumber: String = "",
    val meterNumber: String = "",
    val photoBase64: String = "",
    val customerNote: String? = null,
    val status: String = MeterReadingStatus.PENDING_REVIEW.name,
    val recordedReadingValue: Double? = null,
    val officerComment: String? = null,
    val reviewedById: String? = null,
    val billId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val readingStatus: MeterReadingStatus get() = MeterReadingStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class BillingRecord(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerNumber: String = "",
    val meterNumber: String = "",
    val readingId: String? = null,
    val billingPeriod: String = "",
    val previousReading: Double = 0.0,
    val currentReading: Double = 0.0,
    val consumptionCubicMeters: Double = 0.0,
    val ratePerCubicMeter: Double = 0.0,
    val serviceCharge: Double = 0.0,
    val totalAmountEtb: Double = 0.0,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val paymentReference: String? = null,
    val paidAtLabel: String? = null,
    val dueDateLabel: String = "",
    val issuedById: String = "",
    val issuedByName: String = "",
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val statusEnum: PaymentStatus get() = PaymentStatus.fromRaw(paymentStatus)
}

@Keep
@IgnoreExtraProperties
data class TariffSettings(
    val ratePerCubicMeter: Double = 18.50,
    val fixedServiceCharge: Double = 25.00,
    val officePhone: String = "+251 22 665 0142",
    val officeHours: String = "Mon - Fri, 8:30 AM - 5:00 PM",
    val announcement: String = "Submit your monthly water meter photo before the 25th to receive your updated bill without visiting the office.",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
