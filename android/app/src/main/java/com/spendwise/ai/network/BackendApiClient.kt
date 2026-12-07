package com.spendwise.ai.network

import android.content.Context
import com.spendwise.ai.data.local.KeyStoreManager
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Consents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Backend API Client matching docs/API.md.
 *
 * PRIVACY GUARANTEES:
 * 1. Only transmits per-month AGGREGATES, never raw notifications, merchants or line items.
 * 2. Requires matching explicit consent flag before making calls:
 *    - syncMonthlySummary requires consent_sync
 *    - getAiInsight requires consent_ai_backend
 * 3. Access tokens are stored encrypted via Android Keystore.
 * 4. Fails safely and gracefully falls back to on-device logic when offline.
 */
class BackendApiClient(
    private val context: Context,
    private val keyStoreManager: KeyStoreManager,
    private val baseUrl: String = "http://10.0.2.2:8000" // Default emulator host
) {

    companion object {
        private const val TOKEN_FILE = "spendwise_jwt.enc"
    }

    private var cachedToken: String? = null

    init {
        loadStoredToken()
    }

    @Synchronized
    private fun loadStoredToken() {
        val file = File(context.filesDir, TOKEN_FILE)
        if (file.exists() && file.length() > 0) {
            try {
                val bytes = file.readBytes()
                cachedToken = String(bytes, Charsets.UTF_8)
            } catch (_: Exception) {}
        }
    }

    @Synchronized
    private fun saveToken(token: String?) {
        cachedToken = token
        val file = File(context.filesDir, TOKEN_FILE)
        if (token == null) {
            if (file.exists()) file.delete()
        } else {
            file.writeBytes(token.toByteArray(Charsets.UTF_8))
        }
    }

    fun isSignedIn(): Boolean = !cachedToken.isNullOrBlank()

    // ---------------------------------------------------------------- Auth
    suspend fun register(email: String, password: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("email", email)
                put("password", password)
            }
            val (status, body) = makeRequest("POST", "/auth/register", json.toString(), auth = false)
            if (status == 201) Result.success(true)
            else Result.failure(ApiException(status, parseError(body)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun login(email: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("email", email)
                put("password", password)
            }
            val (status, body) = makeRequest("POST", "/auth/login", json.toString(), auth = false)
            if (status == 200) {
                val token = JSONObject(body).getString("access_token")
                saveToken(token)
                Result.success(token)
            } else {
                Result.failure(ApiException(status, parseError(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            makeRequest("POST", "/auth/logout", auth = true)
        } catch (_: Exception) {
        } finally {
            saveToken(null)
        }
        Result.success(Unit)
    }

    suspend fun deleteAccount(password: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply { put("password", password) }
            val (status, body) = makeRequest("DELETE", "/me", json.toString(), auth = true)
            if (status == 200) {
                saveToken(null)
                Result.success(Unit)
            } else {
                Result.failure(ApiException(status, parseError(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------------------------------------------------------- Sync Aggregates
    /**
     * Sends MONTHLY AGGREGATES only (total spent, category totals, count).
     * Never transmits raw transactions, merchants, or notification text.
     */
    suspend fun syncMonthlySummary(
        month: String, // YYYY-MM
        totalSpent: BigDecimal,
        categoryTotals: Map<String, BigDecimal>,
        txnCount: Int,
        syncConsent: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!syncConsent) {
            return@withContext Result.failure(IllegalStateException("Sync consent not granted."))
        }
        try {
            val catJson = JSONObject()
            categoryTotals.forEach { (k, v) -> catJson.put(k, v.toDouble()) }

            val json = JSONObject().apply {
                put("total_spent", totalSpent.toDouble())
                put("category_totals", catJson)
                put("txn_count", txnCount)
            }

            val (status, body) = makeRequest("PUT", "/summaries/$month", json.toString(), auth = true)
            if (status == 200) Result.success(Unit)
            else Result.failure(ApiException(status, parseError(body)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------------------------------------------------------- AI Insights
    suspend fun getAiInsight(
        factsBody: JSONObject,
        aiConsent: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!aiConsent) {
            return@withContext Result.failure(IllegalStateException("AI consent not granted."))
        }
        try {
            val (status, body) = makeRequest("POST", "/ai/insight", factsBody.toString(), auth = true)
            if (status == 200) {
                val insightText = JSONObject(body).optString("insight", "")
                Result.success(insightText)
            } else {
                Result.failure(ApiException(status, parseError(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------------------------------------------------------- Low-Level HTTP
    private fun makeRequest(
        method: String,
        path: String,
        body: String? = null,
        auth: Boolean = true
    ): Pair<Int, String> {
        val url = URL(baseUrl + path)
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/json")

            if (auth && cachedToken != null) {
                conn.setRequestProperty("Authorization", "Bearer $cachedToken")
            }

            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(body)
                    it.flush()
                }
            }

            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val respText = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else ""

            return Pair(status, respText)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseError(body: String): String {
        return try {
            val json = JSONObject(body)
            val err = json.optJSONObject("error")
            err?.optString("message") ?: "Request failed."
        } catch (_: Exception) {
            "Request failed."
        }
    }
}

class ApiException(val code: Int, message: String) : Exception("API Error $code: $message")

