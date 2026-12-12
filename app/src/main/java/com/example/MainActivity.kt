package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ai.configureAppCheck
import com.example.auth.performSignOut
import com.example.data.InAppUpdateState
import com.example.data.InAppUpdater
import com.example.data.LocalShopPrefs
import com.example.data.RemoteAppUpdate
import com.example.data.ShopRepository
import com.example.data.ShopSettings
import com.example.ui.ShopDashboardData
import com.example.ui.ShopViewModel
import com.example.ui.UiState
import com.example.ui.components.AppUpdateBanner
import com.example.ui.components.PrimaryNavItems
import com.example.ui.components.SaleToastBanner
import com.example.ui.components.SalesmanPickerSheet
import com.example.ui.components.ShopBottomBar
import com.example.ui.components.ShopNavigationRail
import com.example.ui.components.ShopRoutes
import com.example.ui.components.ShopTopHeader
import com.example.ui.components.startInAppApkUpdate
import com.example.ui.screens.ActivityHistoryScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.OpeningSplashScreen
import com.example.ui.screens.ProfitReportsScreen
import com.example.ui.screens.QuickSaleScreen
import com.example.ui.screens.SalesLedgerScreen
import com.example.ui.screens.ShopAiScreen
import com.example.ui.screens.ShopSettingsScreen
import com.example.ui.screens.StockHubScreen
import com.example.ui.theme.EverydayBookAgencyTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            EverydayBookAgencyTheme {
                EverydayBookAgencyAppEntry()
            }
        }
    }
}

@Composable
private fun EverydayBookAgencyAppEntry() {
    val context = LocalContext.current
    val localPrefs = remember(context) { LocalShopPrefs(context.applicationContext) }
    val cachedSettings by localPrefs.cachedSettings.collectAsStateWithLifecycle()
    var showOpeningSplash by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(1050L)
        showOpeningSplash = false
    }

    Crossfade(
        targetState = showOpeningSplash,
        animationSpec = tween(durationMillis = 320),
        label = "opening_splash_transition"
    ) { splashing ->
        if (splashing) {
            OpeningSplashScreen(
                settings = cachedSettings,
                showSpinner = false
            )
        } else {
            EverydayBookAgencyRoot(
                localPrefs = localPrefs,
                cachedSettings = cachedSettings
            )
        }
    }
}

@Composable
fun EverydayBookAgencyRoot(
    localPrefs: LocalShopPrefs,
    cachedSettings: ShopSettings
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            cachedSettings = cachedSettings,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedShopApp(
                currentUserId = uid,
                userEmail = user.email,
                localPrefs = localPrefs,
                cachedSettings = cachedSettings
            )
        }
    }
}

