package com.jobpocket.app

import android.app.assist.AssistStructure
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillContext
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillValue
import android.widget.RemoteViews

class JobAutofillService : AutofillService() {
    override fun onFillRequest(request: FillRequest, cancellationSignal: android.os.CancellationSignal, callback: FillCallback) {
        val state = LocalStore(this).load()
        val fields = state.fields.filter { it.value.isNotBlank() && it.mode in setOf(FieldMode.AUTOFILL, FieldMode.SUGGEST) }
        val response = FillResponse.Builder()
        request.fillContexts.lastOrNull()?.structure?.let { structure ->
            val nodes = mutableListOf<AssistStructure.ViewNode>()
            collect(structure, nodes)
            nodes.forEach { node ->
                val text = listOfNotNull(node.hint, node.idEntry, node.text?.toString(), node.contentDescription?.toString()).joinToString(" ").lowercase()
                val matched = fields.firstOrNull { f -> (listOf(f.label) + f.aliases).any { text.contains(it.lowercase()) } }
                if (matched != null && node.autofillId != null) {
                    val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
                        setTextViewText(android.R.id.text1, "${matched.label}: ${matched.value}")
                    }
                    response.addDataset(Dataset.Builder(presentation).setValue(node.autofillId!!, AutofillValue.forText(matched.value), presentation).build())
                }
            }
        }
        callback.onSuccess(response.build())
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) = callback.onSuccess()

    private fun collect(structure: AssistStructure, out: MutableList<AssistStructure.ViewNode>) {
        for (i in 0 until structure.windowNodeCount) collectNode(structure.getWindowNodeAt(i).rootViewNode, out)
    }
    private fun collectNode(node: AssistStructure.ViewNode, out: MutableList<AssistStructure.ViewNode>) {
        if (node.autofillId != null) out += node
        for (i in 0 until node.childCount) collectNode(node.getChildAt(i), out)
    }
}
