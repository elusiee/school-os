package com.empuci.schoolmgt.feature.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.attendance.data.nowAttendanceMillis
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CalendarRoute(onBack: ()->Unit, vm: CalendarViewModel=koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    key(state.branch) { CalendarScreen(state,vm,onBack) }
}
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun CalendarScreen(s: CalendarState, vm: CalendarViewModel, onBack: ()->Unit, today: String=SchoolOSCalendar.isoFromEpochMillis(nowAttendanceMillis())) {
    var month by rememberSaveable { mutableStateOf(today.take(7)) }
    var selectedDate by rememberSaveable { mutableStateOf(today) }
    var agenda by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var closedOnly by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<EventDraft?>(null) }
    var deleting by remember { mutableStateOf<SchoolEvent?>(null) }
    val snackbar=remember { SnackbarHostState() }
    val active=!s.loading&&!s.busy&&s.branch!=null
    val write=active&&!s.denied&&!s.uncertain
    val selected=s.events.find{it.id==selectedId}
    SchoolOSNavigationDraftGuard(editor!=null,s.busy)
    BackHandler(enabled=editor==null && selected==null && deleting==null) {if(!s.busy)onBack()}
    LaunchedEffect(s.completed){editor=null;deleting=null;selectedId=null}
    LaunchedEffect(s.notice){s.notice?.let{snackbar.showSnackbar(it);vm.clearNotice()}}
    Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={SnackbarHost(snackbar)},topBar={
        SchoolOSTopBar("Calendar & events",leading={SchoolOSIconAction(onClick=onBack,enabled=!s.busy,description="Back",icon=Icons.Default.ArrowBack)},actions={
            SchoolOSIconAction(onClick=vm::refresh,enabled=active,description="Refresh calendar",icon=Icons.Default.Refresh)
            SchoolOSIconAction(onClick={editor=EventDraft(start=selectedDate,end=selectedDate)},enabled=write,description="Add event",icon=Icons.Default.Add)
        })
    }){padding->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=SchoolOSSpace.md),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
            if(s.branch==null) Text("Select a campus to open the calendar.")
            s.error?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
            if(s.uncertain) Text("The outcome is uncertain. Refresh and review events before retrying.",style=MaterialTheme.typography.bodySmall)
            if(s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            SchoolOSTextField(query,{query=it},"Search events",enabled=!s.busy)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
                FilterChip(!agenda,{agenda=false},label={Text("Month")})
                FilterChip(agenda,{agenda=true},label={Text("Agenda")})
                FilterChip(closedOnly,{closedOnly=!closedOnly},label={Text("School closures")})
            }
            if(!agenda){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    SchoolOSIconAction(onClick={month=nextMonth(month,-1)},description="Previous month",icon=Icons.Default.ChevronLeft)
                    Text(SchoolOSCalendar.friendly("$month-01").substringAfter(' '),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    SchoolOSIconAction(onClick={month=today.take(7);selectedDate=today},description="Today (UTC)",icon=Icons.Default.Today)
                    SchoolOSIconAction(onClick={month=nextMonth(month,1)},description="Next month",icon=Icons.Default.ChevronRight)
                }
                val days=monthDays(month)
                Row{listOf("M","T","W","T","F","S","S").forEach{Text(it,Modifier.weight(1f),style=MaterialTheme.typography.labelSmall)}}
                days.chunked(7).forEach{week->Row(Modifier.fillMaxWidth()){
                    (0..6).forEach{i->val day=week.getOrNull(i)
                        val hasEvent=day!=null&&s.events.any{eventOn(it,day)}
                        Surface(Modifier.weight(1f).heightIn(min=SchoolOSSize.touch)
                            .semantics { if(day!=null) { contentDescription=SchoolOSCalendar.friendly(day)+(if(hasEvent) ", has events" else ""); this.selected=day==selectedDate } }
                            .clickable(enabled=day!=null){selectedDate=day!!},shape=SchoolOSShape.control,
                            color=if(day==selectedDate)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface){
                            Box(contentAlignment=Alignment.Center){Text(day?.takeLast(2)?.trimStart('0').orEmpty()+(if(hasEvent) " •" else ""),style=MaterialTheme.typography.labelMedium)}
                        }
                    }
                }}
                Text(SchoolOSCalendar.friendly(selectedDate),style=MaterialTheme.typography.titleSmall)
            }
            val rows=s.events.filter{(!closedOnly||it.closed)&&it.name.contains(query,true)&&(agenda||eventOn(it,selectedDate))}.sortedWith(compareBy({it.start},{it.name}))
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
                if(rows.isEmpty()&&!s.loading)item{Text(if(agenda)"No matching events." else "No events for this day.",color=MaterialTheme.colorScheme.onSurfaceVariant)}
                items(rows,key={it.id}){event->SchoolOSListRow(event.name,
                    "${SchoolOSCalendar.friendly(event.start)} – ${SchoolOSCalendar.friendly(event.end)}\n${event.branchName ?: if(event.branchId==null) "Whole school" else "Current campus"}${if(event.closed) " · School closed" else ""}",
                    onClick={selectedId=event.id},icon=if(event.closed)Icons.Default.EventBusy else Icons.Default.Event)}
            }
        }
    }
    selected?.takeIf{editor==null&&deleting==null}?.let{event->SchoolOSSheet(event.name,{selectedId=null}){
        SchoolOSKeyValueRow("Start",SchoolOSCalendar.friendly(event.start));SchoolOSKeyValueRow("End",SchoolOSCalendar.friendly(event.end))
        SchoolOSKeyValueRow("Applies to",if(event.branchId==null)"Whole school" else event.branchName ?: "Current campus")
        SchoolOSKeyValueRow("School closed",if(event.closed)"Yes" else "No")
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){
            SchoolOSIconAction(onClick={editor=draftOf(event)},enabled=write,description="Edit event",icon=Icons.Default.Edit)
            SchoolOSIconAction(onClick={deleting=event},enabled=write,description="Delete event",icon=Icons.Default.Delete)
        }
        s.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }}
    editor?.let{initial->EventForm(initial,s,{editor=null},vm::save)}
    deleting?.let{event->AlertDialog(onDismissRequest={if(!s.busy)deleting=null},title={Text("Delete event?")},text={
        Column{Text("${event.name}\n${SchoolOSCalendar.friendly(event.start)} – ${SchoolOSCalendar.friendly(event.end)}")
            s.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}}
    },dismissButton={SchoolOSTextButton(onClick={deleting=null},enabled=!s.busy){Text("Cancel")}},confirmButton={
        SchoolOSButton(onClick={vm.delete(event)},enabled=write){Text(if(s.busy)"Deleting…" else "Delete")}
    })}
}
@Composable
internal fun EventForm(initial: EventDraft,s: CalendarState,onClose:()->Unit,onSave:(EventDraft)->Unit){
    var name by remember(initial){mutableStateOf(initial.name)}
    var start by remember(initial){mutableStateOf(initial.start)}
    var end by remember(initial){mutableStateOf(initial.end)}
    var closed by remember(initial){mutableStateOf(initial.closed)}
    var schoolWide by remember(initial){mutableStateOf(initial.schoolWide)}
    val draft=initial.copy(name=name,start=start,end=end,closed=closed,schoolWide=schoolWide)
    SchoolOSFormContainer(if(initial.id==null)"Create event" else "Edit event",onClose,{onSave(draft)},
        valid=draft.valid&&!s.denied&&!s.uncertain,changed=draft!=initial,busy=s.busy,error=s.error){
        SchoolOSTextField(name,{name=it},"Event name")
        SchoolOSDateField(start,{start=it},"Start date")
        SchoolOSDateField(end,{end=it},"End date")
        Row(verticalAlignment=Alignment.CenterVertically){Checkbox(closed,{closed=it},enabled=!s.busy);Text("School closed during this event",Modifier.weight(1f))}
        Row(verticalAlignment=Alignment.CenterVertically){Checkbox(schoolWide,{schoolWide=it},enabled=initial.id==null&&!s.busy);Text("Whole school",Modifier.weight(1f))}
        Text(if(schoolWide)"Applies to all campuses. The server checks school-wide access." else "Applies to the active campus.",style=MaterialTheme.typography.bodySmall)
        if(start.isNotBlank()&&end.isNotBlank()&&end<start)Text("End date must be on or after start date",color=MaterialTheme.colorScheme.error)
    }
}
