package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.repository.MidhExpenseRepository
import com.example.ui.auth.BiometricLockHelper
import com.example.ui.auth.JarvisAuthScreen
import com.example.ui.auth.LocalAccountStore
import com.example.ui.components.formatInr
import com.example.ui.screens.CommandHudScreen
import com.example.ui.screens.FriendLedgerScreen
import com.example.ui.screens.GroupsAndBillsScreen
import com.example.ui.screens.ReportsAndVaultScreen
import com.example.ui.theme.JarvisBgDeep
import com.example.ui.theme.JarvisBgSurface
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCardSurface
import com.example.ui.theme.JarvisCoral
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisMint
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MidhExpenseViewModel
import com.example.ui.viewmodel.UiState
import android.content.Intent
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {
    private val shortcutActionFlow = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShortcutIntent(intent)
        enableEdgeToEdge()
        setContent {
            val shortcutAction by shortcutActionFlow.collectAsStateWithLifecycle()
            MyApplicationTheme {
                MidhExpenseRootApp(
                    shortcutAction = shortcutAction,
                    onConsumeShortcutAction = { shortcutActionFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        val action = intent?.action.orEmpty()
        val extra = intent?.getStringExtra("shortcut_action").orEmpty()
        when {
            action == "com.example.ACTION_QUICK_SPEND" || extra == "QUICK_SPEND" -> {
                shortcutActionFlow.value = "QUICK_SPEND"
            }
            action == "com.example.ACTION_FRIEND_LEDGER" || extra == "FRIEND_LEDGER" -> {
                shortcutActionFlow.value = "FRIEND_LEDGER"
            }
        }
    }
}

enum class JarvisNavTab(val route: String, val label: String) {
    HUD("hud_dashboard", "Dashboard"),
    FRIENDS("friend_ledger", "Friends Owed"),
    GROUPS_BILLS("groups_and_bills", "Groups & Bills"),
    REPORTS_VAULT("reports_and_vault", "Reports")
}

@Composable
fun MidhExpenseRootApp(
    shortcutAction: String? = null,
    onConsumeShortcutAction: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var activeUserId by rememberSaveable {
        mutableStateOf(LocalAccountStore.getActiveUserId(context))
    }
    var wasBackgrounded by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (LocalAccountStore.isBiometricEnabled(context) && activeUserId.isNotBlank()) {
                        wasBackgrounded = true
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (wasBackgrounded && LocalAccountStore.isBiometricEnabled(context)) {
                        wasBackgrounded = false
                        BiometricLockHelper.showBiometricPrompt(
                            context = context,
                            onSuccess = {
                                activeUserId = LocalAccountStore.unlockWithBiometric(context)
                            },
                            onErrorOrUnavailable = {
                                LocalAccountStore.lockSession(context)
                                activeUserId = ""
                            }
                        )
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (activeUserId.isBlank()) {
        JarvisAuthScreen(
            onAuthSuccess = { accountId ->
                activeUserId = accountId
            }
        )
    } else {
        MidhExpenseAuthenticatedShell(
            currentUserId = activeUserId,
            shortcutAction = shortcutAction,
            onConsumeShortcutAction = onConsumeShortcutAction,
            onLockOrSignOut = {
                LocalAccountStore.lockSession(context)
                activeUserId = ""
            }
        )
    }
}

@Composable
fun MidhExpenseAuthenticatedShell(
    currentUserId: String,
    shortcutAction: String? = null,
    onConsumeShortcutAction: () -> Unit = {},
    onLockOrSignOut: () -> Unit = {}
) {
    val context = LocalContext.current

    val viewModel: MidhExpenseViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MidhExpenseViewModel(MidhExpenseRepository(db, currentUserId), currentUserId)
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(JarvisNavTab.HUD) }
    var autoOpenQuickSpend by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(shortcutAction) {
        when (shortcutAction) {
            "QUICK_SPEND" -> {
                currentTab = JarvisNavTab.HUD
                autoOpenQuickSpend = true
                onConsumeShortcutAction()
            }
            "FRIEND_LEDGER" -> {
                currentTab = JarvisNavTab.FRIENDS
                onConsumeShortcutAction()
            }
        }
    }

    // Secret MCU Easter Egg quotes triggered by tapping the top-left Spider-Stark Logo
    val easterEggTransmissions = remember {
        listOf(
            "J.A.R.V.I.S.: \"Proof that Midhun has a heart — and a balanced ledger.\"",
            "KAREN SUIT AI: \"Instant Kill Mode ready if your friends don't pay back soon!\"",
            "MR. DITKOVICH: \"Give me rent!\" — Check your Recurring Bills tab.",
            "PETER PARKER: \"Pizza Time! Joe's 29-minute guarantee is still undefeated.\"",
            "TONY STARK: \"I love you 3000. Keep that savings lock intact, kid.\""
        )
    }
    var eggTapCount by remember { mutableIntStateOf(0) }
    var activeEasterEggBanner by remember { mutableStateOf<String?>(null) }

    val localUsername = remember { LocalAccountStore.getSavedUsername(context) }
    LaunchedEffect(localUsername) {
        if (localUsername.isNotBlank() && localUsername != "Midhun") {
            val currentData = (uiState as? UiState.Success)?.data
            if (currentData != null && currentData.profile.displayName != localUsername) {
                viewModel.updateSalaryConfig(
                    displayName = localUsername,
                    monthlySalary = currentData.profile.monthlySalary,
                    savingsGoal = currentData.profile.savingsGoal,
                    salaryDay = currentData.profile.salaryDay,
                    autoSyncEnabled = currentData.profile.autoSyncEnabled
                )
            }
        }
    }

    if (currentTab != JarvisNavTab.HUD) {
        BackHandler {
            currentTab = JarvisNavTab.HUD
        }
    }

    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = JarvisCyan,
        selectedTextColor = JarvisCyan,
        unselectedIconColor = JarvisTextSecondary,
        unselectedTextColor = JarvisTextSecondary,
        indicatorColor = JarvisCyan.copy(alpha = 0.14f)
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = JarvisBgDeep,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            val profileName = localUsername.ifBlank {
                (uiState as? UiState.Success)?.data?.profile?.displayName ?: "Midhun"
            }
            val netOwed = (uiState as? UiState.Success)?.data?.totalFriendsOweMeNet ?: 0.0
            Surface(
                color = JarvisBgSurface,
                border = BorderStroke(0.5.dp, JarvisBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable {
                                activeEasterEggBanner = easterEggTransmissions[eggTapCount % easterEggTransmissions.size]
                                eggTapCount++
                            }
                            .testTag("top_bar_logo_easter_egg")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_midh_spider_logo),
                            contentDescription = "Midh-Expense Spider-Stark Logo",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Midh-Expense",
                                style = MaterialTheme.typography.titleMedium,
                                color = JarvisTextPrimary
                            )
                            Text(
                                text = "$profileName • E.D.I.T.H. Active",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = JarvisTextSecondary
                            )
                        }
                    }

                    Surface(
                        color = JarvisCardSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, JarvisBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "Friends Owe",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = JarvisTextSecondary
                            )
                            Text(
                                text = formatInr(netOwed, showPlus = true),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (netOwed >= 0) JarvisMint else JarvisCoral
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = JarvisBgSurface,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = currentTab == JarvisNavTab.HUD,
                    onClick = { currentTab = JarvisNavTab.HUD },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = "Dashboard") },
                    label = { Text("Dashboard", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("nav_hud"),
                    colors = navItemColors
                )
                NavigationBarItem(
                    selected = currentTab == JarvisNavTab.FRIENDS,
                    onClick = { currentTab = JarvisNavTab.FRIENDS },
                    icon = { Icon(Icons.Default.People, contentDescription = "Friends Owed") },
                    label = { Text("Friends Owed", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("nav_friends"),
                    colors = navItemColors
                )
                NavigationBarItem(
                    selected = currentTab == JarvisNavTab.GROUPS_BILLS,
                    onClick = { currentTab = JarvisNavTab.GROUPS_BILLS },
                    icon = { Icon(Icons.Default.EventRepeat, contentDescription = "Groups & Bills") },
                    label = { Text("Groups & Bills", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("nav_groups_bills"),
                    colors = navItemColors
                )
                NavigationBarItem(
                    selected = currentTab == JarvisNavTab.REPORTS_VAULT,
                    onClick = { currentTab = JarvisNavTab.REPORTS_VAULT },
                    icon = { Icon(Icons.Default.Analytics, contentDescription = "Reports") },
                    label = { Text("Reports", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("nav_reports"),
                    colors = navItemColors
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // MCU Secret Easter Egg Transmission Banner (when logo is tapped)
            AnimatedVisibility(visible = activeEasterEggBanner != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    color = JarvisCardSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeEasterEggBanner ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { activeEasterEggBanner = null },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss MCU Quote",
                                tint = JarvisTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            when (val current = uiState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = JarvisCyan)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Syncing E.D.I.T.H. Cloud Ledger...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisTextSecondary
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = JarvisCoral
                        )
                    }
                }

                is UiState.Success -> {
                    val data = current.data

                    AnimatedVisibility(visible = data.statusBannerMessage != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            color = JarvisCardSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = data.statusBannerMessage ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.clearStatusBanner() },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss Banner",
                                        tint = JarvisTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    when (currentTab) {
                        JarvisNavTab.HUD -> {
                            CommandHudScreen(
                                state = data,
                                onSelectUpiFilter = viewModel::setUpiFilter,
                                onAddTransaction = viewModel::addUpiTransaction,
                                onParseUpiSms = viewModel::parseUpiSmsAndSync,
                                onDeleteTransaction = viewModel::deleteTransaction,
                                onSeedDemoData = viewModel::seedDemoTelemetryData,
                                onNavigateToFriends = { currentTab = JarvisNavTab.FRIENDS },
                                autoOpenQuickSpend = autoOpenQuickSpend,
                                onConsumedQuickSpend = { autoOpenQuickSpend = false }
                            )
                        }

                        JarvisNavTab.FRIENDS -> {
                            FriendLedgerScreen(
                                state = data,
                                onAddFriendLedgerEntry = viewModel::addFriendLedgerEntry,
                                onToggleCrossMark = viewModel::toggleFriendEntryCrossMark,
                                onDeleteEntry = viewModel::deleteFriendLedgerEntry,
                                onUpdateFriendUpiId = viewModel::updateFriendUpiId
                            )
                        }

                        JarvisNavTab.GROUPS_BILLS -> {
                            GroupsAndBillsScreen(
                                state = data,
                                onCreateGroup = viewModel::createGroup,
                                onAddGroupExpense = viewModel::addGroupExpense,
                                onToggleGroupExpenseSettled = viewModel::toggleGroupExpenseSettled,
                                onDeleteGroup = viewModel::deleteGroup,
                                onAddRecurringBill = viewModel::addRecurringBill,
                                onToggleBillPaid = viewModel::toggleBillPaid,
                                onDeleteBill = viewModel::deleteBill
                            )
                        }

                        JarvisNavTab.REPORTS_VAULT -> {
                            ReportsAndVaultScreen(
                                state = data,
                                onUpdateSalaryConfig = viewModel::updateSalaryConfig,
                                onSeedDemoData = viewModel::seedDemoTelemetryData,
                                onWipeAllCloudData = viewModel::wipeAllCloudData,
                                onSignOut = onLockOrSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}
