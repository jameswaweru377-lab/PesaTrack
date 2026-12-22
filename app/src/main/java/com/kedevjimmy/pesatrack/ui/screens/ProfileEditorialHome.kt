package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.sageAppBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.ProfileVisualColors as C

@Composable
internal fun ProfileEditorialHome(
    padding: PaddingValues,
    back: () -> Unit,
    name: String,
    avatar: String,
    personal: () -> Unit,
    payCycle: () -> Unit,
    statements: () -> Unit,
    imports: () -> Unit,
    reports: () -> Unit,
    settings: () -> Unit,
    privacy: () -> Unit,
    security: () -> Unit = settings,
    backup: () -> Unit = settings,
    appearance: () -> Unit = settings
) {
    Column(Modifier.fillMaxSize().sageAppBackground(MaterialTheme.colorScheme.background).padding(padding)) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProfileDetailTopBar(back)
            ProfileCoverHeader(name, avatar, back, personal)
            ProfileMoneyWorkspace(statements, imports, reports, payCycle)
            ProfileSettingsEntry(settings, security, backup, appearance)
            Box(Modifier.padding(horizontal = 16.dp)) { ProfileDevicePrivacy(privacy) }
            ProfileEditorialFooter()
            Spacer(Modifier.height(16.dp))
        }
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

@Composable
private fun ProfileDevicePrivacy(onClick: () -> Unit) {
    val expanded = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(PesaDesignTokens.innerRadius),
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { expanded.value = !expanded.value }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.VerifiedUser, null)
                Text("Stored on this device", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                Icon(if (expanded.value) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    if (expanded.value) "Collapse privacy" else "Expand privacy")
            }
            if (expanded.value) {
                Text("Your records stay on this phone. Protect any files you export.",
                    Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onClick, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Privacy & data") }
            }
        }
    }
}

@Composable
private fun ProfileEditorialFooter(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 32.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha))
        Text("PesaTrack", modifier = Modifier.padding(start = 12.dp),
            color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
            fontWeight = FontWeight.Bold)
        Text("  ·  " + com.kedevjimmy.pesatrack.BuildConfig.VERSION_NAME, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
            textAlign = TextAlign.Center)
        HorizontalDivider(Modifier.weight(1f).padding(start = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha))
    }
}
