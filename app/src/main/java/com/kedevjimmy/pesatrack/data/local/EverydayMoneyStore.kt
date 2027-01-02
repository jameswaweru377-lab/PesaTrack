package com.kedevjimmy.pesatrack.data.local

import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.domain.everyday.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy
import java.util.UUID
import java.util.Calendar
import java.security.MessageDigest
import com.kedevjimmy.pesatrack.domain.evidence.*
import com.kedevjimmy.pesatrack.domain.ingestion.TransactionFingerprint

/** Separate allocations never create extra cash movements. Writes share the ledger lock. */
class EverydayMoneyStore(context:Context) {
 private val app=context.applicationContext
 private val database=PesaTrackDatabase.get(app)
 private val transactions=TransactionStore.get(app)
 fun ownedAccounts():List<MoneyAccount> = synchronized(CanonicalStoreLock.monitor) {
  val confirmed=FinancialUnderstandingStore.get(app).confirmedAccountIds()
  AccountStore.get(app).listAccounts().filter {AccountDisplayPolicy.isConfirmedOwned(it,confirmed) || it.id==AccountStore.DEFAULT_CASH_ID}
 }
 private fun requireOwned(id:String):MoneyAccount=ownedAccounts().firstOrNull {it.id==id} ?: error("Choose one of your accounts.")
 /** [withdrawalId] says which withdrawal a cash payment came from. Refusing it saves nothing. */
 fun addEntry(token:String,accountId:String,amount:Long,date:Long,label:String,category:String,income:Boolean,withdrawalId:Long?=null):Boolean = synchronized(CanonicalStoreLock.monitor) {
  require(token.isNotBlank())
  requireOwned(accountId);require(amount>0 && date>0 && date<=System.currentTimeMillis()) {"Check the amount and date."}
  require(label.trim().length in 1..200){"Add a short description."}
  val cat=CategoryStore.get(app).find(category) ?: error("Choose a category.")
  require(income || cat.budgetable){"Choose a spending category."}
  val kind=if(income)MoneyDirection.INCOME else MoneyDirection.EXPENSE
  FinancialEvidenceContract.requireCashCandidate(FinancialEvidenceRequest(
   FinancialEvidenceSource.MANUAL,if(income)FinancialEvidenceClaim.CASH_RECEIVED else FinancialEvidenceClaim.CASH_SENT,
   userConfirmed=true,ownAccountResolved=true
  ))
  val parsed=ParsedMpesaTransaction(null,MpesaTransactionType.OTHER,amount,label.trim(),feeMinor=0,balanceMinor=null,occurredAtText=null,rawMessage="manual-entry|$token",reversalOfCode=null)
  val fingerprint=TransactionFingerprint.of(parsed,date)
  val db=database.writableDatabase
  val alreadySaved=db.rawQuery("SELECT 1 FROM transactions WHERE fingerprint=? LIMIT 1",arrayOf(fingerprint)).use {it.moveToFirst()}
  if(alreadySaved)return@synchronized false
  db.beginTransaction()
  try {
   val added=transactions.insertIfNew(parsed,null,"manual_entry",System.currentTimeMillis(),date,rebuildPayCycles=false,runRelationshipReconciliation=false,runMirrorCorrelation=false,accountIdOverride=accountId,allowLegacyAccountFallback=false,directionOverride=kind,reviewStateOverride=ReviewState.USER_CLASSIFIED)
   if(added){
    val id=db.rawQuery("SELECT id FROM transactions WHERE fingerprint=?",arrayOf(fingerprint)).use {it.moveToFirst();it.getLong(0)}
    db.update("transactions",ContentValues().apply {put("category",cat.id)},"id = ?",arrayOf(id.toString()))
    EvidenceJournalStore.observe(db,"MANUAL",accountId,token,accountId,
      if(income)amount else -amount,date,null,id,"CREATED")
    if(withdrawalId!=null)CashUseStore(app).tie(db,id,withdrawalId)
   }
   db.setTransactionSuccessful();added
  } finally {db.endTransaction();LedgerUpdateBus.notifyChanged()}
 }
 /** Puts right what was said about cash from a withdrawal. The same payment keeps its place and its note. */
 fun changeCashUse(id:Long,amount:Long,date:Long,label:String,category:String) = synchronized(CanonicalStoreLock.monitor) {
  val cash=CashUseStore(app);val withdrawal=requireNotNull(cash.withdrawalOf(id)){"This is not cash you recorded here."}
  require(amount>0 && date>0 && date<=System.currentTimeMillis()) {"Check the amount and date."}
  require(label.trim().length in 1..200){"Add a short description."}
  val cat=CategoryStore.get(app).find(category)?.takeIf {it.budgetable} ?: error("Choose a spending category.")
  cash.requireFree(id)
  val db=database.writableDatabase;db.beginTransaction()
  try {
   db.update("transactions",ContentValues().apply {put("amount_minor",amount);put("occurred_at_epoch_ms",date);put("counterparty",label.trim());put("category",cat.id)},"id = ?",arrayOf(id.toString()))
   // What was typed is the evidence, so the corrected answer replaces it.
   db.delete("evidence_observations","source_kind='MANUAL' AND id IN (SELECT observation_id FROM evidence_links WHERE transaction_id = ?)",arrayOf(id.toString()))
   EvidenceJournalStore.observe(db,"MANUAL",AccountStore.DEFAULT_CASH_ID,UUID.randomUUID().toString(),AccountStore.DEFAULT_CASH_ID,-amount,date,null,id,"CREATED")
   cash.tie(db,id,withdrawal)
   PayCycleStore.get(app).rebuild()
   db.setTransactionSuccessful()
  } finally {db.endTransaction()};LedgerUpdateBus.notifyChanged()
 }
 fun allocations(id:Long):List<MoneyPart> = synchronized(CanonicalStoreLock.monitor) {
  database.readableDatabase.rawQuery("SELECT category,amount_minor FROM transaction_allocations WHERE transaction_id = ? ORDER BY position",arrayOf(id.toString())).use {c->buildList {while(c.moveToNext())add(MoneyPart(c.getString(0),c.getLong(1)))}}
 }
 fun allAllocations():Map<Long,List<MoneyPart>> = synchronized(CanonicalStoreLock.monitor) {
  database.readableDatabase.rawQuery("SELECT transaction_id,category,amount_minor FROM transaction_allocations ORDER BY transaction_id,position",null).use {c->val out=linkedMapOf<Long,MutableList<MoneyPart>>();while(c.moveToNext())out.getOrPut(c.getLong(0)){mutableListOf()}.add(MoneyPart(c.getString(1),c.getLong(2)));out}
 }
 fun split(id:Long,parts:List<MoneyPart>) = synchronized(CanonicalStoreLock.monitor) {
  val row=transactions.getById(id) ?: error("Payment no longer exists.")
  require(row.direction==MoneyDirection.EXPENSE.name && row.reviewState!=ReviewState.NEEDS_REVIEW.name && row.reviewState!=ReviewState.EXCLUDED.name && row.relationType==null && row.reversalOfCode==null){"Confirm this expense before splitting it."}
  require(EverydayMoneyPolicy.validSplit(row.amountMinor,parts)){"Parts must add up to the payment, with different categories."}
  require(PersonalReceivableStore(app).eventForTransaction(id)==null){"Remove the personal loan link before splitting this payment into spending categories."}
  require(parts.all {CategoryStore.get(app).find(it.category)?.budgetable==true}){"Choose spending categories."}
  val db=database.writableDatabase;db.beginTransaction();try {
   db.delete("transaction_allocations","transaction_id = ?",arrayOf(id.toString()))
   parts.forEachIndexed {i,p->db.insertOrThrow("transaction_allocations",null,ContentValues().apply {put("transaction_id",id);put("position",i);put("category",p.category);put("amount_minor",p.minor)})}
   db.update("transactions",ContentValues().apply {put("review_state",ReviewState.USER_CLASSIFIED.name)},"id = ?",arrayOf(id.toString()))
   db.setTransactionSuccessful()
  }finally{db.endTransaction()};LedgerUpdateBus.notifyChanged()
 }
 fun removeSplit(id:Long)=synchronized(CanonicalStoreLock.monitor){database.writableDatabase.delete("transaction_allocations","transaction_id = ?",arrayOf(id.toString()));LedgerUpdateBus.notifyChanged()}
 data class Preview(val row:StatementRow,val duplicate:Boolean,val possibleMatch:Boolean=false)
 fun preview(accountId:String,rows:List<StatementRow>):List<Preview> = synchronized(CanonicalStoreLock.monitor) {
  requireOwned(accountId);StatementCsv.validateRows(rows)
  val rangeStart=Calendar.getInstance().apply {
   timeInMillis=rows.minOfOrNull {it.date} ?: 0
   set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
  }
  val rangeEnd=Calendar.getInstance().apply {
   timeInMillis=rows.maxOfOrNull {it.date} ?: 0
   set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
   add(Calendar.DAY_OF_MONTH,1)
  }
  val existing=transactions.transactionsBetween(rangeStart.timeInMillis,rangeEnd.timeInMillis)
  val matchIndex=StatementImportMatchIndex.from(existing.map { row ->
   StatementImportMatchIndex.ExistingLeg(
    accountId=row.accountId,amountMinor=row.amountMinor,direction=row.direction,
    occurredAtEpochMs=row.occurredAtEpochMs,reference=row.transactionCode
   )
  })
  val seen=hashSetOf<String>()
  rows.map {r->
   // Shared event references can contain separate payment, fee or
   // financing legs. A code-only match cannot prove a duplicate cash leg.
   val codeMatch=matchIndex.hasExactReference(accountId,r)
   val match=matchIndex.hasPossibleMatch(accountId,r)
   val key=importKey(accountId,r);val prior=database.readableDatabase.rawQuery("SELECT 1 FROM statement_import_entries WHERE import_key = ?",arrayOf(key)).use {it.moveToFirst()}
   val coded=codedMatch(accountId,r)
   Preview(r,prior||codeMatch||coded==true||!seen.add(key),(match||coded==false) && !codeMatch)
  }
 }
 /**
  * An M-Pesa code names one payment, whichever account holds it. True when that payment, or its charge, is already in
  * Activity. False when the code is there but the side or the day differs, so a person has to look. Null when it is not there.
  */
 private fun codedMatch(accountId:String,r:StatementRow):Boolean? {
  val code=r.reference?.trim()?.uppercase(java.util.Locale.ROOT)?.takeIf {MPESA_CODE.matches(it)} ?: return null
  val amount=kotlin.math.abs(r.signedMinor)
  val fromStatement=EvidenceJournalStore.statementRows(database.writableDatabase,code,amount,r.date)
   .mapNotNull(transactions::getById).filter {it.accountId!=accountId}
  val found=(listOfNotNull(transactions.getByTransactionCode(code))+fromStatement)
  if(found.any {r.signedMinor<0 && it.feeMinor==amount && it.amountMinor!=amount})return true
  val same=found.filter {it.amountMinor==amount}
  if(same.isEmpty())return null
  val side=if(r.signedMinor>0)MoneyDirection.INCOME.name else MoneyDirection.EXPENSE.name
  return same.any {(it.direction==side || it.direction==MoneyDirection.TRANSFER.name) && kotlin.math.abs(it.occurredAtEpochMs-r.date)<=86_400_000L}
 }
 /** Entire selected import either commits or rolls back; recheck duplicates inside the lock. */
 fun importRows(accountId:String,rows:List<StatementRow>,expectedAccountType:AccountType?=null,
                rejectPossibleMatches:Boolean=false):Int = synchronized(CanonicalStoreLock.monitor) {
  val account=requireOwned(accountId)
  require(expectedAccountType==null || account.type==expectedAccountType){"The statement account changed. Choose the correct account and review again."}
  require(rows.isNotEmpty());StatementCsv.validateRows(rows)
  val db=database.writableDatabase;db.beginTransaction();var count=0
  try {
   preview(accountId,rows).forEach { item ->
    val r=item.row;val key=importKey(accountId,r)
    require(!rejectPossibleMatches || !item.possibleMatch || item.duplicate) {
     "A similar Activity movement exists. Review and reconcile it before importing this PDF row."
    }
    var target:Long?=null
    var linkReason="REFERENCE"
    if(!item.duplicate) {
     FinancialEvidenceContract.requireCashCandidate(FinancialEvidenceRequest(
      FinancialEvidenceSource.STATEMENT,if(r.signedMinor>0)FinancialEvidenceClaim.CASH_RECEIVED else FinancialEvidenceClaim.CASH_SENT,
      interpreted=true,userConfirmed=true,ownAccountResolved=true
     ))
     // A canonical SMS transaction uses a code-only fingerprint. Multiple
     // real statement legs may share that code, so statement candidates use
     // their account/date/amount/description hash instead. The original
     // reference is retained separately in the immutable evidence journal.
     val p=StatementLegDraft.create(r,key)
     val fingerprint=TransactionFingerprint.of(p,r.date)
     val added=transactions.insertIfNew(p,null,"statement_import",System.currentTimeMillis(),r.date,rebuildPayCycles=false,runRelationshipReconciliation=false,runMirrorCorrelation=false,accountIdOverride=accountId,allowLegacyAccountFallback=false,directionOverride=if(r.signedMinor>0)MoneyDirection.INCOME else MoneyDirection.EXPENSE,categoryOverride=TransactionCategory.UNCATEGORIZED,reviewStateOverride=ReviewState.NEEDS_REVIEW)
     if(added) {
      count++
      db.insertOrThrow("statement_import_entries",null,ContentValues().apply {put("import_key",key);put("account_id",accountId)})
      target=db.rawQuery("SELECT id FROM transactions WHERE fingerprint=?",arrayOf(fingerprint)).use {it.moveToFirst();it.getLong(0)}
      linkReason="CREATED"
     }
    }
    if(target==null) target=r.reference?.let {transactions.getByTransactionCode(it)}
      ?.takeIf {existing -> exactReferenceLeg(existing,accountId,r)}?.id
    EvidenceJournalStore.observe(db,"STATEMENT",accountId,key,accountId,r.signedMinor,r.date,r.reference,target,linkReason)
   };db.setTransactionSuccessful()
  }finally{db.endTransaction()};LedgerUpdateBus.notifyChanged();count
 }

