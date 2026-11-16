package com.empuci.schoolmgt.core.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

internal data class SchoolOSBellState(val count:Int=0,val known:Boolean=false,val partial:Boolean=false,val refresh:()->Unit={})
internal val LocalSchoolOSBell=staticCompositionLocalOf<SchoolOSBellState?>{null}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolOSNotificationBell(){
    val state=LocalSchoolOSBell.current?:return
    val menu=LocalSchoolOSMenuController.current?:return
    val label=if(state.known)"${state.count}${if(state.partial) "+" else ""} unread notifications" else "Notifications; unread count unavailable"
    BadgedBox(badge={if(state.known&&state.count>0)Badge{Text(if(state.count>99)"99+" else "${state.count}${if(state.partial) "+" else ""}")}},modifier=Modifier.semantics{contentDescription=label}){
        SchoolOSIconAction(onClick={state.refresh();menu.navigate?.invoke("NOTIFICATIONS_HISTORY")},enabled=menu.blocked.values.none{it},description=label,icon=Icons.Default.Notifications)
    }
}
