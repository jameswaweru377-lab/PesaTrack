package com.kedevjimmy.pesatrack.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

@Composable
internal fun SageBalanceCard(
    title: String, amount: String, caption: String, @DrawableRes artwork: Int,
    hidden: Boolean, onToggle: () -> Unit, onBreakdown: (() -> Unit)? = null
) {
    val deep = PremiumVisualTokens.forestDeep
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = deep, contentColor = Color.White) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize()) {
                Image(painterResource(artwork), contentDescription = null,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.58f),
                    contentScale = ContentScale.Crop, alpha = .32f,
                    colorFilter = ColorFilter.tint(PremiumVisualTokens.sand, BlendMode.Modulate))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                    0f to deep, .43f to deep, 1f to deep.copy(alpha = .24f))))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Medium)
                    IconButton(onClick = onToggle) {
                        Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            if (hidden) "Show balances" else "Hide balances")
                    }
                }
                Text(if (hidden) "••••••" else amount, style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold)
                Text(caption, style = MaterialTheme.typography.bodySmall)
                if (onBreakdown != null) TextButton(onClick = onBreakdown,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
                    Text("See breakdown  ›", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