 /** What each of these saved statement lines would do in Activity, in the same order. Nothing is written. */
 fun previewStatementLines(shown:List<StatementActivityStore.ReceivableArchiveMatch>):List<Preview> = synchronized(CanonicalStoreLock.monitor) {
  val archive=StatementActivityStore(app)
  val found=shown.filter {it.totalsVerified && it.signedMinor!=0L}.groupBy {it.accountId}.flatMap {(account,lines)->
   lines.zip(preview(account,lines.map(archive::verifiedMovementForActivity)))
  }.toMap()
  // A line that was not proved can never be added, so it is locked like one that is already there.
  shown.map {found[it] ?: Preview(StatementRow(it.occurredAt,it.description,it.signedMinor,it.reference),duplicate=true)}
 }

 /**
  * Adds lines the person ticked from independently verified PDF evidence: all of them, or none. Every line is read and
  * compared again. One that is already in Activity refuses the whole answer, and so does a likely match the person was
  * not shown as one ([compared]). Does not create or confirm any personal loan.
  */
 fun importStatementLines(shown:List<StatementActivityStore.ReceivableArchiveMatch>,compared:Set<StatementActivityStore.ReceivableArchiveMatch> = emptySet()):Int =
  synchronized(CanonicalStoreLock.monitor) {
   require(shown.isNotEmpty())
   val archive=StatementActivityStore(app)
   val db=database.writableDatabase;db.beginTransaction();var count=0
   try {
    shown.groupBy {it.accountId}.forEach {(account,lines)->
     val rows=lines.map(archive::verifiedMovementForActivity)
     preview(account,rows).forEachIndexed {i,check->
      require(!check.duplicate){"This movement is already in Activity. Search for it above."}
      require(!check.possibleMatch || lines[i] in compared){"A possible matching Activity movement exists. Review it before importing."}
     }
     count+=importRows(account,rows,AccountType.MOBILE_WALLET)
    }
    db.setTransactionSuccessful()
   } finally {db.endTransaction()}
   LedgerUpdateBus.notifyChanged();count
  }

