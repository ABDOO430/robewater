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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AssignmentInd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import com.example.model.BillingRecord
import com.example.model.MaintenanceRequest
import com.example.model.MeterReadingStatus
import com.example.model.MeterReadingSubmission
import com.example.model.PaymentStatus
import com.example.model.RequestStatus
import com.example.model.StaffDirectoryEntry
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.RequestStatusBadge
import com.example.ui.components.UrgencyPill
import com.example.ui.theme.AqueductTeal
import com.example.ui.theme.BaleAmber
import com.example.ui.theme.HydroBlue
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters

private enum class ManagerTab(val label: String, val icon: ImageVector) {
    DISPATCH("Dispatch", Icons.Rounded.AssignmentInd),
    REPORTS("Reports", Icons.Rounded.Analytics),
}

@Composable
fun ManagerPortalScreen(
    allRequestsState: UiState<List<MaintenanceRequest>>,
    allReadingsState: UiState<List<MeterReadingSubmission>>,
    allBillsState: UiState<List<BillingRecord>>,
    staffDirectoryState: UiState<List<StaffDirectoryEntry>>,
    isBusy: Boolean,
    onAssignRequest: (
        requestId: String,
        employeeId: String,
        employeeName: String,
        notes: String,
        onComplete: () -> Unit,
    ) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(ManagerTab.DISPATCH) }
    var assignTarget by remember { mutableStateOf<MaintenanceRequest?>(null) }

    if (selectedTab != ManagerTab.DISPATCH) {
        BackHandler { selectedTab = ManagerTab.DISPATCH }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                ManagerTab.entries.forEach { tab ->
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
                ManagerTab.DISPATCH -> ManagerDispatchTab(
                    allRequestsState = allRequestsState,
                    onAssignClick = { assignTarget = it },
                )

                ManagerTab.REPORTS -> ManagerReportsTab(
                    allRequestsState = allRequestsState,
                    allReadingsState = allReadingsState,
                    allBillsState = allBillsState,
                )
            }
        }
    }

    assignTarget?.let { req ->
        val staffList = (staffDirectoryState as? UiState.Success)?.data.orEmpty()
        AssignMaintenanceDialog(
            request = req,
            staffList = staffList,
            isBusy = isBusy,
            onDismiss = { assignTarget = null },
            onAssign = { empId, empName, notes ->
                onAssignRequest(req.id, empId, empName, notes) {
                    assignTarget = null
                }
            },
        )
    }
}

