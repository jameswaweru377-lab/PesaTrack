package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.waveHeader
import kotlinx.coroutines.launch

/** Profile: who you are, what protects your money, then every page and setting in short groups. */
@Composable
internal fun ProfileHome(
    padding: PaddingValues, care: ProfileCare, habits: ProfileMoneyHabitsPresentation?, startAtSettings: Boolean, open: (String) -> Unit,
    onReports: () -> Unit, onStatements: () -> Unit, onPayCycle: () -> Unit, onSorting: () -> Unit, byMonth: Boolean? = null
) {
    val scope = rememberCoroutineScope()
    val need = remember(care) { nextCare(care, System.currentTimeMillis()) }
    // The gear jumps here: past the top, the warning when there is one, and the money pages.
    val settingsItem = if (need == null) 2 else 3
    val list = rememberLazyListState(if (startAtSettings) settingsItem else 0)
    var hidden by balanceMaskState()
    WavePage(stringResource(R.string.pro_title), PlanPageHead("", "", ""), padding, null, null, {}, "profile-home", state = list,
        headRibbons = false,
        barActions = {
            IconButton({ open("personal") }) { Icon(Icons.Rounded.Edit, stringResource(R.string.pro_edit), tint = PesaDesignTokens.waveOnHeader) }
            IconButton({ scope.launch { list.animateScrollToItem(settingsItem) } }) {
                Icon(Icons.Rounded.Settings, stringResource(R.string.pro_all_settings), tint = PesaDesignTokens.waveOnHeader)
            }
        },
        scene = { ProfileTop(care, open) }) {
        if (need != null) item { CareCard(need, open) }
        item {
            ProfileGroup(stringResource(R.string.pro_money),
                ProfileItem(Icons.Rounded.WbSunny, stringResource(R.string.home_wellness), "", { open("habits") },
                    habits?.let { stringResource(wellnessValue(it.kind)) }),
                ProfileItem(Icons.Rounded.BarChart, stringResource(R.string.pro_reports), "", onReports),
                ProfileItem(Icons.Rounded.Description, stringResource(R.string.pro_statements), "", onStatements),
                ProfileItem(Icons.Rounded.CalendarMonth, stringResource(R.string.pro_pay_cycle), "", onPayCycle),
                ProfileItem(Icons.Rounded.Timelapse, stringResource(R.string.count_row), "", { open("count") },
                    byMonth?.let { stringResource(if (it) R.string.count_month else R.string.count_row_payday) }),
                ProfileItem(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.pro_messages), "", { open("access") }, stringResource(when {
                    care.smsOn && care.bankAlertsOn -> R.string.pro_on
                    care.smsOn -> R.string.pro_messages_sms
                    care.bankAlertsOn -> R.string.pro_messages_alerts
                    else -> R.string.pro_off
                }))
            )
        }
        item {
            ProfileGroup(stringResource(R.string.pro_make_yours),
                ProfileItem(Icons.Rounded.VisibilityOff, stringResource(R.string.pro_hide), "", checked = hidden, onToggle = { hidden = it }),
                ProfileItem(Icons.Rounded.Palette, stringResource(R.string.pro_look), "", { open("appearance") }),
                ProfileItem(Icons.Rounded.Repeat, stringResource(R.string.pro_sorting), "", onSorting)
            )
        }
        item {
            ProfileGroup(stringResource(R.string.pro_support),
                ProfileItem(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(R.string.pro_help), "", { open("support") }),
                ProfileItem(Icons.Rounded.VerifiedUser, stringResource(R.string.pro_privacy), "", { open("privacy") }),
                ProfileItem(Icons.Rounded.Info, stringResource(R.string.pro_about), "", { open("about") })
            )
        }
        item {
            Text(stringResource(R.string.pro_version, BuildConfig.VERSION_NAME), Modifier.fillMaxWidth().padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

private fun wellnessValue(kind: ProfileMoneyHabitsKind): Int = when (kind) {
    ProfileMoneyHabitsKind.LOOKING_GOOD -> R.string.pro_well_good
    ProfileMoneyHabitsKind.AT_RISK -> R.string.pro_well_look
    ProfileMoneyHabitsKind.NEEDS_INFORMATION -> R.string.pro_well_missing
}

/** The person, over the wave. Their own cover photo, when they have one, takes its place. */
@Composable
private fun ProfileTop(care: ProfileCare, open: (String) -> Unit) {
    val context = LocalContext.current
    val cover = remember(context) { ProfileCoverStore(context).load() }
    val prefs = remember(context) { context.getSharedPreferences("pesatrack_preferences", 0) }
    val name = prefs.getString("profile_name", "").orEmpty()
    Box(Modifier.waveHeader(ribbons = cover == null)) {
        if (cover != null) {
            Image(cover.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(PesaDesignTokens.waveHeader.copy(alpha = COVER_SHADE)))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            ProfileAvatar(name, prefs.getString("profile_avatar", "🌿") ?: "🌿") { open("personal") }
            val (first, others) = profileNameLines(name.ifBlank { stringResource(R.string.pro_no_name) })
            Column(Modifier.padding(top = 12.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(first, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                if (others.isNotEmpty()) Text(others, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center)
            }
            CareStrip(care, open)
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
    val white = PesaDesignTokens.waveOnHeader
    // Not clipped: the camera sits on the edge of the circle.
    Box(Modifier.size(PesaDesignTokens.profilePhoto).clickable(role = Role.Button, onClick = onEdit)
        .semantics { contentDescription = label }) {
        Box(Modifier.fillMaxSize().border(4.dp, white, CircleShape).padding(4.dp).clip(CircleShape)
            .background(PesaDesignTokens.waveOnHeaderMuted), contentAlignment = Alignment.Center) {
            if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(profileAvatarLabel(name, avatar), Modifier.clearAndSetSemantics {}, color = PesaDesignTokens.waveHeader,
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Box(Modifier.align(Alignment.BottomEnd).size(34.dp).background(white, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(18.dp), tint = PesaDesignTokens.waveHeader)
        }
    }
}

/** The lock, the last backup and the reminders. Each one opens its page. */
@Composable
private fun CareStrip(care: ProfileCare, open: (String) -> Unit) {
    val large = planLargeText()
    val lock = @Composable { modifier: Modifier -> CareFact(modifier, if (care.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
        stringResource(if (care.locked) R.string.pro_on else R.string.pro_off), stringResource(R.string.pro_lock), care.locked) { open("security") } }
    val backup = @Composable { modifier: Modifier -> CareFact(modifier, Icons.Rounded.CloudUpload,
        care.backupMs?.let { planDate(it, "d MMM") } ?: stringResource(R.string.pro_none), stringResource(R.string.pro_backup),
        care.backupMs != null) { open("backup") } }
    val reminders = @Composable { modifier: Modifier -> CareFact(modifier, Icons.Rounded.Notifications, when {
        care.reminders == 0 -> stringResource(R.string.pro_off)
        !care.alertsAllowed -> stringResource(R.string.pro_blocked)
        else -> stringResource(R.string.pro_count_on, care.reminders)
    }, stringResource(R.string.pro_reminders_title), care.reminders > 0 && care.alertsAllowed) { open("notifications") } }
    val facts = listOf(lock, backup, reminders)
    Surface(Modifier.padding(top = 20.dp).fillMaxWidth(), color = PesaDesignTokens.waveTrack, shape = MaterialTheme.shapes.large) {
        if (large) Column { facts.forEach { it(Modifier.fillMaxWidth()) } }
        else Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            facts.forEachIndexed { index, fact ->
                if (index > 0) VerticalDivider(Modifier.padding(vertical = 14.dp), color = PesaDesignTokens.waveTrunk)
                fact(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CareFact(modifier: Modifier, icon: ImageVector, value: String, name: String, good: Boolean, onClick: () -> Unit) {
    val mark = @Composable { Icon(icon, null, Modifier.size(22.dp),
        tint = if (good) PremiumVisualTokens.darkMoneyIn else PesaDesignTokens.waveOnHeader) }
    val words = @Composable {
        Text(value, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(name, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodySmall)
    }
    val touch = modifier.clickable(role = Role.Button, onClick = onClick)
    if (planLargeText()) Row(touch.padding(16.dp), Arrangement.spacedBy(PesaDesignTokens.sectionGap), Alignment.CenterVertically) { mark(); Column { words() } }
    else Column(touch.padding(vertical = 14.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) { mark(); words() }
}

/** The first thing to put right. Shown only while something needs it. */
@Composable
private fun CareCard(need: CareNeed, open: (String) -> Unit) {
    val (title, line, page) = when (need) {
        CareNeed.LOCK -> Triple(R.string.pro_care_lock, R.string.pro_care_lock_line, "security")
        CareNeed.MESSAGES -> Triple(R.string.pro_care_messages, R.string.pro_care_messages_line, "access")
        CareNeed.BACKUP -> Triple(R.string.pro_care_backup, R.string.pro_care_backup_line, "backup")
        CareNeed.OLD_BACKUP -> Triple(R.string.pro_care_old_backup, R.string.pro_care_old_backup_line, "backup")
    }
    SoftCard(onClick = { open(page) }) {
        Icon(if (need == CareNeed.LOCK) Icons.Rounded.LockOpen else if (need == CareNeed.MESSAGES) Icons.AutoMirrored.Rounded.Message
            else Icons.Rounded.CloudUpload, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
        CardWords(stringResource(title), stringResource(line))
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
