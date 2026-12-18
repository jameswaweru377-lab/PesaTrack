package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.ui.graphics.vector.ImageVector

import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.rules.SalaryDatePickerPolicy
import java.text.SimpleDateFormat
import java.util.Locale

internal fun salaryDisplayDate(epoch: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(epoch)

@Composable
internal fun SalaryAccountSelector(accounts: List<MoneyAccount>, selectedId: String,
    enabled: Boolean, onSelect: (String) -> Unit) {
    val selected = accounts.firstOrNull { it.id == selectedId }
    var expanded by remember(selectedId) { mutableStateOf(false) }
    if (accounts.size <= 3 || expanded || selected == null) {
        Text(stringResource(R.string.plan_account), style = MaterialTheme.typography.labelLarge)
        SalaryAccountGrid(accounts, selectedId, enabled) {
            onSelect(it)
            expanded = false
        }
    } else {
        OutlinedButton(enabled = enabled, onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("salary-account-$selectedId")
                .semantics { this.selected = true },
            shape = MaterialTheme.shapes.medium) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(stringResource(R.string.plan_account), style = MaterialTheme.typography.labelMedium)
                Text(selected.name, style = MaterialTheme.typography.bodyLarge)
            }
            Text(stringResource(R.string.plan_change))
        }
    }
}

@Composable
internal fun SalaryAccountGrid(accounts: List<MoneyAccount>, selectedId: String, enabled: Boolean, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val columns = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) 1 else 2
        accounts.chunked(columns).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { account ->
                    val selected = account.id == selectedId
                    Surface(
                        modifier = Modifier.weight(1f).testTag("salary-account-${account.id}")
                            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(account.id) }),
                        shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(Modifier.defaultMinSize(minHeight = 60.dp).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(account.name, style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                softWrap = true)
                        }
                    }
                }
                if (columns == 2 && pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SalaryReceiptDateButton(date: Long, enabled: Boolean, label: String = "Received on", allowFuture: Boolean = false, onDate: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget).testTag("salary-receipt-date"), shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
        contentPadding = PaddingValues(PesaDesignTokens.sectionGap)) {
        Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(salaryDisplayDate(date), style = MaterialTheme.typography.bodyLarge)
        }
        Text("Choose", style = MaterialTheme.typography.labelLarge)
    }
    if (open) {
        val today = remember { SalaryDatePickerPolicy.toPickerMillis(System.currentTimeMillis()) }
        val state = rememberDatePickerState(initialSelectedDateMillis = SalaryDatePickerPolicy.toPickerMillis(date),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = allowFuture || utcTimeMillis <= today
            })
        DatePickerDialog(onDismissRequest = { open = false },
            shape = RoundedCornerShape(PesaDesignTokens.heroRadius),
            confirmButton = { TextButton(enabled = state.selectedDateMillis != null, onClick = {
                state.selectedDateMillis?.let { onDate(SalaryDatePickerPolicy.toReceiptMillis(it)) }
                open = false
            }, modifier = Modifier.testTag("salary-date-confirm")) { Text("Use date") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }) {
            DatePicker(state = state, showModeToggle = false, title = { Text(if (allowFuture) "Due date" else "Receipt date", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
internal fun SalarySection(title: String, highlighted: Boolean = false,
    icon: ImageVector = if (highlighted) Icons.Rounded.Work else Icons.Rounded.ReceiptLong,
    content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(PesaDesignTokens.cardOutlineWidth,
            if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            SecondaryHeading(title, icon)
            val section = this
            SecondaryEditorTheme { content(section) }
        }
    }
}

