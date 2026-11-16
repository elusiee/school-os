package com.empuci.schoolmgt.feature.calendar

import com.empuci.schoolmgt.core.network.*
import com.empuci.schoolmgt.core.ui.components.SchoolOSCalendar
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

data class SchoolEvent(val id: String, val name: String, val start: String, val end: String,
    val closed: Boolean, val branchId: String?, val branchName: String?)
data class EventDraft(val id: String? = null, val name: String = "", val start: String = "",
    val end: String = "", val closed: Boolean = false, val schoolWide: Boolean = false) {
    val valid get() = name.isNotBlank() && SchoolOSCalendar.epochMillis(start)!=null &&
        SchoolOSCalendar.epochMillis(end)!=null && end>=start
}
internal fun JsonObject.eventText(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
internal fun parseEvent(row: JsonObject): SchoolEvent {
    val branch=row["branch"] as? JsonObject
    return SchoolEvent(row.eventText("id")?.takeIf { it.isNotBlank() } ?: error("Event ID missing"),
        row.eventText("name") ?: "Untitled event", row.eventText("startDate").orEmpty(),row.eventText("endDate").orEmpty(),
        (row["isSchoolClosed"] as? JsonPrimitive)?.booleanOrNull ?: false,branch?.eventText("id"),branch?.eventText("name"))
}
internal fun eventBody(draft: EventDraft, branch: String?): JsonObject {
    require(draft.valid) { "Enter a name and valid dates; end date must not precede start date" }
    require(draft.schoolWide || branch!=null) { "Choose a campus first" }
    return buildJsonObject {
        put("name",draft.name.trim());put("startDate",draft.start);put("endDate",draft.end)
        put("isSchoolClosed",draft.closed)
        put("branchId",if(draft.schoolWide) JsonNull else JsonPrimitive(branch))
    }
}
interface CalendarRepository {
    suspend fun events(branch: String): List<SchoolEvent>
    suspend fun save(draft: EventDraft, branch: String): SchoolEvent
    suspend fun delete(event: SchoolEvent)
}
class CalendarApi(private val client: AuthenticatedSchoolApiClient): CalendarRepository {
    private fun id(value: String) = value.also { require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(it)) { "Invalid event ID" } }
    override suspend fun events(branch: String): List<SchoolEvent> {
        val raw=client.get("/calendar-events",SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
        val array=Json.parseToJsonElement(raw) as? JsonArray ?: error("Expected calendar event list")
        return array.map { parseEvent(it.jsonObject) }.filter { it.branchId==null || it.branchId==branch }
    }
    override suspend fun save(draft: EventDraft, branch: String): SchoolEvent {
        val body=eventBody(draft,branch)
        val raw=client.request(if(draft.id==null) "/calendar-events" else "/calendar-events/${id(draft.id)}",
            if(draft.id==null) HttpMethod.Post else HttpMethod.Patch,
            if(draft.schoolWide) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH) {
                contentType(ContentType.Application.Json);setBody(body.toString())
            }.bodyAsText()
        return parseEvent(Json.parseToJsonElement(raw).jsonObject)
    }
    override suspend fun delete(event: SchoolEvent) {
        client.request("/calendar-events/${id(event.id)}",HttpMethod.Delete,
            if(event.branchId==null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH)
    }
}
internal fun draftOf(e: SchoolEvent) = EventDraft(e.id,e.name,e.start,e.end,e.closed,e.branchId==null)
internal fun eventOn(e: SchoolEvent, date: String) = e.start<=date && e.end>=date
internal fun monthDays(month: String): List<String?> {
    val first=SchoolOSCalendar.epochMillis("$month-01") ?: return emptyList()
    val offset=(((first/86400000L+3)%7+7)%7).toInt()
    val dates=(0..30).map { SchoolOSCalendar.isoFromEpochMillis(first+it*86400000L) }.takeWhile { it.startsWith(month) }
    return List<String?>(offset){null}+dates
}
internal fun nextMonth(month: String, delta: Int): String {
    val first=SchoolOSCalendar.epochMillis("$month-01") ?: return month
    val shifted=SchoolOSCalendar.isoFromEpochMillis(first+(if(delta>0)32L else -1L)*86400000L)
    return shifted.take(7)
}
