package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.BuildConfig
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.ui.theme.ProfileVisualColors as C
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode

@Composable
fun ProfileScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    onSettingsClick: () -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onAccountsClick: (() -> Unit)? = null,
    onDataHealthClick: (() -> Unit)? = null,
    onGoalsClick: (() -> Unit)? = null,
    onHistoricalImportClick: (() -> Unit)? = null,
    homeCache: HomeScreenCache? = null,
    onPlanClick: (() -> Unit)? = null,
    onPayCycleClick: (() -> Unit)? = null,
    onActivityClick: (() -> Unit)? = null,
    onStatementsClick: (() -> Unit)? = null,
    onStatementImportClick: (() -> Unit)? = null,
    onReportsClick: (() -> Unit)? = null,
    onPageChanged: (String) -> Unit = {},
    initialPage: String = "home",
    onWellnessRoute: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pesatrack_preferences", 0) }
    // Direct More shortcuts open the real, existing sub-pages without passing
    // through the Profile home dashboard; normal Profile opens remain unchanged.
    var page by rememberSaveable(initialPage) { mutableStateOf(initialPage) }
    var privacyReturnPage by rememberSaveable { mutableStateOf("security") }
    var accessReturnPage by rememberSaveable { mutableStateOf("security") }
    var legalReturnPage by rememberSaveable { mutableStateOf("about") }
    var settingsSubpage by rememberSaveable { mutableStateOf(false) }
    var backupOpen by rememberSaveable { mutableStateOf(false) }
    val ledgerRevision by LedgerUpdateBus.state.collectAsState()
    var habits by remember(ledgerRevision.revision, homeCache, page) { mutableStateOf<ProfileMoneyHabitsPresentation?>(null) }
    LaunchedEffect(ledgerRevision.revision, homeCache, page) {
        if (page == "home") {
            habits = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    presentProfileMoneyHabits(profileFinancialSignals(context, homeCache, ledgerRevision.revision))
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                presentProfileMoneyHabits(null)
            }
        }
    }

    LaunchedEffect(page) {
        onPageChanged(page)
    }

    BackHandler(enabled = page == "home") {
        onBack()
    }
    // A quick link opened from More should return to More on the first Back,
    // while nested Profile pages retain their existing internal back stack.
    val backFromDirectSection: () -> Unit = {
        if (settingsSubpage) {
            settingsSubpage = false
            page = "settings"
        } else if (initialPage != "home" && page == initialPage) onBack()
        else page = "home"
    }
    BackHandler(enabled = page != "home" && page != "personal") {
        if (settingsSubpage) {
            settingsSubpage = false
            page = "settings"
        } else if (initialPage != "home" && page == initialPage) {
            onBack()
        } else {
            page = when (page) {
                "routine" -> "habits"
                "privacy" -> privacyReturnPage
                "access" -> accessReturnPage
                "archive" -> "privacy"
                "policy" -> legalReturnPage
                "terms", "financial_notice" -> "about"
                else -> "home"
            }
        }
    }

    if (page == "personal") {
        PersonalDetailsScreen(scaffoldPadding, onBack = { page = "home" }, title = "Personal information")
        return
    }

    if (backupOpen) BackupRestoreSheet(onDismiss = { backupOpen = false })
    when (page) {
        "settings" -> {
            ProfileSettingsHub(scaffoldPadding, back = { page = "home" }) { destination ->
                when (destination) {
                    "advanced" -> (onDataHealthClick ?: onSettingsClick).invoke()
                    "legacy" -> onSettingsClick()
                    "backup" -> backupOpen = true
                    "pay-cycle" -> (onPayCycleClick ?: onPlanClick ?: onSettingsClick).invoke()
                    "reports" -> (onReportsClick ?: onSettingsClick).invoke()
                    else -> {
                        settingsSubpage = true
                        when (destination) {
                            "privacy" -> privacyReturnPage = "settings"
                            "access" -> accessReturnPage = "settings"
                            "terms" -> legalReturnPage = "settings"
                        }
                        page = destination
                    }
                }
            }
        }
        "habits", "routine" -> WellnessPage(
            scaffoldPadding, { if (page == "routine") page = "habits" else backFromDirectSection() },
            homeCache, ledgerRevision.revision, page == "routine"
        ) { destination ->
            when (destination) {
                "routine" -> page = "routine"
                "activity" -> (onActivityClick ?: onSettingsClick).invoke()
                "accounts" -> (onAccountsClick ?: onSettingsClick).invoke()
                "reports" -> (onReportsClick ?: onActivityClick ?: onSettingsClick).invoke()
                "goals" -> (onGoalsClick ?: onSettingsClick).invoke()
                "salary" -> (onPayCycleClick ?: onSettingsClick).invoke()
                "home", "bills", "debts", "review", "reminders" ->
                    onWellnessRoute?.invoke(destination) ?: onBack()
                else -> (onPlanClick ?: onSettingsClick).invoke()
            }
        }
        "security" -> ProfileSecurityPage(
            padding = scaffoldPadding,
            back = backFromDirectSection,
            privacy = { privacyReturnPage = "security"; page = "privacy" },
            moneyAccess = { accessReturnPage = "security"; page = "access" }
        )
        "appearance" -> ProfileAppearancePage(scaffoldPadding, backFromDirectSection,
            themeMode, onThemeModeChange)
        "notifications" -> RemindersPage(scaffoldPadding, backFromDirectSection, title = "Notifications")
        "support" -> HelpPage(
            scaffoldPadding,
            backFromDirectSection,
            onDataHealthClick ?: onSettingsClick,
            title = "Help & support",
            onMoneyAccess = { accessReturnPage = "support"; page = "access" },
            onHistory = onHistoricalImportClick ?: onSettingsClick,
            onPrivacy = { privacyReturnPage = "support"; page = "privacy" }
        )
        "about" -> ProfileAboutPage(
            padding = scaffoldPadding,
            back = backFromDirectSection,
            privacyPolicy = { page = "policy" },
            terms = { page = "terms" },
            financialNotice = { page = "financial_notice" }
        )
        "privacy" -> PrivacyPage(
            scaffoldPadding,
            { if (initialPage == "privacy" && privacyReturnPage == "security") onBack() else page = privacyReturnPage },
            { accessReturnPage = "privacy"; page = "access" },
            { page = "archive" },
            privacyPolicy = { legalReturnPage = "privacy"; page = "policy" }
        )
        "archive" -> StatementArchivePrivacyPage(scaffoldPadding) { page = "privacy" }
        "access" -> MoneyAccessPage(
            scaffoldPadding,
            { page = accessReturnPage },
            onHistoricalImportClick ?: onSettingsClick
        )
        "policy" -> LegalInformationPage(scaffoldPadding, { page = legalReturnPage }, LegalNotice.PRIVACY)
        "terms" -> LegalInformationPage(scaffoldPadding, backFromDirectSection, LegalNotice.TERMS)
        "financial_notice" -> LegalInformationPage(scaffoldPadding, { page = "about" }, LegalNotice.FINANCIAL)
        else -> CompositionLocalProvider(LocalPhaseFourProfile provides PhaseFourProfileActions(
            habits = habits,
            accounts = onAccountsClick,
            onHabits = { page = "habits" }
        )) { ProfileEditorialHome(
            padding = scaffoldPadding,
            back = onBack,
            name = prefs.getString("profile_name", "").orEmpty(),
            avatar = prefs.getString("profile_avatar", "🌿") ?: "🌿",
            personal = { page = "personal" },
            payCycle = onPayCycleClick ?: onPlanClick ?: onSettingsClick,
            statements = onStatementsClick ?: onSettingsClick,
            imports = onStatementImportClick ?: onHistoricalImportClick ?: onSettingsClick,
            security = { page = "security" },
            backup = { backupOpen = true },
            appearance = { page = "appearance" },
            reports = onReportsClick ?: onSettingsClick,
            settings = { page = "settings" },
            privacy = { privacyReturnPage = "home"; page = "privacy" }
        ) }
    }
}

