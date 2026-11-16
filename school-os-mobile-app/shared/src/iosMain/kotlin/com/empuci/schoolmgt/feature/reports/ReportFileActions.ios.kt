@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.reports
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import com.empuci.schoolmgt.core.ui.components.*
import kotlinx.cinterop.*
import kotlinx.coroutines.*
import platform.Foundation.*
import platform.UIKit.*

@Composable
internal actual fun ReportFileActions(file:ReportFile,enabled:Boolean,onBusy:(Boolean)->Unit,onError:(String)->Unit,onSaved:(String)->Unit){
 val scope=rememberCoroutineScope();val busy by rememberUpdatedState(onBusy);val failed by rememberUpdatedState(onError);val saved by rememberUpdatedState(onSaved)
 SchoolOSButton(enabled=enabled,onClick={
  var presenter=UIApplication.sharedApplication.keyWindow?.rootViewController
  while(presenter?.presentedViewController!=null)presenter=presenter.presentedViewController
  if(presenter==null){failed("Cannot open file sharing");return@SchoolOSButton}
  val controller=presenter;busy(true)
  scope.launch{
   var folder:String?=null
   try{
    val url=withContext(Dispatchers.Default){
     val directory=NSTemporaryDirectory()+"school-report-"+NSUUID().UUIDString;folder=directory
     check(NSFileManager.defaultManager.createDirectoryAtPath(directory,true,null,null)){"Cannot prepare this report"}
     val name=if(file.pdf&&!file.name.endsWith(".pdf",true))file.name+".pdf" else file.name
     val path="$directory/$name"
     val data=file.bytes.usePinned{NSData.create(bytes=it.addressOf(0),length=file.bytes.size.toULong())}
     check(data.writeToFile(path,true)){"Cannot prepare this report"};NSURL.fileURLWithPath(path)
    }
    val share=UIActivityViewController(listOf(url),null)
    share.popoverPresentationController?.let{it.sourceView=controller.view;it.sourceRect=controller.view.bounds}
    val cleanup=folder
    share.completionWithItemsHandler={_,completed,_,error->
     cleanup?.let{NSFileManager.defaultManager.removeItemAtPath(it,null)};busy(false)
     if(error!=null)failed(error.localizedDescription)else if(completed)saved("File action completed")
    }
    controller.presentViewController(share,true,null)
   }catch(e:CancellationException){folder?.let{NSFileManager.defaultManager.removeItemAtPath(it,null)};busy(false);throw e}
    catch(e:Exception){folder?.let{NSFileManager.defaultManager.removeItemAtPath(it,null)};busy(false);failed(e.message?:"Cannot share this report")}
  }
 }){Text("Save / share file")}
 if(file.pdf)Text("Choose Save to Files or Print in the share sheet.")
}
