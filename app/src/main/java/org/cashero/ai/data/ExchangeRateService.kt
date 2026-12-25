package org.cashero.ai.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CachedRates(
    val base: String,
    val rates: Map<String, Double>,
    val fetchedAtMs: Long,
)

object ExchangeRateService {
    private const val TAG = "ExchangeRateService"
    private const val CACHE_TTL_MS = 60L * 60L * 1000L // 1 hour

    private val cache = mutableMapOf<String, CachedRates>()

    suspend fun fetchRates(baseCurrency: String): Result<Map<String, Double>> = withContext(Dispatchers.IO) {
        val code = baseCurrency.uppercase()
        val existing = synchronized(cache) { cache[code] }
        val now = System.currentTimeMillis()
        if (existing != null && now - existing.fetchedAtMs < CACHE_TTL_MS) {
            return@withContext Result.success(existing.rates)
        }

        try {
            val conn = (URL("https://open.er-api.com/v6/latest/$code").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
            }
            val status = conn.responseCode
            if (status !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Rate API returned HTTP $status"))
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val ratesObj = json.getJSONObject("rates")
            val resultMap = mutableMapOf<String, Double>()
            val keys = ratesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val rawRate = ratesObj.optDouble(k, Double.NaN)
                if (rawRate.isFinite() && rawRate > 0.0) {
                    resultMap[k.uppercase()] = rawRate
                }
            }
            synchronized(cache) {
                cache[code] = CachedRates(base = code, rates = resultMap, fetchedAtMs = now)
            }
            Result.success(resultMap)
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching FX rates for $code", e)
            if (existing != null) Result.success(existing.rates) else Result.failure(e)
        }
    }

    /** Returns multiplier to convert 1 unit of [from] into [to] using fetched rates for [base]. */
    fun rateBetween(from: String, to: String, base: String, rates: Map<String, Double>): Double? {
        val f = from.uppercase()
        val t = to.uppercase()
        val b = base.uppercase()
        if (f == t) return 1.0
        val fRate = if (f == b) 1.0 else rates[f] ?: return null
        val tRate = if (t == b) 1.0 else rates[t] ?: return null
        if (fRate <= 0.0) return null
        return tRate / fRate
    }
}
