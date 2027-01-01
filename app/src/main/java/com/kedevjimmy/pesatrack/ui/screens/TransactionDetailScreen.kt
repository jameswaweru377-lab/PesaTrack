package com.kedevjimmy.pesatrack.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.RememberCategoryRepository
import com.kedevjimmy.pesatrack.data.local.RuleStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionAnnotation
import com.kedevjimmy.pesatrack.data.local.TransactionAnnotationStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningAction
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningCorrectionAction
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningPolicy
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceReader
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceResult
import com.kedevjimmy.pesatrack.ui.theme.CategoryIconPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TransactionDetailScreen(
    scaffoldPadding: PaddingValues,
    transactionId: Long,
    onBack: () -> Unit,
    onTransactionClick: (Long) -> Unit = {},
    onAccountClick: (String) -> Unit = {}
) {
    val mask = balanceMaskState()
    if (mask.value) {
        WavePage(stringResource(R.string.det_payment), PlanPageHead(stringResource(R.string.det_hidden_label), PLAN_MASK, ""), scaffoldPadding,
            onBack, null, {}, "transaction-details-list", barActions = { HideAmountsButton() }) {
            item { ProfileHint(stringResource(R.string.det_hidden)) }
        }
        return
    }
    val context = LocalContext.current
    val store = remember { TransactionStore.get(context) }
    val learningRepository = remember { RememberCategoryRepository(context) }
    val categoryDecisions = remember { TransactionCategoryDecisions(context) }
    val scope = rememberCoroutineScope()
    var learningBusy by remember(transactionId) { mutableStateOf(false) }
    var learningError by remember(transactionId) { mutableStateOf<String?>(null) }
    val ruleStore = remember { RuleStore.get(context) }
    val categoryStore = remember { CategoryStore.get(context) }
    val ledgerUpdateState by LedgerUpdateBus.state.collectAsState()
    val annotationStore =
        remember {
            TransactionAnnotationStore.get(context)
        }
    var reload by remember(transactionId) { mutableStateOf(0) }
    fun refresh() { reload++ }
    var detailRead by remember(transactionId) {
        mutableStateOf<DetailRead<TransactionDetailSnapshot>>(DetailRead.Loading)
    }
    LaunchedEffect(transactionId, ledgerUpdateState.revision, reload) {
        // Keep showing what is there while it is read again, so a saved answer does not throw the page away.
        if (detailRead !is DetailRead.Ready) detailRead = DetailRead.Loading
        detailRead = readDetail { transactionDetailSnapshot(context, transactionId) }
    }
    val detail = (detailRead as? DetailRead.Ready)?.value
    val annotation = detail?.annotation ?: TransactionAnnotation()
    val transaction = detail?.row
    val confirmedTransfer = detail?.confirmedTransfer == true
    var showAnnotationDialog by remember(transactionId) {
        mutableStateOf(false)
    }
    val receiptPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                            annotationStore.saveReceipt(transactionId, uri.toString())
                        }
                        refresh()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { learningError = "Could not save the receipt. Please retry." }
                }
            }
        }
    var debtCategoryOpen by remember(transactionId) { mutableStateOf(false) }
    val receivablePeople = detail?.people.orEmpty()
    val receivableLinks = detail?.receivableLinks.orEmpty()
    var pendingCategoryId by remember(transactionId) {
        mutableStateOf<String?>(null)
    }
    var matches by remember(transactionId) {
        mutableStateOf(RememberCategoryRepository.MatchingPreview(0, 0))
    }
    var learnedMessage by remember(transactionId) {
        mutableStateOf<String?>(null)
    }
    val learningSuggestion = detail?.suggestion
    suspend fun classifyOnly(
        current: StoredTransaction,
        categoryId: String
    ) {
        val correctionAction = withContext(Dispatchers.IO) { categoryDecisions.classifyOnly(current, categoryId) }
        if (correctionAction != null) {
            learnedMessage =
                when (correctionAction) {
                    PersonalLearningCorrectionAction
                        .UPDATE_PREFERENCE ->
                        "Correction saved. PesaTrack updated what it learned for this identity."

                    PersonalLearningCorrectionAction
                        .FORGET_PREFERENCE ->
                        "Correction saved. The old learned category was removed for this identity."
                }
        }
        refresh()
    }

    fun applyCategory(categoryId: String) {
        val current = transaction ?: return
        if (learningBusy) return
        val canonicalId = categoryStore.canonicalId(categoryId)
        learningBusy = true
        learningError = null
        scope.launch {
            try {
                val (canRemember, count) = withContext(Dispatchers.IO) {
                    val direction = categoryStore.directionFor(canonicalId, MoneyDirection.EXPENSE)
                    val allowed = offersCategoryMemory(current, canonicalId, direction)
                    allowed to if (allowed) learningRepository.matchingPreview(current, canonicalId)
                        else RememberCategoryRepository.MatchingPreview(0, 0)
                }
                if (canRemember) {
                    // Explicit choice also matters when zero history matches:
                    // it teaches future PDFs rather than silently changing one row.
                    matches = count
                    pendingCategoryId = canonicalId
                } else {
                    classifyOnly(current, canonicalId)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                learningError = com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(failure, "Could not update this category. Please try again.")
            } finally { learningBusy = false }
        }
    }

    var showCategoryPicker by remember(transactionId) { mutableStateOf(false) }
    var pendingCorrection by remember(transactionId) {
        mutableStateOf<TransactionCorrectionAction?>(null)
    }
    var correctionBusy by remember(transactionId) { mutableStateOf(false) }
    var correctionError by remember(transactionId) { mutableStateOf<String?>(null) }
    var correctionResult by remember(transactionId) { mutableStateOf<String?>(null) }
    var sharedBillCategory by remember(transactionId) { mutableStateOf(false) }
    var messageEvidence by remember(transactionId) { mutableStateOf<TransactionMessageEvidenceResult?>(null) }
    var evidenceRefresh by remember(transactionId) { mutableStateOf(0) }
    val current = transaction
    LaunchedEffect(current?.id, current?.transactionCode, current?.amountMinor, evidenceRefresh) {
        if (current != null) {
            messageEvidence = null
            messageEvidence = try {
                withContext(Dispatchers.IO) {
                    TransactionMessageEvidenceReader(context.applicationContext).read(current)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { TransactionMessageEvidenceResult(unavailableReason = null) }
        }
    }
    if (current != null && pendingCorrection != null) {
        val selectedAction = pendingCorrection!!
        val prompt = transactionCorrectionPrompt(selectedAction)
        val ownMoneySource = rememberOwnMoneySource(
            current.takeIf { selectedAction == TransactionCorrectionAction.MARK_OWN_TRANSFER })
        AlertDialog(
            onDismissRequest = { if (!correctionBusy) pendingCorrection = null },
            title = { Text(prompt.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(prompt.explanation)
                    OwnMoneySourceChoice(ownMoneySource, correctionBusy)
                    Text(
                        "Current entry: " + formatTransactionDetailMoney(current.amountMinor),
                        modifier = Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.labelMedium
                    )
                    correctionError?.let {
                        Text(
                            it,
                            modifier = Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !correctionBusy,
                    onClick = { pendingCorrection = null; correctionError = null }
                ) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    enabled = !correctionBusy && ownMoneySource.ready,
                    onClick = {
                        correctionBusy = true
                        correctionError = null
                        scope.launch {
                            try {
                                val applied = withContext(Dispatchers.IO) {
                                    val latest = store.getById(current.id)
                                    when {
                                        latest == null -> false
                                        selectedAction == TransactionCorrectionAction.ACCEPT_IDENTITY ->
                                            latest.counterparty.isNullOrBlank() &&
                                                !latest.evidenceLabel.isNullOrBlank() &&
                                                store.acceptEvidenceIdentity(latest.id)
                                        selectedAction == TransactionCorrectionAction.REMOVE_REFUND_LINK ->
                                            latest.relationType == TransactionStore.RELATION_REFUND &&
                                                store.unlinkRefund(latest.id)
                                        selectedAction == TransactionCorrectionAction.MARK_OWN_TRANSFER ->
                                            categoryDecisions.markOwnTransfer(latest.id, ownMoneySource.accountId)
                                        selectedAction == TransactionCorrectionAction.EXCLUDE_ENTRY ->
                                            if (latest.reviewState == ReviewState.EXCLUDED.name) false
                                            else {
                                                store.excludeFromBudget(latest.id)
                                                LedgerUpdateBus.notifyChanged()
                                                true
                                            }
                                        else -> false
                                    }
                                }
                                if (applied) {
                                    pendingCorrection = null
                                    correctionResult = "Correction saved. Review the updated transaction and totals."
                                    refresh()
                                } else {
                                    correctionError = "This correction no longer applies. Refresh and review the current entry."
                                }
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                correctionError = "Couldn't save this correction. Your entry is unchanged."
                            } finally {
                                correctionBusy = false
                            }
                        }
                    }
                ) { Text(if (correctionBusy) "Saving…" else prompt.confirmLabel) }
            }
        )
    }

    fun openPersonalLedger(shared: Boolean) {
        val selected = transaction ?: return
        showCategoryPicker = false
        if (!canMakePersonalDebtLink(selected)) {
            learningError = "This money movement cannot be recorded as a personal loan or shared bill."
            return
        }
        scope.launch {
            try {
                val eligible = withContext(Dispatchers.IO) {
                    val splits = com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore(context)
                        .allocations(selected.id)
                    val existing = com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore(context)
                        .eventForTransaction(selected.id)
                    splits.isEmpty() && existing == null
                }
                if (eligible) {
                    sharedBillCategory = shared
                    debtCategoryOpen = true
                } else {
                    learningError = "This payment already has a saved category split or lending link. Review that record before changing it."
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                learningError = "Could not check existing split or lending history. Nothing was changed."
            }
        }
    }
    fun saveGroup(id: String, rememberSimilar: Boolean) {
        val selected = transaction ?: return
        showCategoryPicker = false
        if (rememberSimilar) { applyCategory(id); return }
        learningBusy = true
        scope.launch {
            try { classifyOnly(selected, id) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { learningError = "Could not save this category." }
            finally { learningBusy = false }
        }
    }
    if (showCategoryPicker && current != null) {
        TransactionCategoryChooser(
            item = current,
            initialCategoryId = categoryStore.canonicalId(current.category),
            busy = learningBusy,
            onDismiss = { showCategoryPicker = false },
            onSave = ::saveGroup,
            onMoneyLent = { openPersonalLedger(shared = false) },
            onSharedBill = { openPersonalLedger(shared = true) },
            onCorrection = { action ->
                showCategoryPicker = false
                correctionError = null
                pendingCorrection = action
            },
            allowCorrections = !confirmedTransfer,
            allowSpecial = receivableLinks[current.id] == null
        )
    }
    if (debtCategoryOpen && current != null) ReceivableEntryDialog(
        people = receivablePeople,
        initialPersonId = null,
        kind = if (current.direction == "EXPENSE") "LENT" else "REPAID",
        linkedTransaction = current,
        sharedBill = sharedBillCategory,
        onDismiss = { debtCategoryOpen = false },
        onSaved = { debtCategoryOpen = false; refresh() }
    )
    val appliedRule = detail?.appliedRule
    val linkedRefundOriginal = detail?.linkedRefund
    if (current != null && pendingCategoryId != null) {
        val categoryId = pendingCategoryId ?: return
        CategoryMemoryDialog(
            preview = matches,
            category = detail?.categoryLabel(categoryId) ?: pretty(categoryId),
            recipient = current.counterparty ?: current.counterpartyPhone.orEmpty(),
            error = learningError,
            busy = learningBusy,
            onDismiss = { pendingCategoryId = null },
            onOnlyThis = {
                learningBusy = true
                scope.launch {
                    try {
                        classifyOnly(current, categoryId)
                        pendingCategoryId = null
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        learningError = com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(failure, "Could not save. Please try again.")
                    } finally { learningBusy = false }
                }
            },
            onRememberBoth = {
                learningBusy = true
                learningError = null
                scope.launch {
                    try {
                        val changed = withContext(Dispatchers.IO) { learningRepository.remember(current.id, categoryId) }
                        learnedMessage = "Remembered in Activity and Statements • " +
                            "$changed other Activity entries updated. " +
                            "${matches.reportStatementMatches} eligible report-visible " +
                            "Statement entries will use this category. Other saved PDF " +
                            "records remain independent and are never duplicated in totals."
                        pendingCategoryId = null
                        refresh()
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        learningError = com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(failure, "Could not save. Please try again.")
                    } finally { learningBusy = false }
                }
            }
        )
    }

    if (current != null && showAnnotationDialog) {
        TransactionReceiptPreview(
            item = current,
            annotation = annotation,
            onDismiss = {
                showAnnotationDialog = false
            },
            onSaveNote = { note ->
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { annotationStore.saveNote(current.id, note) }
                        showAnnotationDialog = false
                        refresh()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { learningError = "Could not save note." }
                }
            },
            onAttachReceipt = {
                receiptPicker.launch(
                    arrayOf(
                        "image/*",
                        "application/pdf"
                    )
                )
            },
            onRemoveReceipt = {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { annotationStore.saveReceipt(current.id, null) }
                        refresh()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { learningError = "Could not remove receipt." }
                }
            }
        )
    }

    val availableSources = detail?.sources.orEmpty()
    val categoryLabel = current?.let { receivableLinks[it.id]?.description
        ?: detail?.categoryLabel(it.category) }.orEmpty()
    var merchantRead by remember(current?.id, ledgerUpdateState.revision, reload) {
        mutableStateOf<DetailRead<List<StoredTransaction>>>(DetailRead.Loading)
    }
    var merchantRetry by remember(current?.id) { mutableStateOf(0) }
    LaunchedEffect(current?.id, ledgerUpdateState.revision, reload, merchantRetry) {
        val row = current ?: return@LaunchedEffect
        merchantRead = readDetail { store.earlierInSameDirection(row).filter { sameMerchant(row, it) } }
    }
    val canSplit = current?.let { !confirmedTransfer && canMakePersonalDebtLink(it) } == true
    var splitAvailable by remember(current?.id, ledgerUpdateState.revision, canSplit) {
        mutableStateOf(false)
    }
    LaunchedEffect(current?.id, ledgerUpdateState.revision, canSplit) {
        val row = current ?: return@LaunchedEffect
        if (!canSplit) return@LaunchedEffect
        splitAvailable = try {
            withContext(Dispatchers.IO) {
                com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore(context)
                    .allocations(row.id).isEmpty() &&
                    com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore(context)
                        .eventForTransaction(row.id) == null
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            android.util.Log.w("PesaTrackDetails", "Split eligibility unavailable")
            false
        }
    }
    var spending by remember(current?.id, current?.category) { mutableStateOf<Long?>(null) }
    LaunchedEffect(current?.id, current?.category, ledgerUpdateState.revision) {
        val row = current ?: return@LaunchedEffect
        spending = try { withContext(Dispatchers.IO) { groupSpending(context, row) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }
    val listState = rememberLazyListState()
    // Answers can be saved far down the page; the result is said at the top.
    LaunchedEffect(correctionResult, learnedMessage, learningError) {
        if (correctionResult != null || learnedMessage != null || learningError != null) listState.scrollToItem(0)
    }
    if (current == null || detail == null) {
        WavePage(stringResource(R.string.det_payment), PlanPageHead("", "", ""), scaffoldPadding, onBack, null, {}, "transaction-details-list") {
            item {
                when (detailRead) {
                    DetailRead.Missing -> ProfileHint(stringResource(R.string.det_missing), Icons.Rounded.Close)
                    DetailRead.Failure -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ProfileHint(stringResource(R.string.det_failed), Icons.Rounded.Close)
                        SoftButton(stringResource(R.string.det_retry), Modifier.fillMaxWidth()) { refresh() }
                    }
                    else -> Text(stringResource(R.string.det_loading), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        return
    }

    val kind = paymentKind(current, confirmedTransfer)
    val name = current.paymentDisplayName()?.takeIf(String::isNotBlank) ?: current.evidenceLabel?.takeIf(String::isNotBlank)
    val sameYear = planDate(current.occurredAtEpochMs, "yyyy") == planDate(System.currentTimeMillis(), "yyyy")
    val day = when (planDate(current.occurredAtEpochMs, "yyyyMMdd")) {
        planDate(System.currentTimeMillis(), "yyyyMMdd") -> stringResource(R.string.pro_today)
        planDate(System.currentTimeMillis() - 86_400_000L, "yyyyMMdd") -> stringResource(R.string.det_yesterday)
        else -> planDate(current.occurredAtEpochMs, if (sameYear) "EEE d MMMM" else "d MMMM yyyy")
    }
    val time = planDate(current.occurredAtEpochMs, "h:mm a")
    val asking = needsGroup(current, kind, confirmedTransfer || receivableLinks[current.id] != null)
    var unsureAccount by remember(transactionId) { mutableStateOf(false) }
    val askAccount = detail.canChooseAccount && detail.ownAccounts.isNotEmpty() && kind != PaymentKind.OTHER && !unsureAccount
    // Of a matched pair, the record of the money arriving is saved under the account it reached.
    // Money from sold shares also arrives, though it is not income.
    val arrival = kind == PaymentKind.MOVED && detail.linkedAccount == null &&
        (current.direction == MoneyDirection.INCOME.name || current.type == "RECEIVED")
    val repaysLoan = current.relationType == TransactionStore.RELATION_DEBT_REPAYMENT
    val incoming = kind == PaymentKind.IN || arrival
    val here = detail.account?.let { shortAccountName(it.name) }
    val there = detail.linkedAccount?.let { shortAccountName(it.name) }
    val who = when (kind) {
        PaymentKind.OUT -> name?.let { stringResource(R.string.det_to, it) } ?: stringResource(R.string.det_you_paid_unknown)
        PaymentKind.IN -> name?.let { stringResource(R.string.det_from, it) } ?: stringResource(R.string.det_sent_you_unknown)
        PaymentKind.MOVED -> if (here != null && there != null) stringResource(R.string.det_from_to, here, there)
            else when (current.relationType) {
                TransactionStore.RELATION_DEBT_REPAYMENT -> stringResource(R.string.det_loan_label)
                TransactionStore.RELATION_INVESTMENT_SELL, TransactionStore.RELATION_INVESTMENT_BUY -> transactionFactsKind(current.type, current.relationType)
                else -> stringResource(R.string.det_moved_label)
            }
        PaymentKind.OTHER -> name ?: transactionFactsKind(current.type, current.relationType)
    }
    val whenLine = when {
        here != null && kind == PaymentKind.OUT -> stringResource(R.string.det_when_from, day, time, here)
        here != null && kind == PaymentKind.IN -> stringResource(R.string.det_when_into, day, time, here)
        else -> stringResource(R.string.det_when, day, time)
    }

    val suggestedId = learningSuggestion?.takeIf { it.action == PersonalLearningAction.SUGGEST }?.categoryId
    var chosenGroup by remember(transactionId, suggestedId) { mutableStateOf(suggestedId) }
    var rememberGroup by remember(transactionId) { mutableStateOf(true) }
    val groups = spendingTileIds(suggestedId, detail.spendingGroups).map { it to detail.categoryLabel(it) }
    val canSplitNow = canSplit && splitAvailable && receivableLinks[current.id] == null
    var panel by remember(transactionId) { mutableStateOf<PaymentPanel?>(null) }
    val clipboard = LocalClipboardManager.current
    val portions = transactionDetailFulizaPortions(current.amountMinor, current.fulizaFinancedMinor)

    fun work(failed: String, done: String? = null, action: suspend () -> Unit) {
        if (learningBusy) return
        learningBusy = true
        learningError = null
        scope.launch {
            try { action(); if (done != null) correctionResult = done }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { learningError = failed }
            finally { learningBusy = false }
        }
    }
    val accountFailed = stringResource(R.string.det_account_failed)
    val accountSaved = stringResource(R.string.det_account_saved)
    fun saveAccount(id: String?) = work(accountFailed, accountSaved.takeIf { id != null }) {
        check(withContext(Dispatchers.IO) { store.chooseAccount(current.id, id) })
        refresh()
    }
    fun correct(action: TransactionCorrectionAction) { correctionError = null; pendingCorrection = action }

    var slipOpen by rememberSaveable(transactionId) { mutableStateOf(false) }
    val stamp = slipStamp(current, kind, detail.returned)
    if (slipOpen && stamp != null) {
        val group = if (current.category == TransactionCategory.UNCATEGORIZED.name && receivableLinks[current.id] == null) stringResource(R.string.det_not_sorted) else categoryLabel
        PaymentSlipPage(PaymentSlip(current.id, current.amountMinor, current.occurredAtEpochMs, stamp, listOfNotNull(
            (if (incoming) R.string.slip_from else R.string.slip_to) to (if (kind == PaymentKind.MOVED) there ?: name else name).orEmpty(),
            R.string.slip_when to stringResource(R.string.det_when, planDate(current.occurredAtEpochMs, "d MMMM yyyy"), time),
            (R.string.slip_for to group).takeIf { kind != PaymentKind.MOVED },
            here?.let { (if (incoming) R.string.slip_into else R.string.slip_from) to it }
        ).filter { it.second.isNotBlank() }, current.feeMinor.takeIf { !incoming }), scaffoldPadding) { slipOpen = false }
        return
    }

    // Something typed in or worked out never had a message, so nothing is missing.
    val source = transactionSourceLabel(current.sourceKind)
    val hasMessage = messageEvidence?.message != null || source in setOf("SMS record", "Notification")
    val sender = messageEvidence?.message?.sender?.takeIf(String::isNotBlank)?.let { if (it.replace("-", "").equals("MPESA", true)) "M-Pesa" else it }
    val code = current.transactionCode?.takeIf(String::isNotBlank)
    val facts = buildList {
        if (kind != PaymentKind.OTHER && (here != null || !askAccount)) add(PaymentFact(stringResource(when {
            kind == PaymentKind.MOVED -> if (arrival) R.string.det_reached else R.string.det_left_account
            kind == PaymentKind.IN -> R.string.det_came_into
            else -> R.string.det_paid_from
        }), here ?: stringResource(R.string.det_not_known), detail.account?.let { { onAccountClick(it.id) } }))
        detail.linkedAccount?.let { add(PaymentFact(stringResource(R.string.det_reached), shortAccountName(it.name)) { onAccountClick(it.id) }) }
        if (kind == PaymentKind.MOVED && there == null && name != null) add(PaymentFact(stringResource(if (arrival) R.string.slip_from else R.string.slip_to), name))
        if (!incoming) add(PaymentFact(stringResource(if (kind == PaymentKind.MOVED) R.string.det_fee_moved else R.string.det_fee), KesMoneyFormat.amount(current.feeMinor)))
        if (current.fulizaFinancedMinor > 0L) {
            add(PaymentFact(stringResource(R.string.det_fuliza_fee), KesMoneyFormat.amount(current.fulizaAccessFeeMinor)))
            current.fulizaOutstandingMinor?.let { add(PaymentFact(stringResource(R.string.det_fuliza_left), KesMoneyFormat.amount(it))) }
        }
        current.balanceMinor?.let { add(PaymentFact(stringResource(if (kind == PaymentKind.OUT) R.string.det_left_after else R.string.det_balance), KesMoneyFormat.amount(it))) }
    }
    val how = if (current.type != "OTHER" || current.relationType != null)
        listOf(PaymentFact(stringResource(R.string.det_how), transactionFactsKind(current.type, current.relationType))) else emptyList()
    val fuliza = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FulizaPockets(portions)
            Text(stringResource(R.string.det_fuliza_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val canRemember = current.reviewState == ReviewState.USER_CLASSIFIED.name && current.direction == MoneyDirection.EXPENSE.name &&
        current.ruleId == null && current.relationType == null && !confirmedTransfer && canLearnIdentity(current) &&
        PersonalLearningPolicy.isLearnableCategory(categoryStore.canonicalId(current.category), MoneyDirection.EXPENSE) && !detail.hasLearningPreference
    val open = MaterialTheme.colorScheme.primary
    val fixes = buildList {
        fun fix(icon: ImageVector, tint: Color, title: String, line: String = "", action: () -> Unit) =
            add(PaymentLink(icon, tint, title, line) { panel = null; action() })
        if (!confirmedTransfer && canMarkOwnTransfer(current) && kind != PaymentKind.OTHER)
            fix(Icons.Rounded.SwapHoriz, CategoryIconPalette.internet, stringResource(if (kind == PaymentKind.IN) R.string.det_own_in else R.string.det_own_out),
                stringResource(if (kind == PaymentKind.IN) R.string.det_own_in_line else R.string.det_own_out_line)) { correct(TransactionCorrectionAction.MARK_OWN_TRANSFER) }
        if (canSplitNow) fix(Icons.Rounded.Person, CategoryIconPalette.shopping, stringResource(R.string.det_lent), stringResource(R.string.det_lent_line)) { openPersonalLedger(shared = false) }
        if (detail.hasChosenAccount) fix(Icons.Rounded.Undo, open, stringResource(R.string.det_undo_account)) { saveAccount(null) }
        if (!confirmedTransfer && current.counterparty.isNullOrBlank() && !current.evidenceLabel.isNullOrBlank())
            fix(Icons.Rounded.Check, open, stringResource(R.string.det_use_name)) { correct(TransactionCorrectionAction.ACCEPT_IDENTITY) }
        if (current.relationType == TransactionStore.RELATION_REFUND) fix(Icons.Rounded.Undo, open, stringResource(R.string.det_not_refund)) { correct(TransactionCorrectionAction.REMOVE_REFUND_LINK) }
        if (detail.appliedRule != null) fix(Icons.Rounded.Block, open, stringResource(R.string.det_stop_rule)) { work("Could not disable the rule.") {
            withContext(Dispatchers.IO) { ruleStore.setEnabled(detail.appliedRule.id, false) }
            refresh()
        } }
        if (canRemember) fix(Icons.Rounded.Check, CategoryIconPalette.phone, stringResource(R.string.det_always, detail.categoryLabel(current.category), name ?: current.counterpartyPhone.orEmpty()),
            stringResource(R.string.det_remember_line)) {
            val id = categoryStore.canonicalId(current.category)
            work("Could not check category matches.") {
                matches = withContext(Dispatchers.IO) { learningRepository.matchingPreview(current, id) }
                pendingCategoryId = id
            }
        }
        if (!confirmedTransfer && kind in setOf(PaymentKind.OUT, PaymentKind.IN) && current.reviewState != ReviewState.EXCLUDED.name)
            fix(Icons.Rounded.Close, CategoryIconPalette.health, stringResource(if (kind == PaymentKind.IN) R.string.det_not_mine else R.string.det_not_spending),
                stringResource(R.string.det_not_spending_line)) { correct(TransactionCorrectionAction.EXCLUDE_ENTRY) }
    }
    val earlier = (merchantRead as? DetailRead.Ready)?.value.orEmpty()
    val beforeTitle = stringResource(when (kind) {
        PaymentKind.OUT -> R.string.det_paid_before
        PaymentKind.IN -> R.string.det_sent_before
        else -> R.string.det_moved_before
    })
    val accountTitle = stringResource(if (incoming) R.string.det_which_in else R.string.det_which_out)

    when (panel) {
        PaymentPanel.DETAILS -> HomeSheet(stringResource(if (asking || !hasMessage) R.string.det_details else R.string.det_message), { panel = null }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PaymentFacts(if (asking) facts + how else how, code) { code?.let { clipboard.setText(AnnotatedString(it)) } }
                if (asking && current.fulizaFinancedMinor > 0L) fuliza()
                if (hasMessage) {
                    if (asking) PlanPageHeading(stringResource(R.string.det_the_message))
                    MessageBubble(messageEvidence, if (sender != null && source == "SMS record") stringResource(R.string.det_sms_from, sender, time)
                        else stringResource(R.string.det_message_from, time)) { evidenceRefresh++ }
                }
                if (availableSources.isNotEmpty() || !hasMessage) Column {
                    PlanPageHeading(stringResource(R.string.det_how_we_know))
                    ProfileRows(*(listOf(ProfileItem(sourceIcon(current.sourceKind), source, stringResource(R.string.det_first_source))) +
                        availableSources.map { other -> ProfileItem(sourceIcon(other.sourceKind), transactionSourceLabel(other.sourceKind), stringResource(when {
                            other.needsReview -> R.string.det_source_check
                            other.reason == "REFERENCE" -> R.string.det_source_code
                            else -> R.string.det_source_match
                        })) }).toTypedArray())
                }
            }
        }
        PaymentPanel.BEFORE -> HomeSheet(stringResource(R.string.det_before, name.orEmpty()), { panel = null }) {
            Text(paidBeforeLine(earlier), Modifier.padding(bottom = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            // shortcut: every row is laid out at once, use a lazy list if one shop ever has many hundreds.
            PaymentFacts(earlier.map { row -> PaymentFact(planDate(row.occurredAtEpochMs, "d MMM yyyy"), KesMoneyFormat.amount(row.amountMinor)) { panel = null; onTransactionClick(row.id) } })
        }
        PaymentPanel.ACCOUNT -> HomeSheet(accountTitle, { panel = null }) {
            AccountQuestion(detail.ownAccounts, current.balanceMinor != null, learningBusy, { panel = null; saveAccount(it) }) { panel = null; unsureAccount = true }
        }
        PaymentPanel.FIX -> HomeSheet(stringResource(R.string.det_wrong), { panel = null }) { PaymentLinks(fixes, enabled = !learningBusy) }
        null -> Unit
    }

    val saveLabel = if (asking) chosenGroup?.let { stringResource(R.string.det_save_as, detail.categoryLabel(it)) } else null
    val save = { chosenGroup?.let { saveGroup(it, rememberGroup && canLearnIdentity(current)) }; Unit }
    val large = planLargeText()
    WavePage(stringResource(when (kind) {
        PaymentKind.IN -> R.string.det_money_in
        PaymentKind.MOVED -> R.string.det_moved
        else -> R.string.det_payment
    }), PlanPageHead("", "", ""), scaffoldPadding, onBack,
        // With large text the page scrolls, so the button stays at the bottom of the screen instead.
        action = saveLabel.takeIf { large }, onAction = save, listTag = "transaction-details-list", actionEnabled = !learningBusy,
        barActions = { HideAmountsButton() }, state = listState,
        above = { PaymentHead(KesMoneyFormat.amount(current.amountMinor), who, whenLine) }) {
        listOfNotNull(correctionResult, learnedMessage).forEach { item { ProfileHint(it, Icons.Rounded.Check) } }
        if (pendingCategoryId == null) learningError?.let { item { ProfileHint(it, Icons.Rounded.Close) } }

        if (kind == PaymentKind.MOVED) item(key = "still-yours") {
            SoftCard {
                Icon(Icons.Rounded.Check, null, tint = planGood())
                CardWords(stringResource(if (repaysLoan) R.string.det_loan_less else R.string.det_still_yours),
                    stringResource(if (repaysLoan) R.string.det_loan_less_line else R.string.det_still_yours_line))
            }
        }
        if (asking) item(key = "group-question") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupQuestion(groups, suggestedId?.let(detail::categoryLabel), chosenGroup, !learningBusy, { chosenGroup = it }, { showCategoryPicker = true }, 68.dp)
                if (canLearnIdentity(current)) ProfileRows(ProfileItem(null, stringResource(R.string.det_remember, name ?: current.counterpartyPhone.orEmpty()),
                    "", checked = rememberGroup, onToggle = { rememberGroup = it }))
                if (saveLabel != null && !large) Button(save, Modifier.fillMaxWidth().heightIn(min = 52.dp), !learningBusy, MaterialTheme.shapes.medium) {
                    Text(saveLabel, fontWeight = FontWeight.Bold)
                }
            }
        } else if (kind != PaymentKind.MOVED) item(key = "group") {
            val unsorted = current.category == TransactionCategory.UNCATEGORIZED.name && receivableLinks[current.id] == null
            PaymentBox(Modifier.testTag("payment-group")) {
                PaymentGroupRow(if (unsorted) stringResource(R.string.det_not_sorted) else categoryLabel, when {
                    current.reviewState == ReviewState.EXCLUDED.name -> stringResource(R.string.det_not_counted)
                    current.relationType == TransactionStore.RELATION_REFUND -> stringResource(R.string.det_not_income)
                    kind == PaymentKind.OUT -> spending?.let { stringResource(R.string.det_month, KesMoneyFormat.amount(it),
                        planDate(current.occurredAtEpochMs, if (sameYear) "MMMM" else "MMMM yyyy")) }.orEmpty()
                    current.category == TransactionCategory.SAVINGS.name -> stringResource(R.string.det_not_income)
                    current.category == TransactionCategory.INCOME.name && receivableLinks[current.id] == null -> stringResource(R.string.det_counted_in)
                    else -> ""
                }, !learningBusy, Modifier.padding(vertical = 10.dp)) { showCategoryPicker = true }
            }
        }
        if (!asking && suggestedId != null && suggestedId != current.category) item(key = "suggested") {
            PaymentLinks(listOf(PaymentLink(Icons.Rounded.Check, CategoryIconPalette.phone, stringResource(R.string.det_use_group, detail.categoryLabel(suggestedId)),
                stringResource(R.string.det_use_group_line)) { work("Could not apply the suggestion.") { classifyOnly(current, suggestedId) } }), enabled = !learningBusy)
        }
        if (askAccount) item(key = "account-question") {
            PaymentLinks(listOf(PaymentLink(Icons.Rounded.AccountBalanceWallet, CategoryIconPalette.internet, accountTitle,
                stringResource(R.string.det_tap_account)) { panel = PaymentPanel.ACCOUNT }), enabled = !learningBusy)
        }
        if (current.relationType == TransactionStore.RELATION_REFUND) item(key = "refund") { RefundLinkCard(detail.linkedRefund, detail.categoryLabel(current.category)) }
        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val actions = listOfNotNull(
                    PaymentAction(Icons.Rounded.CallSplit, stringResource(R.string.det_action_split)) { openPersonalLedger(shared = true) }.takeIf { kind == PaymentKind.OUT && canSplitNow },
                    PaymentAction(Icons.Rounded.Edit, stringResource(R.string.det_note)) { showAnnotationDialog = true }.takeIf { !confirmedTransfer },
                    PaymentAction(Icons.Rounded.ReceiptLong, stringResource(R.string.det_action_slip)) { slipOpen = true }.takeIf { stamp != null },
                    PaymentAction(Icons.Rounded.Tune, stringResource(R.string.det_action_fix)) { panel = PaymentPanel.FIX }.takeIf { fixes.isNotEmpty() })
                if (actions.isNotEmpty()) PaymentActions(actions)
                if (confirmedTransfer) OwnedTransferUndoAction(current.id, onChanged = { refresh() })
                else {
                    PersonalReceivableTransactionAction(current, onChanged = { refresh() }, showCreateActions = false)
                    SplitPaymentAction(current, onChanged = { refresh() })
                }
            }
        }
        if (!asking && current.fulizaFinancedMinor > 0L) item(key = "fuliza") { fuliza() }
        if (!asking && facts.isNotEmpty()) item(key = "facts") { PaymentFacts(facts) }
        item(key = "more") {
            val fee = if (current.feeMinor == 0L) stringResource(R.string.det_no_fee) else stringResource(R.string.det_with_fee, KesMoneyFormat.amount(current.feeMinor))
            PaymentLinks(listOfNotNull(
                when {
                    asking -> PaymentLink(Icons.Rounded.Info, open, stringResource(R.string.det_details),
                        if (hasMessage && code != null) stringResource(R.string.det_and_message, fee) else fee) { panel = PaymentPanel.DETAILS }
                    hasMessage -> PaymentLink(Icons.Rounded.Sms, CategoryIconPalette.phone, stringResource(R.string.det_message),
                        if (sender != null) stringResource(R.string.det_from_at, sender, time) else time) { panel = PaymentPanel.DETAILS }
                    else -> PaymentLink(sourceIcon(current.sourceKind), open, stringResource(R.string.det_details), source) { panel = PaymentPanel.DETAILS }
                },
                when {
                    merchantRead == DetailRead.Failure -> PaymentLink(Icons.Rounded.Refresh, CategoryIconPalette.health, stringResource(R.string.det_before_failed), stringResource(R.string.det_retry)) { merchantRetry++ }
                    name != null && earlier.isNotEmpty() -> PaymentLink(Icons.Rounded.Repeat, CategoryIconPalette.internet, beforeTitle, paidBeforeLine(earlier)) { panel = PaymentPanel.BEFORE }
                    else -> null
                },
                annotation.receiptUri?.let { PaymentLink(Icons.Rounded.PhotoCamera, open, stringResource(R.string.det_receipt), stringResource(R.string.det_receipt_added)) { showAnnotationDialog = true } },
                annotation.note.takeIf(String::isNotBlank)?.let { PaymentLink(Icons.Rounded.Edit, open, stringResource(R.string.det_note), it) { showAnnotationDialog = true } }
            ))
        }
    }
}

private fun sourceIcon(sourceKind: String): ImageVector = when (transactionSourceLabel(sourceKind)) {
    "Statement" -> Icons.Rounded.Description
    "Manual entry" -> Icons.Rounded.Keyboard
    else -> Icons.Rounded.Sms
}

/** The purchase a refund belongs to, and what that does to the totals. */
@Composable
private fun RefundLinkCard(original: StoredTransaction?, group: String) = SoftCard {
    Icon(Icons.Rounded.SwapHoriz, null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f)) {
        val trusted = original != null && original.reviewState != ReviewState.NEEDS_REVIEW.name && original.reviewState != ReviewState.EXCLUDED.name
        Text(stringResource(R.string.det_refund), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(if (trusted) stringResource(R.string.det_refund_line, group) else stringResource(R.string.det_refund_check),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        original?.let { Text(stringResource(R.string.det_refund_first, it.counterparty ?: stringResource(R.string.det_the_shop), KesMoneyFormat.amount(it.amountMinor)),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

private fun pretty(value: String): String =
    value.lowercase()
        .replace('_', ' ')
        .replaceFirstChar { it.uppercase() }
