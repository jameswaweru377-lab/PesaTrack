package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import android.app.DatePickerDialog
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.everyday.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.domain.recurring.RecurringPatternCandidate
import com.kedevjimmy.pesatrack.planning.*
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.*
import java.util.Calendar
import java.util.UUID
import java.text.SimpleDateFormat
import java.util.Locale
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * Keeps the money timeline above utilities. Legacy import/statement/payroll
 * actions are still available, unchanged, through one explicitly labelled
 * disclosure rather than four large buttons above every transaction.
 */
@Composable internal fun ActivityToolsDisclosure(
    onChanged: () -> Unit,
    onPaycheckClick: () -> Unit = {},
    onStatementsClick: (() -> Unit)? = null
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Your transactions",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f))
            TextButton(onClick = { expanded = !expanded },
                modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.Tune,
                    contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (expanded) "Hide tools" else "Add & tools")
            }
        }
        if (expanded) ActivityMoneyActions(
            onChanged = onChanged,
            onPaycheckClick = onPaycheckClick,
            onStatementsClick = onStatementsClick
        )
    }
}

@Composable internal fun ActivityMoneyActions(
    onChanged: () -> Unit,
    onPaycheckClick: () -> Unit = {},
    onStatementsClick: (() -> Unit)? = null
) {
 var add by rememberSaveable {mutableStateOf(false)};var importing by rememberSaveable {mutableStateOf(false)}
 Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
   Button(onClick={add=true},modifier=Modifier.weight(1f).heightIn(min=54.dp)) {
    Icon(Icons.Rounded.Add,null);Spacer(Modifier.width(8.dp));Text("Add entry",maxLines=1)
   }
   OutlinedButton(onClick={importing=true},modifier=Modifier.weight(1f).heightIn(min=54.dp)) {
    Icon(Icons.Rounded.UploadFile,null);Spacer(Modifier.width(8.dp));Text("Import",maxLines=1)
   }
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
   if (onStatementsClick != null) OutlinedButton(onClick=onStatementsClick,
    modifier=Modifier.weight(1f).heightIn(min=52.dp),
    contentPadding=PaddingValues(horizontal=10.dp,vertical=8.dp)) {
     Icon(Icons.Rounded.ReceiptLong,null,modifier=Modifier.size(19.dp));Spacer(Modifier.width(6.dp))
     Text("Statements",maxLines=1)
   }
   OutlinedButton(onClick=onPaycheckClick,modifier=Modifier.weight(1f).heightIn(min=52.dp),
    contentPadding=PaddingValues(horizontal=10.dp,vertical=8.dp)) {
    Icon(Icons.Rounded.Paid,null,modifier=Modifier.size(19.dp));Spacer(Modifier.width(6.dp))
    Text("Paycheck",maxLines=1)
   }
  }
 }
 if(add) ManualEntrySheet(onDismiss={add=false},onChanged=onChanged)
 if(importing) StatementImportSheet(onDismiss={importing=false},onChanged=onChanged,
    onPaycheckClick=onPaycheckClick,onOpenStatements=onStatementsClick)
}
/** A payment the person is asked to name: where it left from, how much, and a moment it had already left by. */
internal data class EntryStart(val accountId:String,val amountMinor:Long,val atMs:Long)
@Composable internal fun ManualEntrySheet(onDismiss:()->Unit,onChanged:()->Unit,
 onImport:(()->Unit)?=null,onPaycheck:(()->Unit)?=null,onStatements:(()->Unit)?=null,start:EntryStart?=null) {
 val c=LocalContext.current;val store=remember {EverydayMoneyStore(c)};val scope=rememberCoroutineScope()
 var accounts by remember {mutableStateOf<List<MoneyAccount>>(emptyList())};var categories by remember {mutableStateOf<List<PesaCategory>>(emptyList())}
 var loaded by remember {mutableStateOf(false)};var error by remember {mutableStateOf<String?>(null)}
 LaunchedEffect(Unit){try {withContext(Dispatchers.IO){store.ownedAccounts() to CategoryStore.get(c).budgetCategories()}.let {accounts=it.first;categories=it.second};loaded=true}catch(e:CancellationException){throw e}catch(e:Exception){error="Could not load accounts. Close and try again."}}
 val token=rememberSaveable {UUID.randomUUID().toString()};var accountId by rememberSaveable {mutableStateOf(start?.accountId ?: AccountStore.DEFAULT_CASH_ID)}
 var income by rememberSaveable {mutableStateOf(false)};var amount by rememberSaveable {mutableStateOf(start?.let {KesMoneyFormat.number(it.amountMinor).replace(",","")}.orEmpty())};var label by rememberSaveable {mutableStateOf("")};var category by rememberSaveable {mutableStateOf(TransactionCategory.OTHER.name)};var date by rememberSaveable {mutableLongStateOf(start?.atMs ?: System.currentTimeMillis())};var busy by remember {mutableStateOf(false)}
 var withdrawal by rememberSaveable {mutableStateOf<Long?>(null)};var withdrawnAt by rememberSaveable {mutableLongStateOf(0L)}
 val fromCash=!income && accountId==AccountStore.DEFAULT_CASH_ID
 val columns=if(LocalConfiguration.current.fontScale>1.25f)2 else 3
 var moreCategories by rememberSaveable { mutableStateOf(false) }
 val shortCategories = remember(categories, category) {
     val selected = categories.firstOrNull { it.id == category }
     if (selected != null && selected !in categories.take(6)) categories.take(5) + selected else categories.take(6)
 }
 val shownCategories = if (moreCategories) categories else shortCategories
 EmeraldQuickLogSheet(busy,onDismiss, footer = {
    Text(stringResource(R.string.emerald_quick_log_draft),style=MaterialTheme.typography.bodySmall)
    ToolError(error)
    Button(onClick={
        val minor=EverydayMoneyPolicy.money(amount)
        if(minor==null)error=KesMoneyInput.FORMAT_MESSAGE
        else if(minor<=0)error="Enter an amount above zero."
        else {
            busy=true
            scope.launch {
                try {
                    val added=withContext(Dispatchers.IO){store.addEntry(token,accountId,minor,
                        if(fromCash&&withdrawal!=null)cashDayTime(date,withdrawnAt) else date,label,
                        if(income)TransactionCategory.INCOME.name else category,income,withdrawal.takeIf {fromCash})}
                    if(added){onChanged();onDismiss()}else error="This entry is already saved."
                }catch(e:CancellationException){throw e}
                catch(e:Exception){error=UserFacingError.message(e,"Could not save. Try again.")}
                finally{busy=false}
            }
        }
    },enabled=loaded&&!busy&&accounts.any {it.id==accountId}&&(income||categories.any {it.id==category}),
       modifier=Modifier.fillMaxWidth().heightIn(min=PesaDesignTokens.minimumTouchTarget),shape=MaterialTheme.shapes.small){
       Text(if(busy)"Saving…"else stringResource(R.string.emerald_quick_log_save))
    }
 }) {
  if(onImport!=null||onPaycheck!=null) item {
    val large = LocalConfiguration.current.fontScale > 1.35f
    Row(Modifier.fillMaxWidth().then(if(large) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement=Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
      FilterChip(selected=true,onClick={},label={Text(stringResource(R.string.emerald_quick_log_manual),maxLines=1)},
         modifier=(if(large) Modifier else Modifier.weight(1f)).heightIn(min=48.dp))
      onImport?.let { FilterChip(selected=false,onClick=it,enabled=!busy,
        label={Text(stringResource(R.string.emerald_quick_log_import),maxLines=if(large)1 else 2)},
        modifier=(if(large) Modifier else Modifier.weight(1f)).heightIn(min=48.dp)) }
      onPaycheck?.let { FilterChip(selected=false,onClick=it,enabled=!busy,
        label={Text(stringResource(R.string.emerald_quick_log_paycheck),maxLines=1)},
        modifier=(if(large) Modifier else Modifier.weight(1f)).heightIn(min=48.dp)) }
    }
  }
  item {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !income, onClick = { income = false }, enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget),
            label = { Text("Expense") }, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) })
        FilterChip(selected = income, onClick = { income = true }, enabled = !busy,
            modifier = Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget),
            label = { Text("Income") }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) })
    }
  }
  item { PesaCard { Column(Modifier.padding(PesaDesignTokens.cardContentPadding)) {
    OutlinedTextField(value=amount,onValueChange={amount=it;error=null},label={Text(stringResource(R.string.emerald_quick_log_amount))},singleLine=true,enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),visualTransformation=MoneyGroupingVisualTransformation,textStyle=MaterialTheme.typography.displaySmall,modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.medium)
  }}}
  item {OutlinedTextField(value=label,onValueChange={label=it.take(200)},label={Text(stringResource(R.string.emerald_quick_log_merchant))},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.medium)}
  item {
    ChoiceField(stringResource(R.string.emerald_quick_log_account),accounts.firstOrNull{it.id==accountId}?.name ?: "Choose account",
        accounts.map {it.id to it.name},loaded&&!busy){accountId=it}
    if (!loaded && error == null) Text("Loading owned accounts...", style = MaterialTheme.typography.bodySmall)
    if (loaded && accounts.isEmpty()) Text("Add an owned account before saving an entry.", style = MaterialTheme.typography.bodySmall)
  }
  if(fromCash) item { WhichCash(withdrawal,!busy){withdrawal=it?.withdrawal?.id;withdrawnAt=it?.withdrawal?.occurredAtEpochMs ?: 0L;error=null} }
  if(!income) {
    item { Text("Category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
    items(shownCategories.chunked(columns)) { choices ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            choices.forEach { choice ->
                val scheme = MaterialTheme.colorScheme
                val selected = category == choice.id
                Surface(modifier = Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget)
                    .selectable(selected = selected, enabled = !busy, role = Role.RadioButton, onClick = { category = choice.id }),
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) scheme.secondaryContainer else scheme.surface,
                    border = androidx.compose.foundation.BorderStroke(PesaDesignTokens.cardOutlineWidth,
                        if (selected) scheme.secondary else scheme.outlineVariant)) {
                    Column(Modifier.padding(PesaDesignTokens.compactGap), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                        Icon(categoryIconVisual(choice.label).icon, null, tint = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
                        Text(choice.label, style = MaterialTheme.typography.labelMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            repeat(columns - choices.size) { Spacer(Modifier.weight(1f)) }
        }
    }
  }
  if(!income && categories.size>6) item {
      TextButton(onClick={moreCategories=!moreCategories},enabled=!busy){
          Text(stringResource(if(moreCategories)R.string.emerald_category_less else R.string.emerald_category_more))
      }
  }
  item {OutlinedButton(onClick={chooseDate(c,date){date=it}},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(toolDate(date))}}
  if(onStatements!=null) item { TextButton(onClick=onStatements,enabled=!busy){Text(stringResource(R.string.emerald_quick_log_statements))} }

 }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmeraldQuickLogSheet(busy: Boolean, onDismiss: () -> Unit, footer: @Composable ColumnScope.() -> Unit, content: LazyListScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.94f).imePadding()) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(PesaDesignTokens.screenHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.emerald_quick_log_title), Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        MoneyHelp(stringResource(R.string.emerald_quick_log_help))
                        IconButton(onClick = onDismiss, enabled = !busy) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.emerald_quick_log_close))
                        }
                    }
                }
                content()
            }
            Surface(color=MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(PesaDesignTokens.screenHorizontalPadding),
                    verticalArrangement=Arrangement.spacedBy(PesaDesignTokens.compactGap)) { footer() }
            }
        }
    }
}
