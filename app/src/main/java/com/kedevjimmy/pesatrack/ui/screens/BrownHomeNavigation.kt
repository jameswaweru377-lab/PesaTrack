package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.components.MainTab
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Shared navigation palette, first approved on Home. */
internal object BrownHomePalette {
    val canvas get() = PremiumVisualTokens.cream
    val ink = PremiumVisualTokens.ink
    val coffee get() = PremiumVisualTokens.coffee
    val muted = PremiumVisualTokens.muted
    val cream get() = PremiumVisualTokens.sand
    val outline get() = PremiumVisualTokens.sandBorder
    val attention = Color(0xFF925B10)
    val white = Color.White
}

/** Dark variants reuse the same Home layout and ledger-backed values. */
internal data class HomeColors(
    val canvas: Color, val ink: Color, val coffee: Color, val muted: Color,
    val cream: Color, val outline: Color, val attention: Color, val white: Color
)

@Composable
internal fun homeColors(): HomeColors {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    return if (dark) HomeColors(
        canvas = PremiumVisualTokens.darkCanvas,
        ink = PremiumVisualTokens.darkText,
        coffee = PremiumVisualTokens.darkCoffee,
        muted = PremiumVisualTokens.darkMuted,
        cream = PremiumVisualTokens.darkSurface,
        outline = PremiumVisualTokens.darkBorder,
        attention = Color(0xFFE6AD82),
        white = PremiumVisualTokens.darkCard
    ) else HomeColors(
        canvas = BrownHomePalette.canvas, ink = BrownHomePalette.ink,
        coffee = BrownHomePalette.coffee, muted = BrownHomePalette.muted,
        cream = BrownHomePalette.cream, outline = BrownHomePalette.outline,
        attention = BrownHomePalette.attention, white = BrownHomePalette.white
    )
}

@Composable
internal fun BrownHomeHeader(onNotifications: () -> Unit, onProfile: () -> Unit) {
    val p = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    val revision by com.kedevjimmy.pesatrack.planning.LocalNotificationInboxStore.revision.collectAsState()
    val unread = remember(context, revision) {
        com.kedevjimmy.pesatrack.planning.LocalNotificationInboxStore.list(context)
            .count { !it.read }
    }
    val name = remember(context) {
        context.getSharedPreferences("pesatrack_preferences", 0).getString("profile_name", "").orEmpty()
            .trim().substringBefore(' ')
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 4.dp)) {
        HomeGreetingHeader(name, unread, onProfile, onNotifications)
    }
}

/** A title row shared by the pinned Plan/Accounts header and Activity's sticky tools. */
@Composable
internal fun BrownCompactTabTitle(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val palette = homeColors()
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
    if (large) Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            com.kedevjimmy.pesatrack.ui.components.PesaLogoMark(size = PesaDesignTokens.compactWordmarkLogoSize)
            Text(title, Modifier.weight(1f), color = palette.ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = actions)
    } else Row(modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        com.kedevjimmy.pesatrack.ui.components.PesaLogoMark(size = PesaDesignTokens.compactWordmarkLogoSize)
        Text(title, Modifier.weight(1f), color = palette.ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        actions()
    }
}

/** Four labelled destinations around the Emerald quick-entry action. */
@Composable
internal fun BrownHomeBottomBar(
    currentTab: MainTab,
    onSelected: (MainTab) -> Unit,
    onAdd: () -> Unit
) {
    val p = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), color = p.surface,
        border = androidx.compose.foundation.BorderStroke(PesaDesignTokens.cardOutlineWidth, p.outlineVariant)) {
        Column {
        Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.bottomBarHeight).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BrownNavTab(MainTab.HOME, currentTab, R.string.nav_home, Icons.Outlined.Home, Modifier.weight(1f)) { onSelected(MainTab.HOME) }
            BrownNavTab(MainTab.ACTIVITY, currentTab, R.string.nav_activity, Icons.Rounded.ShowChart, Modifier.weight(1f)) { onSelected(MainTab.ACTIVITY) }
            val addLabel = androidx.compose.ui.res.stringResource(R.string.nav_add)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Surface(Modifier.size(56.dp), shape = CircleShape, color = p.secondaryContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(Modifier.size(PesaDesignTokens.minimumTouchTarget).clip(CircleShape).background(PesaDesignTokens.emeraldHero)
                            .clickable(onClickLabel = addLabel, role = Role.Button, onClick = onAdd),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, addLabel, Modifier.size(26.dp), tint = PremiumVisualTokens.darkCanvas)
                        }
                    }
                }
            }
            BrownNavTab(MainTab.PLAN, currentTab, R.string.nav_plan, Icons.Outlined.CalendarMonth, Modifier.weight(1f)) { onSelected(MainTab.PLAN) }
            BrownNavTab(MainTab.ACCOUNTS, currentTab, R.string.nav_accounts, Icons.Outlined.AccountBalanceWallet, Modifier.weight(1f)) { onSelected(MainTab.ACCOUNTS) }
        }
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) {
            Text(androidx.compose.ui.res.stringResource(when (currentTab) {
                MainTab.HOME -> R.string.nav_home
                MainTab.ACTIVITY -> R.string.nav_activity
                MainTab.PLAN -> R.string.nav_plan
                MainTab.ACCOUNTS -> R.string.nav_accounts
                else -> R.string.nav_profile
            }), Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = p.secondary)
        }
        }
    }
}

/** All four destinations keep visible labels and accessible tab selection. */
@Composable
private fun BrownNavTab(
    tab: MainTab, current: MainTab, @androidx.annotation.StringRes label: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit
) {
    val selected = current == tab
    val view = androidx.compose.ui.platform.LocalView.current
    val p = MaterialTheme.colorScheme
    val text = androidx.compose.ui.res.stringResource(label)
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
    Column(modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .selectable(selected, role = Role.Tab, onClick = {
            if (!selected) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(shape = CircleShape, color = if (selected) p.secondaryContainer else Color.Transparent) {
            Box(Modifier.width(40.dp).height(24.dp), contentAlignment = Alignment.Center) {
                Icon(icon, if (large) text else null, Modifier.size(20.dp), tint = if (selected) p.onSecondaryContainer else p.onSurfaceVariant)
            }
        }
        if (!large) Text(text, color = if (selected) p.secondary else p.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
    }
}

/** Profile now lives behind this round button in the Home, Plan and Accounts headers. */
@Composable
internal fun ProfileAvatarButton(onClick: () -> Unit) {
    val p = MaterialTheme.colorScheme
    val label = androidx.compose.ui.res.stringResource(R.string.nav_profile)
    Box(
        Modifier.size(PesaDesignTokens.minimumTouchTarget).clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(p.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Person, label, Modifier.size(22.dp), tint = p.onSecondaryContainer)
        }
    }
}
