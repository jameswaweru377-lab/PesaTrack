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
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp)) {
        Row(Modifier.align(Alignment.CenterStart).padding(end = 96.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.ic_pesatrack_home_mark), null,
                Modifier.size(32.dp), colorFilter = com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.markColorFilter())
            Text("PesaTrack", color = p.onBackground, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineSmall)
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp)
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
        ProfileAvatarButton(onProfile)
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

/** v2 floating navigation: four tabs around a central add button (owner-approved 17 Dec 2026). */
@Composable
internal fun BrownHomeBottomBar(
    currentTab: MainTab,
    onSelected: (MainTab) -> Unit,
    onAdd: () -> Unit
) {
    val p = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .height(PesaDesignTokens.bottomBarHeight + 4.dp),
        shape = CircleShape,
        color = p.surface,
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, p.outlineVariant)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BrownNavTab(MainTab.HOME, currentTab, R.string.nav_home, Icons.Rounded.Home) { onSelected(MainTab.HOME) }
            BrownNavTab(MainTab.ACTIVITY, currentTab, R.string.nav_activity, Icons.Rounded.SwapVert) { onSelected(MainTab.ACTIVITY) }
            val addLabel = androidx.compose.ui.res.stringResource(R.string.nav_add)
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(p.onBackground)
                    .clickable(onClickLabel = addLabel, role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Add, addLabel, Modifier.size(26.dp), tint = p.background) }
            BrownNavTab(MainTab.PLAN, currentTab, R.string.nav_plan, Icons.Rounded.DonutLarge) { onSelected(MainTab.PLAN) }
            BrownNavTab(MainTab.ACCOUNTS, currentTab, R.string.nav_accounts, Icons.Rounded.AccountBalanceWallet) { onSelected(MainTab.ACCOUNTS) }
        }
    }
}

/** The selected tab is a lime pill with its label; the others show the icon only. */
@Composable
private fun BrownNavTab(
    tab: MainTab,
    current: MainTab,
    @androidx.annotation.StringRes label: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val selected = current == tab
    val view = androidx.compose.ui.platform.LocalView.current
    val p = MaterialTheme.colorScheme
    val text = androidx.compose.ui.res.stringResource(label)
    val pill = if (selected) PremiumVisualTokens.leaf else Color.Transparent
    Row(
        Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget).widthIn(min = PesaDesignTokens.minimumTouchTarget)
            .clip(CircleShape).background(pill)
            .selectable(selected, role = Role.Tab, onClick = {
                if (!selected) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            })
            .padding(horizontal = if (selected) 16.dp else 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        // Lime is light in both themes, so the selected content is always near-black.
        Icon(icon, if (selected) null else text, Modifier.size(22.dp),
            tint = if (selected) PremiumVisualTokens.darkCanvas else p.onSurfaceVariant)
        if (selected) {
            Text(text, color = PremiumVisualTokens.darkCanvas, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1)
        }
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
        Box(Modifier.size(40.dp).clip(CircleShape).background(PremiumVisualTokens.leaf), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Person, label, Modifier.size(22.dp), tint = PremiumVisualTokens.darkCanvas)
        }
    }
}
