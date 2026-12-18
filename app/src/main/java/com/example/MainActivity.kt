package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.RobeWaterRepository
import com.example.model.TariffSettings
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.AuthScreen
import com.example.ui.components.AdminRoleSwitcherBar
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.ProfileEditorDialog
import com.example.ui.components.RwssoTopHeader
import com.example.ui.screens.AdminPortalScreen
import com.example.ui.screens.BillOfficerPortalScreen
import com.example.ui.screens.CustomerPortalScreen
import com.example.ui.screens.MaintenancePortalScreen
import com.example.ui.screens.ManagerPortalScreen
import com.example.ui.theme.RobeWaterTheme
import com.example.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RobeWaterTheme {
                RobeWaterApp()
            }
        }
    }
}

@Composable
fun RobeWaterApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            AuthenticatedWorkspace(currentUserId = user.uid)
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(RobeWaterRepository(db), currentUserId)
            }
        },
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val tariffState by viewModel.tariffSettingsState.collectAsStateWithLifecycle()
    val customerRequestsState by viewModel.customerRequestsState.collectAsStateWithLifecycle()
    val assignedRequestsState by viewModel.assignedRequestsState.collectAsStateWithLifecycle()
    val allRequestsState by viewModel.allRequestsState.collectAsStateWithLifecycle()
    val customerReadingsState by viewModel.customerReadingsState.collectAsStateWithLifecycle()
    val allReadingsState by viewModel.allReadingsState.collectAsStateWithLifecycle()
    val customerBillsState by viewModel.customerBillsState.collectAsStateWithLifecycle()
    val allBillsState by viewModel.allBillsState.collectAsStateWithLifecycle()
    val staffDirectoryState by viewModel.staffDirectoryState.collectAsStateWithLifecycle()
    val allUsersState by viewModel.allUsersState.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var showProfileDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    val profile = (profileState as? UiState.Success)?.data
    val tariff = (tariffState as? UiState.Success)?.data ?: TariffSettings()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                RwssoTopHeader(
                    profile = profile,
                    activeRole = effectiveRole,
                    onOpenProfile = { showProfileDialog = true },
                    onSignOut = { signOut(credentialManager, scope) },
                )
                if (profile?.userRole == UserRole.ADMIN) {
                    AdminRoleSwitcherBar(
                        selectedRole = effectiveRole,
                        onSelectRole = { viewModel.setAdminPreviewRole(it) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
            ) {
                when (val state = profileState) {
                    UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }

                    is UiState.Error -> Box(Modifier.padding(16.dp)) {
                        ErrorStateCard(state.message)
                    }

                    is UiState.Success -> {
                        val loadedProfile = state.data
                        if (loadedProfile != null && !loadedProfile.active) {
                            DeactivatedAccountView(
                                onSignOut = { signOut(credentialManager, scope) }
                            )
                        } else {
                            when (effectiveRole) {
                                UserRole.CUSTOMER -> CustomerPortalScreen(
                                    profile = loadedProfile,
                                    tariffSettings = tariff,
                                    requestsState = customerRequestsState,
                                    readingsState = customerReadingsState,
                                    billsState = customerBillsState,
                                    isBusy = isBusy,
                                    onOpenProfile = { showProfileDialog = true },
                                    onSubmitRequest = { name, phone, kebele, meterNo, cat, urg, title, desc, done ->
                                        viewModel.submitMaintenanceRequest(
                                            customerName = name,
                                            customerPhone = phone,
                                            kebeleAddress = kebele,
                                            meterNumber = meterNo,
                                            category = cat,
                                            urgency = urg,
                                            title = title,
                                            description = desc,
                                            onComplete = done,
                                        )
                                    },
                                    onDeletePendingRequest = { viewModel.deletePendingRequest(it) },
                                    onSubmitMeterPhoto = { uri, cName, cNum, mNum, note, resubmitId, done ->
                                        viewModel.submitMeterPhotoFromUri(
                                            context = context,
                                            imageUri = uri,
                                            customerName = cName,
                                            customerNumber = cNum,
                                            meterNumber = mNum,
                                            customerNote = note,
                                            resubmitReadingId = resubmitId,
                                            onComplete = done,
                                        )
                                    },
                                    onPostFeedback = { viewModel.postFeedback(it) },
                                )

                                UserRole.BILL_OFFICER -> BillOfficerPortalScreen(
                                    officerProfile = loadedProfile,
                                    tariff = tariff,
                                    allReadingsState = allReadingsState,
                                    allBillsState = allBillsState,
                                    isBusy = isBusy,
                                    onCreateBill = { reading, issuedBy, period, prev, curr, rate, fee, due, notes, done ->
                                        viewModel.createBillFromReading(
                                            reading = reading,
                                            issuedByName = issuedBy,
                                            billingPeriod = period,
                                            previousReading = prev,
                                            currentReading = curr,
                                            ratePerCubicMeter = rate,
                                            serviceCharge = fee,
                                            dueDateLabel = due,
                                            notes = notes,
                                            onComplete = done,
                                        )
                                    },
                                    onRequestNewPhoto = { id, comment, done ->
                                        viewModel.requestClearerMeterPhoto(id, comment, done)
                                    },
                                    onMarkBillPaid = { billId, ref, done ->
                                        viewModel.markBillAsPaid(billId, ref, done)
                                    },
                                )

                                UserRole.MAINTENANCE_EMPLOYEE -> MaintenancePortalScreen(
                                    assignedRequestsState = assignedRequestsState,
                                    isBusy = isBusy,
                                    onUpdateStatus = { id, status, notes, done ->
                                        viewModel.updateMaintenanceStatus(id, status, notes, done)
                                    },
                                )

                                UserRole.MANAGER -> ManagerPortalScreen(
                                    allRequestsState = allRequestsState,
                                    allReadingsState = allReadingsState,
                                    allBillsState = allBillsState,
                                    staffDirectoryState = staffDirectoryState,
                                    isBusy = isBusy,
                                    onAssignRequest = { reqId, empId, empName, notes, done ->
                                        viewModel.assignMaintenanceRequest(reqId, empId, empName, notes, done)
                                    },
                                )

                                UserRole.ADMIN -> AdminPortalScreen(
                                    allUsersState = allUsersState,
                                    allRequestsState = allRequestsState,
                                    allReadingsState = allReadingsState,
                                    allBillsState = allBillsState,
                                    tariffSettings = tariff,
                                    isBusy = isBusy,
                                    onUpdateUserRole = { target, role, active, done ->
                                        viewModel.adminUpdateUserRoleAndStatus(target, role, active, done)
                                    },
                                    onUpdateTariff = { rate, fee, phone, hours, notice, done ->
                                        viewModel.updateTariffSettings(rate, fee, phone, hours, notice, done)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog && profile != null) {
        ProfileEditorDialog(
            profile = profile,
            isBusy = isBusy,
            onDismiss = { showProfileDialog = false },
            onSave = { name, phone, kebele, customerNo, meterNo ->
                viewModel.updateProfile(
                    fullName = name,
                    phone = phone,
                    kebeleAddress = kebele,
                    customerNumber = customerNo,
                    meterNumber = meterNo,
                ) {
                    showProfileDialog = false
                }
            },
        )
    }
}

@Composable
private fun DeactivatedAccountView(onSignOut: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Block,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Account Deactivated",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Your RWSSO application access has been deactivated by an Administrator. Please contact Robe Town Water Supply Service Office.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Text("Sign Out")
        }
    }
}
