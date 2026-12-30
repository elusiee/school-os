package com.empuci.schoolmgt.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.core.scanning.ScanEvent
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun LibraryRoute(onBack:()->Unit,vm:LibraryViewModel=koinViewModel()){
    val state by vm.state.collectAsStateWithLifecycle();key(state.branch){LibraryScreen(state,vm,onBack)}
}
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun LibraryScreen(s:LibraryState,vm:LibraryViewModel,onBack:()->Unit){
    var query by rememberSaveable(s.tab){mutableStateOf("")};var editor by remember{mutableStateOf<BookDraft?>(null)}
    var issuing by remember{mutableStateOf<LibraryBook?>(null)};var archive by remember{mutableStateOf<LibraryBook?>(null)};var deleting by remember{mutableStateOf<LibraryBook?>(null)}
    var selectedLoan by remember{mutableStateOf<LibraryLoan?>(null)};var returning by remember{mutableStateOf<LibraryLoan?>(null)}
    val snackbar=remember{SnackbarHostState()};val active=!s.loading&&!s.busy&&s.branch!=null;val write=active&&s.uncertain==null&&s.tab !in s.denied
    SchoolOSNavigationDraftGuard(editor!=null||issuing!=null,s.busy)
    BackHandler(enabled=editor==null&&issuing==null&&archive==null&&deleting==null&&s.selectedBook==null&&selectedLoan==null&&returning==null){if(!s.busy)onBack()}
    LaunchedEffect(s.completed){editor=null;issuing=null;archive=null;deleting=null;returning=null;selectedLoan=null}
    LaunchedEffect(s.notice){s.notice?.let{snackbar.showSnackbar(it);vm.clearNotice()}}
    Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={SnackbarHost(snackbar)},topBar={
        SchoolOSTopBar("Library",leading={SchoolOSIconAction(onClick=onBack,enabled=!s.busy,description="Back",icon=Icons.Default.ArrowBack)},actions={
            SchoolOSIconAction(onClick=vm::refresh,enabled=active,description="Refresh library",icon=Icons.Default.Refresh)
            if(s.tab==LibraryTab.BOOKS)SchoolOSIconAction(onClick={editor=BookDraft()},enabled=write,description="Add book",icon=Icons.Default.Add)
        })
    }){padding->Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=SchoolOSSpace.md),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
        if(s.branch==null)Text("Select a campus to open the library.")
        s.error?.let{SchoolOSErrorBanner(it)}
        s.uncertain?.let{Text("The outcome is uncertain. Return to ${it.title}, refresh and review before retrying.",style=MaterialTheme.typography.bodySmall)}
        if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        SchoolOSSegmented(s.tab,LibraryTab.entries.map{it to it.title},{vm.tab(it)},enabled=active)
        if(s.tab!=LibraryTab.REPORT)SchoolOSTextField(query,{query=it},"Search loaded records",enabled=!s.busy)
        if(s.tab==LibraryTab.BOOKS)FilterChip(s.includeArchived,{vm.archived(!s.includeArchived)},enabled=active,label={Text("Include archived")})
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
            when(s.tab){
                LibraryTab.BOOKS->{
                    val rows=s.books.filter{listOf(it.title,it.author,it.isbn,it.category).any{v->v.contains(query,true)}}
                    if(rows.isEmpty()&&!s.loading)item{Text("No matching books loaded.")}
                    items(rows,key={it.id}){b->SchoolOSListRow(b.title,"${b.author}\n${b.available?.toString()?:"—"} available / ${b.copies?.toString()?:"—"} total${if(b.archived) " · Archived" else ""}",onClick=if(active){{vm.openBook(b.id)}}else null,icon=Icons.Default.MenuBook)}
                }
                LibraryTab.LOANS->{
                    val rows=s.loans.filter{it.title.contains(query,true)||it.borrowerName.contains(query,true)}
                    if(rows.isEmpty()&&!s.loading)item{Text("No matching loans loaded.")}
                    items(rows,key={it.id}){loan->SchoolOSListRow(loan.title,"Borrower: ${loan.borrowerName}\nDue: ${SchoolOSCalendar.friendly(loan.due)} · ${loan.status}",onClick={selectedLoan=loan},icon=Icons.Default.Book)}
                }
                LibraryTab.REPORT->{s.report?.let{r->
                    item{SchoolOSKeyValueRow("Books",r.books?.toString()?:"—");SchoolOSKeyValueRow("Total copies",r.copies?.toString()?:"—");SchoolOSKeyValueRow("Available copies",r.available?.toString()?:"—");SchoolOSKeyValueRow("Active loans",r.active?.toString()?:"—");SchoolOSKeyValueRow("Overdue loans",r.overdue?.toString()?:"—");SchoolOSKeyValueRow("Generated",r.generated?.replace('T',' ')?:"—")}
                };item{Text("Inventory and overdue totals are supplied by the backend.",style=MaterialTheme.typography.bodySmall)}}
            }
            if(s.more)item{SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick=vm::more,enabled=active){Text("Load more")}}}
        }
    }}
    s.selectedBook?.takeIf{editor==null&&issuing==null&&archive==null&&deleting==null}?.let{b->SchoolOSSheet(b.title,vm::close){
        SchoolOSKeyValueRow("Author",b.author);SchoolOSKeyValueRow("ISBN",b.isbn.ifBlank{"—"});SchoolOSKeyValueRow("Category",b.category.ifBlank{"—"})
        SchoolOSKeyValueRow("Published",b.year?.toString()?:"—");SchoolOSKeyValueRow("Copies",b.copies?.toString()?:"—");SchoolOSKeyValueRow("Available",b.available?.toString()?:"—")
        Text(if(b.archived)"Archived" else "Active",style=MaterialTheme.typography.labelMedium)
        SchoolOSCenteredAction{
            SchoolOSIconAction(onClick={editor=bookDraft(b)},enabled=write&&!b.archived,description="Edit book",icon=Icons.Default.Edit)
            SchoolOSButton(onClick={issuing=b;vm.prepareBorrowers()},enabled=write&&!b.archived&&(b.available?:0)>0){Text("Issue book")}
            SchoolOSOutlinedButton(onClick={archive=b},enabled=write&&!b.archived){Text("Archive")}
            SchoolOSOutlinedButton(onClick={deleting=b},enabled=write){Text("Delete permanently")}
        }
        s.error?.let{SchoolOSErrorBanner(it)}
    }}
    selectedLoan?.takeIf{returning==null}?.let{loan->SchoolOSSheet(loan.title,{selectedLoan=null}){
        SchoolOSKeyValueRow("Borrower",loan.borrowerName);SchoolOSKeyValueRow("Due",SchoolOSCalendar.friendly(loan.due));SchoolOSKeyValueRow("Status",loan.status)
        SchoolOSKeyValueRow("Issued",loan.issued?.replace('T',' ')?:"—");SchoolOSKeyValueRow("Returned",loan.returned?.replace('T',' ')?:"—")
        if(loan.status=="ISSUED")SchoolOSCenteredAction{SchoolOSButton(onClick={returning=loan},enabled=write){Text("Record return")}}
        s.error?.let{SchoolOSErrorBanner(it)}
    }}
    if(s.studentScanOpen)StudentScanSheet(s,vm)
    editor?.let{BookForm(it,s,{editor=null},vm::save)}
    issuing?.let{b->IssueForm(b,s,vm,{issuing=null}){type,borrower,due->vm.issue(b,borrower,type,due)}}
    archive?.let{b->LibraryConfirm("Archive book?","${b.title}\nExisting loans remain subject to backend rules.",s,{archive=null}){vm.archive(b)}}
    deleting?.let{b->LibraryConfirm("Delete book permanently?","${b.title}\nThis removes the book record. Archive it instead if you may need it again; the server rejects deletion when loans depend on it.",s,{deleting=null}){vm.delete(b)}}
    returning?.let{loan->LibraryConfirm("Record book return?","${loan.title}\nBorrower: ${loan.borrowerName}",s,{returning=null}){vm.returnBook(loan)}}
}
@Composable
private fun StudentScanSheet(s:LibraryState,vm:LibraryViewModel){
    var mode by remember(s.studentScanOpen){mutableStateOf("camera")}
    SchoolOSSheet("Scan student ID",vm::closeStudentScan){
        Text("Scans identify the borrower only. The book is still issued only after you review and confirm.",style=MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
            SchoolOSOutlinedButton(onClick={vm.rearmStudentScan();mode="camera"}){Text("Use camera")}
            SchoolOSOutlinedButton(onClick={vm.rearmStudentScan();mode="hid"}){Text("Use HID scanner")}
        }
        if(mode=="camera"){
            SchoolOSQrScanner(modifier=Modifier.fillMaxWidth().height(280.dp),active=!s.studentScanProcessing,onDetected=vm::onStudentQrDetected)
        }else{
            HidScanInput(label="Student ID card or barcode",coordinator=vm.scanCoordinatorForInput,onEvents=vm::onStudentHidScanEvents,enabled=!s.studentScanProcessing)
        }
        if(s.studentScanProcessing)LinearProgressIndicator(Modifier.fillMaxWidth())
        s.studentScanError?.let{SchoolOSErrorBanner(it)}
        s.studentScanResult?.let{result->SchoolOSCard{Column(verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){Text(result.label,style=MaterialTheme.typography.titleMedium);Text("Student selected. Review the issue form, then confirm the loan.",style=MaterialTheme.typography.bodySmall)}}}
    }
}
@Composable
internal fun BookForm(initial:BookDraft,s:LibraryState,onClose:()->Unit,onSave:(BookDraft)->Unit){
    var title by remember(initial){mutableStateOf(initial.title)};var author by remember(initial){mutableStateOf(initial.author)}
    var isbn by remember(initial){mutableStateOf(initial.isbn)};var category by remember(initial){mutableStateOf(initial.category)}
    var year by remember(initial){mutableStateOf(initial.year)};var copies by remember(initial){mutableStateOf(initial.copies)}
    val draft=initial.copy(title=title,author=author,isbn=isbn,category=category,year=year,copies=copies)
    SchoolOSFormContainer(if(initial.id==null)"Add book" else "Edit book",onClose,{onSave(draft)},valid=draft.valid&&s.uncertain==null&&s.tab !in s.denied,changed=draft!=initial,busy=s.busy,error=s.error){
        SchoolOSTextField(title,{title=it},"Title");SchoolOSTextField(author,{author=it},"Author");SchoolOSTextField(isbn,{isbn=it},"ISBN (optional)")
        SchoolOSTextField(category,{category=it},"Category (optional)");SchoolOSTextField(year,{year=it},"Publication year (optional)",keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))
        SchoolOSTextField(copies,{copies=it},"Total copies",keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))
        Text("The server validates stock changes against active loans.",style=MaterialTheme.typography.bodySmall)
    }
}
@Composable
internal fun IssueForm(book:LibraryBook,s:LibraryState,vm:LibraryViewModel,onClose:()->Unit,onIssue:(BorrowerType,String,String)->Unit){
    var due by remember{mutableStateOf("")};var confirm by remember{mutableStateOf(false)}
    SchoolOSFormContainer("Issue ${book.title}",onClose,{confirm=true},valid=s.borrower!=null&&!s.loading&&SchoolOSCalendar.epochMillis(due)!=null&&s.uncertain==null&&s.tab !in s.denied,changed=s.borrower!=null||due.isNotBlank(),busy=s.busy,error=s.error,saveLabel="Review issue"){
        BorrowerFields(s,vm)
        SchoolOSDateField(due,{due=it},"Due date")
    }
    if(confirm)s.borrower?.let{borrower->LibraryConfirm("Confirm book issue?","${book.title}\n${s.borrowerType.title}: ${borrower.label}\nDue: ${SchoolOSCalendar.friendly(due)}",s,{confirm=false}){confirm=false;onIssue(s.borrowerType,borrower.id,due)}}
}
@Composable
internal fun BorrowerFields(s:LibraryState,vm:LibraryViewModel){
    var search by remember(s.borrowerType){mutableStateOf("")}
    val active=!s.busy&&!s.loading
    SchoolOSSegmented(s.borrowerType,BorrowerType.entries.map{it to it.title},vm::borrowerType,enabled=active)
    if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(s.borrowerType==BorrowerType.STUDENT){
        SchoolOSDropdownField("Class",s.sections.firstOrNull{it.classId==s.borrowerClass}?.className.orEmpty(),s.sections.distinctBy{it.classId}.map{it.classId to it.className},vm::borrowerClass,enabled=active)
        SchoolOSDropdownField("Class section",s.sections.firstOrNull{it.id==s.borrowerSection}?.name.orEmpty(),s.sections.filter{it.classId==s.borrowerClass}.map{it.id to it.name},vm::borrowerSection,enabled=active)
        SchoolOSOutlinedButton(onClick=vm::openStudentScan,enabled=active){Text("Scan student ID")}
    }else SchoolOSTextField(search,{search=it},"Search loaded staff by name or email",enabled=active)
    val choices=if(s.borrowerType==BorrowerType.USER)s.students.filter{it.label.contains(search,true)}else s.students
    SchoolOSDropdownField("Borrower",s.borrower?.label.orEmpty(),choices.map{it.id to it.label},vm::selectBorrower,enabled=active)
    if(choices.isEmpty()&&!s.loading)Text("No matching borrowers loaded. Search, load more or retry.")
    if(s.borrowerMore)SchoolOSOutlinedButton(onClick=vm::moreBorrowers,enabled=active){Text("Load more ${if(s.borrowerType==BorrowerType.STUDENT) "students" else "staff"}")}
    SchoolOSOutlinedButton(onClick=vm::prepareBorrowers,enabled=active){Text("Reload borrowers")}
 }

@Composable
private fun LibraryConfirm(title:String,summary:String,s:LibraryState,onClose:()->Unit,onConfirm:()->Unit){
    AlertDialog(onDismissRequest={if(!s.busy)onClose()},title={Text(title)},text={Column{Text(summary);s.error?.let{SchoolOSErrorBanner(it)}}},
        dismissButton={SchoolOSTextButton(onClick=onClose,enabled=!s.busy){Text("Cancel")}},confirmButton={SchoolOSButton(onClick=onConfirm,enabled=!s.busy&&s.uncertain==null&&s.tab !in s.denied){Text(if(s.busy)"Submitting…" else "Confirm")}})
}
