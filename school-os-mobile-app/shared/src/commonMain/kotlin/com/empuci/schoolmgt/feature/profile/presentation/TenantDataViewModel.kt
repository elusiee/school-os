package com.empuci.schoolmgt.feature.profile.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.feature.profile.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TenantDataState(
    val exports: List<TenantExportDto> = emptyList(),
    val downloadedExport: com.empuci.schoolmgt.feature.reports.ReportFile? = null,
    val recaptcha: RecaptchaSettingsDto? = null,
    val loading:Boolean=false, val busy:Boolean=false, val error:String?=null, val notice:String?=null
)
class TenantDataViewModel(private val api: TenantDataApi): ViewModel() {
    private val mutable = MutableStateFlow(TenantDataState())
    val state = mutable.asStateFlow()
    init { refresh() }
    fun refresh() { if (mutable.value.loading) return; mutable.value = mutable.value.copy(loading=true,error=null); viewModelScope.launch {
        try {
            val exports = runCatching { api.listExports() }.getOrDefault(emptyList())
            val recaptcha = runCatching { api.getRecaptcha() }.getOrNull()
            mutable.value = mutable.value.copy(exports=exports, recaptcha=recaptcha, loading=false)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { mutable.value = mutable.value.copy(loading=false, error=e.message ?: "Unable to load data settings.") }
    } }
    private fun run(block:suspend()->Unit){ if(mutable.value.busy) return; mutable.value=mutable.value.copy(busy=true,error=null,notice=null); viewModelScope.launch {
        try{ block() } catch(e:CancellationException){throw e} catch(e:Exception){ mutable.value=mutable.value.copy(error=e.message ?: "Request failed") } finally { mutable.value=mutable.value.copy(busy=false) }
    } }
    fun requestExport() = run { api.requestExport(); mutable.value = mutable.value.copy(notice="Export requested."); refresh() }
    fun downloadExport(export: TenantExportDto) = run {
        val id = export.id ?: error("Missing export ID")
        val bytes = api.downloadExport(id)
        val name = export.fileName?.takeIf { it.isNotBlank() } ?: "school_export_$id.zip"
        mutable.value = mutable.value.copy(
            downloadedExport = com.empuci.schoolmgt.feature.reports.ReportFile(name, "application/zip", bytes),
            notice = "Export ready to save."
        )
    }
    fun clearDownloadedExport() { mutable.value = mutable.value.copy(downloadedExport = null) }
    fun requestDeletion(slug:String, reason:String, password:String, code:String) = run { api.requestDeletion(TenantDeletionRequest(slug.trim(), reason.ifBlank{null}, password, code.ifBlank{null})); mutable.value = mutable.value.copy(notice="Deletion request submitted.") }
    fun cancelDeletion() = run { api.cancelDeletion(); mutable.value = mutable.value.copy(notice="Deletion request cancelled.") }
    fun setRecaptcha(enabled:Boolean) = run { mutable.value = mutable.value.copy(recaptcha = api.updateRecaptcha(enabled), notice="reCAPTCHA setting updated.") }
    fun clearNotice(){ mutable.value = mutable.value.copy(notice=null) }
}