@Composable
private fun ManagerDispatchTab(
    allRequestsState: UiState<List<MaintenanceRequest>>,
    onAssignClick: (MaintenanceRequest) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf<RequestStatus?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") })
            RequestStatus.entries.forEach { st ->
                FilterChip(selected = filter == st, onClick = { filter = st }, label = { Text(st.label) })
            }
        }

        when (allRequestsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorStateCard(allRequestsState.message) }

            is UiState.Success -> {
                val all = allRequestsState.data
                val pending = all.count { it.requestStatus == RequestStatus.PENDING }
                val active = all.count {
                    it.requestStatus == RequestStatus.ASSIGNED || it.requestStatus == RequestStatus.IN_PROGRESS
                }
                val done = all.count { it.requestStatus == RequestStatus.COMPLETED }
                val filtered = all.filter { filter == null || it.requestStatus == filter }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMetricTile("Pending", "$pending", BaleAmber, Modifier.weight(1f))
                            KpiMetricTile("Active", "$active", HydroBlue, Modifier.weight(1f))
                            KpiMetricTile("Completed", "$done", AqueductTeal, Modifier.weight(1f))
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.AssignmentInd,
                                title = "No Maintenance Requests",
                                message = "Customer service complaints and maintenance requests will appear here for staff assignment.",
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { req ->
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        RequestStatusBadge(req.requestStatus)
                                        UrgencyPill(req.requestUrgency)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(req.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${req.customerName} • ${req.kebeleAddress}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(req.description, style = MaterialTheme.typography.bodyMedium)
                                    if (!req.assignedEmployeeName.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "Assigned to: ${req.assignedEmployeeName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AqueductTeal,
                                        )
                                    }
                                    if (!req.resolutionNotes.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Tech Notes: ${req.resolutionNotes}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (req.requestStatus != RequestStatus.COMPLETED) {
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = { onAssignClick(req) },
                                            modifier = Modifier.fillMaxWidth().testTag("assign_request_${req.id}"),
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Text(
                                                if (req.assignedEmployeeId.isNullOrBlank()) "Assign Employee" else "Reassign Employee"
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
}

@Composable
private fun ManagerReportsTab(
    allRequestsState: UiState<List<MaintenanceRequest>>,
    allReadingsState: UiState<List<MeterReadingSubmission>>,
    allBillsState: UiState<List<BillingRecord>>,
) {
    val requests = (allRequestsState as? UiState.Success)?.data.orEmpty()
    val readings = (allReadingsState as? UiState.Success)?.data.orEmpty()
    val bills = (allBillsState as? UiState.Success)?.data.orEmpty()

    val completedCount = requests.count { it.requestStatus == RequestStatus.COMPLETED }
    val completionRatio = if (requests.isEmpty()) 0f else completedCount.toFloat() / requests.size.toFloat()

    val totalBilled = bills.sumOf { it.totalAmountEtb }
    val collected = bills.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.totalAmountEtb }
    val outstanding = bills.filter { it.statusEnum == PaymentStatus.UNPAID }.sumOf { it.totalAmountEtb }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("RWSSO Management Summary", style = MaterialTheme.typography.titleLarge)
        }
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Maintenance Resolution Progress", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { completionRatio },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "$completedCount of ${requests.size} total requests completed (${(completionRatio * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricTile(
                    title = "Total Billed",
                    value = Formatters.formatEtb(totalBilled),
                    accentColor = HydroBlue,
                    modifier = Modifier.weight(1f),
                )
                KpiMetricTile(
                    title = "Collected",
                    value = Formatters.formatEtb(collected),
                    accentColor = AqueductTeal,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricTile(
                    title = "Outstanding",
                    value = Formatters.formatEtb(outstanding),
                    accentColor = BaleAmber,
                    modifier = Modifier.weight(1f),
                )
                KpiMetricTile(
                    title = "Pending Meter Photos",
                    value = "${readings.count { it.readingStatus == MeterReadingStatus.PENDING_REVIEW }}",
                    accentColor = HydroBlue,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Complaints by Category", style = MaterialTheme.typography.titleMedium)
                    val grouped = requests.groupBy { it.requestCategory }
                    if (grouped.isEmpty()) {
                        Text("No complaints recorded yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        grouped.forEach { (category, list) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(category.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${list.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = MonoFontFamily,
                                    color = HydroBlue,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssignMaintenanceDialog(
    request: MaintenanceRequest,
    staffList: List<StaffDirectoryEntry>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onAssign: (employeeId: String, employeeName: String, notes: String) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val maintenanceStaff = remember(staffList) {
        staffList.filter { it.active && (it.userRole == UserRole.MAINTENANCE_EMPLOYEE || it.userRole == UserRole.ADMIN) }
    }
    var selectedId by remember { mutableStateOf(request.assignedEmployeeId ?: maintenanceStaff.firstOrNull()?.userId.orEmpty()) }
    var notes by remember { mutableStateOf(request.managerNotes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Maintenance Request") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(request.title, style = MaterialTheme.typography.titleSmall)
                Text("Select Maintenance Employee:", style = MaterialTheme.typography.labelMedium)
                if (maintenanceStaff.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = "No active Maintenance Staff found. Ask the Admin to assign the Maintenance Staff role to an employee account.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                } else {
                    maintenanceStaff.forEach { staff ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            RadioButton(
                                selected = selectedId == staff.userId,
                                onClick = { selectedId = staff.userId },
                            )
                            Column {
                                Text(staff.fullName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = staff.userRole.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Manager Instructions (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            val chosen = maintenanceStaff.firstOrNull { it.userId == selectedId }
            Button(
                onClick = {
                    if (chosen != null) {
                        onAssign(chosen.userId, chosen.fullName, notes)
                    }
                },
                enabled = !isBusy && chosen != null,
                modifier = Modifier.testTag("confirm_assign_button"),
            ) {
                Text("Assign")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
