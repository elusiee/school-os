package com.empuci.schoolmgt.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.scanning.ScanCoordinator
import com.empuci.schoolmgt.core.scanning.ScanEvent
import com.empuci.schoolmgt.core.scanning.ScanInputSource
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Clock

enum class LibraryTab(val title:String){BOOKS("Books"),LOANS("Loans"),REPORT("Summary")}
data class LibraryState(val branch:String?=null,val tab:LibraryTab=LibraryTab.BOOKS,val books:List<LibraryBook> = emptyList(),
    val loans:List<LibraryLoan> = emptyList(),val report:LibraryReport?=null,val page:Int=0,val more:Boolean=false,val includeArchived:Boolean=false,
    val selectedBook:LibraryBook?=null,val loading:Boolean=false,val busy:Boolean=false,val error:String?=null,val notice:String?=null,
    val borrowerType:BorrowerType=BorrowerType.STUDENT,val sections:List<BorrowerSection> = emptyList(),val borrowerClass:String="",val borrowerSection:String="",
    val students:List<BorrowerChoice> = emptyList(),val borrowerSearch:String="",val borrowerPage:Int=0,val borrowerMore:Boolean=false,
    val borrower:BorrowerChoice?=null,
    val completed:Int=0,val uncertain:LibraryTab?=null,val denied:Set<LibraryTab> = emptySet(),
    val studentScanOpen:Boolean=false,val studentScanProcessing:Boolean=false,val studentScanError:String?=null,val studentScanResult:BorrowerChoice?=null)
