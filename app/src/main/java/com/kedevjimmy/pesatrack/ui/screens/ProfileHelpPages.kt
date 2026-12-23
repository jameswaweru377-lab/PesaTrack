package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

internal enum class HelpTopic(val title: Int, val steps: Int) {
    MISSING(R.string.help_missing, R.array.help_missing_steps),
    BALANCE(R.string.help_balance, R.array.help_balance_steps),
    GROUP(R.string.help_group, R.array.help_group_steps),
    PIN(R.string.help_pin, R.array.help_pin_steps),
    PHONE(R.string.help_phone, R.array.help_phone_steps),
    STATEMENT(R.string.help_statement, R.array.help_statement_steps),
    PRIVATE(R.string.help_private, R.array.help_private_steps),
    DETAILS(R.string.help_details, R.array.help_details_steps)
}

/** The app checks the usual causes of a missing payment itself, then answers what people often ask. */
@Composable
internal fun HelpPage(padding: PaddingValues, back: () -> Unit, diagnostics: () -> Unit, onMoneyAccess: () -> Unit, onPrivacy: () -> Unit, onHistory: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf<HelpTopic?>(null) }
    val chosen = topic
    if (chosen != null) {
        BackHandler { topic = null }
        HelpAnswer(chosen, padding, { topic = null }, onMoneyAccess, onPrivacy)
        return
    }
    val returns = returnsToPage()
    val sms = remember(returns) { SmsAccessConsentStore.canRead(context) }
    val alerts = remember(returns) { bankAlertsAllowed(context) }
    ProfilePage(stringResource(R.string.pro_help), padding, back, scene = {
        Column(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.saying_ask), color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.saying_ask_meaning), color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.titleSmall)
        }
    }) {
        item {
            OutlinedTextField(query, { query = it.take(80) }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.help_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = MaterialTheme.shapes.medium)
        }
        if (query.isBlank()) item {
            SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.help_missing), Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    HelpCheck(1, R.string.help_check_sms, if (sms) R.string.help_checked else R.string.help_check_sms_off, sms, R.string.help_allow, onMoneyAccess)
                    HelpCheck(2, R.string.help_check_alerts, if (alerts) R.string.help_checked else R.string.help_check_alerts_off, alerts, R.string.help_allow, onMoneyAccess)
                    HelpCheck(3, R.string.help_check_older, R.string.help_check_older_line, false, R.string.help_choose, onHistory)
                    Text(stringResource(R.string.help_safe), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            val found = HelpTopic.entries.filter { entry ->
                query.isBlank() || (stringArrayResource(entry.steps).toList() + stringResource(entry.title)).any { it.contains(query.trim(), ignoreCase = true) }
            }
            PlanPageHeading(stringResource(if (query.isBlank()) R.string.help_often else R.string.help_found))
            if (found.isEmpty()) Text(stringResource(R.string.help_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else ProfileRows(*found.map { entry -> ProfileItem(null, stringResource(entry.title), "", { topic = entry }) }.toTypedArray())
        }
        item {
            ProfileRows(ProfileItem(Icons.Rounded.Build, stringResource(R.string.help_diagnostics), stringResource(R.string.help_diagnostics_line), diagnostics))
        }
    }
}

@Composable
private fun HelpCheck(number: Int, title: Int, line: Int, done: Boolean, action: Int, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val scheme = MaterialTheme.colorScheme
        Box(Modifier.size(34.dp).background(if (done) planGood() else scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = scheme.background)
            else Text(number.toString(), color = scheme.onPrimary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(line), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (!done && planLargeText()) TextButton(onClick) { Text(stringResource(action)) }
        }
        if (!done && !planLargeText()) TextButton(onClick) { Text(stringResource(action), fontWeight = FontWeight.Bold) }
    }

@Composable
private fun HelpAnswer(topic: HelpTopic, padding: PaddingValues, back: () -> Unit, onMoneyAccess: () -> Unit, onPrivacy: () -> Unit) {
    val steps = stringArrayResource(topic.steps)
    val action = when (topic) {
        HelpTopic.MISSING -> stringResource(R.string.help_open_messages) to onMoneyAccess
        HelpTopic.PRIVATE -> stringResource(R.string.help_open_privacy) to onPrivacy
        else -> null
    }
    ProfilePage(stringResource(topic.title), padding, back, action = action?.first, onAction = { action?.second?.invoke() }) {
        items(steps.size) { index ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Text((index + 1).toString(), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.ExtraBold)
                }
                Text(steps[index], Modifier.weight(1f).padding(top = 5.dp), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
