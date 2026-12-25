package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SupervisorAccount
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.audio.MultiLanguageTtsManager
import com.example.audio.VoiceRecorderManager
import com.example.data.ai.PrescriptionScannerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineRepository
import com.example.data.local.UserPreferences
import com.example.data.remote.CaregiverRepository
import com.example.localization.AppLanguage
import com.example.localization.StringsProvider
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.ActiveAlarmOverlay
import com.example.ui.screens.AddEditMedicineSheet
import com.example.ui.screens.CaregiverPortalScreen
import com.example.ui.screens.MedicinesScreen
import com.example.ui.screens.ScanPrescriptionScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.screens.VitalsScreen
import com.example.ui.theme.VoiceMedTheme
import com.example.ui.viewmodel.CaregiverPortalViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PortalUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

const val ROUTE_TODAY = "today"
const val ROUTE_VOICES = "voices"
const val ROUTE_VITALS = "vitals"
const val ROUTE_MEDICINES = "medicines"
const val ROUTE_CAREGIVER = "caregiver"
const val ROUTE_SCAN_RX = "scan_rx"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(
    launchAlarmMedicineId: Long,
    launchAlarmSlotKey: String,
    onConsumeLaunchAlarm: () -> Unit,
    onAlarmActiveChanged: (Boolean) -> Unit = {},
    auth: FirebaseAuth = Firebase.auth
) {
    val context = LocalContext.current
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val serviceAlarm by com.example.alarm.AlarmPlaybackService.activeAlarmEvent.collectAsStateWithLifecycle()
    val user = currentUser

    if (user == null) {
        val scope = rememberCoroutineScope()
        val pendingMedId = when {
            launchAlarmMedicineId > 0L -> launchAlarmMedicineId
            serviceAlarm != null -> serviceAlarm?.medicineId ?: -1L
            else -> -1L
        }
        val pendingSlot = when {
            launchAlarmMedicineId > 0L -> launchAlarmSlotKey
            serviceAlarm != null -> serviceAlarm?.slotKey ?: "MORNING"
            else -> "MORNING"
        }
        var offlineAlarm by remember { mutableStateOf<com.example.ui.viewmodel.ActiveAlarmUi?>(null) }

        LaunchedEffect(pendingMedId, pendingSlot) {
            if (pendingMedId > 0L) {
                val repo = MedicineRepository(AppDatabase.getInstance(context.applicationContext))
                val med = repo.getMedicineById(pendingMedId)
                if (med != null) {
                    val voice = med.voiceRecordingId?.let { repo.getVoiceById(it) }
                    offlineAlarm = com.example.ui.viewmodel.ActiveAlarmUi(med, pendingSlot, voice?.title)
                }
            } else {
                offlineAlarm = null
            }
        }

        LaunchedEffect(offlineAlarm != null) {
            onAlarmActiveChanged(offlineAlarm != null)
        }

        VoiceMedTheme {
            Box(modifier = Modifier.fillMaxSize()) {
                AuthScreen(onAuthSuccess = {})
                val alarm = offlineAlarm
                if (alarm != null) {
                    val lang = AppLanguage.fromCode(alarm.medicine.languageCode)
                    val strings = remember(lang) { StringsProvider.forLanguage(lang) }
                    ActiveAlarmOverlay(
                        alarm = alarm,
                        strings = strings,
                        onTookIt = {
                            val medId = alarm.medicine.id
                            val slot = alarm.slotKey
                            com.example.alarm.AlarmPlaybackService.stopAlarmService(context.applicationContext)
                            offlineAlarm = null
                            onConsumeLaunchAlarm()
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                MedicineRepository(AppDatabase.getInstance(context.applicationContext))
                                    .markDoseTaken(medId, slot)
                            }
                        },
                        onStopSound = {
                            com.example.alarm.AlarmPlaybackService.stopAlarmService(context.applicationContext)
                            offlineAlarm = null
                            onConsumeLaunchAlarm()
                        }
                    )
                }
            }
        }
    } else {
        key(user.uid) {
            AuthenticatedAppContent(
                currentUserId = user.uid,
                launchAlarmMedicineId = launchAlarmMedicineId,
                launchAlarmSlotKey = launchAlarmSlotKey,
                onConsumeLaunchAlarm = onConsumeLaunchAlarm,
                onAlarmActiveChanged = onAlarmActiveChanged
            )
        }
    }
}

