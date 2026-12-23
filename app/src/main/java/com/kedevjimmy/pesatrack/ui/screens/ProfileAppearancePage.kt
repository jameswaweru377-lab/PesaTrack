package com.kedevjimmy.pesatrack.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode

/** The same house, by day or by night. */
@Composable
internal fun ProfileAppearancePage(padding: PaddingValues, back: () -> Unit, themeMode: ThemeMode, onThemeModeChange: (ThemeMode) -> Unit) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    ProfilePage(stringResource(R.string.pro_look), padding, back, PlanPageHead("", "", stringResource(R.string.look_line)),
        scene = { WaveScene(R.drawable.profile_day_night, wide = true) }) {
        item {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(Triple(ThemeMode.LIGHT, R.string.look_light, Icons.Rounded.WbSunny), Triple(ThemeMode.DARK, R.string.look_dark, Icons.Rounded.Bedtime),
                    Triple(ThemeMode.SYSTEM, R.string.look_phone, Icons.Rounded.PhoneAndroid)).forEach { (mode, name, icon) ->
                    val chosen = themeMode == mode
                    val scheme = MaterialTheme.colorScheme
                    Surface(Modifier.weight(1f).fillMaxHeight().selectable(chosen, role = Role.RadioButton) { onThemeModeChange(mode) },
                        shape = MaterialTheme.shapes.large, color = if (chosen) scheme.surfaceVariant else scheme.background,
                        border = BorderStroke(2.dp, if (chosen) scheme.primary else scheme.outlineVariant)) {
                        Column(Modifier.heightIn(min = 84.dp).padding(8.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                            Icon(icon, null, Modifier.size(24.dp), tint = if (chosen) scheme.primary else scheme.onSurfaceVariant)
                            Text(stringResource(name), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        item {
            ProfileRows(
                ProfileItem(Icons.Rounded.TextFields, stringResource(R.string.look_text), stringResource(R.string.look_text_line),
                    { refused = !openPhoneSetting(context, Intent(Settings.ACTION_DISPLAY_SETTINGS)) }),
                ProfileItem(Icons.Rounded.MotionPhotosOff, stringResource(R.string.look_still), stringResource(R.string.look_still_line),
                    { refused = !openPhoneSetting(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
            )
            if (refused) Text(stringResource(R.string.pro_setting_refused), color = MaterialTheme.colorScheme.error)
        }
        item { LightColorThemePicker() }
        item {
            PlanPageHeading(stringResource(R.string.look_home))
            HomeSectionPicker()
        }
    }
}
