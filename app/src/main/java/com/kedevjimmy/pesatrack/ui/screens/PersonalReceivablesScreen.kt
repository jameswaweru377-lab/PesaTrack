package com.kedevjimmy.pesatrack.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.kedevjimmy.pesatrack.domain.receivables.SharedBillPolicy
import com.kedevjimmy.pesatrack.domain.receivables.ReceivableHistoryPolicy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.everyday.EverydayMoneyPolicy
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar

/** Transaction Details: user explicitly chooses if a payment was lent or a receipt repaid a loan. */
@Composable
internal fun PersonalReceivableTransactionAction(row: StoredTransaction, onChanged: () -> Unit,
    showCreateActions: Boolean = true, showSplitBill: Boolean = false) {
    if (row.direction !in setOf(MoneyDirection.EXPENSE.name, MoneyDirection.INCOME.name) ||
        row.relationType != null || row.reversalOfCode != null ||
        row.reviewState in setOf(ReviewState.EXCLUDED.name, ReviewState.NEEDS_REVIEW.name)) return
    val context = LocalContext.current
    val store = remember { PersonalReceivableStore(context) }
    val revision by LedgerUpdateBus.state.collectAsState()
    var people by remember { mutableStateOf<List<ReceivablePerson>>(emptyList()) }
    var current by remember(row.id) { mutableStateOf<ReceivableEvent?>(null) }
    var open by rememberSaveable(row.id) { mutableStateOf(false) }
    var sharedBill by rememberSaveable(row.id) { mutableStateOf(false) }
    var presentation by remember(row.id) { mutableStateOf<ReceivableActivityLink?>(null) }
    var hasCategorySplit by remember(row.id) { mutableStateOf(false) }
    var actionLoading by remember(row.id) { mutableStateOf(true) }
    var actionError by remember(row.id) { mutableStateOf(false) }
    var reviewHistory by remember(row.id) { mutableStateOf(false) }
    var reviewPersonId by remember(row.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(row.id, revision.revision) {
        actionLoading = true; actionError = false
        try {
            val result = withContext(Dispatchers.IO) {
                Triple(store.people(),store.eventForTransaction(row.id),
                    loadReceivableActivityLinks(context)[row.id] to EverydayMoneyStore(context).allocations(row.id).isNotEmpty())
            }
            people = result.first; current = result.second
            presentation = result.third.first; hasCategorySplit = result.third.second
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { actionError = true }
        finally { actionLoading = false }
    }
    if (actionLoading) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (actionError) {
        Text("Could not read the debt link. Close and reopen this payment to try again.",color = MaterialTheme.colorScheme.error)
    } else if (current == null) {
        SmartPaymentReviewHint(row)
        if (hasCategorySplit) {
            Text("This payment has a saved category split. Remove it using Edit saved category split before recording a loan or shared bill.",
                style = MaterialTheme.typography.bodySmall)
        } else {
            if (showCreateActions) {
                OutlinedButton(onClick = { sharedBill = false; open = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("record-money-lent")) {
                    Text(if (row.direction == MoneyDirection.EXPENSE.name) "Money lent" else "Received debt repayment")
                }
            }
            if (row.direction == MoneyDirection.EXPENSE.name && (showCreateActions || showSplitBill)) {
                if (showSplitBill) {
                    PreviewPrimaryButton("Split bill", { sharedBill = true; open = true },
                        Modifier.fillMaxWidth().testTag("record-shared-bill"))
                } else {
                    OutlinedButton(onClick = { sharedBill = true; open = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("record-shared-bill")) {
                        Text("Shared bill")
                    }
                }
            }
        }
    } else {
        PesaCard {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(presentation?.description ?: "Personal debt record",fontWeight = FontWeight.SemiBold)
                presentation?.billSummary?.let { Text(it,style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { reviewPersonId = current!!.personId; reviewHistory = true }) {
                    Text("Review this person's history")
                }
                Text("Edit or remove this link from Accounts → Debts → Owed to me.",
                    style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (reviewHistory) {
        LaunchedEffect(row.id) {
            try { reviewPersonId = withContext(Dispatchers.IO) { store.eventForTransaction(row.id)?.personId } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { reviewHistory = false }
        }
        if (reviewPersonId != null) ReceivableHistoryReview(reviewPersonId,row.counterparty.orEmpty(),row.counterpartyPhone,
            onDismiss = { reviewHistory = false },
            onSaved = { reviewHistory = false; onChanged() })
    }
    if (open) ReceivableEntryDialog(
        people = people, initialPersonId = null,
        kind = if (row.direction == MoneyDirection.EXPENSE.name) PersonalReceivableStore.LENT else PersonalReceivableStore.REPAID,
        linkedTransaction = row, sharedBill = sharedBill,
        onDismiss = { open = false },
        onSaved = {
            open = false; onChanged()
            reviewPersonId = null; reviewHistory = true
        }
    )
}

@Composable
internal fun ReceivableEntryDialog(
    people: List<ReceivablePerson>,
    initialPersonId: String?,
    kind: String,
    linkedTransaction: StoredTransaction?,
    sharedBill: Boolean = false,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val store = remember { PersonalReceivableStore(context) }
    val scope = rememberCoroutineScope()
    var selectedId by remember(initialPersonId, linkedTransaction?.id) {
        val sourcePhone = if (sharedBill) null else ReceivableHistoryPolicy.normalizedPhone(linkedTransaction?.counterpartyPhone)
        val matches = if (sourcePhone == null) emptyList() else people.filter {
            ReceivableHistoryPolicy.normalizedPhone(it.phone) == sourcePhone
        }
        mutableStateOf(initialPersonId ?: matches.singleOrNull()?.id)
    }
    var name by remember(linkedTransaction?.id) {
        mutableStateOf(if (sharedBill) "" else linkedTransaction?.counterparty.orEmpty())
    }
    var phone by remember(linkedTransaction?.id) {
        mutableStateOf(if (sharedBill) "" else linkedTransaction?.counterpartyPhone.orEmpty())
    }
    var amount by remember(linkedTransaction?.id) {
        mutableStateOf(if (sharedBill) "" else linkedTransaction?.amountMinor?.let { java.math.BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty())
    }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableLongStateOf(linkedTransaction?.occurredAtEpochMs ?: System.currentTimeMillis()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val existing = people.firstOrNull { it.id == selectedId }
    val money = EverydayMoneyPolicy.money(amount)
    val valid = money != null && money > 0L &&
        (linkedTransaction == null || money <= linkedTransaction.amountMinor) &&
        (!sharedBill || (linkedTransaction != null && SharedBillPolicy.validAmount(linkedTransaction.amountMinor,money))) &&
        (existing != null || name.trim().length >= 2)
    val preview = transactionPreviewColors()
    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = usePlatformBillWidth(sharedBill)
        ),
        modifier = if (sharedBill) Modifier.imePadding().padding(horizontal = 16.dp)
            .widthIn(max = 560.dp).fillMaxWidth() else Modifier,
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = if (sharedBill) preview.canvas else AlertDialogDefaults.containerColor,
        titleContentColor = if (sharedBill) preview.ink else AlertDialogDefaults.titleContentColor,
        textContentColor = if (sharedBill) preview.ink else AlertDialogDefaults.textContentColor,
        title = { Text(if (sharedBill) "Split bill" else if (kind == PersonalReceivableStore.LENT) "Record money lent" else "Record repayment") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sharedBill && linkedTransaction != null) PreviewBillSummary(linkedTransaction)
                Text(if (sharedBill)
                    "Choose who shared this bill and enter their share. The payment recipient is the merchant, so no person is selected automatically."
                else if (linkedTransaction == null)
                    "This is a manual debt record, not a new bank or M-Pesa transaction."
                else if (kind == PersonalReceivableStore.LENT)
                    "Record the full payment as money lent. For part of a bill, choose Shared bill instead."
                else "Link some or all of this receipt to a repayment. The original wallet movement remains unchanged.",
                    style = MaterialTheme.typography.bodySmall)
                if (sharedBill) {
                    SharedBillPersonFields(people,selectedId,existing?.name ?: name,existing?.phone ?: phone,busy,
                        onExisting = { person -> selectedId = person?.id; name = person?.name.orEmpty(); phone = person?.phone.orEmpty() },
                        onName = { name = it; phone = "" },onPhone = { phone = it },
                        onIdentity = { fullName,number ->
                            val normalized = ReceivableHistoryPolicy.normalizedPhone(number)
                            val matches = people.filter { normalized != null &&
                                ReceivableHistoryPolicy.normalizedPhone(it.phone) == normalized &&
                                ReceivableHistoryPolicy.normalizedName(it.name) == ReceivableHistoryPolicy.normalizedName(fullName) }
                            selectedId = matches.singleOrNull()?.id
                            name = fullName; phone = number.orEmpty()
                        })
                }
                if (!sharedBill && people.isNotEmpty()) {
                    Text("Choose an existing person", style = MaterialTheme.typography.labelLarge)
                    people.forEach { person ->
                        Row(Modifier.fillMaxWidth().clickable { selectedId = person.id },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedId == person.id, onClick = { selectedId = person.id })
                            Text(person.name + (person.phone?.let { " • " + it } ?: ""))
                        }
                    }
                    TextButton(onClick = { selectedId = null }) { Text("Different person / new person") }
                }
                if (!sharedBill && existing == null) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true,
                        label = { Text("Person's name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, singleLine = true,
                        label = { Text("M-Pesa phone (optional)") }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = amount, onValueChange = { amount = it }, singleLine = true,
                    readOnly = linkedTransaction != null && kind == PersonalReceivableStore.LENT && !sharedBill,
                    enabled = !busy,label = { Text(if (sharedBill) "Their share in KES" else "Amount in KES") },
                    modifier = Modifier.fillMaxWidth().testTag("receivable-entry-amount"))
                if (sharedBill && linkedTransaction != null) {
                    Text("Bill: " + receivableMoney(linkedTransaction.amountMinor) + " · " +
                        CategoryStore.get(context).labelFor(linkedTransaction.category),style = MaterialTheme.typography.bodySmall)
                    if (money != null && SharedBillPolicy.validAmount(linkedTransaction.amountMinor,money)) {
                        Surface(color = preview.sage, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                PreviewFact("Their share", receivableMoney(money))
                                PreviewFact("Your share", receivableMoney(SharedBillPolicy.ownShare(linkedTransaction.amountMinor,money)))
                                Text("Fees stay separate", color = preview.muted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else if (amount.isNotBlank()) Text("Enter a share greater than zero and less than the bill.",
                        color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodySmall)
                }
                if (linkedTransaction == null) {
                    TextButton(onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = date }
                        DatePickerDialog(context,
                            { _, year, month, day ->
                                val chosen = Calendar.getInstance().apply {
                                    set(year, month, day, 12, 0, 0); set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                                date = chosen
                            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
                        ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                    }) {
                        Text("Date: " + SimpleDateFormat("d MMM yyyy", locale).format(date))
                    }
                }
                OutlinedTextField(value = note, onValueChange = { if (it.length <= 250) note = it },
                    label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
                if (kind == PersonalReceivableStore.REPAID && existing != null)
                    Text("Outstanding: " + (existing.outstandingMinor?.let(::receivableMoney) ?: "Balance unavailable"),
                        style = MaterialTheme.typography.bodySmall)
                if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = if (sharedBill) preview.action else MaterialTheme.colorScheme.primary),
                onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            store.record(
                                personId = selectedId,
                                name = existing?.name ?: name,
                                phone = existing?.phone ?: phone,
                                kind = kind,
                                amountMinor = money ?: throw IllegalArgumentException("Invalid amount."),
                                occurredAt = date,
                                transactionId = linkedTransaction?.id,
                                memo = note,sharedBill = sharedBill,expectedTransaction = linkedTransaction
                            )
                        }
                        onSaved()
                    } catch (cancelled: CancellationException) { throw cancelled
                    } catch (failure: Exception) { error = com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(failure, "Could not save this record.") }
                    finally { busy = false }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}

internal fun receivableMoney(minor: Long): String = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(minor)

internal fun usePlatformBillWidth(sharedBill: Boolean): Boolean = !sharedBill
