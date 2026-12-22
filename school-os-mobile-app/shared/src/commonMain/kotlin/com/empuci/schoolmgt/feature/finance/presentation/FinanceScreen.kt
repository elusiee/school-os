package com.empuci.schoolmgt.feature.finance.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.core.platform.ReceiptPicker
import com.empuci.schoolmgt.core.platform.ReceiptPreview
import com.empuci.schoolmgt.feature.finance.data.*
import com.empuci.schoolmgt.feature.finance.domain.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.empuci.schoolmgt.feature.reportcards.ReportCardPdfDocument
import org.koin.compose.viewmodel.koinViewModel

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun FinanceRoute(onBack: () -> Unit, initialTab: String? = null, vm: FinanceViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    displaySymbol = state.currency.symbol
    key(state.branchId, state.permissions, state.currency.code, initialTab) { FinanceScreen(state, vm, onBack, initialTab) }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun FinanceScreen(s: FinanceState, vm: FinanceViewModel, onBack: () -> Unit, initialTab: String? = null) {
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab.orEmpty()) }
    val tabs = buildList {
        if(s.can(FinancePermissions.catalogue)||s.can(FinancePermissions.manage)||s.can(FinancePermissions.generate)) add("Fees")
        if(s.can(FinancePermissions.bills)) add("Bills")
        if(s.can(FinancePermissions.payments)||s.can(FinancePermissions.record)) add("Payments")
        if(s.can(FinancePermissions.report)) add("Reports")
        if(s.can("SCHOOL_SETTINGS_UPDATE")) add("Settings")
    }
    val active = tab.takeIf{it in tabs} ?: tabs.firstOrNull()
    var feeEditor by remember { mutableStateOf<FeeDraft?>(null) }
    var feeArchive by remember { mutableStateOf<FeeItem?>(null) }
    var generate by remember { mutableStateOf(false) }
    var studentPicker by remember { mutableStateOf(false) }
    var record by remember { mutableStateOf(false) }
    var selectedTx by remember { mutableStateOf<FinanceTransaction?>(null) }
    var action by remember { mutableStateOf<String?>(null) }
    var invoice by remember { mutableStateOf<StudentInvoice?>(null) }
    var manualBill by remember { mutableStateOf<StudentInvoice?>(null) }
    var settingsEditor by remember { mutableStateOf<PaymentSettingsDraft?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val enabled = !s.busy && !s.loading && s.branchId!=null
    val uri = LocalUriHandler.current
    SchoolOSNavigationDraftGuard(false,s.busy)
    BackHandler(enabled=feeEditor==null && feeArchive==null && !generate && !studentPicker && !record && selectedTx==null && invoice==null && manualBill==null && settingsEditor==null && s.proof==null && s.receipt==null && s.printedReceipt==null && s.checkout==null) { if(!s.busy)onBack() }
    LaunchedEffect(s.notice) { s.notice?.let { snackbar.showSnackbar(it);vm.clearNotice() } }
    LaunchedEffect(s.completed) { feeEditor=null;record=false;action=null;feeArchive=null;generate=false;invoice=null;manualBill=null;settingsEditor=null }
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
        Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={ SnackbarHost(snackbar) },topBar={
            SchoolOSTopBar("Finance",leading={SchoolOSIconAction(onClick=onBack,enabled=!s.busy,description="Back",icon=Icons.Default.ArrowBack)},actions={
                SchoolOSIconAction(onClick=vm::refresh,enabled=enabled,description="Refresh finance",icon=Icons.Default.Refresh)
            })
        }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if(s.loading || s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(tabs.isNotEmpty()) ScrollableTabRow(tabs.indexOf(active).coerceAtLeast(0),containerColor=MaterialTheme.colorScheme.background,edgePadding=SchoolOSSpace.screen) {
                    tabs.forEach { name -> Tab(selected=active==name,onClick={if(!s.busy)tab=name},text={Text(name)}) }
                }
                LazyColumn(Modifier.fillMaxSize().widthIn(max=SchoolOSSize.contentMax).align(Alignment.CenterHorizontally),
                    contentPadding=PaddingValues(SchoolOSSpace.screen),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.md)) {
                    if(s.branchId==null) item { FinanceHint(
                        if(s.can("PARENT_PORTAL_VIEW")) "Loading your linked child's campus… If this does not clear, ask the school to assign a campus to your child."
                        else "No working campus yet. Create one in the Campuses module, or select an existing campus in the switcher, then return here."
                    ) }
                    if(tabs.isEmpty()) item { FinanceHint("No finance permissions are available for this campus.") }
                    s.error?.let { item { FinanceError(it) } }
                    if(s.uncertain) item {
                        FinanceHint("The operation could not be confirmed. Review the server records before retrying; financial writes are never replayed automatically.")
                        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick=vm::acknowledgeReview,enabled=enabled) {Text("Review and reload")} }
                    }
                    when(active) {
                        "Fees" -> {
                            item { FinanceSectionTitle("Fee catalogue","Fees for the selected session and campus") }
                            item {
                                SchoolOSDropdownField("Academic session",s.sessions.find{it.id==s.sessionId}?.name ?: "Choose session",s.sessions.map{it.id to it.name},vm::selectSession,enabled=enabled)
                                if(!s.can("ACADEMIC_SESSION_VIEW")) FinanceHint("Academic session view permission is needed to select a session.")
                            }
                            if(s.can(FinancePermissions.generate)) item {
                                SchoolOSDropdownField("Billing term",s.terms.find{it.id==s.termId}?.name ?: "Choose term",s.terms.map{it.id to it.name},vm::selectTerm,enabled=enabled)
                                if(!s.can("TERM_VIEW")) FinanceHint("Term view permission is needed to select a billing term.")
                            }
                            item { SchoolOSActionGroup {
                                if(s.can(FinancePermissions.generate)) SchoolOSOutlinedButton(onClick={generate=true},enabled=enabled && s.sessionId!=null && s.termId!=null && !s.uncertain) {Text("Generate bills")}
                                if(s.can(FinancePermissions.manage)) SchoolOSButton(onClick={feeEditor=FeeDraft()},enabled=enabled && s.sessionId!=null && !s.uncertain) { SchoolOSButtonIcon(Icons.Default.Add,null);Text("Add fee") }
                            } }
                            if(!s.can(FinancePermissions.catalogue)) item { FinanceHint("Fee structure view permission is required to list the catalogue.") }
                            else if(s.sessionId!=null && s.fees.isEmpty() && !s.loading) item { FinanceHint("No active fees in this session. Add a fee to get started.") }
                            items(s.fees,key={it.id}) { fee ->
                                var menu by remember { mutableStateOf(false) }
                                SchoolOSListRow(fee.name, "${feeCategoryLabel(fee.category)} · ${money(fee.amount)} · ${fee.className ?: "All classes"}\n${fee.termName ?: "Term unavailable"} · ${if(fee.mandatory) "Mandatory" else "Optional"}",trailing={
                                    if(s.can(FinancePermissions.edit)||s.can(FinancePermissions.manage)) Box {
                                        SchoolOSIconAction(onClick={menu=true},enabled=enabled,description="Actions for ${fee.name}",icon=Icons.Default.MoreVert)
                                        DropdownMenu(menu,{menu=false}) {
                                            if(s.can(FinancePermissions.edit)) DropdownMenuItem(text={Text("Edit fee")},onClick={menu=false;feeEditor=FeeDraft(fee.id,fee.name,fee.amount?.number.orEmpty(),fee.mandatory,fee.classId,fee.category ?: "SCHOOL_FEES")})
                                            if(s.can(FinancePermissions.manage)) DropdownMenuItem(text={Text("Archive fee")},onClick={menu=false;feeArchive=fee})
                                        }
                                    }
                                })
                            }
                        }
                        "Bills" -> {
                            item { FinanceSectionTitle("Student bills","Server balances reflect confirmed invoice allocations") }
                            item { StudentSelection(s,enabled){studentPicker=true} }
                            if(s.studentId==null) item {FinanceHint("Choose a student to view invoices and pay online.")}
                            else if(s.bills.isEmpty() && !s.loading) item {FinanceHint("No bills returned for this student. If generation was requested, refresh after it finishes.")}
                            items(s.bills,key={it.id}) { bill ->
                                SchoolOSListRow(bill.name,"${feeCategoryLabel(bill.category)} · Total ${money(bill.total)} · Paid ${money(bill.paid)}\nBalance ${money(bill.balance)}${if(s.can(FinancePermissions.payments) && bill.balance!=null && bill.balance>FinanceMoney.zero) " · Tap to pay" else ""}",onClick=if(enabled && s.can(FinancePermissions.payments) && bill.balance!=null && bill.balance>FinanceMoney.zero) {{invoice=bill}} else null,trailing={FinanceStatus(bill.status)})
                            }
                            if (s.paymentInstructions?.manualPaymentEnabled == true && s.can(FinancePermissions.payments)) item {
                                val info = s.paymentInstructions
                                FinanceHint(listOfNotNull(info?.bankDetails, info?.paymentInstructions).joinToString("\n"))
                                SchoolOSCenteredAction {
                                    SchoolOSOutlinedButton(onClick = {
                                        s.bills.firstOrNull { it.balance != null && it.balance > FinanceMoney.zero }?.let { manualBill = it }
                                    }, enabled = enabled && s.bills.any { it.balance != null && it.balance > FinanceMoney.zero }) {
                                        Text("Pay by bank transfer")
                                    }
                                }
                            }
                        }
                        "Payments" -> {
                            item { FinanceSectionTitle("Payments & receipts","Tap a settled payment for receipt preview, PDF download and printing") }
                            item { StudentSelection(s,enabled){studentPicker=true} }
                            if(s.can(FinancePermissions.record)) item {SchoolOSCenteredAction {SchoolOSButton(onClick={record=true},enabled=enabled && s.studentId!=null && !s.uncertain){SchoolOSButtonIcon(Icons.Default.Add,null);Text("Record payment")}}}
                            if(s.can(FinancePermissions.payments)) item {
                                var reference by rememberSaveable { mutableStateOf(s.reference) }
                                var only by rememberSaveable { mutableStateOf(false) }
                                SchoolOSTextField(reference,{reference=it},"Payment reference",enabled=enabled)
                                Row(verticalAlignment=Alignment.CenterVertically){Checkbox(only,{only=it},enabled=enabled && s.studentId!=null);Text("Selected student only",style=MaterialTheme.typography.bodyMedium)}
                                SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={vm.searchTransactions(reference,only)},enabled=enabled && (!only || s.studentId!=null)){Text("Search")}}
                                SchoolOSDropdownField("Status", s.statusFilter.ifBlank { "All statuses" },
                                    listOf("" to "All statuses", "PENDING" to "Waiting", "SUCCESSFUL" to "Paid",
                                        "MANUALLY_VERIFIED" to "Verified by staff", "FAILED" to "Failed", "CANCELLED" to "Cancelled",
                                        "REFUNDED" to "Refunded"), { vm.filterTransactions(it) }, enabled = enabled)
                                SchoolOSDropdownField("Sort", when (s.sortBy to s.direction) {
                                    "createdAt" to "desc" -> "Newest first"
                                    "createdAt" to "asc" -> "Oldest first"
                                    "amount" to "desc" -> "Highest amount"
                                    "amount" to "asc" -> "Lowest amount"
                                    else -> "${s.sortBy} ${s.direction}"
                                }, listOf("createdAt:desc" to "Newest first", "createdAt:asc" to "Oldest first",
                                    "amount:desc" to "Highest amount", "amount:asc" to "Lowest amount",
                                    "status:asc" to "Status A–Z"), { selected ->
                                    val parts = selected.split(":")
                                    vm.sortTransactions(parts[0], parts.getOrNull(1) ?: "desc")
                                }, enabled = enabled)
                            }
                            if(s.transactions.isEmpty() && !s.loading) item {FinanceHint(if(s.can(FinancePermissions.payments)) "No matching payments." else "Payment view permission is needed to search the ledger.")}
                            items(s.transactions,key={it.id}) { tx -> SchoolOSListRow(tx.reference.ifBlank{"Payment ${tx.id.take(8)}"},"${money(tx.amount)} · ${tx.studentName}\n${tx.method.replace('_',' ')} · ${readableFinanceDate(tx.createdAt)}",onClick=if(enabled){{selectedTx=tx}}else null,trailing={Row(verticalAlignment=Alignment.CenterVertically) {
                                FinanceStatus(tx.status)
                                if(tx.settled && s.can(FinancePermissions.receipt)) SchoolOSIconAction(
                                    onClick={selectedTx=tx;vm.receipt(tx,false)},enabled=enabled,
                                    description="View payment receipt",icon=Icons.Default.Receipt)
                            }}) }
                            if(s.transactionMore) item {SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick=vm::moreTransactions,enabled=enabled){Text("Load more payments")}}}
                        }
                        "Settings" -> {
                            item { FinanceSectionTitle("Payment settings", "Bank details, base currency and Paystack credentials") }
                            item {
                                SchoolOSDropdownField("Base currency", "${s.currency.code} · ${s.currency.symbol}",
                                    listOf("NGN", "USD", "GBP", "EUR", "KES", "GHS", "ZAR", "CAD").map { it to it },
                                    { vm.saveCurrency(it) }, enabled = enabled)
                                FinanceHint("Applied across fees, bills, payments and receipts, including the parent portal.")
                            }
                            val settings = s.paymentSettings
                            if (settings == null) item { FinanceHint("Payment settings are not available for this campus.") }
                            else {
                                item {
                                    SchoolOSKeyValueRow("Provider", settings.paymentProvider)
                                    SchoolOSKeyValueRow("Secret key", if (settings.paystackSecretConfigured) "Configured" else "Using deployment-wide key")
                                    SchoolOSKeyValueRow("Manual bank payment", if (settings.manualPaymentEnabled) "Enabled" else "Disabled")
                                    FinanceHint(settings.bankDetails?.takeIf { it.isNotBlank() } ?: "No bank details saved yet.")
                                }
                                item {
                                    SchoolOSCenteredAction {
                                        SchoolOSButton(onClick = { settingsEditor = PaymentSettingsDraft(
                                            settings.manualPaymentEnabled, settings.bankDetails.orEmpty(),
                                            settings.paymentInstructions.orEmpty(), settings.paymentProvider,
                                            settings.paystackPublicKey.orEmpty(), "") }, enabled = enabled) {
                                            Text("Edit payment settings")
                                        }
                                    }
                                }
                            }
                        }
                        "Reports" -> {
                            item {FinanceSectionTitle("Campus financial summary","Reported by the backend; no local balance estimates")}
                            val report=s.report
                            if(report!=null) item {
                                SchoolOSKeyValueRow("Payments counted",report.count?.toString() ?: "-")
                                val net = (report.successful ?: FinanceMoney.zero) - (report.adjusted ?: FinanceMoney.zero)
                                SchoolOSKeyValueRow("Money received",money(report.successful))
                                SchoolOSKeyValueRow("Reversed or refunded",money(report.adjusted))
                                SchoolOSKeyValueRow("Net collected",money(net))
                                SchoolOSKeyValueRow("Generated",readableFinanceDate(report.generatedAt))
                                FinanceHint("Money received is successful and verified payments. Net collected is received minus refunds and reversals. Adjustments are ledger records. They do not initiate a gateway refund or change the original transaction status.")
                            }
                            if (s.can(FinancePermissions.payments)) item {
                                FinanceSectionTitle("Drill down into payments", "Jump to matching ledger entries")
                                SchoolOSActionGroup {
                                    SchoolOSOutlinedButton(
                                        onClick = { vm.filterTransactions("SUCCESSFUL"); tab = "Payments" },
                                        enabled = enabled
                                    ) { Text("Paid") }
                                    SchoolOSOutlinedButton(
                                        onClick = { vm.filterTransactions("MANUALLY_VERIFIED"); tab = "Payments" },
                                        enabled = enabled
                                    ) { Text("Verified") }
                                    SchoolOSOutlinedButton(
                                        onClick = { vm.filterTransactions("PENDING"); tab = "Payments" },
                                        enabled = enabled
                                    ) { Text("Waiting") }
                                    SchoolOSOutlinedButton(
                                        onClick = { vm.filterTransactions("REFUNDED"); tab = "Payments" },
                                        enabled = enabled
                                    ) { Text("Refunded") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    feeEditor?.let { initial -> FeeForm(s,initial,{feeEditor=null},vm::saveFee) }
    if(record && s.studentId!=null) PaymentForm(s,{record=false},vm::record)
    invoice?.let { bill -> CheckoutForm(s,bill,{invoice=null}) {email,amount->vm.checkout(email,mapOf(bill.id to amount))} }
    if(studentPicker) StudentPicker(s,vm,{studentPicker=false})
    feeArchive?.let { fee -> FinanceConfirm("Archive ${fee.name}?","This retires the fee from future billing. Existing invoices remain on the server.",s.busy,{feeArchive=null}){vm.archive(fee.id)} }
    if(generate) FinanceConfirm("Generate term bills?","${s.sessions.find{it.id==s.sessionId}?.name} · ${s.terms.find{it.id==s.termId}?.name}\nThe server queues bill generation for this campus. Completion must be checked by refreshing student bills.",s.busy,{generate=false}){vm.generate()}
    manualBill?.let { bill -> ManualTransferForm(bill, s, { manualBill = null }) { amount, reference, name, bytes ->
        vm.submitManual(bill, amount, reference, name, bytes)
    } }
    settingsEditor?.let { draft -> PaymentSettingsForm(draft, s, { settingsEditor = null }, vm::savePaymentSettings) }
    s.proof?.let { bytes -> FinanceDocumentWindow("Uploaded receipt", vm::clearProof) { ReceiptPreview(bytes) } }
    selectedTx?.let { original ->
        val tx=s.transactions.find{it.id==original.id} ?: original
        if(action==null && s.receipt==null && s.printedReceipt==null) SchoolOSSheet("Payment details",{selectedTx=null}) {
            SchoolOSKeyValueRow("Reference",tx.reference)
            SchoolOSKeyValueRow("Amount",money(tx.amount))
            SchoolOSKeyValueRow("Method",tx.method.replace('_',' '))
            SchoolOSKeyValueRow("Created",readableFinanceDate(tx.createdAt))
            FinanceStatus(tx.status)
            if(s.can(FinancePermissions.verify)&&tx.status=="PENDING") SchoolOSListRow("Verify manually","Checks this pending payment and records it as cash",onClick=if(enabled){{action="verify"}}else null,icon=Icons.Default.CheckCircle)
            if(s.can(FinancePermissions.payments)&&tx.status=="PENDING"&&tx.method!="BANK_TRANSFER"&&tx.reference.isNotBlank()) SchoolOSListRow("Verify online payment","Check settlement status with the payment provider",onClick=if(enabled){{vm.verifyCheckout(tx.reference)}}else null,icon=Icons.Default.Sync)
            if(s.can(FinancePermissions.verify)&&tx.status=="PENDING") SchoolOSListRow("Reject payment","Requires a reason recorded in the audit log",onClick=if(enabled){{action="reject"}}else null,icon=Icons.Default.Cancel)
            if(tx.method=="BANK_TRANSFER") SchoolOSListRow("View uploaded proof",onClick=if(enabled){{vm.loadProof(tx)}}else null,icon=Icons.Default.Attachment)
            if(tx.settled && s.can(FinancePermissions.refund)) SchoolOSListRow("Record refund adjustment","Ledger adjustment; no gateway payout",onClick=if(enabled){{action="refund"}}else null,icon=Icons.Default.Undo)
            if(tx.settled && s.can(FinancePermissions.reverse)) SchoolOSListRow("Record reversal adjustment","Requires an amount and audit reason",onClick=if(enabled){{action="reverse"}}else null,icon=Icons.Default.Restore)
            if(tx.settled) {
                if(s.can(FinancePermissions.receipt)) SchoolOSListRow("View receipt",onClick=if(enabled){{vm.receipt(tx,false)}}else null,icon=Icons.Default.Receipt)
                if(s.can(FinancePermissions.receiptGenerate)) SchoolOSListRow("Generate receipt",onClick=if(enabled){{vm.receipt(tx,true)}}else null,icon=Icons.Default.ReceiptLong)
                if(s.can(FinancePermissions.receiptPrint) && s.can(FinancePermissions.receipt)) SchoolOSListRow("Printable receipt",onClick=if(enabled){{vm.printReceipt(tx)}}else null,icon=Icons.Default.Print)
            } else FinanceHint("Receipts become available after server-confirmed settlement.")
            s.error?.let{FinanceError(it)}
        }
        action?.let { mode -> AdjustmentForm(s,tx,mode,{action=null}) {amount,reason->
            when(mode) {
                "verify" -> vm.verify(tx,reason)
                "reject" -> vm.reject(tx,reason)
                else -> vm.adjust(tx,mode=="refund",amount,reason)
            }
        } }
    }
    s.receipt?.takeIf { !s.receiptPdf }?.let { receipt -> SchoolOSSheet("Receipt",vm::clearReceipt) {
        if(s.can(FinancePermissions.receiptPrint)) SchoolOSCenteredAction {
            SchoolOSButton(onClick=vm::showReceiptPdf) { SchoolOSButtonIcon(Icons.Default.Print,null); Text("Download / print PDF") }
        }
        SchoolOSKeyValueRow("Student name (fee paid for)",receiptStudentName(receipt,s.receiptTransaction))
        SchoolOSKeyValueRow("Reference",receipt.reference)
        SchoolOSKeyValueRow("Amount",money(receipt.amount))
        SchoolOSKeyValueRow("Method",receipt.method.replace('_',' '))
        SchoolOSKeyValueRow("Issued",readableFinanceDate(receipt.issuedAt))
        FinanceStatus(receipt.status)
        receipt.items.forEach{(name,amount)->SchoolOSKeyValueRow(name,money(amount))}
        receipt.url?.takeIf{it.startsWith("https://")}?.let{url->SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={uri.openUri(url)}){Text("Open receipt document")}}}
    } }
    if(s.receiptPdf) s.receipt?.let { receipt ->
        FinanceDocumentWindow("Payment receipt",vm::clearReceipt) {
            var error by remember { mutableStateOf<String?>(null) }
            error?.let { FinanceError(it) }
            ReportCardPdfDocument(receiptHtml(receipt,s.receiptTransaction),
                "receipt-${s.receiptTransaction?.id ?: "payment"}.pdf",
                s.can(FinancePermissions.receiptPrint),Modifier.fillMaxSize(),{error=it})
        }
    }
    s.checkout?.let { checkout ->
        FinanceDocumentWindow("Secure Paystack checkout",vm::checkoutClosed) {
            Text("${checkout.reference} · ${money(checkout.amount)}",style=MaterialTheme.typography.bodySmall)
            FinanceHint("Close checkout to refresh payment status from the server. A checkout page is not proof of payment.")
            var error by remember(checkout.id) { mutableStateOf<String?>(null) }
            error?.let { FinanceError(it) }
            if(isPaystackCheckout(checkout.url)) FinanceCheckoutView(checkout.url,Modifier.fillMaxSize(),{error=it})
            else FinanceError("The server returned an unsupported checkout address.")
        }
    }
}

internal fun isPaystackCheckout(url: String): Boolean = Regex("https://checkout\\.paystack\\.com/[A-Za-z0-9_/?=&%.-]+").matches(url)
internal fun readableFinanceDate(value: String?): String = value?.let {
    val date=it.take(10);val parts=date.split('-');val months=listOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec")
    if(parts.size!=3) it else { val month=parts[1].toIntOrNull()?.minus(1);val day=parts[2].toIntOrNull();if(month==null || month !in months.indices || day==null)it else "$day ${months[month]} ${parts[0]}" }
} ?: "—"
private var displaySymbol: String = "NGN "
private fun money(amount: FinanceMoney?) = amount?.let{"$displaySymbol${it.display()}"} ?: "—"
@Composable private fun FinanceHint(text: String) {Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
@Composable private fun FinanceError(text: String) {SchoolOSErrorBanner(text)}
@Composable private fun FinanceSectionTitle(title:String,subtitle:String){SchoolOSSectionHeading(title,subtitle)}
@Composable private fun FinanceStatus(value:String){SchoolOSStatusPill(value.replace('_',' ').lowercase().replaceFirstChar{it.uppercase()},when(value){"SUCCESSFUL","MANUALLY_VERIFIED","PAID"->SchoolOSStatus.Success;"FAILED"->SchoolOSStatus.Error;"PENDING","PARTIALLY_PAID"->SchoolOSStatus.Warning;else->SchoolOSStatus.Neutral})}
@Composable private fun StudentSelection(s:FinanceState,enabled:Boolean,onClick:()->Unit){SchoolOSListRow(s.studentName,"Select a student or linked child",icon=Icons.Default.Person,onClick=if(enabled)onClick else null,trailing={SchoolOSActionIcon(Icons.Default.ChevronRight,null)})}
@Composable private fun FinanceConfirm(title:String,message:String,busy:Boolean,onDismiss:()->Unit,onConfirm:()->Unit){AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text(title)},text={Text(message)},confirmButton={SchoolOSTextButton(onClick=onConfirm,enabled=!busy){Text(if(busy)"Working…" else "Confirm")}},dismissButton={SchoolOSTextButton(onClick=onDismiss,enabled=!busy){Text("Cancel")}})}

