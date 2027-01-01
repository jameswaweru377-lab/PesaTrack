package com.kedevjimmy.pesatrack

import android.os.Bundle
import android.app.Activity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.invisibleToUser
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import android.os.CancellationSignal
import android.hardware.biometrics.BiometricPrompt
import android.app.KeyguardManager
import android.content.Intent
import android.view.WindowManager
import com.kedevjimmy.pesatrack.salary.SalaryReminders
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.security.ScreenCapturePolicy
import com.kedevjimmy.pesatrack.security.StrongBiometrics
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.planning.ReviewAttentionReminders
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kedevjimmy.pesatrack.ingestion.AutomaticHistoryRepair
import com.kedevjimmy.pesatrack.ingestion.FinancialRefreshCoordinator
import com.kedevjimmy.pesatrack.ingestion.RecentSmsCatchUp
import com.kedevjimmy.pesatrack.ui.PesaTrackApp
import com.kedevjimmy.pesatrack.ui.screens.StartupSplashScreen
import com.kedevjimmy.pesatrack.ui.screens.AppLockScreen
import com.kedevjimmy.pesatrack.ui.screens.MandatoryAppLockSetupScreen
import com.kedevjimmy.pesatrack.ui.screens.SecureAppLockDialog
import com.kedevjimmy.pesatrack.ui.screens.LocalFinancialContentUnlocked
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