@Composable
private fun AuthenticatedAppContent(
    currentUserId: String,
    launchAlarmMedicineId: Long,
    launchAlarmSlotKey: String,
    onConsumeLaunchAlarm: () -> Unit,
    onAlarmActiveChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val mainViewModel: MainViewModel = viewModel(
        key = "main_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    appContext = app,
                    repository = MedicineRepository(AppDatabase.getInstance(app)),
                    preferences = UserPreferences(app),
                    caregiverRepo = CaregiverRepository(firestore),
                    scannerRepo = PrescriptionScannerRepository(),
                    voiceRecorder = VoiceRecorderManager(app),
                    ttsManager = MultiLanguageTtsManager(app)
                )
            }
        }
    )

    val portalViewModel: CaregiverPortalViewModel = viewModel(
        key = "portal_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                CaregiverPortalViewModel(
                    appContext = app,
                    repository = CaregiverRepository(firestore),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val settings by mainViewModel.userSettings.collectAsStateWithLifecycle()
    val medicines by mainViewModel.medicines.collectAsStateWithLifecycle()
    val todayLogs by mainViewModel.todayLogs.collectAsStateWithLifecycle()
    val voices by mainViewModel.voices.collectAsStateWithLifecycle()
    val vitals by mainViewModel.vitals.collectAsStateWithLifecycle()
    val scanState by mainViewModel.scanState.collectAsStateWithLifecycle()
    val activeAlarm by mainViewModel.activeAlarm.collectAsStateWithLifecycle()
    val statusBanner by mainViewModel.statusBanner.collectAsStateWithLifecycle()

    val isRecording by mainViewModel.voiceRecorder.isRecording.collectAsStateWithLifecycle()
    val amplitude by mainViewModel.voiceRecorder.amplitude.collectAsStateWithLifecycle()
    val elapsedSeconds by mainViewModel.voiceRecorder.elapsedSeconds.collectAsStateWithLifecycle()
    val playingVoiceId by mainViewModel.voiceRecorder.playingVoiceId.collectAsStateWithLifecycle()
    val ttsStatus by mainViewModel.ttsManager.lastStatusMessage.collectAsStateWithLifecycle()

    val profileState by portalViewModel.profileState.collectAsStateWithLifecycle()
    val myCaregiversState by portalViewModel.myCaregiversState.collectAsStateWithLifecycle()
    val patientsICareForState by portalViewModel.patientsICareForState.collectAsStateWithLifecycle()
    val incomingRequestsState by portalViewModel.incomingRequestsState.collectAsStateWithLifecycle()
    val selectedPatientLink by portalViewModel.selectedPatientLink.collectAsStateWithLifecycle()
    val remoteMedicinesState by portalViewModel.remoteMedicinesState.collectAsStateWithLifecycle()
    val remoteDoseStatusState by portalViewModel.remoteDoseStatusState.collectAsStateWithLifecycle()
    val remoteMissedAlertsState by portalViewModel.remoteMissedAlertsState.collectAsStateWithLifecycle()
    val mySubmittedRequestsState by portalViewModel.mySubmittedRequestsState.collectAsStateWithLifecycle()
    val portalBusy by portalViewModel.isBusy.collectAsStateWithLifecycle()
    val portalActionMessage by portalViewModel.actionMessage.collectAsStateWithLifecycle()

    val pendingProposals = (incomingRequestsState as? PortalUiState.Success)?.data
        ?.filter { it.status == "PENDING" }.orEmpty()

    LaunchedEffect(launchAlarmMedicineId) {
        if (launchAlarmMedicineId > 0L) {
            mainViewModel.openAlarmFromIntent(launchAlarmMedicineId, launchAlarmSlotKey)
            onConsumeLaunchAlarm()
        }
    }

    LaunchedEffect(activeAlarm != null) {
        onAlarmActiveChanged(activeAlarm != null)
    }

    val strings = remember(settings.language) { StringsProvider.forLanguage(settings.language) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            mainViewModel.clearStatusBanner()
        }
    }

    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingMedicine by remember { mutableStateOf<MedicineEntity?>(null) }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_TODAY

    val tabs = listOf(
        NavTab(ROUTE_TODAY, strings.tabToday, Icons.Filled.Today, Icons.Outlined.Today),
        NavTab(ROUTE_VOICES, strings.tabVoices, Icons.Filled.RecordVoiceOver, Icons.Outlined.RecordVoiceOver),
        NavTab(ROUTE_VITALS, strings.tabVitals, Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder),
        NavTab(ROUTE_MEDICINES, strings.tabMedicines, Icons.Filled.Medication, Icons.Outlined.Medication),
        NavTab(ROUTE_CAREGIVER, "Caregiver", Icons.Filled.SupervisorAccount, Icons.Outlined.SupervisorAccount)
    )

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    VoiceMedTheme(largeTextMode = settings.largeTextMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 700.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail && currentRoute != ROUTE_SCAN_RX) {
                            NavigationBar {
                                tabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail && currentRoute != ROUTE_SCAN_RX) {
                            NavigationRail(modifier = Modifier.statusBarsPadding()) {
                                tabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_TODAY,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(ROUTE_TODAY) {
                                TodayScreen(
                                    medicines = medicines,
                                    todayLogs = todayLogs,
                                    voices = voices,
                                    pendingProposals = pendingProposals,
                                    strings = strings,
                                    currentLanguage = settings.language,
                                    onCycleLanguage = {
                                        val entries = AppLanguage.entries
                                        val next = entries[(entries.indexOf(settings.language) + 1) % entries.size]
                                        mainViewModel.setLanguage(next)
                                    },
                                    onToggleDose = mainViewModel::toggleDoseTaken,
                                    onTestAlarm = mainViewModel::triggerInAppAlarm,
                                    onAddMedicine = {
                                        editingMedicine = null
                                        showAddEditSheet = true
                                    },
                                    onScanPrescription = {
                                        mainViewModel.resetScanState()
                                        navController.navigate(ROUTE_SCAN_RX)
                                    },
                                    onRespondProposal = { proposal, approve ->
                                        portalViewModel.respondToReminderRequest(proposal, approve) { approved ->
                                            mainViewModel.importApprovedCaregiverRequest(approved)
                                        }
                                    },
                                    onCheckMissedDoses = mainViewModel::checkAndPublishMissedDoses
                                )
                            }

                            composable(ROUTE_VOICES) {
                                VoiceStudioScreen(
                                    voices = voices,
                                    isRecording = isRecording,
                                    amplitude = amplitude,
                                    elapsedSeconds = elapsedSeconds,
                                    playingVoiceId = playingVoiceId,
                                    ttsStatusMessage = ttsStatus,
                                    currentLanguage = settings.language,
                                    strings = strings,
                                    onStartRecording = mainViewModel::startVoiceRecording,
                                    onStopAndSave = mainViewModel::stopAndSaveVoiceRecording,
                                    onPlayOrStopVoice = mainViewModel::playOrStopVoice,
                                    onDeleteVoice = mainViewModel::deleteVoice,
                                    onTestLanguageVoice = { lang -> mainViewModel.testLanguageVoice(lang) }
                                )
                            }

                            composable(ROUTE_VITALS) {
                                VitalsScreen(
                                    vitals = vitals,
                                    strings = strings,
                                    onLogBp = mainViewModel::logBloodPressure,
                                    onLogSugar = mainViewModel::logBloodSugar,
                                    onDeleteVital = mainViewModel::deleteVital
                                )
                            }

                            composable(ROUTE_MEDICINES) {
                                MedicinesScreen(
                                    medicines = medicines,
                                    voices = voices,
                                    settings = settings,
                                    strings = strings,
                                    onAddMedicine = {
                                        editingMedicine = null
                                        showAddEditSheet = true
                                    },
                                    onEditMedicine = { med ->
                                        editingMedicine = med
                                        showAddEditSheet = true
                                    },
                                    onDeleteMedicine = mainViewModel::deleteMedicine,
                                    onTestAlarm = mainViewModel::triggerInAppAlarm,
                                    onScanPrescription = {
                                        mainViewModel.resetScanState()
                                        navController.navigate(ROUTE_SCAN_RX)
                                    },
                                    onChangeLanguage = mainViewModel::setLanguage,
                                    onToggleLargeText = mainViewModel::setLargeTextMode,
                                    onToggleSpeakAfterVoice = mainViewModel::setSpeakAfterVoice,
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    }
                                )
                            }

                            composable(ROUTE_CAREGIVER) {
                                CaregiverPortalScreen(
                                    profileState = profileState,
                                    myCaregiversState = myCaregiversState,
                                    patientsICareForState = patientsICareForState,
                                    incomingRequestsState = incomingRequestsState,
                                    selectedPatientLink = selectedPatientLink,
                                    remoteMedicinesState = remoteMedicinesState,
                                    remoteDoseStatusState = remoteDoseStatusState,
                                    remoteMissedAlertsState = remoteMissedAlertsState,
                                    mySubmittedRequestsState = mySubmittedRequestsState,
                                    isBusy = portalBusy,
                                    actionMessage = portalActionMessage,
                                    onClearMessage = portalViewModel::clearMessage,
                                    onRegenerateCareCode = portalViewModel::regenerateCareCode,
                                    onRequestLink = portalViewModel::requestCaregiverLink,
                                    onApproveCaregiver = portalViewModel::approveCaregiver,
                                    onRevokeCaregiver = portalViewModel::revokeCaregiver,
                                    onUpdatePrivacy = { link, vSched, vDose, vAlerts, vEdit ->
                                        portalViewModel.updatePermissions(
                                            link = link,
                                            status = link.status,
                                            canViewSchedule = vSched,
                                            canViewDoseStatus = vDose,
                                            canReceiveMissedAlerts = vAlerts,
                                            canEditReminders = vEdit
                                        )
                                    },
                                    onRemoveCaregiver = portalViewModel::removeCaregiver,
                                    onRespondProposal = { proposal, approve ->
                                        portalViewModel.respondToReminderRequest(proposal, approve) { approved ->
                                            mainViewModel.importApprovedCaregiverRequest(approved)
                                        }
                                    },
                                    onSelectPatient = portalViewModel::selectPatient,
                                    onAcknowledgeAlert = portalViewModel::acknowledgeMissedAlert,
                                    onSubmitProposal = portalViewModel::submitReminderProposal,
                                    onDirectSaveMedicine = portalViewModel::saveDirectConsentedMedicine
                                )
                            }

                            composable(ROUTE_SCAN_RX) {
                                ScanPrescriptionScreen(
                                    scanState = scanState,
                                    voices = voices,
                                    strings = strings,
                                    onScanImage = mainViewModel::scanPrescription,
                                    onImportDrafts = mainViewModel::importScannedMedicines,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }

            if (showAddEditSheet) {
                AddEditMedicineSheet(
                    existingMedicine = editingMedicine,
                    voices = voices,
                    defaultLanguage = settings.language,
                    strings = strings,
                    onDismiss = { showAddEditSheet = false },
                    onSave = { entity ->
                        mainViewModel.saveMedicine(entity)
                        showAddEditSheet = false
                    }
                )
            }

            val alarm = activeAlarm
            if (alarm != null) {
                ActiveAlarmOverlay(
                    alarm = alarm,
                    strings = strings,
                    onTookIt = { mainViewModel.dismissActiveAlarm(markTaken = true) },
                    onStopSound = { mainViewModel.dismissActiveAlarm(markTaken = false) }
                )
            }
        }
    }
}
