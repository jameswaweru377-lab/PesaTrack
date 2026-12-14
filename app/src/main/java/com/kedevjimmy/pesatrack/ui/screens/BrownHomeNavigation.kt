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
internal fun BrownHomeHeader(onNotifications: () -> Unit) {
    val p = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    val revision by com.kedevjimmy.pesatrack.planning.LocalNotificationInboxStore.revision.collectAsState()
    val unread = remember(context, revision) {
        com.kedevjimmy.pesatrack.planning.LocalNotificationInboxStore.list(context)
            .count { !it.read }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp)) {
        Row(Modifier.align(Alignment.CenterStart).padding(end = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.ic_pesatrack_home_mark), null,
                Modifier.size(32.dp), colorFilter = com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.markColorFilter())
            Text("PesaTrack", color = p.onBackground, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineSmall)
        }
        Box(Modifier.align(Alignment.CenterEnd).size(48.dp)
            .clickable(onClickLabel = if (unread > 0) "Notifications, $unread unread" else "Notifications",
                onClick = onNotifications),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.NotificationsNone, "Notifications", Modifier.size(26.dp), tint = p.onBackground)
            if (unread > 0) {
                Box(Modifier.align(Alignment.TopEnd).size(18.dp)
                    .background(p.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Text(if (unread > 9) "9+" else "$unread", color = p.onPrimary, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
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
    Row(
        modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)
    ) {
        Image(
            painterResource(R.drawable.ic_pesatrack_home_mark), contentDescription = null,
            colorFilter = com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.markColorFilter(),
            modifier = Modifier.size(PesaDesignTokens.compactWordmarkLogoSize)
                .clip(RoundedCornerShape(PesaDesignTokens.iconRadius))
        )
        Text(title, Modifier.weight(1f), color = palette.ink,
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        actions()
    }
}

@Composable
internal fun BrownHomeBottomBar(
    currentTab: MainTab,
    onSelected: (MainTab) -> Unit,
    onProfile: () -> Unit
) {
    val p = MaterialTheme.colorScheme
    Surface(color = p.surface, shadowElevation = 4.dp,
        shape = androidx.compose.ui.graphics.RectangleShape) {
        Column {
        HorizontalDivider(color = p.outlineVariant)
        Row(Modifier.fillMaxWidth().height(PesaDesignTokens.bottomBarHeight).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BrownNavTab(MainTab.HOME, currentTab, "Home", Icons.Rounded.Home,
                Modifier.weight(1f)) { onSelected(MainTab.HOME) }
            BrownNavTab(MainTab.ACTIVITY, currentTab, "Activity", Icons.Rounded.FormatListBulleted,
                Modifier.weight(1f)) { onSelected(MainTab.ACTIVITY) }
            BrownNavTab(MainTab.PLAN, currentTab, "Plan", Icons.Rounded.CalendarMonth,
                Modifier.weight(1f)) { onSelected(MainTab.PLAN) }
            BrownNavTab(MainTab.ACCOUNTS, currentTab, "Accounts", Icons.Rounded.AccountBalanceWallet,
                Modifier.weight(1f)) { onSelected(MainTab.ACCOUNTS) }
            BrownNavTab(MainTab.MORE, currentTab, "Profile", Icons.Rounded.Person,
                Modifier.weight(1f), onProfile)
        }
        }
    }
}

@Composable
private fun BrownNavTab(
    tab: MainTab,
    current: MainTab,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val selected = current == tab
    val view = androidx.compose.ui.platform.LocalView.current
    val p = MaterialTheme.colorScheme
    val indicator by androidx.compose.animation.animateColorAsState(
        if (selected) p.primaryContainer else Color.Transparent, label = "Selected tab")
    Column(modifier.fillMaxHeight().selectable(selected, role = Role.Tab, onClick = {
        if (!selected) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        onClick()
    }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Box(Modifier.width(56.dp).height(32.dp).clip(CircleShape)
            .background(indicator),
            contentAlignment = Alignment.Center) {
            val shown = if (selected) icon else when (tab) {
                MainTab.HOME -> Icons.Outlined.Home
                MainTab.ACTIVITY -> Icons.Outlined.FormatListBulleted
                MainTab.PLAN -> Icons.Outlined.CalendarMonth
                MainTab.ACCOUNTS -> Icons.Outlined.AccountBalanceWallet
                else -> Icons.Outlined.Person
            }
            Icon(shown, null, Modifier.size(24.dp),
                tint = if (selected) p.primary else p.onBackground)
        }
        Text(label, color = if (selected) p.primary else p.onBackground, fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}