 /** The payments in Activity that [row] may be: the same code, or the same amount within a day. Newest first. */
 fun lookAlikes(row:StatementRow):List<StoredTransaction> = synchronized(CanonicalStoreLock.monitor) {
  val day=86_400_000L;val amount=kotlin.math.abs(row.signedMinor)
  (listOfNotNull(row.reference?.let(transactions::getByTransactionCode))+
   transactions.transactionsBetween(row.date-day,row.date+day).filter {it.amountMinor==amount}).distinctBy {it.id}.take(3)
 }
 fun saveObservedBalance(accountId:String,balance:Long,expected:Long?):Unit=synchronized(CanonicalStoreLock.monitor) {
  val account=requireOwned(accountId);require(balance>=0 || account.type==AccountType.BANK){"Balance cannot be below zero for this account."}
  val now=System.currentTimeMillis();val current=PaydaySnapshotStore.get(app).currentAccountSnapshot(account,now).balanceMinor
  require(current==expected){"Your balance changed. Check it again before saving."}
  // The balance is only an observation. If it is higher than expected, UnseenMoneyStore records the difference as unclassified money in.
  val entity=database.readableDatabase.rawQuery("SELECT entity_key FROM financial_entities WHERE confirmed_account_id = ? LIMIT 1",arrayOf(accountId)).use {if(it.moveToFirst())it.getString(0)else "user-account:$accountId"}
  val key="user-check:"+UUID.randomUUID();val db=database.writableDatabase;db.beginTransaction()
  try {
  db.insertOrThrow("account_balance_observations",null,ContentValues().apply {put("observation_key",key);put("entity_key",entity);put("account_id",accountId);put("balance_minor",balance);put("confidence","HIGH");put("observed_at_epoch_ms",now);put("source_kind","user_balance_check");put("created_at_epoch_ms",now)})
  if(UnseenMoneyStore(app).reconcile(key))PayCycleStore.get(app).rebuild()
  db.setTransactionSuccessful()
  } finally {db.endTransaction()}
  LedgerUpdateBus.notifyChanged()
 }
 /** A receipt reference is only duplicate evidence when the observed
  * account, direction, minor-unit amount and date also agree. */
 private fun exactReferenceLeg(existing:StoredTransaction,accountId:String,row:StatementRow):Boolean =
  existing.accountId==accountId &&
  existing.amountMinor==kotlin.math.abs(row.signedMinor) &&
  ((row.signedMinor>0 && existing.direction==MoneyDirection.INCOME.name) ||
   (row.signedMinor<0 && existing.direction in setOf(MoneyDirection.EXPENSE.name,MoneyDirection.TRANSFER.name))) &&
  sameDay(existing.occurredAtEpochMs,row.date)
 private companion object {val MPESA_CODE=Regex("(?=.*[A-Z])(?=.*[0-9])[A-Z0-9]{10}")}
 private fun sameDay(a:Long,b:Long):Boolean {val x=Calendar.getInstance().apply {timeInMillis=a};val y=Calendar.getInstance().apply {timeInMillis=b};return x.get(Calendar.YEAR)==y.get(Calendar.YEAR)&&x.get(Calendar.DAY_OF_YEAR)==y.get(Calendar.DAY_OF_YEAR)}
 private fun importKey(account:String,r:StatementRow)=MessageDigest.getInstance("SHA-256").digest("$account|${r.date}|${r.signedMinor}|${r.description}|${r.reference.orEmpty()}".toByteArray()).joinToString(""){"%02x".format(it)}
}
