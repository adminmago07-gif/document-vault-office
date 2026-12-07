package com.example.documentvault.autofill

import android.app.assist.AssistStructure
import android.content.Context
import android.os.CancellationSignal
import android.service.autofill.*
import android.widget.RemoteViews
import com.example.documentvault.AppSession
import com.example.documentvault.R
import com.example.documentvault.data.model.DocumentRecord
import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.data.repository.DocumentRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class DocumentAutofillService : AutofillService() {
    @Inject lateinit var repository: DocumentRepository

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        runCatching {
            val nodes = mutableListOf<AssistStructure.ViewNode>()
            request.fillContexts.lastOrNull()?.structure?.let { collectNodes(it, nodes) }
            if (nodes.isEmpty() || cancellationSignal.isCanceled) {
                callback.onSuccess(null)
                return
            }

            val (settings, documents) = runBlocking(Dispatchers.IO) {
                repository.settings() to repository.documents.first()
            }
            val profileId = settings.selectedProfileId
            if (profileId.isNullOrBlank() || (settings.appLockEnabled && !AppSession.unlocked)) {
                callback.onSuccess(null)
                return
            }

            val verified = documents.filter { it.verified && it.profileId == profileId }
            val aadhaar = verified.firstOrNull { it.type == DocumentType.AADHAAR }
            val vehicles = verified.filter { it.type == DocumentType.RC }
            val variants = if (vehicles.isEmpty()) listOf<DocumentRecord?>(null) else vehicles
            val response = FillResponse.Builder()
            var datasetCount = 0

            variants.forEachIndexed { index, vehicle ->
                if (cancellationSignal.isCanceled) return@forEachIndexed
                val sourceFields = buildMap {
                    listOfNotNull(aadhaar, vehicle).forEach { document ->
                        document.fields.forEach { field ->
                            if (field.value.isNotBlank()) putIfAbsent(field.key, field.value)
                        }
                    }
                }
                val label = if (vehicle == null) "Document Vault" else "Document Vault • Vehicle ${index + 1}"
                val dataset = Dataset.Builder(presentation(this, label))
                var mappedCount = 0
                nodes.forEach { node ->
                    val key = nodeKey(node)
                    val match = sourceFields.entries.firstOrNull { keyMatches(key, it.key) }
                    val autofillId = node.autofillId
                    if (match != null && autofillId != null && node.autofillType == android.view.View.AUTOFILL_TYPE_TEXT) {
                        dataset.setValue(autofillId, android.view.autofill.AutofillValue.forText(match.value))
                        mappedCount++
                    }
                }
                if (mappedCount > 0) {
                    response.addDataset(dataset.build())
                    datasetCount++
                }
            }
            callback.onSuccess(if (datasetCount == 0) null else response.build())
        }.onFailure { callback.onFailure("Could not prepare local autofill data") }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        callback.onSuccess()
    }

    private fun collectNodes(structure: AssistStructure, output: MutableList<AssistStructure.ViewNode>) {
        for (i in 0 until structure.windowNodeCount) collectNode(structure.getWindowNodeAt(i).rootViewNode, output)
    }

    private fun collectNode(node: AssistStructure.ViewNode, output: MutableList<AssistStructure.ViewNode>) {
        output += node
        for (i in 0 until node.childCount) collectNode(node.getChildAt(i), output)
    }

    private fun nodeKey(node: AssistStructure.ViewNode): String =
        listOf(node.autofillHints.orEmpty().joinToString(" "), node.hint.orEmpty(), node.idEntry.orEmpty())
            .joinToString(" ").lowercase(Locale.ROOT)

    private fun keyMatches(formKey: String, sourceKey: String): Boolean {
        val form = formKey.replace(Regex("[^a-z0-9]"), "")
        val source = sourceKey.replace(Regex("[^a-z0-9]"), "")
        return form == source || aliases[source].orEmpty().contains(form) || aliases[form].orEmpty().contains(source)
    }

    private fun presentation(context: Context, label: String): RemoteViews =
        RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, context.getString(R.string.autofill_label, label))
        }

    companion object {
        private val aliases = mapOf(
            "fullname" to setOf("name", "applicantname", "ownername"),
            "dob" to setOf("dateofbirth", "birthdate"),
            "yearofbirth" to setOf("yob", "birthyear"),
            "aadhaarnumber" to setOf("aadhaar", "uid"),
            "registrationnumber" to setOf("registrationno", "vehiclenumber", "regnno"),
            "mobilenumber" to setOf("mobile", "phone", "phonenumber"),
            "chassisnumber" to setOf("chassis", "chassisno"),
            "enginenumber" to setOf("engine", "engineno")
        )
    }
}
