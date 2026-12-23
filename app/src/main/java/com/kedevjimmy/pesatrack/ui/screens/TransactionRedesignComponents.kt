package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.material.icons.rounded.Groups
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import androidx.compose.foundation.selection.selectableGroup
import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.PesaCategory
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


internal fun canMakePersonalDebtLink(
    direction: String,
    relationType: String?,
    reversalCode: String?,
    reviewState: String
): Boolean =
    direction == MoneyDirection.EXPENSE.name &&
        relationType == null &&
        reversalCode == null &&
        reviewState != ReviewState.EXCLUDED.name &&
        reviewState != ReviewState.NEEDS_REVIEW.name

internal fun canMakePersonalDebtLink(item: StoredTransaction): Boolean =
    canMakePersonalDebtLink(
        item.direction, item.relationType, item.reversalOfCode, item.reviewState
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionCategoryChooser(
    item: StoredTransaction,
    initialCategoryId: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit,
    onMoneyLent: () -> Unit,
    onSharedBill: () -> Unit,
    onCorrection: (TransactionCorrectionAction) -> Unit = {},
    allowCorrections: Boolean = false,
    allowSpecial: Boolean = true
) {
    val context = LocalContext.current
    val categoryStore = remember { CategoryStore.get(context) }
    val scope = rememberCoroutineScope()
    var categories by remember(item.id) { mutableStateOf<List<PesaCategory>>(emptyList()) }
    var categoryRead by remember(item.id) { mutableStateOf<DetailRead<List<PesaCategory>>>(DetailRead.Loading) }
    var retry by remember(item.id) { mutableStateOf(0) }
    LaunchedEffect(item.id, retry) {
        categoryRead = DetailRead.Loading
        categoryRead = readDetail { categoryStore.activityCategories() }
        categories = (categoryRead as? DetailRead.Ready)?.value.orEmpty()
    }
    var selectedId by remember(item.id) { mutableStateOf(initialCategoryId) }
    var query by remember(item.id) { mutableStateOf("") }
    var onlyThis by remember(item.id) { mutableStateOf(false) }
    var addingCategory by remember(item.id) { mutableStateOf(false) }
    var newCategoryName by remember(item.id) { mutableStateOf("") }
    var customError by remember(item.id) { mutableStateOf<String?>(null) }
    val scheme = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val matching = categories.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
    val canDebtLink = allowSpecial && canMakePersonalDebtLink(item)
    val canOwnTransfer = allowCorrections && item.relationType == null &&
        item.direction != MoneyDirection.TRANSFER.name &&
        item.reviewState != ReviewState.EXCLUDED.name
    if (addingCategory) {
        AlertDialog(
            onDismissRequest = { addingCategory = false },
            title = { Text("Add category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This category will also be available in your budgets.",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(newCategoryName, { newCategoryName = it },
                        label = { Text("Category name") }, singleLine = true)
                    customError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val added = withContext(Dispatchers.IO) { categoryStore.addCustom(newCategoryName) }
                            selectedId = added.id
                            customError = null
                            addingCategory = false
                            retry++
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { customError = "Choose a valid, unique category name." }
                    }
                }) { Text("Add category") }
            },
            dismissButton = {
                TextButton(onClick = { addingCategory = false }) { Text("Cancel") }
            }
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = scheme.background) {
        val side = PesaDesignTokens.screenHorizontalPadding
        Column(Modifier.fillMaxWidth().fillMaxHeight(.91f)) {
            Column(Modifier.padding(horizontal = side)) {
                PlanPageHeading(stringResource(R.string.det_group_title)) { TextButton(onDismiss) { Text(stringResource(R.string.review_cancel)) } }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
                    label = { Text(stringResource(R.string.det_group_search)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
            }
            LazyColumn(Modifier.weight(1f).testTag("category-selection-list"), contentPadding = PaddingValues(horizontal = side, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Box(Modifier.selectableGroup()) {
                        ReviewTileGrid(matching.size, if (planLargeText()) 2 else 3) { index, tile ->
                            val group = matching[index]
                            GroupTile(group.label, categoryIconVisual(group.label).icon, categoryTint(group.label), selectedId == group.id, !busy, tile) { selectedId = group.id }
                        }
                    }
                }
                if (categoryRead == DetailRead.Loading) item { Text(stringResource(R.string.det_group_loading), color = scheme.onSurfaceVariant) }
                if (categoryRead == DetailRead.Failure) item {
                    Text(stringResource(R.string.det_group_failed), color = scheme.onSurfaceVariant)
                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.det_retry)) }
                }
                if (categoryRead is DetailRead.Ready && matching.isEmpty()) item { Text(stringResource(R.string.det_group_none), color = scheme.onSurfaceVariant) }
                item { SoftButton(stringResource(R.string.det_group_add), Modifier.fillMaxWidth()) { addingCategory = true } }
                // These are not groups: they change how the payment is counted, and each asks before it saves.
                if (query.isBlank()) item {
                    val others = buildList {
                        if (canDebtLink) {
                            add(ProfileItem(Icons.Rounded.VolunteerActivism, stringResource(R.string.det_lent), "", onMoneyLent, enabled = !busy))
                            add(ProfileItem(Icons.Rounded.Groups, stringResource(R.string.det_split), "", onSharedBill, enabled = !busy))
                        }
                        if (canOwnTransfer) add(ProfileItem(Icons.Rounded.SwapHoriz, stringResource(if (item.direction == MoneyDirection.INCOME.name) R.string.det_own_in else R.string.det_own_out), "",
                            { onCorrection(TransactionCorrectionAction.MARK_OWN_TRANSFER) }, enabled = !busy))
                        if (allowCorrections && item.counterparty.isNullOrBlank() && !item.evidenceLabel.isNullOrBlank())
                            add(ProfileItem(Icons.Rounded.CheckCircle, stringResource(R.string.det_use_name), "", { onCorrection(TransactionCorrectionAction.ACCEPT_IDENTITY) }, enabled = !busy))
                        if (allowCorrections && item.relationType == TransactionStore.RELATION_REFUND)
                            add(ProfileItem(Icons.Rounded.LinkOff, stringResource(R.string.det_not_refund), "", { onCorrection(TransactionCorrectionAction.REMOVE_REFUND_LINK) }, enabled = !busy))
                        if (allowCorrections && item.reviewState != ReviewState.EXCLUDED.name)
                            add(ProfileItem(Icons.Rounded.Block, stringResource(if (item.direction == MoneyDirection.INCOME.name) R.string.det_not_mine else R.string.det_not_spending),
                                stringResource(R.string.det_not_spending_line), { onCorrection(TransactionCorrectionAction.EXCLUDE_ENTRY) }, enabled = !busy))
                    }
                    if (others.isNotEmpty()) Column {
                        PlanPageHeading(stringResource(R.string.det_wrong))
                        ProfileRows(*others.toTypedArray())
                    }
                }
            }
            Column(Modifier.padding(horizontal = side).padding(bottom = 16.dp)) {
                ProfileRows(ProfileItem(null, stringResource(R.string.det_only_this), stringResource(R.string.det_only_this_line), checked = onlyThis, onToggle = { onlyThis = it }))
                Button({ onSave(selectedId, !onlyThis) }, Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = MaterialTheme.shapes.medium,
                    enabled = !busy && categories.any { it.id == selectedId }) {
                    Text(categories.firstOrNull { it.id == selectedId }?.let { stringResource(R.string.det_save_as, it.label) } ?: stringResource(R.string.det_group_save), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
