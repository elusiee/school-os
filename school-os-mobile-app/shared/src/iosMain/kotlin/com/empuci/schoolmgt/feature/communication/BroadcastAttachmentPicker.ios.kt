@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.communication

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import com.empuci.schoolmgt.core.ui.components.SchoolOSOutlinedButton
import kotlinx.cinterop.*
import kotlinx.coroutines.*
import platform.Foundation.*
import platform.UIKit.*
import platform.darwin.NSObject
import platform.posix.memcpy

private class BroadcastFileDelegate(val limit:Int,val scope:CoroutineScope,val picked:(String,String,ByteArray)->Unit,val failed:(String)->Unit,val finished:()->Unit):NSObject(),UIDocumentPickerDelegateProtocol{
    override fun documentPicker(controller:UIDocumentPickerViewController,didPickDocumentsAtURLs:List<*>){
        val url=didPickDocumentsAtURLs.firstOrNull() as? NSURL
        if(url==null){finished();return}
        scope.launch{
            try{
                val result=withContext(Dispatchers.Default){
                    val access=url.startAccessingSecurityScopedResource()
                    try{
                        val name=url.lastPathComponent?:"attachment"
                        val handle=NSFileHandle.fileHandleForReadingAtPath(url.path?:error("Cannot open the selected file"))?:error("Cannot read the selected file")
                        val data=try{handle.readDataOfLength((limit+1).toULong())}finally{handle.closeFile()}
                        require(data.length>0uL&&data.length<=limit.toULong()){"Choose a nonempty file within the remaining attachment limit"}
                        val bytes=ByteArray(data.length.toInt());bytes.usePinned{memcpy(it.addressOf(0),data.bytes,data.length)}
                        Triple(name,broadcastMime(name),bytes)
                    }finally{if(access)url.stopAccessingSecurityScopedResource()}
                }
                picked(result.first,result.second,result.third)
            }catch(e:CancellationException){throw e}catch(e:Exception){failed(e.message?:"Cannot read the selected file")}finally{finished()}
        }
    }
    override fun documentPickerWasCancelled(controller:UIDocumentPickerViewController){finished()}
}
@Composable
internal actual fun BroadcastAttachmentPicker(enabled:Boolean,maxBytes:Int,onPicked:(String,String,ByteArray)->Unit,onError:(String)->Unit,onBusy:(Boolean)->Unit){
    val picked by rememberUpdatedState(onPicked);val failed by rememberUpdatedState(onError);val busy by rememberUpdatedState(onBusy)
    val scope=rememberCoroutineScope();var delegate by remember{mutableStateOf<BroadcastFileDelegate?>(null)};var working by remember{mutableStateOf(false)}
    SchoolOSOutlinedButton(enabled=enabled&&!working,onClick={
        var presenter=UIApplication.sharedApplication.keyWindow?.rootViewController
        while(presenter?.presentedViewController!=null)presenter=presenter.presentedViewController
        if(presenter==null){failed("Cannot open the file picker");return@SchoolOSOutlinedButton}
        try{
            working=true;busy(true)
            val retained=BroadcastFileDelegate(maxBytes,scope,{n,m,b->picked(n,m,b)},{failed(it)},{working=false;busy(false);delegate=null})
            delegate=retained
            val picker=UIDocumentPickerViewController(documentTypes=listOf("public.data","public.content"),inMode=UIDocumentPickerMode.UIDocumentPickerModeImport)
            picker.delegate=retained;picker.allowsMultipleSelection=false
            presenter.presentViewController(picker,true,null)
        }catch(e:Exception){working=false;busy(false);delegate=null;failed(e.message?:"Cannot open the file picker")}
    }){Text(if(working)"Reading file…" else "Add attachment")}
}
