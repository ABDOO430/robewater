package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.model.BillingRecord
import com.example.model.MaintenanceRequest
import com.example.model.MeterReadingStatus
import com.example.model.MeterReadingSubmission
import com.example.model.PaymentStatus
import com.example.model.RequestCategory
import com.example.model.RequestStatus
import com.example.model.RequestUrgency
import com.example.model.TariffSettings
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.Base64MeterPhoto
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FullPhotoViewerDialog
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.MeterReadingStatusBadge
import com.example.ui.components.PaymentStatusBadge
import com.example.ui.components.RequestStatusBadge
import com.example.ui.components.UrgencyPill
import com.example.ui.theme.AqueductTeal
import com.example.ui.theme.BaleAmber
import com.example.ui.theme.HydroBlue
import com.example.ui.theme.HydroBlueDark
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters
import java.io.File

private enum class CustomerTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    REQUESTS("Requests", Icons.Rounded.Build),
    METER_BILLS("Meter & Bills", Icons.Rounded.ReceiptLong),
}

@Composable
fun CustomerPortalScreen(
    profile: UserProfile?,
    tariffSettings: TariffSettings,
    requestsState: UiState<List<MaintenanceRequest>>,
    readingsState: UiState<List<MeterReadingSubmission>>,
    billsState: UiState<List<BillingRecord>>,
    isBusy: Boolean,
    onOpenProfile: () -> Unit,
    onSubmitRequest: (
        customerName: String,
        phone: String,
        kebele: String,
        meterNo: String,
        category: RequestCategory,
        urgency: RequestUrgency,
        title: String,
        description: String,
        onComplete: () -> Unit,
    ) -> Unit,
    onDeletePendingRequest: (String) -> Unit,
    onSubmitMeterPhoto: (
        imageUri: Uri,
        customerName: String,
        customerNumber: String,
        meterNumber: String,
        note: String,
        resubmitId: String?,
        onComplete: () -> Unit,
    ) -> Unit,
    onPostFeedback: (String) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(CustomerTab.HOME) }
    var meterBillsSubTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Meter Photos, 1 = Bills
    var showNewRequestDialog by rememberSaveable { mutableStateOf(false) }
    var pendingMeterUri by remember { mutableStateOf<Uri?>(null) }
    var resubmitTargetReading by remember { mutableStateOf<MeterReadingSubmission?>(null) }
    var viewerReading by remember { mutableStateOf<MeterReadingSubmission?>(null) }

    val context = LocalContext.current
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && cameraTempUri != null) {
            pendingMeterUri = cameraTempUri
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempMeterPhotoUri(context)
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } else {
            onPostFeedback("Camera permission denied. You can also select a photo from Gallery.")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingMeterUri = uri
        }
    }

    fun launchMeterCamera(resubmitFor: MeterReadingSubmission? = null) {
        resubmitTargetReading = resubmitFor
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPerm) {
            val uri = createTempMeterPhotoUri(context)
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchMeterGallery(resubmitFor: MeterReadingSubmission? = null) {
        resubmitTargetReading = resubmitFor
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    if (selectedTab != CustomerTab.HOME) {
        BackHandler { selectedTab = CustomerTab.HOME }
    }

    Scaffold(
        floatingActionButton = {
            if (selectedTab == CustomerTab.REQUESTS) {
                FloatingActionButton(
                    onClick = { showNewRequestDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("new_request_fab"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Submit Maintenance Request")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                CustomerTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("customer_tab_${tab.name.lowercase()}"),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                CustomerTab.HOME -> CustomerHomeTab(
                    profile = profile,
                    tariff = tariffSettings,
                    requestsState = requestsState,
                    readingsState = readingsState,
                    billsState = billsState,
                    onOpenProfile = onOpenProfile,
                    onNewRequestClick = { showNewRequestDialog = true },
                    onCaptureMeterClick = { launchMeterCamera(null) },
                    onPickMeterClick = { launchMeterGallery(null) },
                    onOpenBills = {
                        meterBillsSubTab = 1
                        selectedTab = CustomerTab.METER_BILLS
                    },
                    onOpenRequests = { selectedTab = CustomerTab.REQUESTS },
                )

                CustomerTab.REQUESTS -> CustomerRequestsTab(
                    requestsState = requestsState,
                    onNewRequestClick = { showNewRequestDialog = true },
                    onDeletePending = onDeletePendingRequest,
                )

                CustomerTab.METER_BILLS -> CustomerMeterAndBillsTab(
                    subTabIndex = meterBillsSubTab,
                    onSubTabChange = { meterBillsSubTab = it },
                    readingsState = readingsState,
                    billsState = billsState,
                    onCapturePhoto = { launchMeterCamera(it) },
                    onPickPhoto = { launchMeterGallery(it) },
                    onViewPhoto = { viewerReading = it },
                )
            }
        }
    }

    if (showNewRequestDialog && profile != null) {
        SubmitMaintenanceRequestDialog(
            profile = profile,
            isBusy = isBusy,
            onDismiss = { showNewRequestDialog = false },
            onSubmit = { name, phone, kebele, meterNo, cat, urg, title, desc ->
                onSubmitRequest(name, phone, kebele, meterNo, cat, urg, title, desc) {
                    showNewRequestDialog = false
                }
            },
        )
    }

    val capturedUri = pendingMeterUri
    if (capturedUri != null && profile != null) {
        ConfirmMeterPhotoDialog(
            profile = profile,
            resubmitTarget = resubmitTargetReading,
            isBusy = isBusy,
            onDismiss = {
                pendingMeterUri = null
                resubmitTargetReading = null
            },
            onSubmit = { meterNo, note ->
                onSubmitMeterPhoto(
                    capturedUri,
                    profile.fullName.ifBlank { "Customer" },
                    profile.customerNumber,
                    meterNo,
                    note,
                    resubmitTargetReading?.id,
                ) {
                    pendingMeterUri = null
                    resubmitTargetReading = null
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
private fun CustomerHomeTab(
    profile: UserProfile?,
    tariff: TariffSettings,
    requestsState: UiState<List<MaintenanceRequest>>,
    readingsState: UiState<List<MeterReadingSubmission>>,
    billsState: UiState<List<BillingRecord>>,
    onOpenProfile: () -> Unit,
    onNewRequestClick: () -> Unit,
    onCaptureMeterClick: () -> Unit,
    onPickMeterClick: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenRequests: () -> Unit,
) {
    val requests = (requestsState as? UiState.Success)?.data.orEmpty()
    val readings = (readingsState as? UiState.Success)?.data.orEmpty()
    val bills = (billsState as? UiState.Success)?.data.orEmpty()
    val activeRequests = requests.count { it.requestStatus != RequestStatus.COMPLETED }
    val unpaidBills = bills.filter { it.statusEnum == PaymentStatus.UNPAID }
    val unpaidTotal = unpaidBills.sumOf { it.totalAmountEtb }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(HydroBlueDark, HydroBlue, AqueductTeal)))
                        .padding(20.dp)
                ) {
                    Column {
                        Text(
                            text = "Selam, ${profile?.fullName?.ifBlank { "Customer" } ?: "Customer"}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(4.dp))
                        val meterText = profile?.meterNumber?.ifBlank { "Not set" } ?: "Not set"
                        val kebeleText = profile?.kebeleAddress?.ifBlank { "Robe City" } ?: "Robe City"
                        Text(
                            text = "Meter #$meterText • $kebeleText",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Tariff Rate",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                    Text(
                                        text = "${tariff.ratePerCubicMeter} ETB/m³",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = MonoFontFamily,
                                        color = Color.White,
                                    )
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Unpaid Balance",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                    Text(
                                        text = Formatters.formatEtb(unpaidTotal),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = MonoFontFamily,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (profile != null && (profile.meterNumber.isBlank() || profile.kebeleAddress.isBlank())) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenProfile),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Complete Your Meter & Kebele Details",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "Tap here to save your meter number and Kebele address for faster service.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricTile(
                    title = "Active Requests",
                    value = "$activeRequests",
                    accentColor = HydroBlue,
                    modifier = Modifier.weight(1f),
                )
                KpiMetricTile(
                    title = "Meter Photos",
                    value = "${readings.size}",
                    accentColor = AqueductTeal,
                    modifier = Modifier.weight(1f),
                )
                KpiMetricTile(
                    title = "Unpaid Bills",
                    value = "${unpaidBills.size}",
                    accentColor = if (unpaidBills.isNotEmpty()) BaleAmber else AqueductTeal,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Text(
                text = "Customer Services",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickServiceActionCard(
                    icon = Icons.Rounded.Build,
                    title = "Submit Maintenance Request",
                    subtitle = "Report pipe leaks, burst mains, water outages, or meter faults.",
                    accent = HydroBlue,
                    testTag = "quick_submit_request",
                    onClick = onNewRequestClick,
                )
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AqueductTeal.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = AqueductTeal,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Submit Water Meter Photo",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Capture or choose a clear meter photo for Bill Officer review.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onCaptureMeterClick,
                                modifier = Modifier.weight(1f).testTag("home_capture_meter_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Camera")
                            }
                            OutlinedButton(
                                onClick = onPickMeterClick,
                                modifier = Modifier.weight(1f).testTag("home_pick_meter_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Gallery")
                            }
                        }
                    }
                }
                QuickServiceActionCard(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "View Water Billing Records",
                    subtitle = "Check current bills, consumption history (m³), and payment records.",
                    accent = BaleAmber,
                    testTag = "quick_view_bills",
                    onClick = onOpenBills,
                )
            }
        }

        if (tariff.announcement.isNotBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "RWSSO Office Notice",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = tariff.announcement,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${tariff.officeHours} • ${tariff.officePhone}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        if (requests.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Latest Request",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(onClick = onOpenRequests) { Text("View All") }
                }
                MaintenanceRequestCard(
                    request = requests.first(),
                    onDeletePending = null,
                )
            }
        }
    }
}

@Composable
private fun QuickServiceActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CustomerRequestsTab(
    requestsState: UiState<List<MaintenanceRequest>>,
    onNewRequestClick: () -> Unit,
    onDeletePending: (String) -> Unit,
) {
    var statusFilter by rememberSaveable { mutableStateOf<RequestStatus?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = statusFilter == null,
                onClick = { statusFilter = null },
                label = { Text("All") },
            )
            RequestStatus.entries.forEach { st ->
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = st },
                    label = { Text(st.label) },
                )
            }
        }

        when (requestsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is UiState.Error -> Box(Modifier.padding(16.dp)) {
                ErrorStateCard(requestsState.message)
            }

            is UiState.Success -> {
                val filtered = requestsState.data.filter {
                    statusFilter == null || it.requestStatus == statusFilter
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Build,
                            title = "No Maintenance Requests",
                            message = "Tap + to report a water supply problem or request maintenance from RWSSO without visiting the office.",
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(filtered, key = { it.id }) { req ->
                            MaintenanceRequestCard(
                                request = req,
                                onDeletePending = if (req.requestStatus == RequestStatus.PENDING) {
                                    { onDeletePending(req.id) }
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
private fun MaintenanceRequestCard(
    request: MaintenanceRequest,
    onDeletePending: (() -> Unit)?,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RequestStatusBadge(request.requestStatus)
                    UrgencyPill(request.requestUrgency)
                }
                if (onDeletePending != null) {
                    IconButton(onClick = onDeletePending) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Cancel pending request",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = request.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${request.requestCategory.label} • ${request.kebeleAddress}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (request.meterNumber.isNotBlank()) {
                Text(
                    text = "Meter #${request.meterNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = request.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!request.assignedEmployeeName.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Assigned Technician: ${request.assignedEmployeeName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (!request.resolutionNotes.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Update: ${request.resolutionNotes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Submitted ${Formatters.formatTimestamp(request.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CustomerMeterAndBillsTab(
    subTabIndex: Int,
    onSubTabChange: (Int) -> Unit,
    readingsState: UiState<List<MeterReadingSubmission>>,
    billsState: UiState<List<BillingRecord>>,
    onCapturePhoto: (MeterReadingSubmission?) -> Unit,
    onPickPhoto: (MeterReadingSubmission?) -> Unit,
    onViewPhoto: (MeterReadingSubmission) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            SegmentedButton(
                selected = subTabIndex == 0,
                onClick = { onSubTabChange(0) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("segment_meter_photos"),
            ) {
                Text("Meter Photos")
            }
            SegmentedButton(
                selected = subTabIndex == 1,
                onClick = { onSubTabChange(1) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("segment_water_bills"),
            ) {
                Text("Water Bills")
            }
        }

        if (subTabIndex == 0) {
            CustomerMeterSubmissionsList(
                readingsState = readingsState,
                onCapturePhoto = onCapturePhoto,
                onPickPhoto = onPickPhoto,
                onViewPhoto = onViewPhoto,
            )
        } else {
            CustomerBillsList(billsState = billsState)
        }
    }
}

@Composable
private fun CustomerMeterSubmissionsList(
    readingsState: UiState<List<MeterReadingSubmission>>,
    onCapturePhoto: (MeterReadingSubmission?) -> Unit,
    onPickPhoto: (MeterReadingSubmission?) -> Unit,
    onViewPhoto: (MeterReadingSubmission) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Water Meter Photo Guidance",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Clean the meter glass, ensure good lighting, and frame all digits clearly. The Bill Officer examines your photo to calculate your official water bill.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onCapturePhoto(null) },
                            modifier = Modifier.weight(1f).testTag("capture_meter_photo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Capture Photo")
                        }
                        OutlinedButton(
                            onClick = { onPickPhoto(null) },
                            modifier = Modifier.weight(1f).testTag("pick_meter_photo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Pick Photo")
                        }
                    }
                }
            }
        }

        when (readingsState) {
            UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> item { ErrorStateCard(readingsState.message) }

            is UiState.Success -> {
                if (readingsState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.CameraAlt,
                            title = "No Meter Photos Submitted",
                            message = "Use Capture Photo or Pick Photo above to send your monthly water meter reading to RWSSO.",
                        )
                    }
                } else {
                    items(readingsState.data, key = { it.id }) { reading ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Meter #${reading.meterNumber}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = MonoFontFamily,
                                    )
                                    MeterReadingStatusBadge(reading.readingStatus)
                                }
                                Spacer(Modifier.height(10.dp))
                                Base64MeterPhoto(
                                    photoBase64 = reading.photoBase64,
                                    contentDescription = "Submitted water meter photo",
                                    modifier = Modifier.fillMaxWidth().height(170.dp),
                                    onClick = { onViewPhoto(reading) },
                                )
                                if (reading.recordedReadingValue != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Verified Reading: ${Formatters.formatCubicMeters(reading.recordedReadingValue)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = MonoFontFamily,
                                        color = AqueductTeal,
                                    )
                                }
                                if (!reading.officerComment.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Bill Officer Note: ${reading.officerComment}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (reading.readingStatus == MeterReadingStatus.RESUBMIT_REQUESTED) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                if (reading.readingStatus == MeterReadingStatus.RESUBMIT_REQUESTED) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onCapturePhoto(reading) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Retake Photo")
                                        }
                                        OutlinedButton(
                                            onClick = { onPickPhoto(reading) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Pick New")
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Submitted ${Formatters.formatTimestamp(reading.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun CustomerBillsList(billsState: UiState<List<BillingRecord>>) {
    when (billsState) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorStateCard(billsState.message) }

        is UiState.Success -> {
            if (billsState.data.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "No Water Bills Yet",
                        message = "Once the Bill Officer examines your submitted meter photo, your calculated bill will appear here.",
                    )
                }
            } else {
                val unpaidTotal = billsState.data
                    .filter { it.statusEnum == PaymentStatus.UNPAID }
                    .sumOf { it.totalAmountEtb }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Total Outstanding Balance",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = Formatters.formatEtb(unpaidTotal),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = MonoFontFamily,
                                    color = if (unpaidTotal > 0) MaterialTheme.colorScheme.error else AqueductTeal,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Payments are processed in person at RWSSO office counters; receipts sync here automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    items(billsState.data, key = { it.id }) { bill ->
                        BillingRecordCard(bill = bill, actionButton = null)
                    }
                }
            }
        }
    }
}

@Composable
fun BillingRecordCard(
    bill: BillingRecord,
    actionButton: (@Composable () -> Unit)?,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bill.billingPeriod,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${bill.customerName} • Meter #${bill.meterNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PaymentStatusBadge(bill.statusEnum)
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Spacer(Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Previous -> Current", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "${bill.previousReading} -> ${bill.currentReading} m³",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = MonoFontFamily,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Consumption", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = Formatters.formatCubicMeters(bill.consumptionCubicMeters),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "Rate: ${bill.ratePerCubicMeter} ETB/m³ + Fee: ${bill.serviceCharge} ETB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = Formatters.formatEtb(bill.totalAmountEtb),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Due: ${bill.dueDateLabel} • Issued by ${bill.issuedByName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!bill.paymentReference.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Receipt #${bill.paymentReference} (${bill.paidAtLabel ?: ""})",
                    style = MaterialTheme.typography.labelMedium,
                    color = AqueductTeal,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (actionButton != null) {
                Spacer(Modifier.height(10.dp))
                actionButton()
            }
        }
    }
}

@Composable
private fun SubmitMaintenanceRequestDialog(
    profile: UserProfile,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        customerName: String,
        phone: String,
        kebele: String,
        meterNo: String,
        category: RequestCategory,
        urgency: RequestUrgency,
        title: String,
        description: String,
    ) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var customerName by remember { mutableStateOf(profile.fullName) }
    var phone by remember { mutableStateOf(profile.phone) }
    var kebele by remember { mutableStateOf(profile.kebeleAddress) }
    var meterNo by remember { mutableStateOf(profile.meterNumber) }
    var category by remember { mutableStateOf(RequestCategory.PIPE_LEAK) }
    var urgency by remember { mutableStateOf(RequestUrgency.NORMAL) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Maintenance Request") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RequestCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item.label) },
                        )
                    }
                }
                Text("Urgency", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RequestUrgency.entries.forEach { item ->
                        FilterChip(
                            selected = urgency == item,
                            onClick = { urgency = item },
                            label = { Text(item.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Issue Summary *") },
                    placeholder = { Text("e.g., Main pipe leaking near gate") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("request_title_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Detailed Problem Description *") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("request_desc_input"),
                )
                OutlinedTextField(
                    value = kebele,
                    onValueChange = { kebele = it },
                    label = { Text("Kebele / Location Address *") },
                    placeholder = { Text("Kebele 02, near Stadium") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("request_kebele_input"),
                )
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("Contact Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = meterNo,
                    onValueChange = { meterNo = it },
                    label = { Text("Meter Number (if applicable)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(customerName, phone, kebele, meterNo, category, urgency, title, description)
                },
                enabled = !isBusy &&
                    customerName.isNotBlank() &&
                    kebele.isNotBlank() &&
                    title.trim().length >= 3 &&
                    description.trim().length >= 5,
                modifier = Modifier.testTag("submit_request_button"),
            ) {
                Text("Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ConfirmMeterPhotoDialog(
    profile: UserProfile,
    resubmitTarget: MeterReadingSubmission?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (meterNumber: String, note: String) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var meterNo by remember {
        mutableStateOf(resubmitTarget?.meterNumber ?: profile.meterNumber)
    }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (resubmitTarget != null) "Resubmit Meter Photo" else "Submit Meter Reading Photo"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your photo will be compressed automatically and sent to the RWSSO Bill Officer for manual reading verification and bill calculation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = meterNo,
                    onValueChange = { meterNo = it },
                    label = { Text("Water Meter Number *") },
                    placeholder = { Text("e.g., MTR-88210") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("meter_number_input"),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Optional Note (e.g., Month / Location)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(meterNo, note) },
                enabled = !isBusy && meterNo.isNotBlank(),
                modifier = Modifier.testTag("confirm_meter_photo_button"),
            ) {
                Text(if (isBusy) "Uploading..." else "Submit Photo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun createTempMeterPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "meter_photos").apply { mkdirs() }
    val file = File(dir, "meter_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
