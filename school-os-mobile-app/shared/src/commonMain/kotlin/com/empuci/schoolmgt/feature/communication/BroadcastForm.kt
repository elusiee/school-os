package com.empuci.schoolmgt.feature.communication

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.ui.Modifier

@Composable
internal expect fun BroadcastAttachmentPicker(enabled:Boolean,maxBytes:Int,onPicked:(String,String,ByteArray)->Unit,onError:(String)->Unit,onBusy:(Boolean)->Unit)

@Composable
internal fun BroadcastForm(s:CommunicationState,onClose:()->Unit,onSend:(BroadcastDraft)->Unit){
    var draft by remember{mutableStateOf(BroadcastDraft())};var review by remember{mutableStateOf<BroadcastDraft?>(null)}
    var fileError by remember{mutableStateOf<String?>(null)};var picking by remember{mutableStateOf(false)}
    val canSend=s.canBroadcast&&!s.broadcastDenied&&!s.broadcastUncertain&&!s.busy&&!picking
    SchoolOSFormContainer("Broadcast message",onClose,{review=draft},valid=draft.valid&&canSend,changed=draft!=BroadcastDraft(),busy=s.busy||picking,error=s.error,saveLabel="Review broadcast"){
        BroadcastFields(draft,{draft=it},canSend)
        Column(verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
            Text("Attachments (optional)",style=MaterialTheme.typography.titleSmall)
            Text("Up to 5 files, 10 MB per file.",style=MaterialTheme.typography.bodySmall)
            draft.attachments.forEachIndexed{index,a->
                SchoolOSKeyValueRow(a.fileName,"${(a.sizeBytes+1023)/1024} KB")
                SchoolOSTextButton(onClick={draft=draft.copy(attachments=draft.attachments.filterIndexed{i,_->i!=index})},enabled=canSend){Text("Remove file")}
            }
            val remaining=(BROADCAST_TOTAL_LIMIT-draft.attachments.sumOf{it.sizeBytes}).coerceAtLeast(0)
            BroadcastAttachmentPicker(canSend&&remaining>0&&draft.attachments.size<5,minOf(remaining,BROADCAST_FILE_LIMIT),{name,mime,bytes->
                try{val a=broadcastAttachment(name,mime,bytes);require(draft.attachments.sumOf{it.sizeBytes.toLong()}+a.sizeBytes<=BROADCAST_TOTAL_LIMIT){"Attachments exceed 50 MB"};draft=draft.copy(attachments=draft.attachments+a);fileError=null}
                catch(e:Exception){fileError=e.message?:"Cannot attach this file"}
            },{fileError=it},{picking=it})
            fileError?.let{SchoolOSErrorBanner(it)}
        }
        if(s.broadcastDenied)Text("Broadcast permission was denied. Your session permissions must be updated before sending.")
        if(s.broadcastUncertain)Text("The submission outcome is unknown. Check delivery records with your administrator before sending again. Sending is paused for this session to prevent duplicates.")
        Text("A successful submission queues the broadcast. Delivery is processed in the background.",style=MaterialTheme.typography.bodySmall)
    }
    review?.let{snapshot->AlertDialog(onDismissRequest={if(!s.busy)review=null},title={Text("Queue this broadcast?")},
        text={Column(Modifier.verticalScroll(rememberScrollState())){
            Text("${snapshot.channel.title} · ${snapshot.recipients.size} recipient${if(snapshot.recipients.size==1) "" else "s"}")
            Text(snapshot.recipients.joinToString("\n"));Text(snapshot.title,style=MaterialTheme.typography.titleSmall);if(snapshot.message.isNotBlank())Text(snapshot.message)
            if(snapshot.emailTemplateName.isNotBlank())Text("Email template: ${snapshot.emailTemplateName}")
            snapshot.variables.takeIf{snapshot.channel.email}?.forEach{Text("${it.name}: ${it.value}")}
            snapshot.attachments.forEach{Text("Attachment: ${it.fileName}")}
            s.error?.let{SchoolOSErrorBanner(it)}
        }},dismissButton={SchoolOSTextButton(onClick={review=null},enabled=!s.busy){Text("Cancel")}},
        confirmButton={SchoolOSButton(onClick={onSend(snapshot)},enabled=canSend){Text(if(s.busy)"Submitting…" else "Queue broadcast")}})}
}

@Composable
internal fun BroadcastFields(d:BroadcastDraft,onChange:(BroadcastDraft)->Unit,enabled:Boolean){
    SchoolOSDropdownField("Channel",d.channel.title,BroadcastChannel.entries.map{it.name to it.title},{name->
        val channel=BroadcastChannel.valueOf(name)
        onChange(d.copy(channel=channel,attachments=d.attachments,emailTemplateName=if(channel.email)d.emailTemplateName else "",variables=if(channel.email)d.variables else emptyList()))
    },enabled=enabled)
    SchoolOSTextField(d.recipientsText,{onChange(d.copy(recipientsText=it))},"Recipients (one per line)",singleLine=false,enabled=enabled)
    Text("${d.recipients.size} unique recipient${if(d.recipients.size==1) "" else "s"}. Use the recipient handles configured for this channel.",style=MaterialTheme.typography.bodySmall)
    SchoolOSTextField(d.title,{onChange(d.copy(title=it))},"Title / subject",enabled=enabled)
    SchoolOSTextField(d.message,{onChange(d.copy(message=it))},"Message / fallback text (optional)",singleLine=false,enabled=enabled)
    if(d.channel.email){
        SchoolOSTextField(d.emailTemplateName,{onChange(d.copy(emailTemplateName=it))},"Email template name (optional)",enabled=enabled)
        Text("Template variables",style=MaterialTheme.typography.titleSmall)
        d.variables.forEachIndexed{index,v->
            fun update(next:BroadcastVariable)=onChange(d.copy(variables=d.variables.mapIndexed{i,old->if(i==index)next else old}))
            SchoolOSTextField(v.name,{update(v.copy(name=it))},"Variable name",enabled=enabled)
            SchoolOSDropdownField("Value type",v.type.title,BroadcastValueType.entries.map{it.name to it.title},{update(v.copy(type=BroadcastValueType.valueOf(it)))},enabled=enabled)
            SchoolOSTextField(v.value,{update(v.copy(value=it))},"Value",singleLine=v.type!=BroadcastValueType.JSON,enabled=enabled)
            if(!v.valid)Text("Enter a name and a valid ${v.type.title.lowercase()} value.",style=MaterialTheme.typography.bodySmall)
            SchoolOSTextButton(onClick={onChange(d.copy(variables=d.variables.filterIndexed{i,_->i!=index}))},enabled=enabled){Text("Remove variable")}
        }
        SchoolOSOutlinedButton(onClick={onChange(d.copy(variables=d.variables+BroadcastVariable()))},enabled=enabled){Text("Add variable")}
    }
}