class LibraryViewModel(private val repository:LibraryRepository,private val session:SessionManager):ViewModel(){
    private val mutable=MutableStateFlow(LibraryState());val state=mutable.asStateFlow();private var work:Job?=null;private var generation=0
    private val scanCoordinator=ScanCoordinator()
    val scanCoordinatorForInput:ScanCoordinator get()=scanCoordinator
    private var scanJob:Job?=null
    init{viewModelScope.launch{combine(session.state,session.activeBranchId){s,b->(s as? SessionState.SignedIn)?.session to b}.distinctUntilChanged().collect{(user,branch)->
        work?.cancel();generation++;mutable.value=LibraryState(branch=if(user==null)null else branch);if(user!=null&&branch!=null)refresh()
    }}}
    private fun run(write:Boolean=false,block:suspend()->Unit){
        val s=mutable.value;if(s.busy||s.loading)return
        if(s.branch==null||session.state.value !is SessionState.SignedIn||session.activeBranchId.value!=s.branch){mutable.value=s.copy(error="Sign in and select a campus");return}
        if(write&&(s.uncertain!=null||s.tab in s.denied))return
        val token=generation;mutable.value=s.copy(loading=!write,busy=write,error=null)
        work=viewModelScope.launch{try{block()}catch(e:CancellationException){throw e}catch(e:Exception){if(token==generation)mutable.value=mutable.value.copy(error=e.message?:"Library request failed",
            denied=if(write&&e is SchoolApiHttpException&&e.statusCode==403)mutable.value.denied+s.tab else mutable.value.denied,
            uncertain=if(write&&e !is IllegalArgumentException&&(e !is SchoolApiHttpException||e.statusCode>=500))s.tab else mutable.value.uncertain)}finally{if(token==generation)mutable.value=mutable.value.copy(loading=false,busy=false)}}
    }
    private suspend fun load(more:Boolean=false){
        val s=mutable.value;val p=if(more)s.page+1 else 0
        when(s.tab){
            LibraryTab.BOOKS->{val r=repository.books(s.includeArchived,p);currentCoroutineContext().ensureActive();if(more)require(r.page>s.page){"Repeated book page"}
                val rows=r.rows.filter{it.branch==null||it.branch==s.branch}.filter{s.includeArchived||!it.archived}
                mutable.value=mutable.value.copy(books=if(more)(s.books+rows).distinctBy{it.id}else rows,page=r.page,more=r.more)}
            LibraryTab.LOANS->{val r=repository.loans(p);currentCoroutineContext().ensureActive();if(more)require(r.page>s.page){"Repeated loan page"}
                val rows=r.rows.filter{it.branch==null||it.branch==s.branch};mutable.value=mutable.value.copy(loans=if(more)(s.loans+rows).distinctBy{it.id}else rows,page=r.page,more=r.more)}
            LibraryTab.REPORT->{val r=repository.report();currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(report=r,more=false)}
        }
    }
    fun refresh()=run{load();if(mutable.value.uncertain==mutable.value.tab)mutable.value=mutable.value.copy(uncertain=null)}
    fun more()=run{if(mutable.value.more)load(true)}
    fun tab(value:LibraryTab){if(mutable.value.busy||mutable.value.loading)return;mutable.value=mutable.value.copy(tab=value,page=0,more=false,selectedBook=null,error=null);refresh()}
    fun archived(value:Boolean){if(mutable.value.busy||mutable.value.loading)return;mutable.value=mutable.value.copy(includeArchived=value,books=emptyList(),page=0,more=false);refresh()}
    fun openBook(id:String)=run{val r=repository.book(id);currentCoroutineContext().ensureActive();require(r.branch==null||r.branch==mutable.value.branch){"Book belongs to a different campus"};mutable.value=mutable.value.copy(selectedBook=r)}
    fun close(){mutable.value=mutable.value.copy(selectedBook=null)}
    private suspend fun completed(message:String){
        mutable.value=mutable.value.copy(completed=mutable.value.completed+1,notice=message,selectedBook=null)
        try{load()}catch(e:CancellationException){throw e}catch(e:Exception){mutable.value=mutable.value.copy(error="Operation confirmed. Refresh to reload library records: ${e.message.orEmpty()}",books=emptyList(),loans=emptyList(),more=false)}
    }
    fun save(draft:BookDraft)=run(true){
        require(draft.valid){"Check the book fields"}
        if(draft.id!=null)require(mutable.value.selectedBook?.id==draft.id){"Reopen the book before editing"}
        val r=repository.save(draft);currentCoroutineContext().ensureActive();check(r.branch==null||r.branch==mutable.value.branch){"Unexpected campus in saved book; refresh before retrying"};completed("Book saved")
    }
    fun archive(book:LibraryBook)=run(true){require(mutable.value.selectedBook?.id==book.id){"Reopen the book"};require(!book.archived);repository.archive(book.id);currentCoroutineContext().ensureActive();completed("Book archived")}
    fun delete(book:LibraryBook)=run(true){require(mutable.value.selectedBook?.id==book.id){"Reopen the book"};repository.delete(book.id);currentCoroutineContext().ensureActive();completed("Book deleted")}
    fun issue(book:LibraryBook,borrower:String,borrowerType:BorrowerType,due:String)=run(true){
        require(mutable.value.selectedBook?.id==book.id){"Reopen the book"}
        require(!book.archived&&book.available!=null&&book.available>0){"Reload book availability before issuing"}
        require(mutable.value.borrowerType==borrowerType&&mutable.value.borrower?.id==borrower){"Select a borrower from the current directory"}
        issueBody(borrower,borrowerType,due)
        repository.issue(book.id,borrower,borrowerType,due);currentCoroutineContext().ensureActive();completed("Loan recorded; availability is refreshed from the server")
    }
    private suspend fun loadBorrowers(more:Boolean=false){
        val s=mutable.value;if(s.borrowerType==BorrowerType.STUDENT&&(s.borrowerClass.isBlank()||s.borrowerSection.isBlank()))return
        val page=if(more)s.borrowerPage+1 else 0
        val r=if(s.borrowerType==BorrowerType.USER)repository.borrowerUsers(page) else repository.borrowerStudents(s.borrowerClass,s.borrowerSection,s.borrowerSearch,page)
        currentCoroutineContext().ensureActive();require(r.page==page){"Student page mismatch"}
        mutable.value=mutable.value.copy(students=if(more)(s.students+r.rows).distinctBy{it.id}else r.rows,borrowerPage=page,borrowerMore=r.more)
    }
    fun prepareBorrowers()=run{
        mutable.value=mutable.value.copy(students=emptyList(),borrower=null,borrowerMore=false,sections=emptyList(),borrowerClass="",borrowerSection="",borrowerSearch="",borrowerPage=0)
        val sections=if(mutable.value.borrowerType==BorrowerType.STUDENT)repository.borrowerSections()else emptyList();currentCoroutineContext().ensureActive();val first=sections.firstOrNull()
        mutable.value=mutable.value.copy(sections=sections,borrowerClass=first?.classId.orEmpty(),borrowerSection=first?.id.orEmpty(),students=emptyList(),borrower=null,borrowerSearch="",borrowerMore=false)
        loadBorrowers()
    }
    fun borrowerType(type:BorrowerType){
        if(mutable.value.loading||mutable.value.busy||mutable.value.borrowerType==type)return
        mutable.value=mutable.value.copy(borrowerType=type,borrower=null,students=emptyList(),borrowerMore=false)
        prepareBorrowers()
    }
    fun borrowerClass(id:String){
        if(mutable.value.loading||mutable.value.busy||mutable.value.borrowerType!=BorrowerType.STUDENT)return
        val section=mutable.value.sections.firstOrNull{it.classId==id}?:return
        mutable.value=mutable.value.copy(borrowerClass=id,borrowerSection=section.id,students=emptyList(),borrower=null,borrowerMore=false)
        run{loadBorrowers()}
    }
    fun borrowerSection(id:String){
        if(mutable.value.loading||mutable.value.busy||mutable.value.sections.none{it.id==id&&it.classId==mutable.value.borrowerClass})return
        mutable.value=mutable.value.copy(borrowerSection=id,students=emptyList(),borrower=null,borrowerMore=false)
        run{loadBorrowers()}
    }
    fun searchBorrowers(value:String){
        if(mutable.value.loading||mutable.value.busy)return
        mutable.value=mutable.value.copy(borrowerSearch=value,students=emptyList(),borrower=null,borrowerMore=false)
        run{loadBorrowers()}
    }
    fun moreBorrowers()=run{if(mutable.value.borrowerMore)loadBorrowers(true)}
    fun selectBorrower(id:String){if(!mutable.value.loading&&!mutable.value.busy)mutable.value=mutable.value.copy(borrower=mutable.value.students.firstOrNull{it.id==id})}
    fun returnBook(loan:LibraryLoan)=run(true){require(mutable.value.loans.any{it.id==loan.id}){"Reload loans"};require(loan.status=="ISSUED"){"Only an issued loan can be returned"};repository.returnBook(loan.id);currentCoroutineContext().ensureActive();completed("Return recorded")}
    fun clearNotice(){mutable.value=mutable.value.copy(notice=null)}
    fun openStudentScan(){scanJob?.cancel();scanJob=null;scanCoordinator.reset();mutable.value=mutable.value.copy(studentScanOpen=true,studentScanProcessing=false,studentScanError=null,studentScanResult=null)}
    fun closeStudentScan(){scanJob?.cancel();scanJob=null;scanCoordinator.reset();mutable.value=mutable.value.copy(studentScanOpen=false,studentScanProcessing=false,studentScanError=null,studentScanResult=null)}
    fun onStudentQrDetected(raw:String){if(mutable.value.studentScanOpen)consumeStudentScanEvent(scanCoordinator.offerPayload(raw,ScanInputSource.CAMERA,Clock.System.now().toEpochMilliseconds()))}
    fun onStudentHidScanEvents(events:List<ScanEvent>){if(mutable.value.studentScanOpen)events.forEach(::consumeStudentScanEvent)}
    fun rearmStudentScan(){scanCoordinator.rearm()}
    private fun consumeStudentScanEvent(event:ScanEvent){
        when(event){
            is ScanEvent.Accepted->processStudentScan(event.submissionId,event.result.payload)
            ScanEvent.Duplicate->Unit
            ScanEvent.Backpressure->mutable.value=mutable.value.copy(studentScanError="Too many scans are pending. Wait and retry.")
            is ScanEvent.Rejected->mutable.value=mutable.value.copy(studentScanError="The scan was incomplete or malformed. Resume scanner input and try again.")
        }
    }
    private fun processStudentScan(submissionId:Long,raw:String){
        if(mutable.value.studentScanProcessing||mutable.value.borrowerType!=BorrowerType.STUDENT){
            scanCoordinator.fail(submissionId);mutable.value=mutable.value.copy(studentScanError="Student ID scanning is available only for student borrowers.");return
        }
        mutable.value=mutable.value.copy(studentScanProcessing=true,studentScanError=null)
        scanJob=viewModelScope.launch{
            try{
                val student=repository.resolveStudent(raw.trim())
                if(!mutable.value.studentScanOpen){scanCoordinator.fail(submissionId);return@launch}
                val updated=(mutable.value.students+student).distinctBy{it.id}
                mutable.value=mutable.value.copy(students=updated,borrower=student,studentScanProcessing=false,studentScanResult=student)
                scanCoordinator.complete(submissionId,Clock.System.now().toEpochMilliseconds())
            }catch(e:CancellationException){throw e}catch(e:Exception){
                scanCoordinator.fail(submissionId)
                if(mutable.value.studentScanOpen)mutable.value=mutable.value.copy(studentScanProcessing=false,studentScanError="The student identifier could not be resolved. Check the card or barcode and retry.")
            }
        }
    }
    override fun onCleared(){scanJob?.cancel();scanCoordinator.dispose();work?.cancel();super.onCleared()}
}
