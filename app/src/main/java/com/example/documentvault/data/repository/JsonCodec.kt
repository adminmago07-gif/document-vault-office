package com.example.documentvault.data.repository

import com.example.documentvault.data.model.*
import org.json.JSONArray
import org.json.JSONObject

object JsonCodec {
    fun doc(d: DocumentRecord) = JSONObject()
        .put("id", d.id)
        .put("profileId", d.profileId)
        .put("type", d.type.name)
        .put("title", d.title)
        .put("verified", d.verified)
        .put("createdAt", d.createdAt)
        .put("updatedAt", d.updatedAt)
        .put("fields", JSONArray().also { array ->
            d.fields.forEach { f ->
                array.put(JSONObject()
                    .put("key", f.key)
                    .put("label", f.label)
                    .put("value", f.value)
                    .put("confidence", f.confidence)
                    .put("source", f.source.name)
                    .put("timestamp", f.timestamp))
            }
        }).toString()

    fun doc(raw: String): DocumentRecord {
        val o = JSONObject(raw)
        val array = o.getJSONArray("fields")
        val fields = buildList {
            for (i in 0 until array.length()) {
                val x = array.getJSONObject(i)
                add(ExtractedField(
                    key = x.getString("key"),
                    label = x.getString("label"),
                    value = x.getString("value"),
                    confidence = x.getDouble("confidence"),
                    source = DocumentType.valueOf(x.getString("source")),
                    timestamp = x.getLong("timestamp")
                ))
            }
        }
        return DocumentRecord(
            id = o.getString("id"),
            profileId = o.getString("profileId"),
            type = DocumentType.valueOf(o.getString("type")),
            title = o.getString("title"),
            fields = fields,
            verified = o.optBoolean("verified", false),
            createdAt = o.getLong("createdAt"),
            updatedAt = o.getLong("updatedAt")
        )
    }

    fun profile(p: UserProfile) = JSONObject()
        .put("id", p.id)
        .put("name", p.name)
        .put("fields", JSONObject(p.fields))
        .put("createdAt", p.createdAt)
        .put("updatedAt", p.updatedAt)
        .toString()

    fun profile(raw: String): UserProfile {
        val o = JSONObject(raw)
        val x = o.getJSONObject("fields")
        val fields = mutableMapOf<String, String>()
        x.keys().forEach { fields[it] = x.getString(it) }
        return UserProfile(o.getString("id"), o.getString("name"), fields, o.getLong("createdAt"), o.getLong("updatedAt"))
    }

    fun form(form: FormTemplate) = JSONObject()
        .put("id", form.id)
        .put("name", form.name)
        .put("fields", JSONArray().also { array -> form.fields.forEach { f ->
            array.put(JSONObject().put("id", f.id).put("label", f.label).put("key", f.key).put("order", f.order).put("mappedSourceKey", f.mappedSourceKey ?: JSONObject.NULL))
        }})
        .toString()

    fun form(raw: String): FormTemplate {
        val o = JSONObject(raw)
        val array = o.optJSONArray("fields") ?: JSONArray()
        val fields = buildList {
            for (i in 0 until array.length()) {
                val f = array.getJSONObject(i)
                add(FormField(
                    id = f.getString("id"),
                    label = f.getString("label"),
                    key = f.getString("key"),
                    order = f.optInt("order", i),
                    mappedSourceKey = f.optString("mappedSourceKey").takeIf { it.isNotBlank() && it != "null" }
                ))
            }
        }
        return FormTemplate(o.getString("id"), o.getString("name"), fields)
    }
}
