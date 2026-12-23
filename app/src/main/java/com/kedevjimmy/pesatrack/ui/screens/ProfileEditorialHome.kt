package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.BuildConfig
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.profile.ProfileCoverStore
import com.kedevjimmy.pesatrack.data.profile.ProfilePhotoStore
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.launch

/** Where the settings part of the list starts; the gear jumps to it. */
private const val SETTINGS_ITEM = 3

/** Profile: who you are, whether everything is looked after, then every page and setting in one list. */
@Composable
internal fun ProfileHome(
    padding: PaddingValues, care: ProfileCare, habits: ProfileMoneyHabitsPresentation?, startAtSettings: Boolean, open: (String) -> Unit,
    onReports: () -> Unit, onStatements: () -> Unit, onImport: () -> Unit, onPayCycle: () -> Unit, onSorting: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState(if (startAtSettings) SETTINGS_ITEM else 0)
    var hidden by balanceMaskState()
    WavePage(stringResource(R.string.pro_title), PlanPageHead("", "", ""), padding, null, null, {}, "profile-home", state = list,
        barActions = {
            IconButton({ open("personal") }) { Icon(Icons.Rounded.Edit, stringResource(R.string.pro_edit), tint = PesaDesignTokens.waveOnHeader) }
            IconButton({ scope.launch { list.animateScrollToItem(SETTINGS_ITEM) } }) {
                Icon(Icons.Rounded.Settings, stringResource(R.string.pro_all_settings), tint = PesaDesignTokens.waveOnHeader)
            }
        },
        scene = { ProfileTop(care, open) }) {
        item { CareCard(care, open) }
        item {
            PlanPageHeading(stringResource(R.string.pro_money))
            ProfileRows(
                ProfileItem(Icons.Rounded.WbSunny, stringResource(R.string.home_wellness),
                    habits?.let { stringResource(R.string.pro_sky_line, stringResource(moneySky(it.kind).label), it.subtitle) }
                        ?: stringResource(R.string.phase4_habits_loading), { open("habits") }),
                ProfileItem(Icons.Rounded.BarChart, stringResource(R.string.pro_reports), stringResource(R.string.pro_reports_line), onReports),
                ProfileItem(Icons.Rounded.Description, stringResource(R.string.pro_statements), stringResource(R.string.pro_statements_line), onStatements),
                ProfileItem(Icons.Rounded.NoteAdd, stringResource(R.string.pro_import), stringResource(R.string.pro_import_line), onImport),
                ProfileItem(Icons.Rounded.CalendarMonth, stringResource(R.string.pro_pay_cycle), stringResource(R.string.pro_pay_cycle_line), onPayCycle)
            )
        }
        item {
            PlanPageHeading(stringResource(R.string.pro_look_after))
            ProfileRows(
                ProfileItem(Icons.Rounded.Lock, stringResource(R.string.pro_lock), stringResource(lockLine(care)), { open("security") },
                    stringResource(if (care.locked) R.string.pro_on else R.string.pro_off), good = care.locked),
                ProfileItem(Icons.Rounded.CloudUpload, stringResource(R.string.pro_backup), care.backupMs?.let {
                    stringResource(R.string.pro_backup_saved, planDate(it, "d MMMM")) } ?: stringResource(R.string.pro_backup_none), { open("backup") }),
                ProfileItem(Icons.Rounded.Notifications, stringResource(R.string.pro_reminders_title), when {
                    care.reminders == 0 -> stringResource(R.string.pro_reminders_none)
                    !care.alertsAllowed -> stringResource(R.string.pro_alerts_blocked)
                    else -> pluralStringResource(R.plurals.pro_reminders_on, care.reminders, care.reminders)
                }, { open("notifications") }),
                ProfileItem(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.pro_messages), stringResource(when {
                    care.smsOn && care.bankAlertsOn -> R.string.pro_messages_both
                    care.smsOn -> R.string.pro_messages_sms
                    care.bankAlertsOn -> R.string.pro_messages_alerts
                    else -> R.string.pro_messages_none
                }), { open("access") })
            )
        }
        item {
            PlanPageHeading(stringResource(R.string.pro_make_yours))
            ProfileRows(
                ProfileItem(Icons.Rounded.VisibilityOff, stringResource(R.string.pro_hide), stringResource(R.string.pro_hide_line),
                    checked = hidden, onToggle = { hidden = it }),
                ProfileItem(Icons.Rounded.Palette, stringResource(R.string.pro_look), stringResource(R.string.pro_look_line), { open("appearance") }),
                ProfileItem(Icons.Rounded.Repeat, stringResource(R.string.pro_sorting), stringResource(R.string.pro_sorting_line), onSorting)
            )
        }
        item {
            PlanPageHeading(stringResource(R.string.pro_help))
            ProfileRows(
                ProfileItem(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(R.string.pro_help), stringResource(R.string.pro_help_line), { open("support") }),
                ProfileItem(Icons.Rounded.VerifiedUser, stringResource(R.string.pro_privacy), stringResource(R.string.pro_privacy_line), { open("privacy") }),
                ProfileItem(Icons.Rounded.Info, stringResource(R.string.pro_about), stringResource(R.string.pro_about_line), { open("about") })
            )
        }
        item {
            Text(stringResource(R.string.pro_version, BuildConfig.VERSION_NAME), Modifier.fillMaxWidth().padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

internal fun lockLine(care: ProfileCare): Int = when {
    !care.locked -> R.string.pro_lock_off_line
    care.fingerprint -> R.string.pro_lock_both
    else -> R.string.pro_lock_pin
}

/** The person and their home. Their own cover photo, when they have one, sits behind both. */
@Composable
private fun ProfileTop(care: ProfileCare, open: (String) -> Unit) {
    val context = LocalContext.current
    val cover = remember(context) { ProfileCoverStore(context).load() }
    val prefs = remember(context) { context.getSharedPreferences("pesatrack_preferences", 0) }
    val name = prefs.getString("profile_name", "").orEmpty()
    Box {
        if (cover != null) {
            Image(cover.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(PesaDesignTokens.waveHeader.copy(alpha = COVER_SHADE)))
        }
        Column {
            Row(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ProfileAvatar(name, prefs.getString("profile_avatar", "🌿") ?: "🌿") { open("personal") }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(swahiliGreeting(hourNow())), color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.titleSmall)
                    Text(name.ifBlank { stringResource(R.string.pro_no_name) }, color = PesaDesignTokens.waveOnHeader,
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
            ProfileHomestead(care, { open("security") }, { open("notifications") }, { open("backup") })
        }
    }
}

/** Dark enough for white words to stay clear on any photo. */
private const val COVER_SHADE = .66f

@Composable
private fun ProfileAvatar(name: String, avatar: String, onEdit: () -> Unit) {
    val context = LocalContext.current
    val photo = remember(context) { ProfilePhotoStore(context).load() }
    val label = stringResource(R.string.pro_photo)
    Box(Modifier.size(64.dp).clip(CircleShape).background(PesaDesignTokens.waveOnHeaderMuted).clickable(role = Role.Button, onClick = onEdit)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(profileAvatarLabel(name, avatar), color = PesaDesignTokens.waveHeader, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
    }
}

/** One look: is everything looked after, and if not, the first thing to do. */
@Composable
private fun CareCard(care: ProfileCare, open: (String) -> Unit) {
    val need = nextCare(care, System.currentTimeMillis())
    val (title, line, page) = when (need) {
        null -> Triple(R.string.pro_care_good, R.string.pro_care_good_line, null)
        CareNeed.LOCK -> Triple(R.string.pro_care_lock, R.string.pro_care_lock_line, "security")
        CareNeed.MESSAGES -> Triple(R.string.pro_care_messages, R.string.pro_care_messages_line, "access")
        CareNeed.BACKUP -> Triple(R.string.pro_care_backup, R.string.pro_care_backup_line, "backup")
        CareNeed.OLD_BACKUP -> Triple(R.string.pro_care_old_backup, R.string.pro_care_old_backup_line, "backup")
    }
    SoftCard(onClick = page?.let { { open(it) } }) {
        if (need == null) RoundMark(Icons.Rounded.Check, good = true)
        else Icon(if (need == CareNeed.LOCK) Icons.Rounded.LockOpen else if (need == CareNeed.MESSAGES) Icons.AutoMirrored.Rounded.Message
            else Icons.Rounded.CloudUpload, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
        CardWords(stringResource(title), stringResource(line))
        if (page != null) Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ProfileNairobiWellnessFeature(
    state: ProfileMoneyHabitsPresentation,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
        .background(MaterialTheme.colorScheme.surface)
        .clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.BarChart, null, tint = colors.primary)
            Text(stringResource(R.string.home_wellness), style = MaterialTheme.typography.titleSmall,
                color = colors.primary)
        }
        Text(state.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(if (state.kind == ProfileMoneyHabitsKind.NEEDS_INFORMATION)
            stringResource(R.string.home_missing) else state.subtitle,
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        if (state.isProvisional && state.kind == ProfileMoneyHabitsKind.AT_RISK) {
            Text(stringResource(R.string.home_partial), style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_habits), Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Icon(Icons.Rounded.ChevronRight, null, tint = colors.primary)
        }
    }
}
