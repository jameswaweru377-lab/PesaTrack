package com.kedevjimmy.pesatrack.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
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
import kotlinx.coroutines.*
import java.util.Calendar
import java.util.UUID
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import android.os.Build
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.kedevjimmy.pesatrack.documents.OfflineMpesaPdfReader
import com.kedevjimmy.pesatrack.documents.OfflineBankTableReader
import com.kedevjimmy.pesatrack.documents.OfflineNativeBankProbeReader
import com.kedevjimmy.pesatrack.documents.StatementBankInspectionBlocked
import com.kedevjimmy.pesatrack.documents.StatementPdfOpeningPasswordRequiredException
import com.kedevjimmy.pesatrack.domain.statements.BankStatementAccountIdentityUiPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementAdmissionResult
import com.kedevjimmy.pesatrack.domain.statements.StatementBankAdmission
import com.kedevjimmy.pesatrack.domain.statements.StatementDocumentAssurance
import com.kedevjimmy.pesatrack.domain.statements.StatementSourceProfileRegistry
import com.kedevjimmy.pesatrack.domain.statements.NativeBankProbeResult
import com.kedevjimmy.pesatrack.domain.statements.StatementFallbackProbeGate
import com.kedevjimmy.pesatrack.domain.statements.StatementKnownImportReasonPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementKnownReaderRouting
import com.kedevjimmy.pesatrack.domain.statements.StatementProvisionalSelection
import com.kedevjimmy.pesatrack.domain.statements.StatementProvisionalSelectionPolicy

private data class StagedBankPdf(
 val parsed: OfflineBankTableReader.Prepared,
 val admitted: StatementAdmissionResult.Accepted
)
private data class SuggestedBankPdf(val label: String, val staged: StagedBankPdf)

/** Blocks asynchronous statement dialogs until app-lock authentication completes. */
internal val LocalFinancialContentUnlocked = compositionLocalOf { true }

private const val UNFAMILIAR_BANK_PDF = "UNFAMILIAR_BANK"

