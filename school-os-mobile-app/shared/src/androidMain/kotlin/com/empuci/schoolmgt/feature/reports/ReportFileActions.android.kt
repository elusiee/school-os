package com.empuci.schoolmgt.feature.reports
import android.content.Context
import android.os.*
import android.print.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.empuci.schoolmgt.core.ui.components.*
import kotlinx.coroutines.*
import java.io.FileOutputStream

@Composable
internal actual fun ReportFileActions(file:ReportFile,enabled:Boolean,onBusy:(Boolean)->Unit,onError:(String)->Unit,onSaved:(String)->Unit){
 val context=LocalContext.current;val scope=rememberCoroutineScope();val busy by rememberUpdatedState(onBusy);val failed by rememberUpdatedState(onError);val saved by rememberUpdatedState(onSaved)
 val current by rememberUpdatedState(file)
 val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(file.mime)){uri->
  if(uri==null)busy(false)else scope.launch{
   try{val snapshot=current;withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri)?.use{it.write(snapshot.bytes)}?:error("Cannot write to the selected location")};saved("File saved")}
   catch(e:CancellationException){throw e}catch(e:Exception){failed(e.message?:"Cannot save this report")}finally{busy(false)}
  }
 }
 SchoolOSCenteredAction{
  SchoolOSButton(enabled=enabled,onClick={try{busy(true);save.launch(file.name)}catch(e:Exception){busy(false);failed(e.message?:"Cannot open file saving")}}){Text("Save file")}
  if(file.pdf)SchoolOSOutlinedButton(enabled=enabled,onClick={
   try{
    busy(true);val snapshot=file
    val manager=context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    manager.print(snapshot.name,object:PrintDocumentAdapter(){
     override fun onLayout(oldAttributes:PrintAttributes?,newAttributes:PrintAttributes?,cancellationSignal:CancellationSignal?,callback:LayoutResultCallback?,extras:Bundle?){
      if(cancellationSignal?.isCanceled==true)callback?.onLayoutCancelled()else callback?.onLayoutFinished(PrintDocumentInfo.Builder(snapshot.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN).build(),oldAttributes!=newAttributes)
     }
     override fun onWrite(pages:Array<out PageRange>?,destination:ParcelFileDescriptor?,cancellationSignal:CancellationSignal?,callback:WriteResultCallback?){
      scope.launch{try{
       if(cancellationSignal?.isCanceled==true){callback?.onWriteCancelled();return@launch}
       withContext(Dispatchers.IO){FileOutputStream(destination?.fileDescriptor?:error("No print destination")).use{it.write(snapshot.bytes)}}
       if(cancellationSignal?.isCanceled==true)callback?.onWriteCancelled()else callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
      }catch(e:CancellationException){callback?.onWriteCancelled();throw e}catch(e:Exception){callback?.onWriteFailed(e.message);failed(e.message?:"Cannot prepare printing")}}
     }
     override fun onFinish(){busy(false);saved("Print dialog closed")}
    },PrintAttributes.Builder().build())
   }catch(e:Exception){busy(false);failed(e.message?:"Cannot open printing")}
  }){Text("Print PDF")}
 }
 if(!file.pdf)Text("Save the file and open it in a compatible app to print it.")
}