@Composable
private fun ProfileSecurityPage(
    padding: PaddingValues,
    back: () -> Unit,
    privacy: () -> Unit,
    moneyAccess: () -> Unit
) {
    val context = LocalContext.current
    val manager = remember(context) { AppLockManager(context) }
    var changed by remember { mutableIntStateOf(0) }
    val enabled = remember(changed) { manager.isEnabled() }
    var biometrics by remember(changed) { mutableStateOf(manager.isBiometricUnlockEnabled()) }
    var grace by remember(changed) { mutableLongStateOf(manager.backgroundLockGraceMs()) }
    val available = remember(context) { profileBiometricsAvailable(context) }
    var lock by remember { mutableStateOf(false) }
    var backup by rememberSaveable { mutableStateOf(false) }
    var timing by rememberSaveable { mutableStateOf(false) }
    if (lock) AppLockSettingsSheet(onDismiss = { lock = false; changed++ }, onChanged = { lock = false; changed++ })
    if (backup) BackupRestoreSheet(onDismiss = { backup = false })
    if (timing) AlertDialog(
        onDismissRequest = { timing = false },
        title = { Text("Lock automatically") },
        text = {
            Column {
                listOf(0L to "Immediately", 30_000L to "After 30 seconds", 60_000L to "After 1 minute")
                    .forEach { (value, label) ->
                        Row(Modifier.fillMaxWidth().clickable {
                            grace = value; manager.setBackgroundLockGraceMs(value); timing = false
                        }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(grace == value, onClick = {
                                grace = value; manager.setBackgroundLockGraceMs(value); timing = false
                            })
                            Text(label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
            }
        },
        confirmButton = { TextButton(onClick = { timing = false }) { Text("Done") } }
    )

    ProfilePremiumPage("App lock & security", padding, back) {
        item {
            ProfileBanner("Your money stays private", "Choose how you unlock PesaTrack.",
                Icons.Rounded.EnhancedEncryption, dark = true, art = ProfileHeroArt.SHIELD)
        }
        item { ProfileSection("App access") }
        item {
            ProfilePremiumGroup(listOf(
                ProfilePremiumItem(Icons.Rounded.Dialpad, "App PIN",
                    if (enabled) "Change PIN" else "Set a PIN to protect your records",
                    ProfileTone.VIOLET, onClick = { lock = true }),
                ProfilePremiumItem(Icons.Rounded.Fingerprint, "Use fingerprint",
                    when {
                        !enabled -> "Set your app PIN first"
                        !available -> "Not available on this phone"
                        else -> "Unlock without typing your PIN"
                    }, ProfileTone.GREEN, checked = biometrics && enabled && available,
                    enabled = enabled && available,
                    onToggle = { value ->
                        biometrics = value; manager.setBiometricUnlockEnabled(value)
                    }),
                ProfilePremiumItem(Icons.Rounded.LockClock, "Lock automatically",
                    when (grace) {
                        0L -> "Immediately"
                        30_000L -> "After 30 seconds"
                        else -> "After 1 minute"
                    }, ProfileTone.AMBER, onClick = { timing = true }, enabled = enabled)
            ))
        }
        item { ProfileSection("Protect your data") }
        item {
            ProfilePremiumGroup(listOf(
                ProfilePremiumItem(Icons.Rounded.CloudUpload, "Encrypted backup & restore",
                    "Save a protected copy", ProfileTone.BLUE, onClick = { backup = true }),
                ProfilePremiumItem(Icons.Rounded.GppGood, "Privacy & data",
                    "See what's kept on this phone", ProfileTone.PINK, onClick = privacy)
            ))
        }
        item { ProfileHint("Your backup password is separate from your PIN.", Icons.Rounded.Info) }
        item { TextButton(onClick = moneyAccess) { Text("Manage money message access") } }
    }
}
private fun profileBiometricsAvailable(context: android.content.Context): Boolean =
    com.kedevjimmy.pesatrack.security.StrongBiometrics.available(context)

@Composable
internal fun ProfileAboutPage(
    padding: PaddingValues,
    back: () -> Unit,
    privacyPolicy: () -> Unit,
    terms: () -> Unit,
    financialNotice: () -> Unit
) {
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    if (details != null) AlertDialog(
        onDismissRequest = { details = null },
        title = { Text(if (details == "version") "App version" else "Open-source licenses") },
        text = { Text(if (details == "version") "Installed version: ${BuildConfig.VERSION_NAME}"
            else "PesaTrack uses Kotlin, AndroidX, Jetpack Compose and other open-source libraries. Their license notices are available with the source code.") },
        confirmButton = { TextButton(onClick = { details = null }) { Text("Close") } }
    )
    ProfilePremiumPage("About PesaTrack", padding, back) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(80.dp).background(
                    Brush.linearGradient(listOf(C.violetBright, C.violetDeep)),
                    RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
                    Text("P", color = Color.White, fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.displayLarge)
                }
                Text("Your money, better days.", color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text("A private way to understand your money.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            ProfilePremiumGroup(listOf(
                ProfilePremiumItem(Icons.Rounded.BarChart, "Made for everyday money",
                    "Understand bills, spending and goals", ProfileTone.VIOLET),
                ProfilePremiumItem(Icons.Rounded.Lock, "Private by design",
                    "Your records stay in your control", ProfileTone.GREEN)
            ))
        }
        item { ProfileSection("App information") }
        item {
            ProfilePremiumGroup(listOf(
                ProfilePremiumItem(Icons.Rounded.Info, "App version",
                    "See installed version", ProfileTone.BLUE, onClick = { details = "version" }),
                ProfilePremiumItem(Icons.Rounded.Shield, "Privacy policy",
                    "How your data is handled", ProfileTone.PINK, onClick = privacyPolicy),
                ProfilePremiumItem(Icons.Rounded.Description, "Terms of use",
                    "The important details", ProfileTone.GREEN, onClick = terms),
                ProfilePremiumItem(Icons.Rounded.Code, "Licenses",
                    "The tools that help us build", ProfileTone.AMBER, onClick = { details = "licenses" })
            ))
        }
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.Favorite, null, tint = C.violet, modifier = Modifier.size(19.dp))
                Text("Made with care for everyday money.",
                    modifier = Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        item { TextButton(onClick = financialNotice) {
            Text("About money guidance", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
    }
}