private fun readStatement(c:Context,uri:Uri):String {
 val bytes=c.contentResolver.openInputStream(uri)?.use {input->val out=ByteArrayOutputStream();val buffer=ByteArray(8192);while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=StatementCsv.MAX_BYTES){"Choose a CSV smaller than 2 MB."};out.write(buffer,0,n)};out.toByteArray()} ?: error("Could not open the file.")
 return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
}
@Composable internal fun StatementImportSheet(onDismiss:()->Unit,onChanged:()->Unit,onPaycheckClick:()->Unit = {},statementOnly:Boolean = false,onOpenStatements:(()->Unit)? = null) {
 val c=LocalContext.current;val store=remember {EverydayMoneyStore(c)};val scope=rememberCoroutineScope()
 var accounts by remember {mutableStateOf<List<MoneyAccount>>(emptyList())};var accountId by rememberSaveable {mutableStateOf("")}
 var rows by remember {mutableStateOf<List<StatementRow>>(emptyList())};var preview by remember {mutableStateOf<List<EverydayMoneyStore.Preview>>(emptyList())}
 var sourcePdfUri by remember {mutableStateOf<Uri?>(null)}
 var sourcePdfProviderKey by rememberSaveable {mutableStateOf("SAFARICOM_MPESA")}
 var sourcePdfPassword by remember {mutableStateOf("")}
 var pdfPasswordWrong by remember {mutableStateOf(false)}
 var stagedPdf by remember {mutableStateOf<OfflineMpesaPdfReader.Prepared?>(null)}
 var stagedBankPdf by remember {mutableStateOf<StagedBankPdf?>(null)}
 var suggestedBankPdf by remember {mutableStateOf<SuggestedBankPdf?>(null)}
 var provisionalBankPdf by remember {mutableStateOf<StatementProvisionalSelection?>(null)}
 var documentToken by remember {mutableStateOf(0L)}
 var statementPdfApproved by remember {mutableStateOf(false)}
 // This constraint belongs to the current rows; changing accounts must not clear it.
 var activityRowsRequireAccountType by remember {mutableStateOf<AccountType?>(null)}
 val zoneId=rememberSaveable {TimeZone.getDefault().id}
 val today=remember {StatementImportDates.day(System.currentTimeMillis(),zoneId)}
 var customDates by rememberSaveable {mutableStateOf(false)}
 var fromDay by rememberSaveable {mutableStateOf(today.substring(0,8)+"01")}
 var toDay by rememberSaveable {mutableStateOf(today)}
 val selection=remember(accountId,rows,customDates,fromDay,toDay,zoneId) {
  StatementImportSelection(accountId,rows.toList(),if(customDates)StatementDateRange(fromDay,toDay)else null,zoneId)
 }
 var previewSource by remember {mutableStateOf<StatementImportSelection?>(null)}
 var dateResult by remember {mutableStateOf<StatementDateSelection?>(null)}
 var preparing by remember {mutableStateOf<StatementImportSelection?>(null)}
 var reading by remember {mutableStateOf(false)};var importing by remember {mutableStateOf(false)}
 var savingBankAccountNumber by remember {mutableStateOf(false)}
 var bankAccountNumberDraft by remember {mutableStateOf("")}
 var bankAccountEditingId by remember {mutableStateOf<String?>(null)}
 val busy=reading||importing||preparing!=null||savingBankAccountNumber
 val selectedBankAccount=accounts.firstOrNull{it.id==accountId&&it.type==AccountType.BANK}
 val bankAccountNumberReady=selectedBankAccount?.let {
  BankStatementAccountIdentityUiPolicy.hasFullNumber(it.identifier)
 } ?: false
 val selected=remember {mutableStateMapOf<Int,Boolean>()};var error by remember {mutableStateOf<String?>(null)};var dateError by remember {mutableStateOf<String?>(null)};var done by remember {mutableStateOf<String?>(null)}
 val notSaved=stringResource(R.string.stm_not_saved)
 fun invalidatePreview() {stagedPdf=null;stagedBankPdf=null;suggestedBankPdf=null;provisionalBankPdf=null;documentToken++;statementPdfApproved=false;previewSource=null;preview=emptyList();dateResult=null;selected.clear();error=null;dateError=null;done=null}
 LaunchedEffect(Unit){try{accounts=withContext(Dispatchers.IO){store.ownedAccounts()}.filter {it.type==AccountType.BANK||it.type==AccountType.MOBILE_WALLET}}catch(e:CancellationException){throw e}catch(e:Exception){error="Could not load accounts."}}
  LaunchedEffect(selection,activityRowsRequireAccountType){
  val source=selection
  previewSource=null;preview=emptyList();dateResult=null;selected.clear();dateError=null
  try {
   StatementImportDates.validateRange(source.range,System.currentTimeMillis(),source.zoneId)
   if(source.rows.isNotEmpty() && source.accountId.isNotEmpty()) {
     activityRowsRequireAccountType?.let {requiredType->
      require(accounts.any{it.id==source.accountId&&it.type==requiredType}) {
       "M-Pesa statement movements must use a confirmed mobile wallet account."
      }
     }
    preparing=source
    val (dates,checked)=withContext(Dispatchers.IO) {
     val dates=StatementImportDates.select(source)
     dates to if(dates.rows.isEmpty())emptyList()else store.preview(source.accountId,dates.rows)
    }
    dateResult=dates;preview=checked;previewSource=source
    checked.forEachIndexed {i,p->
     selected[i]=!p.duplicate&&!p.possibleMatch
    }
   }
  }catch(e:CancellationException){throw e}catch(e:Exception){dateError=UserFacingError.message(e, "Could not check entries.")}
  finally {if(preparing==source)preparing=null}
 }
 suspend fun inspectUnfamiliarPdf(uri: Uri, password: String, target: String, token: Long) {
  val result=OfflineNativeBankProbeReader.inspect(c,uri,password)
  if(accountId==target && documentToken==token) {
   provisionalBankPdf=StatementProvisionalSelection(target,token,result)
   done=null
  }
 }
 suspend fun admitBank(prepared: OfflineBankTableReader.Prepared, providerKey: String, target: String): StagedBankPdf {
  val selectedAccount=accounts.firstOrNull{it.id==target} ?: error("Choose the account first.")
  val confirmed=withContext(Dispatchers.IO){
   StatementAccountConsentReader(c).confirmedAccountIds()
  }
  val admission=StatementBankAdmission.verify(
   StatementSourceProfileRegistry.forProvider(providerKey),selectedAccount,
   confirmed,providerKey,prepared.document,prepared.tables
  )
  val accepted=admission as? StatementAdmissionResult.Accepted
   ?:error(BankStatementAccountIdentityUiPolicy.safeBlockedMessage((admission as StatementAdmissionResult.Blocked).reason))
  return StagedBankPdf(prepared,accepted)
 }
 fun verifyPdfLocally(uri: Uri, password: String, providerKey: String) {
  sourcePdfUri=null;sourcePdfPassword="";pdfPasswordWrong=false
  invalidatePreview();reading=true
  val target=accountId;val token=documentToken
  scope.launch {
   try {
    if(providerKey==UNFAMILIAR_BANK_PDF) {
     val matches=mutableListOf<Pair<String, OfflineBankTableReader.Prepared>>()
     for(profile in StatementSourceProfileRegistry.importableBankProfiles()) {
      try {
       val prepared=withContext(Dispatchers.IO){OfflineBankTableReader.inspect(c,uri,password,profile.providerKey)}
       matches.add(profile.providerKey to prepared)
      } catch (_: StatementBankInspectionBlocked) {
       // A refusal is never admitted; the read-only probe remains available.
      }
     }
     val candidate=StatementKnownReaderRouting.uniqueCandidate(matches.map {it.first})
     if(candidate==null) inspectUnfamiliarPdf(uri,password,target,token)
     else {
      val staged=admitBank(matches.single {it.first==candidate}.second,candidate,target)
      if(accountId==target && documentToken==token) {
       suggestedBankPdf=SuggestedBankPdf(StatementSourceProfileRegistry.forProvider(candidate)!!.label,staged)
      }
     }
    } else if(providerKey=="SAFARICOM_MPESA") {
     stagedPdf=withContext(Dispatchers.IO){OfflineMpesaPdfReader.inspect(c,uri,password)}
    } else {
     val prepared=try {
      withContext(Dispatchers.IO){OfflineBankTableReader.inspect(c,uri,password,providerKey)}
     }catch(e:StatementBankInspectionBlocked){
      if(android.os.Build.VERSION.SDK_INT>=35 && StatementFallbackProbeGate.mayRunReadOnlyProbe(
          StatementKnownImportReasonPolicy.classify(e.reasonCode))) {
       inspectUnfamiliarPdf(uri,password,target,token)
       return@launch
      }
      throw e
     }
     val staged=admitBank(prepared,providerKey,target)
     if(accountId!=target || documentToken!=token) return@launch
     stagedBankPdf=staged
    }
   }catch(e:CancellationException){throw e}
   catch(e:StatementPdfOpeningPasswordRequiredException){
    sourcePdfUri=uri;sourcePdfProviderKey=providerKey;pdfPasswordWrong=password.isNotEmpty()
   }
   catch(e:Exception){error=UserFacingError.message(e, "The PDF did not pass verification. No statement records were saved.")}
   finally{reading=false}
  }
 }
 suggestedBankPdf?.let { candidate ->
  AlertDialog(
   onDismissRequest={suggestedBankPdf=null},
   title={Text(stringResource(R.string.stm_is_it,candidate.label))},
   text={Text(stringResource(R.string.stm_is_it_line,candidate.label))},
   confirmButton={TextButton(onClick={stagedBankPdf=candidate.staged;suggestedBankPdf=null}){Text(stringResource(R.string.stm_is_it_yes))}},
   dismissButton={TextButton(onClick={suggestedBankPdf=null}){Text(stringResource(R.string.stm_cancel))}}
  )
 }
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null&&!reading&&!importing&&preparing==null){
    activityRowsRequireAccountType=null
   reading=true;invalidatePreview();rows=emptyList()
   scope.launch {
    try{rows=withContext(Dispatchers.IO){StatementCsv.parse(readStatement(c,uri),TimeZone.getTimeZone(zoneId))}}
    catch(e:CancellationException){throw e}
    catch(e:Exception){error=UserFacingError.message(e, "Could not read this CSV. Check its format.")}
    finally{reading=false}
   }
  }
 }
 val statementPdfPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null&&!busy&&accountId.isNotEmpty()){
   verifyPdfLocally(uri,"",sourcePdfProviderKey)
  }
 }
 // Counted once the paper has been read, so the person knows what it brings again.
 var repeats by remember {mutableStateOf(0)}
 LaunchedEffect(stagedPdf,stagedBankPdf) {
  val account=accountId
  val fresh=stagedPdf?.lines?.map {StatementShelfReader.line(account,"",it)}
   ?:stagedBankPdf?.admitted?.legs?.map {StatementShelfReader.line(account,"",it.occurredAt,it.description,it.reference.orEmpty(),it.movementMinor)}
  repeats=0
  if(fresh!=null) try {repeats=withContext(Dispatchers.IO){StatementShelfPolicy.alsoOn(fresh,StatementShelfReader(c).saved(account))}}
  catch(e:CancellationException){throw e}catch(_:Exception){}
 }
 fun save(approvedPaper:Any) {
  if(!statementPdfApproved||busy) return
  importing=true;error=null
  scope.launch {
   try {
    withContext(Dispatchers.IO) {
     when(approvedPaper) {
      is OfflineMpesaPdfReader.Prepared -> StatementActivityStore(c).save(accountId,approvedPaper.lines,approvedPaper.proof)
      is StagedBankPdf -> StatementBankArchiveStore(c).save(approvedPaper.admitted,approvedPaper.parsed.tables)
     }
    }
    invalidatePreview()
    onChanged();onDismiss()
    if(!statementOnly) onOpenStatements?.invoke()
   }catch(e:CancellationException){throw e}
   catch(e:Exception){error=UserFacingError.message(e,notSaved)}
   finally{importing=false}
  }
 }
 fun leaveRows() {rows=emptyList();activityRowsRequireAccountType=null;previewSource=null;dateResult=null;preview=emptyList();selected.clear();dateError=null}
 val lockedUri=sourcePdfUri.takeIf {LocalFinancialContentUnlocked.current}
 fun forgetPassword() {sourcePdfUri=null;sourcePdfPassword="";pdfPasswordWrong=false}
 StatementImportWorkspace(busy,onDismiss,typingPassword=lockedUri!=null) {padding ->
  val pdf=stagedPdf;val bank=stagedBankPdf
  BackHandler(lockedUri!=null||rows.isNotEmpty()||pdf!=null||bank!=null) {
   if(!busy) when {lockedUri!=null->forgetPassword();rows.isNotEmpty()->leaveRows();else->invalidatePreview()}
  }
  when {
   lockedUri!=null -> {
    val file=remember(lockedUri){backupDisplayName(c,lockedUri)}
    LockedPaperPage(file,sourcePdfPassword,pdfPasswordWrong,{sourcePdfPassword=it},padding,::forgetPassword) {
     verifyPdfLocally(lockedUri,sourcePdfPassword,sourcePdfProviderKey)
    }
   }
   rows.isNotEmpty() -> {
    val ready=previewSource==selection
    val count=selected.values.count {it}
    val mayAdd=!busy&&dateError==null&&ready&&count>0&&
     (activityRowsRequireAccountType==null||accounts.any{it.id==selection.accountId&&it.type==activityRowsRequireAccountType})
    WavePage(stringResource(R.string.stm_rows_title),PlanPageHead(accounts.firstOrNull{it.id==accountId}?.name.orEmpty(),
     pluralStringResource(R.plurals.stm_payments,preview.size,preview.size),stringResource(R.string.stm_rows_head,preview.count{!it.duplicate&&!it.possibleMatch},
      preview.count{!it.duplicate&&it.possibleMatch},preview.count{it.duplicate})),padding,{if(!busy)leaveRows()},pluralStringResource(R.plurals.stm_rows_add,count,count),{
      val source=selection;val reviewed=previewSource
      val chosen=preview.mapIndexedNotNull {i,p->if(selected[i]==true&&!p.duplicate)p.row else null}
      importing=true;error=null
      scope.launch{try{
       val expectedAccountType=activityRowsRequireAccountType
        ?:accounts.firstOrNull{it.id==source.accountId}?.type
        ?:error("Choose a confirmed account and review the statement again.")
       val added=withContext(Dispatchers.IO){
        store.importRows(source.accountId,StatementImportDates.requireReviewed(source,reviewed,chosen),expectedAccountType)
       }
       onChanged();done=c.resources.getQuantityString(R.plurals.stm_rows_added,added,added);leaveRows()
      }catch(e:CancellationException){throw e}catch(e:Exception){error=UserFacingError.message(e,notSaved)}finally{importing=false}}
     },"statement-rows",actionEnabled=mayAdd) {
     (error?:dateError)?.let {item(key="message"){ProfileHint(it,Icons.Rounded.PriorityHigh)}}
     if(busy) item(key="busy"){ReadingPaper()}
     item(key="dates") {
      Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
       WaveChoices(listOf(false to stringResource(R.string.stm_all_dates),true to stringResource(R.string.stm_some_dates)),customDates){if(!busy)customDates=it}
       if(customDates) {
        StatementImportDateButton(stringResource(R.string.stm_from),fromDay,!busy){fromDay=it}
        StatementImportDateButton(stringResource(R.string.stm_to),toDay,!busy){toDay=it}
       }
       dateResult?.takeIf{ready}?.let {dates->QuietText(if(dates.rows.isEmpty())stringResource(R.string.stm_no_dates)
        else stringResource(R.string.stm_dates_in_file,dates.rows.size,rows.size,dates.availableFromDay.orEmpty(),dates.availableToDay.orEmpty()))}
      }
     }
     if(ready) items(preview.size,key={"row:$it"}){i->
      val p=preview[i]
      Row(Modifier.fillMaxWidth().heightIn(min=PesaDesignTokens.bottomBarHeight).toggleable(selected[i]==true,!busy&&!p.duplicate,Role.Checkbox){selected[i]=it},
       verticalAlignment=Alignment.CenterVertically){
       Checkbox(checked=selected[i]==true,onCheckedChange=null,enabled=!busy&&!p.duplicate,modifier=Modifier.padding(end=12.dp))
       Column(Modifier.weight(1f)){
        Text(p.row.description,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
        Text(StatementImportDates.day(p.row.date,zoneId)+(if(p.duplicate)", "+stringResource(R.string.stm_row_there) else if(p.possibleMatch)", "+stringResource(R.string.stm_row_maybe) else ""),
         style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
       }
       Text(KesMoneyFormat.signed(p.row.signedMinor),style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
      }
     }
     item(key="note"){QuietText(stringResource(R.string.stm_rows_note))}
    }
   }
   pdf!=null -> {
    val gapIn=pdf.categoryPaidInGapMinor;val gapOut=pdf.categoryPaidOutGapMinor
    val wallet=accounts.any{it.id==accountId&&it.type==AccountType.MOBILE_WALLET}
    val check=PaperCheck(paperTitle(accounts,accountId,pdf.lines.minOf{it.occurredAt},pdf.lines.maxOf{it.occurredAt}),KesMoneyFormat.amount(pdf.paidInMinor),KesMoneyFormat.amount(pdf.paidOutMinor),
     pdf.proof.totalsVerified,listOfNotNull(pluralStringResource(R.plurals.stm_pages_read,pdf.pages,pdf.pages),stringResource(R.string.stm_lines_add),
      stringResource(R.string.stm_same_totals).takeIf{pdf.proof.totalsVerified}),
     listOfNotNull(stringResource(R.string.stm_whose_mpesa),stringResource(R.string.stm_group_gap,KesMoneyFormat.amount(gapIn),KesMoneyFormat.amount(gapOut)).takeIf{gapIn!=0L||gapOut!=0L}),
     listOfNotNull(stringResource(R.string.stm_no_opening),pluralStringResource(R.plurals.stm_notes_only,pdf.informationalRows,pdf.informationalRows).takeIf{pdf.informationalRows>0}))
    CheckPaperPage(check,repeats,statementPdfApproved,{statementPdfApproved=it},stringResource(R.string.stm_looked_line),busy,error?:done,pdf.lines.size,padding,{invalidatePreview()},
     {if(wallet)save(pdf)},{
      try {
       val accountType=accounts.firstOrNull{it.id==accountId}?.type?:error("Choose a confirmed mobile wallet account first.")
       val activityRows=StatementPdfActivityPolicy.toActivityRows(pdf.lines,pdf.proof,accountType)
       activityRowsRequireAccountType=AccountType.MOBILE_WALLET
       previewSource=null;preview=emptyList();dateResult=null;selected.clear();dateError=null;error=null;done=null;customDates=false
       rows=activityRows
      }catch(e:Exception){error=UserFacingError.message(e,notSaved)}
     }.takeIf{pdf.proof.totalsVerified&&pdf.proof.cashRows>0&&wallet}) {i->
     val record=pdf.lines[i]
     StatementImportEvidenceRow(record.description,stringResource(R.string.stm_page_line,record.page,record.row),
      if(record.informational)stringResource(R.string.stm_note_only) else KesMoneyFormat.signed(record.movementMinor),
      stringResource(R.string.stm_printed_balance,KesMoneyFormat.amount(record.balanceMinor)))
    }
   }
   bank!=null -> {
    val paper=bank.admitted;val limited=paper.assurance==StatementDocumentAssurance.GRAND_TOTAL_AND_CHAIN_ONLY
    val pages=bank.parsed.document.pages
    val check=PaperCheck(paperTitle(accounts,accountId,paper.legs.minOf{it.occurredAt},paper.legs.maxOf{it.occurredAt}),KesMoneyFormat.amount(paper.moneyInMinor),KesMoneyFormat.amount(paper.moneyOutMinor),
     !limited,listOf(pluralStringResource(R.plurals.stm_pages_read,pages,pages),stringResource(R.string.stm_lines_add),stringResource(R.string.stm_same_totals),stringResource(R.string.stm_your_account)),
     listOfNotNull(stringResource(R.string.stm_limited).takeIf{limited}),
     listOfNotNull(stringResource(R.string.stm_derived).takeIf{paper.assurance==StatementDocumentAssurance.VERIFIED_DERIVED_OPENING}))
    CheckPaperPage(check,if(limited)0 else repeats,statementPdfApproved,{statementPdfApproved=it},stringResource(if(limited)R.string.stm_looked_limited else R.string.stm_looked_line),busy,error,paper.legs.size,padding,
     {invalidatePreview()},{save(bank)},null) {i->
     val row=paper.legs[i]
     StatementImportEvidenceRow(row.description,stringResource(R.string.stm_page_line,row.pageNumber,row.rowNumber),KesMoneyFormat.signed(row.movementMinor),
      stringResource(R.string.stm_printed_balance,KesMoneyFormat.amount(row.runningBalanceMinor)))
    }
   }
   else -> {
    val chosen=accounts.firstOrNull{it.id==accountId}
    val probe=android.os.Build.VERSION.SDK_INT>=35
    val profiles=StatementSourceProfileRegistry.importableBankProfiles()
    val editingNumber=selectedBankAccount!=null&&(!bankAccountNumberReady||bankAccountEditingId==selectedBankAccount.id)
    WavePage(stringResource(R.string.stm_add),PlanPageHead(stringResource(R.string.stm_lete),stringResource(R.string.stm_bring),stringResource(R.string.stm_bring_line)),padding,{if(!busy)onDismiss()},
     stringResource(R.string.stm_choose_pdf),{statementPdfPicker.launch(arrayOf("application/pdf"))},"statement-add",
     actionEnabled=!busy&&chosen!=null&&(chosen.type==AccountType.MOBILE_WALLET||bankAccountNumberReady&&bankAccountEditingId==null&&(sourcePdfProviderKey!=UNFAMILIAR_BANK_PDF||probe)),
     scene={WaveScene(R.drawable.statements_bring)}) {
     error?.let {item(key="error"){ProfileHint(it,Icons.Rounded.PriorityHigh)}}
     done?.let {item(key="done"){SoftCard{TickLine(it)}}}
     if(busy) item(key="busy"){ReadingPaper()}
     StatementProvisionalSelectionPolicy.visible(provisionalBankPdf,accountId,documentToken)?.let {result->
      item(key="probe"){StatementUniversalProbePreview(result,onDismiss={provisionalBankPdf=null})}
     }
     item(key="whose") {
      Column(Modifier.selectableGroup()) {
       PlanPageHeading(stringResource(R.string.stm_whose))
       if(accounts.isEmpty()&&!busy) QuietText(stringResource(R.string.stm_no_accounts))
       accounts.forEach {account->
        val wallet=account.type==AccountType.MOBILE_WALLET
        ChoiceRow(shortAccountName(account.name),stringResource(if(wallet)R.string.stm_from_safaricom else R.string.stm_from_your_bank),account.id==accountId,!busy,{AccountProviderMark(account.name)}) {
         if(accountId!=account.id) {
          invalidatePreview();bankAccountNumberDraft="";bankAccountEditingId=null;accountId=account.id
          sourcePdfProviderKey=if(wallet)"SAFARICOM_MPESA" else profiles.firstOrNull{account.name.contains(it.label.substringBefore(' '),true)}?.providerKey?:UNFAMILIAR_BANK_PDF
         }
        }
       }
      }
     }
     if(selectedBankAccount!=null) item(key="bank") {
      Column(Modifier.selectableGroup()) {
       PlanPageHeading(stringResource(R.string.stm_which_bank))
       profiles.forEach {profile->ChoiceRow(profile.label,stringResource(R.string.stm_we_know),sourcePdfProviderKey==profile.providerKey,!busy){sourcePdfProviderKey=profile.providerKey}}
       ChoiceRow(stringResource(R.string.stm_another_bank),stringResource(if(probe)R.string.stm_another_line else R.string.stm_another_old),sourcePdfProviderKey==UNFAMILIAR_BANK_PDF,!busy&&probe){sourcePdfProviderKey=UNFAMILIAR_BANK_PDF}
      }
     }
     if(selectedBankAccount!=null) item(key="number") {
      if(!editingNumber) ProfileRows(ProfileItem(Icons.Rounded.Check,stringResource(R.string.stm_number_there),stringResource(R.string.stm_number_there_line),
       {bankAccountNumberDraft="";bankAccountEditingId=selectedBankAccount.id},stringResource(R.string.det_change),enabled=!busy))
      else Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
       val full=BankStatementAccountIdentityUiPolicy.normalizeFullNumber(bankAccountNumberDraft)
       QuietText(stringResource(R.string.stm_number_why))
       OutlinedTextField(value=bankAccountNumberDraft,onValueChange={bankAccountNumberDraft=it.take(64)},label={Text(stringResource(R.string.stm_number))},singleLine=true,
        visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),shape=MaterialTheme.shapes.medium,
        isError=bankAccountNumberDraft.isNotEmpty()&&full==null,supportingText={Text(stringResource(R.string.stm_number_hint))},modifier=Modifier.fillMaxWidth())
       SoftButton(stringResource(R.string.stm_number_save),Modifier.fillMaxWidth(),enabled=!busy&&full!=null) {
        val target=selectedBankAccount.id
        if(full!=null) {
         savingBankAccountNumber=true;error=null
         scope.launch {
          try {
           val refreshed=withContext(Dispatchers.IO){
            AccountStore.get(c).updateIdentifier(target,full)
            store.ownedAccounts().filter{it.type==AccountType.BANK||it.type==AccountType.MOBILE_WALLET}
           }
           if(accountId==target){accounts=refreshed;bankAccountNumberDraft="";bankAccountEditingId=null;provisionalBankPdf=null;documentToken++}
          }catch(e:CancellationException){throw e}
          catch(_:Exception){error=notSaved}
          finally{savingBankAccountNumber=false}
         }
        }
       }
      }
     }
     item(key="other-ways") {
      ProfileRows(*listOfNotNull(
       ProfileItem(Icons.Rounded.TableChart,stringResource(R.string.stm_csv),stringResource(R.string.stm_csv_line),
        {picker.launch(arrayOf("text/csv","text/comma-separated-values","application/csv","text/plain","application/octet-stream"))},enabled=!busy&&accountId.isNotEmpty()).takeIf{!statementOnly},
       onOpenStatements?.let{ProfileItem(Icons.Rounded.FolderOpen,stringResource(R.string.stm_open_shelf),stringResource(R.string.stm_open_shelf_line),{onDismiss();it()},enabled=!busy)}.takeIf{!statementOnly}).toTypedArray())
     }
     item(key="help") {
      var how by remember {mutableStateOf(false)}
      SoftCard(onClick={how=!how}) {
       Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.stm_no_pdf),style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
        QuietText(stringResource(R.string.stm_no_pdf_line))
        if(how) QuietText(stringResource(R.string.stm_how_line))
        Text(stringResource(if(how)R.string.stm_hide_how else R.string.stm_show_how),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold)
       }
      }
     }
     item(key="private"){PrivateNote()}
    }
   }
  }
 }
}

