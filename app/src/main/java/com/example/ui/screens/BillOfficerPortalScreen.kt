package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.BillingRecord
import com.example.model.MeterReadingStatus
import com.example.model.MeterReadingSubmission
import com.example.model.PaymentStatus
import com.example.model.TariffSettings
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.Base64MeterPhoto
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FullPhotoViewerDialog
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.MeterReadingStatusBadge
import com.example.ui.theme.AqueductTeal
import com.example.ui.theme.BaleAmber
import com.example.ui.theme.HydroBlue
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters

private enum class BillOfficerTab(val label: String, val icon: ImageVector) {
    METER_QUEUE("Meter Queue", Icons.Rounded.PhotoCamera),
    BILLING_LEDGER("Billing Ledger", Icons.Rounded.ReceiptLong),
}

@Composable
fun BillOfficerPortalScreen(
    officerProfile: UserProfile?,
    tariff: TariffSettings,
    allReadingsState: UiState<List<MeterReadingSubmission>>,
    allBillsState: UiState<List<BillingRecord>>,
    isBusy: Boolean,
    onCreateBill: (
        reading: MeterReadingSubmission,
        issuedByName: String,
        billingPeriod: String,
        previousReading: Double,
        currentReading: Double,
        ratePerCubicMeter: Double,
        serviceCharge: Double,
        dueDateLabel: String,
        notes: String,
        onComplete: () -> Unit,
    ) -> Unit,
    onRequestNewPhoto: (readingId: String, comment: String, onComplete: () -> Unit) -> Unit,
    onMarkBillPaid: (billId: String, paymentRef: String, onComplete: () -> Unit) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(BillOfficerTab.METER_QUEUE) }
    var calculateTarget by remember { mutableStateOf<MeterReadingSubmission?>(null) }
    var resubmitTarget by remember { mutableStateOf<MeterReadingSubmission?>(null) }
    var viewerReading by remember { mutableStateOf<MeterReadingSubmission?>(null) }
    var markPaidTarget by remember { mutableStateOf<BillingRecord?>(null) }

    if (selectedTab != BillOfficerTab.METER_QUEUE) {
        BackHandler { selectedTab = BillOfficerTab.METER_QUEUE }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                BillOfficerTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                BillOfficerTab.METER_QUEUE -> OfficerMeterQueueTab(
                    allReadingsState = allReadingsState,
                    onExamineAndBill = { calculateTarget = it },
                    onRequestClearerPhoto = { resubmitTarget = it },
                    onZoomPhoto = { viewerReading = it },
                )

                BillOfficerTab.BILLING_LEDGER -> OfficerBillingLedgerTab(
                    allBillsState = allBillsState,
                    onMarkPaidClick = { markPaidTarget = it },
                )
            }
        }
    }

    calculateTarget?.let { reading ->
        CalculateWaterBillDialog(
            reading = reading,
            tariff = tariff,
            isBusy = isBusy,
            onDismiss = { calculateTarget = null },
            onSubmit = { period, prev, curr, rate, fee, due, notes ->
                onCreateBill(
                    reading,
                    officerProfile?.fullName?.ifBlank { "Bill Officer" } ?: "Bill Officer",
                    period,
                    prev,
                    curr,
                    rate,
                    fee,
                    due,
                    notes,
                ) {
                    calculateTarget = null
                }
            },
        )
    }

    resubmitTarget?.let { reading ->
        RequestClearerPhotoDialog(
            reading = reading,
            isBusy = isBusy,
            onDismiss = { resubmitTarget = null },
            onSubmit = { reason ->
                onRequestNewPhoto(reading.id, reason) {
                    resubmitTarget = null
                }
            },
        )
    }

    markPaidTarget?.let { bill ->
        MarkBillPaidDialog(
            bill = bill,
            isBusy = isBusy,
            onDismiss = { markPaidTarget = null },
            onSubmit = { ref ->
                onMarkBillPaid(bill.id, ref) {
                    markPaidTarget = null
                }
            },
        )
    }

    viewerReading?.let { reading ->
        FullPhotoViewerDialog(
            photoBase64 = reading.photoBase64,
            meterNumber = reading.meterNumber,
            customerName = reading.customerName,
            onDismiss = { viewerReading = null },
        )
    }
}

