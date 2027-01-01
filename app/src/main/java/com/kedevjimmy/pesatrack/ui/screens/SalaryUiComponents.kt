package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.domain.rules.SalaryDatePickerPolicy
import java.text.SimpleDateFormat
import java.util.Locale

internal fun salaryDisplayDate(epoch: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(epoch)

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
    if (open) SalaryDateDialog(date, allowFuture, { open = false }, onDate)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SalaryDateDialog(date: Long, allowFuture: Boolean, onClose: () -> Unit, onDate: (Long) -> Unit) {
    val today = remember { SalaryDatePickerPolicy.toPickerMillis(System.currentTimeMillis()) }
    val state = rememberDatePickerState(initialSelectedDateMillis = SalaryDatePickerPolicy.toPickerMillis(date),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = allowFuture || utcTimeMillis <= today
        })
    DatePickerDialog(onDismissRequest = onClose, shape = RoundedCornerShape(PesaDesignTokens.heroRadius),
        confirmButton = { TextButton(enabled = state.selectedDateMillis != null, onClick = {
            state.selectedDateMillis?.let { onDate(SalaryDatePickerPolicy.toReceiptMillis(it)) }
            onClose()
        }, modifier = Modifier.testTag("salary-date-confirm")) { Text("Use date") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }) {
        DatePicker(state = state, showModeToggle = false, title = { Text(if (allowFuture) "Due date" else "Receipt date", Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}
