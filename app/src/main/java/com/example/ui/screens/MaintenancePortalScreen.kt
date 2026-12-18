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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MaintenanceRequest
import com.example.model.RequestStatus
import com.example.model.UiState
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

@Composable
fun MaintenancePortalScreen(
    assignedRequestsState: UiState<List<MaintenanceRequest>>,
    isBusy: Boolean,
    onUpdateStatus: (requestId: String, newStatus: RequestStatus, notes: String, onComplete: () -> Unit) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf<RequestStatus?>(null) }
    var selectedTask by remember { mutableStateOf<MaintenanceRequest?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") })
            listOf(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS, RequestStatus.COMPLETED).forEach { st ->
                FilterChip(selected = filter == st, onClick = { filter = st }, label = { Text(st.label) })
            }
        }

        when (assignedRequestsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorStateCard(assignedRequestsState.message) }

            is UiState.Success -> {
                val all = assignedRequestsState.data
                val assignedCount = all.count { it.requestStatus == RequestStatus.ASSIGNED }
                val progressCount = all.count { it.requestStatus == RequestStatus.IN_PROGRESS }
                val completedCount = all.count { it.requestStatus == RequestStatus.COMPLETED }
                val filtered = all.filter { filter == null || it.requestStatus == filter }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMetricTile("Assigned", "$assignedCount", HydroBlue, Modifier.weight(1f))
                            KpiMetricTile("In Progress", "$progressCount", BaleAmber, Modifier.weight(1f))
                            KpiMetricTile("Completed", "$completedCount", AqueductTeal, Modifier.weight(1f))
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Engineering,
                                title = "No Assigned Work Orders",
                                message = "Maintenance requests assigned to you by the RWSSO Manager will appear here.",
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
                                        text = "${req.requestCategory.label} • ${req.kebeleAddress}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Customer: ${req.customerName} (${req.customerPhone.ifBlank { "No phone" }})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    if (req.meterNumber.isNotBlank()) {
                                        Text(
                                            text = "Meter #${req.meterNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MonoFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(req.description, style = MaterialTheme.typography.bodyMedium)

                                    if (!req.managerNotes.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = "Manager Instructions: ${req.managerNotes}",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.padding(10.dp),
                                            )
                                        }
                                    }
                                    if (!req.resolutionNotes.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "Technician Notes: ${req.resolutionNotes}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AqueductTeal,
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Updated ${Formatters.formatTimestamp(req.updatedAt ?: req.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (req.requestStatus != RequestStatus.COMPLETED) {
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = { selectedTask = req },
                                            modifier = Modifier.fillMaxWidth().testTag("update_task_status_${req.id}"),
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Text("Update Work Status")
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

    selectedTask?.let { task ->
        UpdateMaintenanceStatusDialog(
            request = task,
            isBusy = isBusy,
            onDismiss = { selectedTask = null },
            onSave = { newStatus, notes ->
                onUpdateStatus(task.id, newStatus, notes) {
                    selectedTask = null
                }
            },
        )
    }
}

@Composable
private fun UpdateMaintenanceStatusDialog(
    request: MaintenanceRequest,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (RequestStatus, String) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var chosenStatus by remember {
        mutableStateOf(
            if (request.requestStatus == RequestStatus.ASSIGNED) RequestStatus.IN_PROGRESS else RequestStatus.COMPLETED
        )
    }
    var notes by remember { mutableStateOf(request.resolutionNotes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Maintenance Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(request.title, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = chosenStatus == RequestStatus.IN_PROGRESS,
                        onClick = { chosenStatus = RequestStatus.IN_PROGRESS },
                        label = { Text("In Progress") },
                    )
                    FilterChip(
                        selected = chosenStatus == RequestStatus.COMPLETED,
                        onClick = { chosenStatus = RequestStatus.COMPLETED },
                        label = { Text("Completed") },
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Field Work / Resolution Notes") },
                    placeholder = { Text("Describe inspection or repair completed...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("resolution_notes_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(chosenStatus, notes) },
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_status_update_button"),
            ) {
                Text("Save Update")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
