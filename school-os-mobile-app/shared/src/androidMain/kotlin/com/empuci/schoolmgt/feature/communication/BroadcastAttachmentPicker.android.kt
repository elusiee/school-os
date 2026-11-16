package com.empuci.schoolmgt.feature.communication

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.empuci.schoolmgt.core.ui.components.SchoolOSOutlinedButton
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

@Composable
internal actual fun BroadcastAttachmentPicker(enabled:Boolean,maxBytes:Int,onPicked:(String,String,ByteArray)->Unit,onError:(String)->Unit,onBusy:(Boolean)->Unit){
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked);val failed by rememberUpdatedState(onError);val busy by rememberUpdatedState(onBusy)
    val limit by rememberUpdatedState(maxBytes);var working by remember{mutableStateOf(false)}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri==null){working=false;busy(false)}else scope.launch{
            try{
                val result=withContext(Dispatchers.IO){
                    var name="attachment"
                    context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{c->if(c.moveToFirst())name=c.getString(0).orEmpty()}
                    val mime=context.contentResolver.getType(uri)?:broadcastMime(name)
                    val output=ByteArrayOutputStream()
                    context.contentResolver.openInputStream(uri)?.use{stream->
                        val buffer=ByteArray(8192)
                        while(true){val count=stream.read(buffer);if(count<0)break;require(output.size()+count<=limit){"The file exceeds the remaining attachment limit"};output.write(buffer,0,count)}
                    }?:error("Cannot open the selected file")
                    require(output.size()>0){"The selected file is empty"}
                    Triple(name,mime,output.toByteArray())
                }
                picked(result.first,result.second,result.third)
            }catch(e:CancellationException){throw e}catch(e:Exception){failed(e.message?:"Cannot read the selected file")}finally{working=false;busy(false)}
        }
    }
    SchoolOSOutlinedButton(onClick={
        try{working=true;busy(true);launcher.launch(arrayOf("*/*"))}catch(e:Exception){working=false;busy(false);failed(e.message?:"Cannot open the file picker")}
    },enabled=enabled&&!working){Text(if(working)"Reading file…" else "Add attachment")}
}