class MainActivity : ComponentActivity() {
    private var salaryOpenRequest by mutableStateOf(0)
    private var billsOpenRequest by mutableStateOf(0)
    private var planningOpenRequest by mutableStateOf(0)
    private var reviewOpenRequest by mutableStateOf(0)
    private var smartOpenRequest by mutableStateOf(0)
    private var smartKey by mutableStateOf("")
    private var smartAction by mutableStateOf("review")
    private var smartRevision by mutableStateOf("")
    private var planningRoute by mutableStateOf("budgets")
    private var phonePageRequest by mutableStateOf(0)
    private var phonePageRoute by mutableStateOf("")
    private lateinit var appLockManager:
        AppLockManager
    private var appLocked by mutableStateOf(false)
    /** The app locked again while it was away, so the opening plays in front of the PIN page. */
    private var relockOpening by mutableStateOf(false)
    private var biometricCancellation: CancellationSignal? = null
    /** Ephemeral: device credential authorization is lost when leaving the activity. */
    private var pinRecoveryAuthorized by mutableStateOf(false)
    private val pinRecoveryLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK &&
            appLocked && ::appLockManager.isInitialized && appLockManager.isEnabled()
        ) {
            pinRecoveryAuthorized = true
            updateSecureWindowState()
        }
    }

    private fun canRecoverPinWithDeviceCredential(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    private fun requestPinRecovery() {
        if (!appLocked || !appLockManager.isEnabled() || !canRecoverPinWithDeviceCredential()) {
            return
        }
        val keyguard = getSystemService(KeyguardManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val challenge = keyguard.createConfirmDeviceCredentialIntent(
            "Recover PesaTrack PIN",
            "Confirm your phone lock to set a new app PIN without erasing your records."
        ) ?: return
        pinRecoveryLauncher.launch(challenge)
    }
    private var captureForeground = false
    private fun readSmartIntent(intent: Intent) {
        intent.getStringExtra(com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator.OPEN_KEY)?.let {
            smartKey = it
            smartAction = intent.getStringExtra(com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator.OPEN_ACTION)
                ?.takeIf { action -> action in setOf("review","entry","gift","other") } ?: "review"
            smartOpenRequest++
            smartRevision = intent.getStringExtra(com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator.OPEN_REVISION).orEmpty()
        }
    }
    private fun readPhonePageIntent(intent: Intent) {
        intent.getStringExtra(com.kedevjimmy.pesatrack.planning.PhoneNotificationPreview.OPEN_PAGE)
            ?.takeIf { it in setOf("bills", "salary", "budgets", "activity-attention",
                "saving-goals", "debts", "data-health", "backup-reminder", "accounts") }
            ?.let { phonePageRoute = it; phonePageRequest++ }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("smart_request",smartOpenRequest)
        outState.putString("smart_key",smartKey)
        outState.putString("smart_action",smartAction)
        outState.putString("smart_revision",smartRevision)
        super.onSaveInstanceState(outState)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readSmartIntent(intent)
        readPhonePageIntent(intent)
        if (intent.getBooleanExtra(SalaryReminders.OPEN_SALARY, false)) salaryOpenRequest++
        if (intent.getBooleanExtra(BillSchedules.OPEN_BILLS, false)) billsOpenRequest++
        if (intent.getBooleanExtra(ReviewAttentionReminders.OPEN_ACTIVITY_REVIEW, false)) reviewOpenRequest++
        intent.getStringExtra(com.kedevjimmy.pesatrack.planning.PlanningReminders.OPEN_PLAN)?.takeIf { it in setOf("budgets","saving-goals") }?.let { planningRoute=it; planningOpenRequest++ }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            smartOpenRequest = it.getInt("smart_request",0)
            smartKey = it.getString("smart_key").orEmpty()
            smartAction = it.getString("smart_action") ?: "review"
            smartRevision = it.getString("smart_revision").orEmpty()
        }
        com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.retry(this)
        if (com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.failure != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            setContentView(android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                // This native recovery screen appears before Compose. Give it an
                // explicit light surface so the dark startup window cannot hide text.
                setBackgroundColor(android.graphics.Color.WHITE)
                setPadding(32, 64, 32, 32)
                addView(android.widget.TextView(this@MainActivity).apply {
                    text = getString(R.string.backup_recovery_retry_message)
                    textSize = 18f
                    setTextColor(android.graphics.Color.BLACK)
                })
                addView(android.widget.Button(this@MainActivity).apply {
                    text = getString(R.string.backup_recovery_retry_action)
                    setOnClickListener {
                        com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.retry(this@MainActivity)
                        recreate()
                    }
                })
            })
            return
        }
        appLockManager =
            AppLockManager(this)
        // The recent-apps preview must never show balances or transactions.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        appLocked =
            appLockManager.isEnabled()
        updateSecureWindowState()
        readSmartIntent(intent)
        readPhonePageIntent(intent)
        if (intent.getBooleanExtra(SalaryReminders.OPEN_SALARY, false)) salaryOpenRequest++
        if (intent.getBooleanExtra(BillSchedules.OPEN_BILLS, false)) billsOpenRequest++
        if (intent.getBooleanExtra(ReviewAttentionReminders.OPEN_ACTIVITY_REVIEW, false)) reviewOpenRequest++
        intent.getStringExtra(com.kedevjimmy.pesatrack.planning.PlanningReminders.OPEN_PLAN)?.takeIf { it in setOf("budgets","saving-goals") }?.let { planningRoute=it; planningOpenRequest++ }
        SalaryReminders.schedule(this)
        BillSchedules.schedule(this)
        com.kedevjimmy.pesatrack.planning.PlanningReminders.schedule(this)
        ReviewAttentionReminders.schedule(this)
        com.kedevjimmy.pesatrack.planning.BackupReminders.schedule(this)
        enableEdgeToEdge()
        AutomaticHistoryRepair.scheduleIfAllowed(this)
        com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.load(this)
        setContent {
            val recoveryFailure by com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.failures.collectAsState()
            // Observe this in the outer composition so PIN/biometric unlock resyncs flags.
            val lockedForCapture = appLocked
            androidx.compose.runtime.SideEffect { updateSecureWindowState(lockedForCapture) }
            if (recoveryFailure != null) {
                com.kedevjimmy.pesatrack.ui.screens.BackupRecoveryBlockingScreen(onRetry = {
                    com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.retry(this)
                    if (com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.failure == null) recreate()
                })
                return@setContent
            }
            val preferences = remember {
                getSharedPreferences("pesatrack_preferences", MODE_PRIVATE)
            }
            val displayPrefs = remember { getSharedPreferences("pesatrack_appearance", MODE_PRIVATE) }
            var themeMode by remember {
                mutableStateOf(when {
                    displayPrefs.getBoolean("follow_phone", false) -> ThemeMode.SYSTEM
                    displayPrefs.getBoolean("dark_surface", false) -> ThemeMode.DARK
                    else -> ThemeMode.LIGHT
                })
            }
            var setupComplete by remember {
                mutableStateOf(preferences.getBoolean("setup_complete", false))
            }
            var securityConfigured by remember { mutableStateOf(appLockManager.isEnabled()) }
            var welcomeVisible by remember { mutableStateOf(!setupComplete) }
            var showLaunchSplash by remember {
                mutableStateOf(true)
            }

            val useDark = themeMode == ThemeMode.DARK ||
                themeMode == ThemeMode.SYSTEM && androidx.compose.foundation.isSystemInDarkTheme()
            // The lock screen covers a navy header, so it keeps its own dark icons.
            val navyHeader = showLaunchSplash || com.kedevjimmy.pesatrack.ui.theme.WaveStatusBar.pages > 0 &&
                !appLocked && !pinRecoveryAuthorized

            androidx.compose.runtime.SideEffect {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                val lightPage = com.kedevjimmy.pesatrack.ui.theme.WaveStatusBar.lightPages > 0 && !appLocked && !pinRecoveryAuthorized
                controller.isAppearanceLightStatusBars = lightPage || !useDark && !navyHeader
                controller.isAppearanceLightNavigationBars = !useDark && !showLaunchSplash
            }
            PesaTrackTheme(darkTheme = useDark) {
                if (showLaunchSplash) {
                    StartupSplashScreen { showLaunchSplash = false }
                } else if (setupComplete && !securityConfigured) {
                    MandatoryAppLockSetupScreen(onSecured = {
                        securityConfigured = appLockManager.isEnabled()
                        appLocked = false
                    })
                } else {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.fillMaxSize()
                    ) {
                        androidx.compose.foundation.layout.Box(
                            modifier = androidx.compose.ui.Modifier.fillMaxSize().then(
                                if (appLocked || pinRecoveryAuthorized)
                                    androidx.compose.ui.Modifier.semantics {
                                        invisibleToUser()
                                    }
                                else androidx.compose.ui.Modifier
                            )
                        ) {
                            CompositionLocalProvider(LocalFinancialContentUnlocked provides (!appLocked && !pinRecoveryAuthorized)) {
                            com.kedevjimmy.pesatrack.ui.screens.AppUpdateOnLaunch(
                                enabled = setupComplete && !appLocked && !pinRecoveryAuthorized
                            )
                            PesaTrackApp(
                    salaryOpenRequest = if (appLocked || pinRecoveryAuthorized) 0 else salaryOpenRequest,
                    billsOpenRequest = if (appLocked || pinRecoveryAuthorized) 0 else billsOpenRequest,
                    reviewOpenRequest = if (appLocked || pinRecoveryAuthorized) 0 else reviewOpenRequest,
                    smartOpenRequest = if (appLocked || pinRecoveryAuthorized) 0 else smartOpenRequest, smartKey = smartKey, smartAction = smartAction, smartRevision = smartRevision,
                    phonePageRequest = if (appLocked || pinRecoveryAuthorized) 0 else phonePageRequest, phonePageRoute = phonePageRoute,
                    onPhoneRequestHandled = {
                        phonePageRequest = 0
                        intent.removeExtra(com.kedevjimmy.pesatrack.planning.PhoneNotificationPreview.OPEN_PAGE)
                    },
                    onSmartRequestHandled = {
                        smartOpenRequest = 0
                        intent.removeExtra(com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator.OPEN_KEY)
                        intent.removeExtra(com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator.OPEN_ACTION)
                        intent.removeExtra(com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator.OPEN_REVISION)
                    },
                            planningOpenRequest = if (appLocked || pinRecoveryAuthorized) 0 else planningOpenRequest, planningRoute = planningRoute,
                    themeMode = themeMode,
                    onThemeModeChange = { mode ->
                        displayPrefs.edit().putBoolean("dark_surface", mode == ThemeMode.DARK)
                            .putBoolean("follow_phone", mode == ThemeMode.SYSTEM).apply()
                        themeMode = mode
                    },
                    setupComplete = setupComplete,
                    onWelcomeVisibilityChange = { welcomeVisible = it },
                    onSetupComplete = {
                        setupComplete = true
                        securityConfigured = appLockManager.isEnabled()
                        preferences.edit()
                            .putBoolean(
                                "setup_complete",
                                true
                            )
                            .apply()
                        SalaryReminders.schedule(this@MainActivity)
        BillSchedules.schedule(this@MainActivity)
        com.kedevjimmy.pesatrack.planning.PlanningReminders.schedule(this@MainActivity)
        ReviewAttentionReminders.schedule(this@MainActivity)
        com.kedevjimmy.pesatrack.planning.BackupReminders.schedule(this@MainActivity)
                        AutomaticHistoryRepair.scheduleIfAllowed(this@MainActivity)
                    }
                )
                            }
                        }
                        if (appLocked || pinRecoveryAuthorized) {
                            // Hides the app and shows behind the system bars: navy above, the page's colour below.
                            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.matchParentSize()) {
                                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth()
                                    .height(com.kedevjimmy.pesatrack.ui.theme.lockHeaderHeight())
                                    .background(if (useDark) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader))
                                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth().weight(1f)
                                    .background(androidx.compose.material3.MaterialTheme.colorScheme.background))
                            }
                        }
                        if (pinRecoveryAuthorized) {
                            SecureAppLockDialog {
                                MandatoryAppLockSetupScreen(
                                recoveringExistingPin = true,
                                onSecured = {
                                    pinRecoveryAuthorized = false
                                    securityConfigured = appLockManager.isEnabled()
                                    appLocked = false
                                }
                            )
                            }
                        } else if (appLocked && appLockManager.isEnabled()) {
                            SecureAppLockDialog {
                    // Inside the lock's own window, so nothing of the app can sit on top of the opening.
                    if (relockOpening) {
                        com.kedevjimmy.pesatrack.ui.screens.LockWindowBars()
                        StartupSplashScreen { relockOpening = false }
                    } else AppLockScreen(
                        biometricAvailable =
                            canUseBiometrics(),
                        storedPinLength = appLockManager.storedPinLength(),
                        onPinUnlock = { pin ->
                            if (!captureForeground || !appLocked || !appLockManager.isEnabled()) {
                                false
                            } else {
                                val unlocked = appLockManager.verifyPin(pin)
                                if (unlocked && captureForeground && appLocked) {
                                    appLockManager.markUnlocked()
                                    appLocked = false
                                    true
                                } else {
                                    false
                                }
                            }
                        },
                        pinLockoutRemainingMs = {
                            appLockManager
                                .remainingLockoutMs()
                        },
                        onBiometricUnlock = {
                            requestBiometricUnlock()
                        },
                        deviceCredentialRecoveryAvailable = canRecoverPinWithDeviceCredential(),
                        onRecoverWithDeviceCredential = { requestPinRecovery() }
                    )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.failure != null) return
        FinancialRefreshCoordinator.onForeground(this)
        RecentSmsCatchUp.schedule(this)
        if (
            ::appLockManager
                .isInitialized &&
            appLockManager
                .shouldRequireUnlock()
        ) {
            if (!appLocked) relockOpening = true
            appLocked = true
        }
        updateSecureWindowState()
    }

    override fun onResume() {
        super.onResume()
        PesaTrackApplication.useKenyanTime()
        captureForeground = true
        if (::appLockManager.isInitialized) updateSecureWindowState()
    }

    override fun onPause() {
        captureForeground = false
        if (::appLockManager.isInitialized) updateSecureWindowState()
        super.onPause()
    }

    override fun onStop() {
        // A prompt started before backgrounding must never unlock a later foreground session.
        biometricCancellation?.cancel()
        biometricCancellation = null
        pinRecoveryAuthorized = false
        if (
            ::appLockManager
                .isInitialized &&
            !isChangingConfigurations
        ) {
            appLockManager
                .markBackgrounded()
        }
        super.onStop()
    }

    override fun onWindowFocusChanged(
        hasFocus: Boolean
    ) {
        super.onWindowFocusChanged(
            hasFocus
        )
        if (
            hasFocus &&
            ::appLockManager.isInitialized
        ) {
            updateSecureWindowState()
        }
    }

    private fun updateSecureWindowState(lockedForCapture: Boolean = appLocked) {
        if (
            !::appLockManager
                .isInitialized
        ) {
            return
        }
        if (pinRecoveryAuthorized ||
            (!appLockManager.isEnabled() &&
                getSharedPreferences("pesatrack_preferences", MODE_PRIVATE)
                    .getBoolean("setup_complete", false)) ||
            ScreenCapturePolicy.shouldBlockCapture(
                appLockEnabled = appLockManager.isEnabled(),
                appLocked = lockedForCapture,
                foreground = captureForeground,
                backupRecoveryBlocked = com.kedevjimmy.pesatrack.security.BackupRecoveryStatus.failure != null
            )) {
            window.addFlags(
                WindowManager.LayoutParams
                    .FLAG_SECURE
            )
        } else {
            window.clearFlags(
                WindowManager.LayoutParams
                    .FLAG_SECURE
            )
        }
    }

    private fun canUseBiometrics(): Boolean =
        appLockManager.isBiometricUnlockEnabled() && StrongBiometrics.available(this)

    private fun requestBiometricUnlock() {
        if (!captureForeground || !appLocked || !::appLockManager.isInitialized ||
            !appLockManager.isEnabled() || !canUseBiometrics()
        ) return
        if (
            Build.VERSION.SDK_INT <
            Build.VERSION_CODES.P
        ) {
            return
        }

        val prompt =
            StrongBiometrics.restrict(BiometricPrompt.Builder(this))
                .setTitle(
                    "Unlock PesaTrack"
                )
                .setSubtitle(
                    "Confirm your identity to view your money data."
                )
                .setNegativeButton(
                    "Use PIN",
                    mainExecutor
                ) { _, _ -> }
                .build()

        biometricCancellation?.cancel()
        val signal = CancellationSignal()
        biometricCancellation = signal
        prompt.authenticate(
            signal,
            mainExecutor,
            object :
                BiometricPrompt
                    .AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result:
                        BiometricPrompt
                            .AuthenticationResult
                ) {
                    super
                        .onAuthenticationSucceeded(
                            result
                        )
                    if (biometricCancellation !== signal || signal.isCanceled ||
                        !captureForeground || !appLocked || !appLockManager.isEnabled()
                    ) return
                    biometricCancellation = null
                    appLockManager.markUnlocked()
                    appLocked = false
                }
            }
        )
    }

}
