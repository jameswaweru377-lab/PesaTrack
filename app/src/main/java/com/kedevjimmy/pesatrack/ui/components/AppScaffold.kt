package com.kedevjimmy.pesatrack.ui.components

import com.kedevjimmy.pesatrack.ui.theme.WaveStatusBar
import com.kedevjimmy.pesatrack.ui.theme.waveHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.ui.screens.ManualEntrySheet
import com.kedevjimmy.pesatrack.ui.screens.StatementImportSheet
import com.kedevjimmy.pesatrack.ui.screens.BrownHomeHeader
import com.kedevjimmy.pesatrack.ui.screens.LocalSlimHome
import com.kedevjimmy.pesatrack.ui.screens.SlimHome
import com.kedevjimmy.pesatrack.ui.screens.slimBar
import com.kedevjimmy.pesatrack.ui.screens.BrownHomeBottomBar

/** Opens the add sheet, with its import choices, that the app frame owns. */
val LocalAppAddDestination = compositionLocalOf<(() -> Unit)?> { null }

/** All tabs share one route for the notification bell. */
val LocalAppNotificationsDestination = compositionLocalOf<(() -> Unit)?> { null }

enum class MainTab(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home),
    ACTIVITY("activity", "Activity", Icons.AutoMirrored.Rounded.ReceiptLong),
    PLAN("plan", "Plan", Icons.Rounded.CalendarMonth),
    ACCOUNTS("accounts", "Accounts", Icons.Rounded.AccountBalanceWallet),
    MORE("more", "More", Icons.Rounded.MoreHoriz)
}

/** Only Home keeps the centered full brand; Activity owns its own sticky header. */
internal fun showBrandedTopHeader(currentTab: MainTab?, showTopBar: Boolean): Boolean =
    showTopBar && currentTab == MainTab.HOME

/**
 * Primary navigation (Wave, owner-approved 22 Dec 2026): Home, Activity, Plan, Accounts and
 * Profile. Add is the first action on Home. Activity owns a sticky ledger header and inline search.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScaffold(
    currentTab: MainTab?,
    onTabSelected: (MainTab) -> Unit,
    onProfileClick: () -> Unit = {},
    onPaycheckClick: () -> Unit = {},
    onStatementsClick: (() -> Unit)? = null,
    onNotificationsClick: (() -> Unit)? = null,
    onReviewClick: (() -> Unit)? = null,
    showTopBar: Boolean = true,
    useHomeHeader: Boolean = false,
    useBrownHome: Boolean = false,
    content: @Composable (PaddingValues) -> Unit
) {
    var toolsOpen by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    val sharedNotifications = LocalAppNotificationsDestination.current
    val slimHome = remember { SlimHome() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (showBrandedTopHeader(currentTab, showTopBar)) {
                WaveStatusBar.LightIcons()
                Box(Modifier.waveHeader().slimBar(slimHome.progress).statusBarsPadding()) {
                    BrownHomeHeader(slimHome,
                        onNotifications = {
                            when {
                                onNotificationsClick != null -> onNotificationsClick()
                                sharedNotifications != null -> sharedNotifications()
                                else -> onTabSelected(MainTab.ACTIVITY)
                            }
                        }
                    )
                }
            }
        },
        bottomBar = {
            if (currentTab != null) {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
                    BrownHomeBottomBar(currentTab, onTabSelected, onProfile = onProfileClick)
                }
            }
        },
        content = { padding ->
            CompositionLocalProvider(LocalAppAddDestination provides { toolsOpen = true }, LocalSlimHome provides slimHome) { content(padding) }
        }
    )
    if (toolsOpen) {
        ManualEntrySheet(onDismiss = { toolsOpen = false },
            onChanged = { LedgerUpdateBus.notifyChanged(); toolsOpen = false },
            onImport = { toolsOpen = false; importOpen = true },
            onPaycheck = { toolsOpen = false; onPaycheckClick() },
            onStatements = onStatementsClick?.let { go -> { toolsOpen = false; go() } })
    }
    if (importOpen) StatementImportSheet(onDismiss = { importOpen = false },
        onChanged = { LedgerUpdateBus.notifyChanged(); importOpen = false },
        onPaycheckClick = { importOpen = false; onPaycheckClick() },
        onOpenStatements = onStatementsClick?.let { go -> { importOpen = false; go() } })
}
