package com.empuci.schoolmgt.feature.library

import com.empuci.schoolmgt.core.network.*
import com.empuci.schoolmgt.core.ui.components.SchoolOSCalendar
import com.empuci.schoolmgt.feature.communication.commRows
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

internal fun JsonObject.libText(key:String)=(get(key) as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.libInt(key:String)=(get(key) as? JsonPrimitive)?.intOrNull
internal fun JsonObject.libLong(key:String)=(get(key) as? JsonPrimitive)?.longOrNull
internal fun libraryUuid(id:String)=Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(id)
data class LibraryBook(val id:String,val title:String,val author:String,val isbn:String,val category:String,
    val year:Int?,val copies:Int?,val available:Int?,val archived:Boolean,val branch:String?)
data class LibraryLoan(val id:String,val bookId:String?,val title:String,val borrower:String,val due:String,val issued:String?,val returned:String?,val status:String,val branch:String?,val borrowerName:String="Borrower details unavailable")
data class LibraryReport(val books:Long?,val copies:Long?,val available:Long?,val active:Long?,val overdue:Long?,val generated:String?)
data class LibraryPage<T>(val rows:List<T>,val page:Int,val more:Boolean)
data class BookDraft(val id:String?=null,val title:String="",val author:String="",val isbn:String="",val category:String="",val year:String="",val copies:String="1"){
    val valid get()=title.isNotBlank()&&author.isNotBlank()&&copies.toIntOrNull()?.let{it>=0}==true&&(year.isBlank()||year.toIntOrNull()?.let{it in 1..9999}==true)
}
internal fun book(row:JsonObject)=LibraryBook(row.libText("id")?:error("Missing book ID"),row.libText("title")?:"Untitled book",row.libText("author").orEmpty(),row.libText("isbn").orEmpty(),row.libText("category").orEmpty(),row.libInt("publishedYear"),row.libInt("totalCopies"),row.libInt("availableCopies"),(row["archived"] as? JsonPrimitive)?.booleanOrNull?:false,row.libText("branchId"))
internal fun loan(row:JsonObject)=LibraryLoan(row.libText("id")?:error("Missing loan ID"),row.libText("bookId"),row.libText("bookTitle")?:"Book",row.libText("borrowerId").orEmpty(),row.libText("dueDate").orEmpty(),row.libText("issuedAt"),row.libText("returnedAt"),row.libText("status")?:"UNKNOWN",row.libText("branchId"),row.libText("borrowerName")?:row.libText("studentName")?:"Borrower details unavailable")
internal fun bookDraft(b:LibraryBook)=BookDraft(b.id,b.title,b.author,b.isbn,b.category,b.year?.toString().orEmpty(),b.copies?.toString().orEmpty())
internal fun bookBody(d:BookDraft)=buildJsonObject{
    require(d.valid){"Enter title, author, nonnegative copies and a valid optional publication year"}
    put("title",d.title.trim());put("author",d.author.trim());put("isbn",d.isbn.trim());put("category",d.category.trim())
    put("totalCopies",d.copies.toInt());put("publishedYear",d.year.toIntOrNull()?.let{JsonPrimitive(it)}?:JsonNull)
}
enum class BorrowerType(val title:String){STUDENT("Student"),USER("Staff")}
internal fun issueBody(borrower:String,borrowerType:BorrowerType,due:String)=buildJsonObject{
    require(libraryUuid(borrower.trim())){"Select a borrower"}
    require(SchoolOSCalendar.epochMillis(due)!=null){"Choose a valid due date"}
    put("borrowerId",borrower.trim());put("borrowerType",borrowerType.name);put("dueDate",due)
}
data class BorrowerSection(val id:String,val name:String,val classId:String,val className:String)
data class BorrowerChoice(val id:String,val name:String,val reference:String) { val label get()=name+if(reference.isBlank()) "" else " · $reference" }
interface LibraryRepository{
    suspend fun borrowerUsers(page:Int):LibraryPage<BorrowerChoice> = error("Staff selection is unavailable")
    suspend fun borrowerSections():List<BorrowerSection> = error("Student selection is unavailable")
    suspend fun borrowerStudents(classId:String,sectionId:String,search:String,page:Int):LibraryPage<BorrowerChoice> = error("Student selection is unavailable")
    suspend fun books(archived:Boolean,page:Int):LibraryPage<LibraryBook>
    suspend fun book(id:String):LibraryBook
    suspend fun save(draft:BookDraft):LibraryBook
    suspend fun archive(id:String):LibraryBook
    suspend fun delete(id:String):LibraryBook = error("Deleting books is unavailable")
    suspend fun issue(id:String,borrower:String,borrowerType:BorrowerType,due:String):LibraryLoan
    suspend fun loans(page:Int):LibraryPage<LibraryLoan>
    suspend fun returnBook(id:String):LibraryLoan
    suspend fun report():LibraryReport
    suspend fun resolveStudent(identifier:String):BorrowerChoice
}
class LibraryApi(private val client:AuthenticatedSchoolApiClient):LibraryRepository{
    private val scope=SchoolRequestScope.ACTIVE_BRANCH
    private fun id(s:String)=s.also{require(libraryUuid(it)){"Invalid library record ID"}}
    private suspend fun list(path:String,page:Int,archived:Boolean?=null):Triple<List<JsonObject>,Int,Boolean>{
        require(page>=0)
        val raw=client.request(path,HttpMethod.Get,scope){url.parameters.append("page",page.toString());url.parameters.append("size","20");archived?.let{url.parameters.append("includeArchived",it.toString())}}.bodyAsText()
        return commRows(raw,page)
    }
    private suspend fun send(path:String,body:JsonObject?=null,method:HttpMethod=HttpMethod.Post):JsonObject{
        val raw=client.request(path,method,scope){if(body!=null){contentType(ContentType.Application.Json);setBody(body.toString())}}.bodyAsText()
        return Json.parseToJsonElement(raw).jsonObject
    }
    override suspend fun borrowerUsers(page:Int):LibraryPage<BorrowerChoice>{
        val(rows,p,more)=list("/staff",page)
        return LibraryPage(rows.filter{(it["active"] as? JsonPrimitive)?.booleanOrNull!=false}.mapNotNull{r->r.libText("id")?.let{BorrowerChoice(it,
            listOfNotNull(r.libText("firstName"),r.libText("otherNames"),r.libText("lastName")).filter{it.isNotBlank()}.joinToString(" ").ifBlank{"Staff member"},r.libText("email").orEmpty())}},p,more)
    }
    override suspend fun borrowerSections():List<BorrowerSection>{
        val raw=client.get("/academics/class-sections",scope).bodyAsText()
        return Json.parseToJsonElement(raw).jsonArray.mapNotNull{e->val r=e.jsonObject
            val section=r.libText("id");val cls=r.libText("classId")
            if(section==null||cls==null||(r["isActive"] as? JsonPrimitive)?.booleanOrNull==false)null
            else BorrowerSection(section,r.libText("name")?:"Section",cls,r.libText("className")?:"Class")
        }
    }
    override suspend fun borrowerStudents(classId:String,sectionId:String,search:String,page:Int):LibraryPage<BorrowerChoice>{
        val raw=client.request("/students",HttpMethod.Get,scope){
            url.parameters.append("classId",id(classId));url.parameters.append("classSectionId",id(sectionId))
            url.parameters.append("page",page.toString());url.parameters.append("size","20")
            if(search.isNotBlank())url.parameters.append("nameOrId",search.trim())
        }.bodyAsText()
        val(rows,p,more)=commRows(raw,page)
        return LibraryPage(rows.mapNotNull{r->r.libText("id")?.let{BorrowerChoice(it,
            listOfNotNull(r.libText("firstName"),r.libText("otherNames"),r.libText("lastName")).filter{it.isNotBlank()}.joinToString(" ").ifBlank{"Unnamed student"},r.libText("admissionNumber").orEmpty())}},p,more)
    }
    override suspend fun books(archived:Boolean,page:Int):LibraryPage<LibraryBook>{val(r,p,m)=list("/library/books",page,archived);return LibraryPage(r.map(::book),p,m)}
    override suspend fun book(id:String)=book(Json.parseToJsonElement(client.get("/library/books/${id(id)}",scope).bodyAsText()).jsonObject)
    override suspend fun save(draft:BookDraft)=book(send("/library/books"+(draft.id?.let{"/${id(it)}"}?:""),bookBody(draft),if(draft.id==null)HttpMethod.Post else HttpMethod.Put))
    override suspend fun archive(id:String)=book(send("/library/books/${id(id)}/archive"))
    override suspend fun delete(id:String)=book(send("/library/books/${id(id)}",null,HttpMethod.Delete))
    override suspend fun issue(id:String,borrower:String,borrowerType:BorrowerType,due:String)=loan(send("/library/books/${id(id)}/issue",issueBody(borrower,borrowerType,due)))
    override suspend fun loans(page:Int):LibraryPage<LibraryLoan>{
        val(rows,p,more)=list("/library/loans",page)
        return LibraryPage(rows.map(::loan),p,more)
    }
    override suspend fun returnBook(id:String)=loan(send("/library/loans/${id(id)}/return"))
    override suspend fun report()=Json.parseToJsonElement(client.get("/library/reports",scope).bodyAsText()).jsonObject.let{LibraryReport(it.libLong("totalBooks"),it.libLong("totalCopies"),it.libLong("availableCopies"),it.libLong("activeLoans"),it.libLong("overdueLoans"),it.libText("generatedAt"))}
    override suspend fun resolveStudent(identifier:String):BorrowerChoice{
        require(identifier.trim().length<=2048){"Student identifier is too long"}
        val body=buildJsonObject{put("identifier",identifier.trim())}
        val row=send("/library/student-scan",body)
        val id=row.libText("studentProfileId")?:error("Missing resolved student ID")
        val name=listOfNotNull(row.libText("firstName"),row.libText("lastName")).filter{it.isNotBlank()}.joinToString(" ").ifBlank{"Student"}
        val reference=row.libText("admissionNumber").orEmpty()
        return BorrowerChoice(id,name,reference)
    }
}