@Composable private fun FeeForm(s:FinanceState,initial:FeeDraft,onClose:()->Unit,onSave:(FeeDraft)->Unit){
    var draft by remember(initial){mutableStateOf(initial)}
    val options=listOf(FinanceChoice("","All classes"))+s.classes
    SchoolOSFormContainer(if(initial.id==null)"Add fee" else "Edit fee",onClose,{onSave(draft)},
        valid=!s.uncertain && draft.name.isNotBlank() && FinanceMoney.input(draft.amount)!=null && (draft.classId==null || s.classes.any{it.id==draft.classId} || draft.classId==initial.classId),changed=draft!=initial,busy=s.busy,error=s.error){
        SchoolOSTextField(draft.name,{draft=draft.copy(name=it)},"Fee name")
        SchoolOSDropdownField("Fee category",feeCategoryLabel(draft.category),listOf("SCHOOL_FEES" to "School fees","OTHER_FEES" to "Other fees"),{draft=draft.copy(category=it)})
        FinanceHint("School fees and other fees are reported separately, including in report-card fee clearance policies.")
        SchoolOSTextField(draft.amount,{draft=draft.copy(amount=it)},"Amount (${s.currency.code})",keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        if(s.can("CLASS_VIEW")) SchoolOSDropdownField("Applies to",options.find{it.id==draft.classId.orEmpty()}?.name ?: "Assigned class",options.filter{initial.classId==null || it.id.isNotEmpty()}.map{it.id to it.name},{draft=draft.copy(classId=it.ifEmpty{null})})
        else FinanceHint(if(initial.classId==null)"Applies to all classes. Class view permission is needed to choose a class." else "Existing class assignment will be retained.")
        Row(verticalAlignment=Alignment.CenterVertically){Text("Mandatory",Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium);Switch(draft.mandatory,{draft=draft.copy(mandatory=it)})}
        FinanceHint(if(initial.id==null)"The backend assigns new fees to this session's first term." else "Changes affect the fee definition. Existing bills remain managed by the server.")
    }
}
@Composable private fun PaymentForm(s:FinanceState,onClose:()->Unit,onSave:(PaymentDraft)->Unit){
    var amount by rememberSaveable{mutableStateOf("")};var method by rememberSaveable{mutableStateOf("CASH")};var reference by rememberSaveable{mutableStateOf("")};var note by rememberSaveable{mutableStateOf("")}
    SchoolOSFormContainer("Record payment",onClose,{onSave(PaymentDraft(s.studentId!!,amount,method,reference,note))},valid=!s.uncertain && FinanceMoney.input(amount)!=null,changed=amount.isNotBlank()||reference.isNotBlank()||note.isNotBlank()||method!="CASH",busy=s.busy,error=s.error,saveLabel="Record payment"){
        FinanceHint(s.studentName)
        SchoolOSTextField(amount,{amount=it},"Amount (${s.currency.code})",keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        SchoolOSDropdownField("Method",method.replace('_',' '),listOf("CASH","BANK_TRANSFER","CARD","USSD","ONLINE").map{it to it.replace('_',' ')},{method=it})
        SchoolOSTextField(reference,{reference=it},"Reference (optional)")
        SchoolOSTextField(note,{note=it},"Audit note (optional)",singleLine=false,maxLines=3)
        FinanceHint("This records a verified ledger payment. It does not allocate money to student invoices. Use online bill payment or verify an allocated pending transaction for invoice settlement.")
    }
}
@Composable private fun CheckoutForm(s:FinanceState,bill:StudentInvoice,onClose:()->Unit,onSave:(String,String)->Unit){
    var email by rememberSaveable{mutableStateOf("")};var amount by rememberSaveable{mutableStateOf(bill.balance?.number.orEmpty())}
    val parsedAmount=FinanceMoney.input(amount)
    SchoolOSFormContainer("Pay invoice online",onClose,{onSave(email,amount)},valid=!s.uncertain && Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(email.trim()) && parsedAmount!=null && bill.balance!=null && parsedAmount<=bill.balance,changed=email.isNotBlank()||amount!=bill.balance?.number,busy=s.busy,error=s.error,saveLabel="Create checkout"){
        FinanceHint("${s.studentName} · ${bill.name}")
        SchoolOSKeyValueRow("Outstanding",money(bill.balance))
        SchoolOSTextField(email,{email=it},"Payer email",keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email))
        SchoolOSTextField(amount,{amount=it},"Amount to pay (${s.currency.code})",keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        FinanceHint("Partial payment is supported up to the invoice balance. The server confirms payment through Paystack.")
    }
}
@Composable private fun AdjustmentForm(s:FinanceState,tx:FinanceTransaction,mode:String,onClose:()->Unit,onSave:(String,String)->Unit){
    var amount by rememberSaveable{mutableStateOf("")};var reason by rememberSaveable{mutableStateOf("")};var confirm by remember{mutableStateOf(false)}
    val verify=mode=="verify";val reject=mode=="reject";val parsed=FinanceMoney.input(amount)
    val title=if(verify)"Verify manual payment" else if(reject)"Reject payment" else "Record $mode adjustment"
    SchoolOSFormContainer(title,onClose,{confirm=true},valid=!s.uncertain && reason.isNotBlank() && (verify || reject || parsed!=null && tx.amount!=null && parsed<=tx.amount),changed=amount.isNotBlank()||reason.isNotBlank(),busy=s.busy,error=s.error,saveLabel="Review"){
        FinanceHint(tx.reference)
        SchoolOSKeyValueRow("Original amount",money(tx.amount))
        if(!verify && !reject) SchoolOSTextField(amount,{amount=it},"Adjustment amount",keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        SchoolOSTextField(reason,{reason=it},if(verify)"Verification note" else if(reject)"Rejection reason" else "Audit reason",singleLine=false,maxLines=4)
        FinanceHint(if(verify)"The backend records verification as CASH and applies existing invoice allocations." else if(reject)"The payment is marked FAILED and the reason is kept in the audit log." else "Records an adjustment only. No Paystack payout is initiated. The server checks previous adjustments against the payment amount.")
    }
    if(confirm) FinanceConfirm("Confirm $title?","${tx.reference}\n${if(verify)money(tx.amount) else "${s.currency.code} $amount"}\n$reason",s.busy,{confirm=false}){confirm=false;onSave(amount,reason)}
}
@Composable
private fun ManualTransferForm(bill: StudentInvoice, s: FinanceState, onClose: () -> Unit,
                               onSubmit: (String, String, String, ByteArray) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(bill.balance?.number.orEmpty()) }
    var reference by rememberSaveable { mutableStateOf("") }
    var fileName by remember { mutableStateOf<String?>(null) }
    var receiptBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pickerError by remember { mutableStateOf<String?>(null) }
    SchoolOSFormContainer("Pay by bank transfer", onClose, {
        receiptBytes?.let { onSubmit(amount, reference, fileName ?: "receipt.pdf", it) }
    }, valid = !s.uncertain && FinanceMoney.input(amount) != null && receiptBytes != null && reference.isNotBlank(),
        changed = amount != bill.balance?.number || reference.isNotBlank() || receiptBytes != null,
        busy = s.busy, error = s.error, saveLabel = "Submit receipt") {
        FinanceHint("${s.studentName} · ${bill.name}")
        SchoolOSKeyValueRow("Outstanding", money(bill.balance))
        SchoolOSTextField(reference, { reference = it }, "Transfer reference")
        SchoolOSTextField(amount, { amount = it }, "Amount", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Text("Upload the transfer receipt (PDF or image, up to 5 MB)", style = MaterialTheme.typography.bodySmall)
        ReceiptPicker(enabled = !s.busy, onPicked = { name, bytes ->
            fileName = name; receiptBytes = bytes; pickerError = null
        }, onError = { pickerError = it })
        pickerError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        fileName?.let { Text("Selected: $it", style = MaterialTheme.typography.bodySmall) }
        FinanceHint("The backend records this as a PENDING bank transfer. An accountant verifies it before the bill changes.")
    }
}

@Composable
private fun PaymentSettingsForm(initial: PaymentSettingsDraft, s: FinanceState, onClose: () -> Unit,
                                onSave: (PaymentSettingsDraft) -> Unit) {
    var draft by remember(initial) { mutableStateOf(initial) }
    SchoolOSFormContainer("Payment settings", onClose, { onSave(draft) },
        valid = !s.uncertain && draft.bankDetails.isNotBlank(), changed = draft != initial,
        busy = s.busy, error = s.error) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Accept manual bank transfers", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(draft.manualPaymentEnabled, { draft = draft.copy(manualPaymentEnabled = it) })
        }
        SchoolOSTextField(draft.bankDetails, { draft = draft.copy(bankDetails = it) },
            "Bank name, account name/number, routing details…", singleLine = false, maxLines = 6)
        SchoolOSTextField(draft.paymentInstructions, { draft = draft.copy(paymentInstructions = it) },
            "Instructions for parents", singleLine = false, maxLines = 3)
        SchoolOSTextField(draft.paystackPublicKey, { draft = draft.copy(paystackPublicKey = it) }, "Paystack public key")
        SchoolOSTextField(draft.paystackSecretKey, { draft = draft.copy(paystackSecretKey = it) },
            "Paystack secret key (leave blank to keep current)", singleLine = false, maxLines = 2)
        FinanceHint("The secret key is encrypted on the server and never shown again after saving.")
    }
}

@Composable private fun StudentPicker(s:FinanceState,vm:FinanceViewModel,onClose:()->Unit){
    var query by rememberSaveable{mutableStateOf("")}
    SchoolOSSheet("Choose student",onClose){
        if(s.can("STUDENT_VIEW")){
            SchoolOSTextField(query,{query=it},"Search name or admission number",enabled=!s.loading)
            SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={vm.searchStudents(query)},enabled=!s.loading){Text("Search students")}}
        } else FinanceHint("Your linked children are shown. Directory search requires student view permission.")
        if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        s.students.forEach { student->SchoolOSListRow(student.name,onClick=if(!s.loading){{vm.selectStudent(student.id);onClose()}}else null) }
        if(s.studentMore)SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={vm.searchStudents(query,true)},enabled=!s.loading){Text("Load more students")}}
        if(s.students.isEmpty()&&!s.loading)FinanceHint("No students available. Check your campus and permissions.")
        s.error?.let{FinanceError(it)}
    }
}

@Composable
private fun FinanceDocumentWindow(title: String, onClose: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                SchoolOSTopBar(title,leading={SchoolOSIconAction(onClick=onClose,description="Close and return",icon=Icons.Default.Close)})
                body()
            }
        }
    }
}

private fun feeCategoryLabel(value: String?): String = when (value) {
    "OTHER_FEES" -> "Other fees"
    "SCHOOL_FEES" -> "School fees"
    else -> "School fees"
}
