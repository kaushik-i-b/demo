package com.crimson.launcher.search

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.crimson.launcher.launcher.CrimsonApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/**
 * Walks folders the user granted through the Storage Access Framework and indexes file *names*
 * (not contents) into FTS. Runs only when asked or via a JobScheduler job that requires charging.
 */
class DocumentIndexer(private val context: Context, private val db: SearchDb) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    val status = MutableStateFlow("IDLE")
    val running get() = job?.isActive == true

    fun indexNow(trees: List<String>, onDone: (() -> Unit)? = null) {
        if (running) return
        job = scope.launch {
            try {
                trees.forEach { t -> indexTree(t) }
                status.value = "DONE · ${db.docCount()} FILES"
            } catch (e: Exception) {
                status.value = "STOPPED"
            } finally { onDone?.invoke() }
        }
    }

    fun cancel() { job?.cancel(); status.value = "CANCELLED" }

    private suspend fun indexTree(tree: String) {
        val treeUri = Uri.parse(tree)
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return
        val names = ArrayList<SearchDb.Doc>()
        val mods = ArrayList<Long>()
        val stack = ArrayDeque<Pair<String, String>>()
        stack.add(rootId to "")
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while (stack.isNotEmpty() && names.size < 20_000) {
            coroutineContext.ensureActive()
            val (docId, path) = stack.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            runCatching {
                context.contentResolver.query(children, cols, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        val mime = c.getString(2)
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (!name.startsWith(".")) stack.add(id to "$path/$name")
                        } else {
                            names += SearchDb.Doc(name, path.ifEmpty { "/" }, DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString(), mime)
                            mods += c.getLong(3)
                        }
                    }
                }
            }
            status.value = "INDEXING · ${names.size} FILES"
        }
        db.replaceTree(tree, names, mods)
    }

    companion object {
        private const val JOB_ID = 0x0C121

        /** Daily refresh that Android runs only while charging and not low on battery. */
        fun schedule(context: Context, enabled: Boolean) {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            if (!enabled) { js.cancel(JOB_ID); return }
            if (js.getPendingJob(JOB_ID) != null) return
            val info = JobInfo.Builder(JOB_ID, ComponentName(context, IndexJobService::class.java))
                .setRequiresCharging(true)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(24 * 60 * 60 * 1000L)
                .setPersisted(false)
                .build()
            runCatching { js.schedule(info) }
        }
    }
}

/** JobScheduler entry point (charging only). Does nothing in Ultra or with document search off. */
class IndexJobService : JobService() {
    private var work: Job? = null
    override fun onStartJob(params: JobParameters?): Boolean {
        val app = application as CrimsonApp
        work = CoroutineScope(Dispatchers.IO).launch {
            val s = app.settingsRepository.settings.first()
            if (s.search.documents && s.search.documentTrees.isNotEmpty() && s.power.mode != com.crimson.launcher.domain.PowerMode.ULTRA) {
                val done = Job()
                app.documentIndexer.indexNow(s.search.documentTrees) { done.complete() }
                done.join()
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        (application as CrimsonApp).documentIndexer.cancel()
        work?.cancel()
        return true
    }
}
