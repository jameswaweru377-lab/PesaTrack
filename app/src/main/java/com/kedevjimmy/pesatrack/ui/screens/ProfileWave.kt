package com.kedevjimmy.pesatrack.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

private const val SCENE_WIDTH = 390
private const val SCENE_HEIGHT = 126

/** A picture on the navy header, drawn [SCENE_WIDTH] wide. The ground runs on past it on wider screens. Decoration only. */
@Composable
internal fun WaveScene(art: Int, groundFrom: Int = 112, wide: Boolean = false, overlay: @Composable BoxScope.() -> Unit = {}) =
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        val scale = (maxWidth / SCENE_WIDTH.dp).coerceAtMost(1f)
        Box(Modifier.fillMaxWidth().height(SCENE_HEIGHT.dp * scale).drawBehind {
            val ground = groundFrom.dp.toPx() * scale
            drawRect(PesaDesignTokens.streetGround, Offset(0f, ground), Size(size.width, size.height - ground))
        }) {
            Image(painterResource(art), null, if (wide) Modifier.fillMaxSize() else Modifier.align(Alignment.TopCenter)
                .width(SCENE_WIDTH.dp * scale), Alignment.TopCenter, if (wide) ContentScale.FillBounds else ContentScale.FillWidth)
            overlay()
        }
    }

/** The jogoo's cry, drawn at one size like the picture it sits on. */
@Composable
internal fun BoxScope.JogooSays() {
    val size = with(LocalDensity.current) { 13.dp.toSp() }
    Surface(Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 16.dp), color = PesaDesignTokens.waveOnHeader,
        shape = MaterialTheme.shapes.small) {
        Text(stringResource(R.string.pro_crow), Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = PesaDesignTokens.waveHeader,
            fontSize = size, lineHeight = size, fontWeight = FontWeight.ExtraBold)
    }
}

/** A soft card that says one thing. */
@Composable
internal fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Row((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(PesaDesignTokens.cardContentPadding),
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap), verticalAlignment = Alignment.CenterVertically, content = content)
    }

@Composable
internal fun RowScope.CardWords(title: String, line: String? = null) = Column(Modifier.weight(1f)) {
    Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    if (line != null) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun RoundMark(icon: androidx.compose.ui.graphics.vector.ImageVector, good: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(PesaDesignTokens.iconBubble).background(if (good) planGood() else scheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (good) scheme.background else scheme.primary)
    }
}

/** Asks for the phone's notification permission, only when a reminder is switched on and it is still missing. */
@Composable
internal fun rememberAlertPermission(onAnswer: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer() }
    return {
        if (Build.VERSION.SDK_INT >= 33 && !NotificationManagerCompat.from(context).areNotificationsEnabled())
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

/** The eye that hides or shows amounts on this and every other page. */
@Composable
internal fun HideAmountsButton() {
    var hidden by balanceMaskState()
    IconButton({ hidden = !hidden }) { Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
        stringResource(if (hidden) R.string.plan_show_amounts else R.string.plan_hide_amounts), tint = PesaDesignTokens.waveOnHeader) }
}

@Composable
internal fun ShowAmountsButton() {
    var hidden by balanceMaskState()
    TextButton({ hidden = false }) { Text(stringResource(R.string.plan_show_amounts)) }
}