@Composable
private fun AuthenticatedShopApp(
    currentUserId: String,
    userEmail: String?,
    localPrefs: LocalShopPrefs,
    cachedSettings: ShopSettings
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val shopViewModel: ShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = ShopRepository.getConfiguredFirestore(app)
                ShopViewModel(ShopRepository(db), localPrefs, currentUserId)
            }
        }
    )

    val dashboardState by shopViewModel.dashboardState.collectAsStateWithLifecycle()
    val transientState by shopViewModel.transient.collectAsStateWithLifecycle()
    val activeSalesman by shopViewModel.activeSalesman.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(transientState.actionError) {
        val err = transientState.actionError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        shopViewModel.dismissError()
    }

    when (val state = dashboardState) {
        is UiState.Loading -> {
            OpeningSplashScreen(
                settings = cachedSettings,
                showSpinner = true
            )
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.widthIn(max = 420.dp)
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }

        is UiState.Success -> {
            ShopScaffoldShell(
                data = state.data,
                activeSalesman = activeSalesman,
                userEmail = userEmail,
                viewModel = shopViewModel,
                snackbarHostState = snackbarHostState,
                onSignOut = {
                    performSignOut(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

@Composable
private fun ShopScaffoldShell(
    data: ShopDashboardData,
    activeSalesman: String,
    userEmail: String?,
    viewModel: ShopViewModel,
    snackbarHostState: SnackbarHostState,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val updateScope = rememberCoroutineScope()
    var githubUpdate by remember { mutableStateOf<RemoteAppUpdate?>(null) }
    LaunchedEffect(Unit) {
        githubUpdate = InAppUpdater.fetchLatestGitHubRelease(BuildConfig.VERSION_NAME)
    }
    val activeGithubUpdate = githubUpdate
    val effectiveUpdateSettings = if (activeGithubUpdate != null) {
        data.settings.copy(
            latestVersionName = activeGithubUpdate.versionName,
            updateDownloadUrl = activeGithubUpdate.downloadUrl,
            updateNotes = activeGithubUpdate.notes.ifEmpty { data.settings.updateNotes }
        )
    } else {
        data.settings
    }
    val effectiveUpdateFingerprint = if (activeGithubUpdate != null) {
        "gh|${activeGithubUpdate.versionName}|${activeGithubUpdate.downloadUrl}"
    } else {
        data.settings.updateFingerprint
    }
    var inAppUpdateState by remember(effectiveUpdateFingerprint) {
        mutableStateOf<InAppUpdateState>(InAppUpdateState.Idle)
    }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ShopRoutes.QUICK_SALE
    val transientState by viewModel.transient.collectAsStateWithLifecycle()
    val dismissedUpdateKey by viewModel.dismissedUpdateKey.collectAsStateWithLifecycle()
    val aiBriefState by viewModel.aiBriefState.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val isAiStreaming by viewModel.isAiStreaming.collectAsStateWithLifecycle()
    val aiChatError by viewModel.aiChatError.collectAsStateWithLifecycle()
    var showSalesmanPicker by remember { mutableStateOf(false) }

    val showUpdateBanner = (activeGithubUpdate != null || data.settings.hasAvailableUpdate(
        installedVersionCode = BuildConfig.VERSION_CODE,
        installedVersionName = BuildConfig.VERSION_NAME
    )) && dismissedUpdateKey != effectiveUpdateFingerprint

    val isContextualRoute = currentRoute == ShopRoutes.SETTINGS ||
        currentRoute == ShopRoutes.HISTORY ||
        currentRoute == ShopRoutes.AI_ADVISOR
    val currentNavItem = PrimaryNavItems.firstOrNull { it.route == currentRoute }
        ?: PrimaryNavItems.first()

    val navigateToTab: (String) -> Unit = { route ->
        if (isContextualRoute) {
            navController.popBackStack()
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = !isContextualRoute
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                ShopNavigationRail(
                    currentRoute = currentRoute,
                    onNavigate = navigateToTab
                )
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (!isContextualRoute) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ShopTopHeader(
                                settings = data.settings,
                                subtitle = stringResource(currentNavItem.subtitleRes),
                                activeSalesman = activeSalesman,
                                activityCount = data.activityLogs.size,
                                onSwitchSalesmanClick = { showSalesmanPicker = true },
                                onAiAdvisorClick = {
                                    navController.navigate(ShopRoutes.AI_ADVISOR) {
                                        launchSingleTop = true
                                    }
                                },
                                onHistoryClick = {
                                    navController.navigate(ShopRoutes.HISTORY) {
                                        launchSingleTop = true
                                    }
                                },
                                onSettingsClick = {
                                    navController.navigate(ShopRoutes.SETTINGS) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                            AppUpdateBanner(
                                visible = showUpdateBanner,
                                settings = effectiveUpdateSettings,
                                updateState = inAppUpdateState,
                                onUpdateClick = {
                                    startInAppApkUpdate(
                                        context = context,
                                        scope = updateScope,
                                        rawUrl = effectiveUpdateSettings.cleanUpdateUrl,
                                        currentState = inAppUpdateState,
                                        onStateChange = { inAppUpdateState = it },
                                        onError = viewModel::reportActionError
                                    )
                                },
                                onDismissClick = {
                                    viewModel.dismissUpdateBanner(effectiveUpdateFingerprint)
                                }
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!useNavRail) {
                        ShopBottomBar(
                            currentRoute = currentRoute,
                            onNavigate = navigateToTab
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ShopRoutes.QUICK_SALE,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(ShopRoutes.QUICK_SALE) {
                                QuickSaleScreen(
                                    data = data,
                                    saleQuantities = transientState.saleQuantities,
                                    isSubmitting = transientState.isSubmitting,
                                    onIncrementQty = viewModel::incrementSaleQty,
                                    onDecrementQty = viewModel::decrementSaleQty,
                                    onConfirmSale = viewModel::markProductSold,
                                    onAddCategory = viewModel::addCategory,
                                    onRenameCategory = viewModel::renameCategory,
                                    onDeleteCategory = viewModel::deleteCategory,
                                    onAddFirstSku = { navigateToTab(ShopRoutes.STOCK) }
                                )
                            }
                            composable(ShopRoutes.SALES) {
                                SalesLedgerScreen(
                                    data = data,
                                    activeSalesman = activeSalesman,
                                    isSubmitting = transientState.isSubmitting,
                                    onAddManualSale = viewModel::recordManualSale,
                                    onAddDayTotalSale = viewModel::recordDayTotalSale,
                                    onEditSale = viewModel::updateSaleEntry,
                                    onDeleteSale = viewModel::deleteSaleEntry,
                                    onSaveCashClosing = viewModel::saveDailyCashClosing
                                )
                            }
                            composable(ShopRoutes.STOCK) {
                                StockHubScreen(
                                    data = data,
                                    isSubmitting = transientState.isSubmitting,
                                    onQuickRestock = viewModel::quickRestock,
                                    onAddProduct = viewModel::addProduct,
                                    onEditProduct = viewModel::updateProduct,
                                    onDeleteProduct = viewModel::deleteProduct,
                                    onUpdateTripHeader = viewModel::updateActiveTripHeader,
                                    onAddExistingStock = viewModel::addExistingStockToTrip,
                                    onAddNewSkuToTrip = viewModel::addNewSkuToTrip,
                                    onEditTripItem = viewModel::updateTripItem,
                                    onDeleteTripItem = viewModel::deleteTripItem,
                                    onArchiveActiveTrip = viewModel::archiveActiveTrip,
                                    onAddPastTrip = viewModel::addPastStockTrip,
                                    onEditPastTrip = viewModel::updatePastStockTrip,
                                    onDeletePastTrip = viewModel::deleteStockTrip,
                                    onAddCategory = viewModel::addCategory,
                                    onRenameCategory = viewModel::renameCategory,
                                    onDeleteCategory = viewModel::deleteCategory
                                )
                            }
                            composable(ShopRoutes.EXPENSES) {
                                ExpensesScreen(
                                    data = data,
                                    isSubmitting = transientState.isSubmitting,
                                    onRecordExpense = viewModel::recordExpense,
                                    onEditExpense = viewModel::updateExpense,
                                    onDeleteExpense = viewModel::deleteExpense,
                                    onAddExpenseCategory = viewModel::addExpenseCategory,
                                    onRenameExpenseCategory = viewModel::renameExpenseCategory,
                                    onDeleteExpenseCategory = viewModel::deleteExpenseCategory
                                )
                            }
                            composable(ShopRoutes.REPORTS) {
                                ProfitReportsScreen(
                                    data = data,
                                    isSubmitting = transientState.isSubmitting,
                                    onOpenAiAdvisor = {
                                        navController.navigate(ShopRoutes.AI_ADVISOR) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onAddCustomerRequest = viewModel::addCustomerRequest,
                                    onQuickIncrementDemand = viewModel::incrementCustomerRequest,
                                    onEditCustomerRequest = viewModel::updateCustomerRequest,
                                    onDeleteCustomerRequest = viewModel::deleteCustomerRequest,
                                    onEditSale = viewModel::updateSaleEntry
                                )
                            }
                            composable(ShopRoutes.SETTINGS) {
                                ShopSettingsScreen(
                                    settings = data.settings,
                                    activeSalesman = activeSalesman,
                                    userEmail = userEmail,
                                    showSavedBadge = transientState.settingsSavedBadge,
                                    isSubmitting = transientState.isSubmitting,
                                    onBack = { navController.popBackStack() },
                                    onSwitchSalesmanClick = { showSalesmanPicker = true },
                                    onPhotoError = viewModel::reportActionError,
                                    onSave = viewModel::saveShopSettings,
                                    onSaveUpdateConfig = viewModel::saveAppUpdateConfig,
                                    onSignOut = onSignOut
                                )
                            }
                            composable(ShopRoutes.HISTORY) {
                                ActivityHistoryScreen(
                                    logs = data.activityLogs,
                                    activeSalesman = activeSalesman,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShopRoutes.AI_ADVISOR) {
                                ShopAiScreen(
                                    activeSalesman = activeSalesman,
                                    briefState = aiBriefState,
                                    messages = aiMessages,
                                    isStreaming = isAiStreaming,
                                    chatError = aiChatError,
                                    onBack = { navController.popBackStack() },
                                    onRefreshBrief = { viewModel.refreshAiBrief(data) },
                                    onAskQuestion = { q -> viewModel.askShopAi(q, data) },
                                    onConfirmActions = { msgId -> viewModel.confirmAiActions(msgId, data) },
                                    onCancelActions = viewModel::cancelAiActions,
                                    onDismissChatError = viewModel::clearAiChatError,
                                    onClearChat = viewModel::clearAiChat
                                )
                            }
                        }

                        SaleToastBanner(
                            toast = transientState.saleToast,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (activeSalesman.isBlank() || showSalesmanPicker) {
        SalesmanPickerSheet(
            selectedSalesman = activeSalesman,
            dismissible = activeSalesman.isNotBlank(),
            onSelect = { chosen ->
                viewModel.selectSalesman(chosen)
                showSalesmanPicker = false
            },
            onDismiss = { showSalesmanPicker = false }
        )
    }
}
