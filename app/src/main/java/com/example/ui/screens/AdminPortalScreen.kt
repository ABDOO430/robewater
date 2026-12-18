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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.model.MaintenanceRequest
import com.example.model.MeterReadingSubmission
import com.example.model.TariffSettings
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.RoleBadge
import com.example.ui.theme.AqueductTeal
import com.example.ui.theme.BaleAmber
import com.example.ui.theme.HydroBlue
import com.example.ui.theme.MonoFontFamily

private enum class AdminTab(val label: String, val icon: ImageVector) {
    USERS("Users & Roles", Icons.Rounded.ManageAccounts),
    SETTINGS("System & Tariff", Icons.Rounded.Settings),
}

@Composable
fun AdminPortalScreen(
    allUsersState: UiState<List<UserProfile>>,
    allRequestsState: UiState<List<MaintenanceRequest>>,
    allReadingsState: UiState<List<MeterReadingSubmission>>,
    allBillsState: UiState<List<BillingRecord>>,
    tariffSettings: TariffSettings,
    isBusy: Boolean,
    onUpdateUserRole: (UserProfile, UserRole, Boolean, () -> Unit) -> Unit,
    onUpdateTariff: (Double, Double, String, String, String, () -> Unit) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(AdminTab.USERS) }
    var manageTarget by remember { mutableStateOf<UserProfile?>(null) }

    if (selectedTab != AdminTab.USERS) {
        BackHandler { selectedTab = AdminTab.USERS }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                AdminTab.entries.forEach { tab ->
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
                AdminTab.USERS -> AdminUsersTab(
                    allUsersState = allUsersState,
                    onManageUser = { manageTarget = it },
                )

                AdminTab.SETTINGS -> AdminSystemAndTariffTab(
                    allUsersState = allUsersState,
                    allRequestsState = allRequestsState,
                    allReadingsState = allReadingsState,
                    allBillsState = allBillsState,
                    tariff = tariffSettings,
                    isBusy = isBusy,
                    onSaveTariff = onUpdateTariff,
                )
            }
        }
    }

    manageTarget?.let { user ->
        ManageUserAccessDialog(
            user = user,
            isBusy = isBusy,
            onDismiss = { manageTarget = null },
            onSave = { role, active ->
                onUpdateUserRole(user, role, active) {
                    manageTarget = null
                }
            },
        )
    }
}

@Composable
private fun AdminUsersTab(
    allUsersState: UiState<List<UserProfile>>,
    onManageUser: (UserProfile) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var roleFilter by rememberSaveable { mutableStateOf<UserRole?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search users by name or email") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = roleFilter == null, onClick = { roleFilter = null }, label = { Text("All") })
            UserRole.entries.forEach { role ->
                FilterChip(selected = roleFilter == role, onClick = { roleFilter = role }, label = { Text(role.shortLabel) })
            }
        }

        when (allUsersState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorStateCard(allUsersState.message) }

            is UiState.Success -> {
                val filtered = allUsersState.data.filter { user ->
                    val matchesRole = roleFilter == null || user.userRole == roleFilter
                    val q = search.trim().lowercase()
                    val matchesQuery = q.isBlank() ||
                        user.fullName.lowercase().contains(q) ||
                        user.email.lowercase().contains(q) ||
                        user.meterNumber.lowercase().contains(q)
                    matchesRole && matchesQuery
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Rounded.AdminPanelSettings,
                            title = "No Matching Accounts",
                            message = "Adjust your search or role filter to view RWSSO user accounts.",
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filtered, key = { it.userId }) { user ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user.fullName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = user.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        RoleBadge(user.userRole)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            color = if (user.active) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.errorContainer
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Text(
                                                text = if (user.active) "Active" else "Deactivated",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                        if (user.meterNumber.isNotBlank()) {
                                            Text(
                                                text = "Meter #${user.meterNumber}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = MonoFontFamily,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { onManageUser(user) },
                                        modifier = Modifier.fillMaxWidth().testTag("manage_user_${user.userId}"),
                                    ) {
                                        Text("Assign Role & Access")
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
private fun AdminSystemAndTariffTab(
    allUsersState: UiState<List<UserProfile>>,
    allRequestsState: UiState<List<MaintenanceRequest>>,
    allReadingsState: UiState<List<MeterReadingSubmission>>,
    allBillsState: UiState<List<BillingRecord>>,
    tariff: TariffSettings,
    isBusy: Boolean,
    onSaveTariff: (Double, Double, String, String, String, () -> Unit) -> Unit,
) {
    val users = (allUsersState as? UiState.Success)?.data.orEmpty()
    val requests = (allRequestsState as? UiState.Success)?.data.orEmpty()
    val readings = (allReadingsState as? UiState.Success)?.data.orEmpty()
    val bills = (allBillsState as? UiState.Success)?.data.orEmpty()

    var rateText by remember(tariff) { mutableStateOf(tariff.ratePerCubicMeter.toString()) }
    var feeText by remember(tariff) { mutableStateOf(tariff.fixedServiceCharge.toString()) }
    var phoneText by remember(tariff) { mutableStateOf(tariff.officePhone) }
    var hoursText by remember(tariff) { mutableStateOf(tariff.officeHours) }
    var noticeText by remember(tariff) { mutableStateOf(tariff.announcement) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("System Activity Monitor", style = MaterialTheme.typography.titleLarge)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricTile("Accounts", "${users.size}", HydroBlue, Modifier.weight(1f))
                KpiMetricTile("Requests", "${requests.size}", BaleAmber, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricTile("Meter Photos", "${readings.size}", AqueductTeal, Modifier.weight(1f))
                KpiMetricTile("Bills Issued", "${bills.size}", HydroBlue, Modifier.weight(1f))
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("RWSSO Tariff & Office Settings", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("Rate (ETB/m³)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = feeText,
                            onValueChange = { feeText = it },
                            label = { Text("Service Fee (ETB)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = phoneText,
                        onValueChange = { phoneText = it },
                        label = { Text("RWSSO Office Phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it },
                        label = { Text("Office Hours") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = noticeText,
                        onValueChange = { noticeText = it },
                        label = { Text("Customer Announcement") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val parsedRate = rateText.toDoubleOrNull()
                    val parsedFee = feeText.toDoubleOrNull()
                    Button(
                        onClick = {
                            if (parsedRate != null && parsedFee != null) {
                                onSaveTariff(parsedRate, parsedFee, phoneText, hoursText, noticeText) {}
                            }
                        },
                        enabled = !isBusy && parsedRate != null && parsedRate > 0 && parsedFee != null && parsedFee >= 0,
                        modifier = Modifier.fillMaxWidth().testTag("save_tariff_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Save Settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageUserAccessDialog(
    user: UserProfile,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (UserRole, Boolean) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var selectedRole by remember { mutableStateOf(user.userRole) }
    var active by remember { mutableStateOf(user.active) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage User Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(user.fullName, style = MaterialTheme.typography.titleSmall)
                Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Account Active", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                Text("Assign Role:", style = MaterialTheme.typography.labelMedium)
                UserRole.entries.forEach { role ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        RadioButton(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                        )
                        Text(role.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedRole, active) },
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_user_role_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
