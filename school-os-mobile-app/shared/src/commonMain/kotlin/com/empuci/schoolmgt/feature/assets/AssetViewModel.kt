package com.empuci.schoolmgt.feature.assets

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.reports.ReportFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class AssetState(
    val signedIn: Boolean = false, val branchId: String? = null,
    val rows: List<Asset> = emptyList(), val page: Int = 0, val more: Boolean = false,
    val category: String? = null, val search: String = "", val usage: StorageUsage? = null,
    val logo: Asset? = null, val logoImage: ImageBitmap? = null,
    val file: ReportFile? = null,
    val loading: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val notice: String? = null, val completed: Int = 0
)

class AssetViewModel(
    private val repository: AssetRepository,
    private val session: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(AssetState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            combine(session.state, session.activeBranchId) { s, b -> ((s as? SessionState.SignedIn)?.session != null) to b }
                .distinctUntilChanged().collect { (signedIn, branch) ->
                    job?.cancel()
                    mutable.value = AssetState(signedIn = signedIn, branchId = branch)
                    if (signedIn) refresh()
                }
        }
    }

    private fun run(write: Boolean = false, task: suspend () -> Unit) {
        val s = mutable.value
        if (s.loading || s.busy) return
        if (!s.signedIn) { mutable.value = s.copy(error = "Sign in to manage files"); return }
        mutable.value = s.copy(loading = !write, busy = write, error = null)
        job = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SchoolApiHttpException) {
                mutable.value = mutable.value.copy(
                    error = if (e.statusCode == 403) "You do not have permission to do that." else e.message ?: "Request failed")
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(error = e.message ?: "Request failed")
            } finally {
                mutable.value = mutable.value.copy(loading = false, busy = false)
            }
        }
    }

    private suspend fun loadLogo(): Pair<Asset?, ImageBitmap?> {
        val logo = try { repository.branding() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val image = if (logo == null) null else try {
            repository.logoContent()?.let { decodeImageOrNull(it) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        return logo to image
    }

    fun refresh() = run {
        val s = mutable.value
        val page = repository.assets(s.category, s.search, 0); currentCoroutineContext().ensureActive()
        val usage = try { repository.usage() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val (logo, image) = loadLogo(); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(rows = page.rows, page = page.page, more = page.more, usage = usage, logo = logo, logoImage = image)
    }

    fun more() = run {
        val s = mutable.value
        if (!s.more) return@run
        val result = repository.assets(s.category, s.search, s.page + 1); currentCoroutineContext().ensureActive()
        require(result.page > s.page) { "The server repeated a page. Refresh the list." }
        mutable.value = mutable.value.copy(rows = (s.rows + result.rows).distinctBy { it.id }, page = result.page, more = result.more)
    }

    fun filter(category: String?) {
        if (mutable.value.category == category) return
        mutable.value = mutable.value.copy(category = category); refresh()
    }

    fun search(text: String) { mutable.value = mutable.value.copy(search = text) }

    fun upload(fileName: String, mime: String, bytes: ByteArray, category: String, name: String?) = run(true) {
        val created = repository.upload(fileName, mime, bytes, category, name, mutable.value.branchId); currentCoroutineContext().ensureActive()
        val usage = try { repository.usage() } catch (e: CancellationException) { throw e } catch (_: Exception) { mutable.value.usage }
        mutable.value = mutable.value.copy(rows = listOf(created) + mutable.value.rows.filterNot { it.id == created.id }, usage = usage,
            completed = mutable.value.completed + 1, notice = "${created.name} uploaded")
    }

    fun delete(asset: Asset) = run(true) {
        repository.delete(asset.id); currentCoroutineContext().ensureActive()
        val usage = try { repository.usage() } catch (e: CancellationException) { throw e } catch (_: Exception) { mutable.value.usage }
        val removedLogo = mutable.value.logo?.id == asset.id
        mutable.value = mutable.value.copy(rows = mutable.value.rows.filterNot { it.id == asset.id }, usage = usage,
            logo = if (removedLogo) null else mutable.value.logo, logoImage = if (removedLogo) null else mutable.value.logoImage,
            completed = mutable.value.completed + 1, notice = "${asset.name} deleted")
    }

    fun useAsLogo(asset: Asset) = run(true) {
        require(asset.isImage) { "Choose a PNG, JPEG or WebP image for the logo" }
        repository.setLogo(asset.id); currentCoroutineContext().ensureActive()
        val (logo, image) = loadLogo(); currentCoroutineContext().ensureActive()
        val page = repository.assets(mutable.value.category, mutable.value.search, 0); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(logo = logo, logoImage = image, rows = page.rows, page = page.page, more = page.more,
            completed = mutable.value.completed + 1, notice = "School logo updated")
    }

    fun removeLogo() = run(true) {
        repository.removeLogo(); currentCoroutineContext().ensureActive()
        val page = repository.assets(mutable.value.category, mutable.value.search, 0); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(logo = null, logoImage = null, rows = page.rows, page = page.page, more = page.more,
            completed = mutable.value.completed + 1, notice = "School logo removed")
    }

    fun download(asset: Asset) = run {
        val bytes = repository.content(asset.id); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(file = ReportFile(asset.fileName, asset.contentType, bytes))
    }

    fun clearFile() { mutable.value = mutable.value.copy(file = null) }
    fun fileError(message: String) { mutable.value = mutable.value.copy(error = message) }
    fun fileSaved(message: String) { mutable.value = mutable.value.copy(notice = message) }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}