@Composable
private fun OfficerMeterQueueTab(
    allReadingsState: UiState<List<MeterReadingSubmission>>,
    onExamineAndBill: (MeterReadingSubmission) -> Unit,
    onRequestClearerPhoto: (MeterReadingSubmission) -> Unit,
    onZoomPhoto: (MeterReadingSubmission) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf<MeterReadingStatus?>(MeterReadingStatus.PENDING_REVIEW) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filter == null,
                onClick = { filter = null },
                label = { Text("All") },
            )
            MeterReadingStatus.entries.forEach { st ->
                FilterChip(
                    selected = filter == st,
                    onClick = { filter = st },
                    label = { Text(st.label) },
                )
            }
        }

        when (allReadingsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorStateCard(allReadingsState.message) }

            is UiState.Success -> {
                val pendingCount = allReadingsState.data.count { it.readingStatus == MeterReadingStatus.PENDING_REVIEW }
                val billedCount = allReadingsState.data.count { it.readingStatus == MeterReadingStatus.BILLED }
                val filtered = allReadingsState.data.filter { filter == null || it.readingStatus == filter }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMetricTile(
                                title = "Pending Exam",
                                value = "$pendingCount",
                                accentColor = BaleAmber,
                                modifier = Modifier.weight(1f),
                            )
                            KpiMetricTile(
                                title = "Billed Photos",
                                value = "$billedCount",
                                accentColor = AqueductTeal,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.PhotoCamera,
                                title = "No Meter Photos in Queue",
                                message = "Customer-submitted water meter photos will appear here for manual reading and bill calculation.",
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { reading ->
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(reading.customerName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "Meter #${reading.meterNumber} • Acct: ${reading.customerNumber.ifBlank { "-" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = MonoFontFamily,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        MeterReadingStatusBadge(reading.readingStatus)
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Base64MeterPhoto(
                                        photoBase64 = reading.photoBase64,
                                        contentDescription = "Customer meter photo",
                                        modifier = Modifier.fillMaxWidth().height(180.dp),
                                        onClick = { onZoomPhoto(reading) },
                                    )
                                    if (!reading.customerNote.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "Customer Note: ${reading.customerNote}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (reading.readingStatus != MeterReadingStatus.BILLED) {
                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Button(
                                                onClick = { onExamineAndBill(reading) },
                                                modifier = Modifier.weight(1f).testTag("calculate_bill_button_${reading.id}"),
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Icon(Icons.Rounded.Calculate, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Calculate Bill")
                                            }
                                            OutlinedButton(
                                                onClick = { onRequestClearerPhoto(reading) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Text("New Photo")
                                            }
                                        }
                                    } else if (reading.recordedReadingValue != null) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "Recorded Reading: ${Formatters.formatCubicMeters(reading.recordedReadingValue)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontFamily = MonoFontFamily,
                                            color = AqueductTeal,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficerBillingLedgerTab(
    allBillsState: UiState<List<BillingRecord>>,
    onMarkPaidClick: (BillingRecord) -> Unit,
) {
    var statusFilter by rememberSaveable { mutableStateOf<PaymentStatus?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All") })
            PaymentStatus.entries.forEach { st ->
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = st },
                    label = { Text(st.label) },
                )
            }
        }

        when (allBillsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorStateCard(allBillsState.message) }

            is UiState.Success -> {
                val filtered = allBillsState.data.filter { statusFilter == null || it.statusEnum == statusFilter }
                if (filtered.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Rounded.ReceiptLong,
                            title = "No Billing Records",
                            message = "Examine a submitted meter photo in the Meter Queue to calculate and save a customer water bill.",
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(filtered, key = { it.id }) { bill ->
                            BillingRecordCard(
                                bill = bill,
                                actionButton = if (bill.statusEnum == PaymentStatus.UNPAID) {
                                    {
                                        OutlinedButton(
                                            onClick = { onMarkPaidClick(bill) },
                                            modifier = Modifier.fillMaxWidth().testTag("mark_paid_button_${bill.id}"),
                                        ) {
                                            Text("Record Office Payment")
                                        }
                                    }
                                } else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalculateWaterBillDialog(
    reading: MeterReadingSubmission,
    tariff: TariffSettings,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        billingPeriod: String,
        previousReading: Double,
        currentReading: Double,
        ratePerCubicMeter: Double,
        serviceCharge: Double,
        dueDateLabel: String,
        notes: String,
    ) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var billingPeriod by remember { mutableStateOf("Dec 2026") }
    var prevText by remember { mutableStateOf("0") }
    var currText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf(tariff.ratePerCubicMeter.toString()) }
    var feeText by remember { mutableStateOf(tariff.fixedServiceCharge.toString()) }
    var dueDate by remember { mutableStateOf("2026-12-30") }
    var notes by remember { mutableStateOf("") }

    val prevVal = prevText.toDoubleOrNull()
    val currVal = currText.toDoubleOrNull()
    val rateVal = rateText.toDoubleOrNull()
    val feeVal = feeText.toDoubleOrNull()

    val validNumbers = prevVal != null && currVal != null && rateVal != null && feeVal != null &&
        prevVal >= 0.0 && currVal >= prevVal && rateVal > 0.0 && feeVal >= 0.0
    val consumption = if (validNumbers) (currVal!! - prevVal!!) else 0.0
    val totalEtb = if (validNumbers) (consumption * rateVal!!) + feeVal!! else 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Examine Meter & Calculate Bill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Base64MeterPhoto(
                    photoBase64 = reading.photoBase64,
                    contentDescription = "Meter photo for examination",
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                )
                Text(
                    text = "${reading.customerName} • Meter #${reading.meterNumber}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                )
                OutlinedTextField(
                    value = billingPeriod,
                    onValueChange = { billingPeriod = it },
                    label = { Text("Billing Period *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prevText,
                        onValueChange = { prevText = it },
                        label = { Text("Prev (m³) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("prev_reading_input"),
                    )
                    OutlinedTextField(
                        value = currText,
                        onValueChange = { currText = it },
                        label = { Text("Current (m³) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("curr_reading_input"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text("Rate ETB/m³") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { feeText = it },
                        label = { Text("Service Fee") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    label = { Text("Due Date *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Officer Remarks (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Calculated Consumption: ${Formatters.formatCubicMeters(consumption)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Total Bill: ${Formatters.formatEtb(totalEtb)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = HydroBlue,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        billingPeriod,
                        prevVal!!,
                        currVal!!,
                        rateVal!!,
                        feeVal!!,
                        dueDate,
                        notes,
                    )
                },
                enabled = !isBusy && validNumbers && billingPeriod.trim().length >= 2 && dueDate.isNotBlank(),
                modifier = Modifier.testTag("save_calculated_bill_button"),
            ) {
                Text("Save Bill")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RequestClearerPhotoDialog(
    reading: MeterReadingSubmission,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var comment by remember { mutableStateOf("Meter digits are blurry or obscured. Please retake in bright light.") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request Clearer Meter Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Customer: ${reading.customerName} (#${reading.meterNumber})", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Reason for Resubmission *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(comment) },
                enabled = !isBusy && comment.trim().length >= 3,
            ) {
                Text("Send Request")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MarkBillPaidDialog(
    bill: BillingRecord,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var receiptRef by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Office Payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${bill.customerName} • ${Formatters.formatEtb(bill.totalAmountEtb)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = MonoFontFamily,
                )
                OutlinedTextField(
                    value = receiptRef,
                    onValueChange = { receiptRef = it },
                    label = { Text("Office Receipt / Voucher # *") },
                    placeholder = { Text("e.g., RCPT-2026-0842") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_receipt_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(receiptRef) },
                enabled = !isBusy && receiptRef.trim().length >= 2,
                modifier = Modifier.testTag("confirm_mark_paid_button"),
            ) {
                Text("Confirm Paid")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
