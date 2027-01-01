package com.kedevjimmy.pesatrack.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kedevjimmy.pesatrack.BuildConfig
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.update.AppRelease
import com.kedevjimmy.pesatrack.update.AppUpdater
import com.kedevjimmy.pesatrack.update.GitHubStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import javax.net.ssl.SSLException

internal sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState
    data class Available(val release: AppRelease) : AppUpdateState
    data class Downloading(val progress: Float?) : AppUpdateState
    data class Ready(val apk: File) : AppUpdateState
    data class Failed(val message: String) : AppUpdateState
}

/** Checks GitHub for a newer PesaTrack, downloads it in the app and opens Android's installer. */
internal class AppUpdateFlow(private val context: Context, private val scope: CoroutineScope,
    private val newest: suspend () -> AppRelease? = { AppUpdater.newerRelease(context) }) {
    var state by mutableStateOf<AppUpdateState>(AppUpdateState.Idle)
        private set
    private var job: Job? = null
    private val failed = context.getString(R.string.upd_failed)

    /** A quiet check shows nothing unless an update is found. */
    fun check(quiet: Boolean) {
        if (job?.isActive == true) return
        if (!quiet) state = AppUpdateState.Checking
        job = scope.launch {
            state = try {
                newest()?.let { AppUpdateState.Available(it) }
                    ?: if (quiet) AppUpdateState.Idle else AppUpdateState.UpToDate
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("PesaTrackUpdate", "Update check failed: ${error.javaClass.simpleName}")
                if (quiet) AppUpdateState.Idle else AppUpdateState.Failed(reason(error))
            }
        }
    }

    fun download(release: AppRelease) {
        state = AppUpdateState.Downloading(null)
        job = scope.launch {
            state = try {
                AppUpdateState.Ready(AppUpdater.download(context, release) { state = AppUpdateState.Downloading(it) })
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("PesaTrackUpdate", "Update download failed: ${error.javaClass.simpleName}")
                AppUpdateState.Failed(reason(error))
            }
        }
    }

    /** Says why GitHub could not be used, so the person knows whether to wait or check the connection. */
    private fun reason(error: Exception): String = when {
        error is GitHubStatusException && error.rateLimited -> context.getString(R.string.upd_busy)
        error is GitHubStatusException -> context.getString(R.string.upd_github_error, error.status)
        error is SSLException -> context.getString(R.string.upd_secure)
        else -> UserFacingError.message(error, failed)
    }

    fun install(apk: File) {
        try {
            if (!AppUpdater.canInstall(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startActivity(AppUpdater.allowInstallsIntent(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                context.startActivity(AppUpdater.installIntent(context, apk))
            }
        } catch (error: ActivityNotFoundException) {
            android.util.Log.w("PesaTrackUpdate", "Installer could not open")
            state = AppUpdateState.Failed(UserFacingError.message(error, failed))
        }
    }

    fun close() {
        job?.cancel()
        state = AppUpdateState.Idle
    }
}

@Composable
internal fun rememberAppUpdateFlow(): AppUpdateFlow {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember(context, scope) { AppUpdateFlow(context, scope) }
}

/** Once per launch, after unlock, offers a newer GitHub build if there is one. */
@Composable
internal fun AppUpdateOnLaunch(enabled: Boolean) {
    val flow = rememberAppUpdateFlow()
    val context = LocalContext.current
    LaunchedEffect(enabled) {
        if (enabled && !BuildConfig.DEBUG && !AppUpdater.launchChecked) {
            AppUpdater.launchChecked = true
            AppUpdater.clearDownloads(context)
            flow.check(quiet = true)
        }
    }
    if (enabled) AppUpdateDialog(flow)
}

@Composable
internal fun AppUpdateDialog(flow: AppUpdateFlow) {
    val state = flow.state
    if (state == AppUpdateState.Idle) return
    val busy = state is AppUpdateState.Checking || state is AppUpdateState.Downloading
    val context = LocalContext.current
    // Re-read the install permission when the person comes back from Android's settings.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    val canInstall = remember(state, resumes) { AppUpdater.canInstall(context) }
    AlertDialog(
        onDismissRequest = { if (!busy) flow.close() },
        title = {
            Text(stringResource(when (state) {
                AppUpdateState.UpToDate -> R.string.upd_latest_title
                is AppUpdateState.Available -> R.string.upd_found_title
                is AppUpdateState.Ready -> R.string.upd_ready_title
                is AppUpdateState.Failed -> R.string.upd_failed_title
                else -> R.string.upd_updating
            }))
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                when (state) {
                    AppUpdateState.Checking -> { Text(stringResource(R.string.upd_checking)); CircularProgressIndicator() }
                    AppUpdateState.UpToDate -> Text(stringResource(R.string.upd_latest))
                    is AppUpdateState.Available -> Text(stringResource(R.string.upd_found,
                        state.release.versionName ?: state.release.versionCode.toString()))
                    is AppUpdateState.Downloading -> {
                        Text(stringResource(R.string.upd_updating_line))
                        val progress = state.progress
                        if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                    is AppUpdateState.Ready -> Text(stringResource(if (canInstall) R.string.upd_ready else R.string.upd_allow))
                    is AppUpdateState.Failed -> Text(state.message)
                    AppUpdateState.Idle -> Unit
                }
            }
        },
        dismissButton = {
            if (state !is AppUpdateState.UpToDate) {
                TextButton(onClick = flow::close) {
                    Text(stringResource(if (state is AppUpdateState.Available) R.string.upd_later else R.string.review_cancel))
                }
            }
        },
        confirmButton = {
            when (state) {
                is AppUpdateState.Available -> Button(onClick = { flow.download(state.release) }) { Text(stringResource(R.string.upd_now)) }
                is AppUpdateState.Ready -> Button(onClick = { flow.install(state.apk) }) {
                    Text(stringResource(if (canInstall) R.string.upd_install else R.string.upd_open_settings))
                }
                is AppUpdateState.Failed -> Button(onClick = { flow.check(quiet = false) }) { Text(stringResource(R.string.upd_retry)) }
                AppUpdateState.UpToDate -> TextButton(onClick = flow::close) { Text(stringResource(R.string.upd_close)) }
                else -> Unit
            }
        }
    )
}
