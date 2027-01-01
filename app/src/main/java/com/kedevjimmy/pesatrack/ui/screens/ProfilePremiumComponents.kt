package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.pesaSwitchColors

/** Every page inside Profile: the navy top with its own picture, then a plain list. */
@Composable
internal fun ProfilePage(
    title: String, padding: PaddingValues, back: () -> Unit, head: PlanPageHead = PlanPageHead("", "", ""),
    action: String? = null, onAction: () -> Unit = {}, actionEnabled: Boolean = true, state: LazyListState = rememberLazyListState(),
    barActions: @Composable RowScope.() -> Unit = {}, scene: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit
) = WavePage(title, head, padding, back, action, onAction, "profile-page", actionEnabled, barActions, scene = scene, state = state, content = content)

/** One line in a Profile list: a way to another page, a switch, or a fact when it has neither. */
internal data class ProfileItem(
    val icon: ImageVector?,
    val title: String,
    val line: String,
    val onClick: (() -> Unit)? = null,
    val value: String? = null,
    val good: Boolean = false,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val onToggle: ((Boolean) -> Unit)? = null
)

@Composable
internal fun ProfileRows(vararg items: ProfileItem) = Column {
    items.forEachIndexed { index, item ->
        ProfileRow(item)
        if (index != items.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ProfileRow(item: ProfileItem) {
    val scheme = MaterialTheme.colorScheme
    val large = planLargeText()
    val value = @Composable { item.value?.let { Text(it, color = if (item.good) planGood() else scheme.primary,
        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) } }
    Row(Modifier.fillMaxWidth()
        .then(item.touch())
        .heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        if (item.icon != null) RoundMark(item.icon)
        Column(Modifier.weight(1f)) {
            Text(item.title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (item.line.isNotEmpty()) Text(item.line, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (large) value()
        }
        when {
            item.checked != null -> Switch(item.checked, onCheckedChange = null, enabled = item.enabled, colors = pesaSwitchColors())
            item.value != null -> if (!large) value()
            item.onClick != null -> Icon(Icons.Rounded.ChevronRight, null, tint = scheme.onSurfaceVariant)
        }
    }
}

private fun ProfileItem.touch(): Modifier = when {
    checked != null -> Modifier.toggleable(checked, enabled, Role.Switch) { onToggle?.invoke(it) }
    onClick != null -> Modifier.clickable(enabled, role = Role.Button, onClick = onClick)
    else -> Modifier
}

/** A titled box of short rows: a name, what it is set to, and the way in. */
@Composable
internal fun ProfileGroup(title: String, vararg items: ProfileItem) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
    RowBox(*items)
}

/** The box of short rows on its own. */
@Composable
internal fun RowBox(vararg items: ProfileItem) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column {
            items.forEachIndexed { index, item ->
                GroupRow(item)
                if (index != items.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.onSurfaceVariant.copy(alpha = .2f))
            }
        }
    }
}

@Composable
private fun GroupRow(item: ProfileItem) {
    val scheme = MaterialTheme.colorScheme
    val large = planLargeText()
    val value = @Composable { item.value?.let { Text(it, color = if (item.good) planGood() else scheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) } }
    Row(Modifier.fillMaxWidth().then(item.touch()).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        if (item.icon != null) Icon(item.icon, null, Modifier.size(22.dp), tint = scheme.primary)
        Column(Modifier.weight(1f)) {
            Text(item.title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall)
            if (large) value()
        }
        if (!large) value()
        // The usual track is the colour of this box, so an off switch takes the page colour here.
        if (item.checked != null) Switch(item.checked, onCheckedChange = null, enabled = item.enabled, colors = pesaSwitchColors()
            .copy(uncheckedTrackColor = scheme.background, uncheckedBorderColor = scheme.onSurfaceVariant))
        else if (item.onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = scheme.onSurfaceVariant)
    }
}

@Composable
internal fun ProfileHint(message: String, icon: ImageVector = Icons.Rounded.Lock) = SoftCard {
    Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
    Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
}
