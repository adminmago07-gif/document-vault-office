package com.example.documentvault.data.sheet

import android.content.Context
import com.example.documentvault.data.model.DocumentRecord
import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.data.security.CryptoManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Office Google Sheet se judaav — wahi Google Apps Script backend jo DocScan PWA use karti hai.
 * Login office PIN se hota hai (Admin/User wahi jo PWA ke Users tab mein bane hain).
 * Token phone par Android Keystore se encrypt hokar rehta hai.
 */
@Singleton
class SheetSync @Inject constructor(
    @ApplicationContext context: Context,
    private val crypto: CryptoManager
) {
    private val prefs = context.getSharedPreferences("sheet_sync", Context.MODE_PRIVATE)

    data class Session(val userName: String, val role: String)
    class SheetException(message: String) : Exception(message)

    var serverUrl: String
        get() = prefs.getString("server_url", null)?.takeIf(String::isNotBlank) ?: DEFAULT_SERVER_URL
        set(value) { prefs.edit().putString("server_url", value.trim()).apply() }

    val session: Session?
        get() {
            if (token() == null) return null
            return Session(prefs.getString("user_name", "") ?: "", prefs.getString("role", "user") ?: "user")
        }

    fun isSent(documentId: String): Boolean = prefs.getBoolean("sent_$documentId", false)

    private fun token(): String? = prefs.getString("token", null)?.let { enc ->
        runCatching { String(crypto.decrypt(enc), StandardCharsets.UTF_8) }.getOrNull()
    }

    fun disconnect() {
        prefs.edit().remove("token").remove("user_name").remove("role").apply()
    }

    suspend fun login(pin: String): Session {
        val res = call(JSONObject().put("action", "login").put("pin", pin))
        val user = res.getJSONObject("user")
        val session = Session(user.optString("name"), user.optString("role", "user"))
        prefs.edit()
            .putString("token", crypto.encrypt(res.getString("token").toByteArray(StandardCharsets.UTF_8)))
            .putString("user_name", session.userName)
            .putString("role", session.role)
            .apply()
        return session
    }

    /** Verified document ko Sheet mein nayi row ki tarah bhejta hai. */
    suspend fun send(document: DocumentRecord, employee: String) {
        val token = token() ?: throw SheetException("Pehle Google Sheet se connect karein (office PIN)")
        val (type, data) = toSheet(document)
        data.put("employee", employee)
        call(JSONObject().put("action", "addRecord").put("token", token).put("type", type).put("data", data))
        prefs.edit().putBoolean("sent_${document.id}", true).apply()
    }

    /** Sheet mein search: q = kuch bhi (naam, PAN, gaadi no, last 4 Aadhaar), type = "", "aadhaar", "pan", "rc". */
    suspend fun search(q: String, type: String): List<Map<String, String>> {
        val token = token() ?: throw SheetException("Pehle Google Sheet se connect karein (office PIN)")
        val res = call(JSONObject().put("action", "search").put("token", token).put("q", q).put("type", type))
        val arr = res.getJSONArray("results")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            o.keys().asSequence().associateWith { k -> o.optString(k) }
        }
    }

    private fun toSheet(d: DocumentRecord): Pair<String, JSONObject> {
        val f = d.fields.associate { it.key to it.value.trim() }
        fun v(key: String) = f[key].orEmpty()
        return when (d.type) {
            DocumentType.AADHAAR -> {
                val digits = v("aadhaarNumber").filter(Char::isDigit)
                val address = v("address")
                "aadhaar" to JSONObject()
                    .put("name", v("fullName"))
                    .put("dob", v("dob").ifBlank { v("yearOfBirth") })
                    .put("gender", v("gender").uppercase())
                    .put("aadhaar", if (digits.length >= 4) "XXXX XXXX " + digits.takeLast(4) else "")
                    .put("co", "")
                    .put("address", address)
                    .put("pincode", Regex("(?<!\\d)\\d{6}(?!\\d)").findAll(address).lastOrNull()?.value.orEmpty())
            }
            DocumentType.PAN -> "pan" to JSONObject()
                .put("pan", v("panNumber"))
                .put("name", v("fullName"))
                .put("father", v("fatherName"))
                .put("dob", v("dob"))
            DocumentType.RC -> "rc" to JSONObject()
                .put("reg_no", v("registrationNumber"))
                .put("owner", v("ownerName"))
                .put("relation", v("fatherName"))
                .put("reg_date", v("registrationDate"))
                .put("valid_upto", v("validity"))
                .put("chassis", v("chassisNumber"))
                .put("engine", v("engineNumber"))
                .put("fuel", v("fuelType"))
                .put("maker_model", listOf(v("manufacturer"), v("model")).filter(String::isNotBlank).joinToString(" / "))
                .put("address", v("address"))
            DocumentType.UNKNOWN -> throw SheetException("Ye document type Sheet mein nahi jaata")
        }
    }

    /** Apps Script ko POST; Google ke redirect (302) ko khud GET se follow karta hai. */
    private suspend fun call(body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val text = try {
            var conn = (URL(serverUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("Content-Type", "text/plain;charset=utf-8")
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            var hops = 0
            while (conn.responseCode in 300..399 && hops < 5) {
                val next = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                conn = (URL(next).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 20_000
                    readTimeout = 60_000
                }
                hops++
            }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val result = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            result
        } catch (e: IOException) {
            throw SheetException("Internet nahi hai ya server se baat nahi ho payi. Dobara try karein.")
        }
        val json = runCatching { JSONObject(text) }.getOrNull()
            ?: throw SheetException("Server ka jawab samajh nahi aaya. Server URL check karein.")
        if (!json.optBoolean("ok")) {
            val error = json.optString("error", "Kuch galat hua")
            if (error == "LOGIN_REQUIRED") {
                disconnect()
                throw SheetException("Session khatam ho gaya. Settings > Google Sheet mein dobara PIN se connect karein.")
            }
            throw SheetException(error)
        }
        json
    }

    companion object {
        const val DEFAULT_SERVER_URL =
            "https://script.google.com/macros/s/AKfycbyFqrIa4YOZoM9mg2n_B7MvrbXLKciPf_MOF1K6ZmHLLYrqv0zDCkA_FznRp8F23mc/exec"
    }
}