@Composable private fun paperTitle(accounts:List<MoneyAccount>,accountId:String,first:Long,last:Long):String {
 val name=shortAccountName(accounts.firstOrNull{it.id==accountId}?.name.orEmpty())
 return stringResource(R.string.stm_paper_line,name,rangeName(listOf(planDate(first,"yyyy-MM"),planDate(last,"yyyy-MM"))))
}

@Composable private fun ChoiceRow(title:String,line:String,chosen:Boolean,enabled:Boolean,mark:@Composable ()->Unit = {},onClick:()->Unit) =
 Row(Modifier.fillMaxWidth().selectable(chosen,enabled=enabled,role=Role.RadioButton,onClick=onClick).heightIn(min=PesaDesignTokens.bottomBarHeight).padding(vertical=8.dp),
  verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
  mark()
  CardWords(title,line)
  RadioButton(chosen,onClick=null,enabled=enabled)
 }

@Composable private fun StatementImportDateButton(label:String,day:String,enabled:Boolean,onChanged:(String)->Unit) {
 val context=LocalContext.current
 SoftButton("$label $day",Modifier.fillMaxWidth(),enabled) {
  val parts=day.split('-').map {it.toInt()}
  DatePickerDialog(context,{_,year,month,date->onChanged(String.format(Locale.ROOT,"%04d-%02d-%02d",year,month+1,date))},parts[0],parts[1]-1,parts[2])
   .apply {datePicker.maxDate=System.currentTimeMillis()}.show()
 }
}
