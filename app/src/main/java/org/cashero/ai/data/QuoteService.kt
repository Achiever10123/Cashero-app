package org.cashero.ai.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.cashero.ai.domain.DailyQuote
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import kotlin.random.Random

object QuoteService {
    private const val ZEN_QUOTES_RANDOM_URL = "https://zenquotes.io/api/random"
    private val json = Json { ignoreUnknownKeys = true }

    private val fallbackQuotes = listOf(
        "Well done is better than well said." to "Benjamin Franklin",
        "Energy and persistence conquer all things." to "Benjamin Franklin",
        "Diligence is the mother of good luck." to "Benjamin Franklin",
        "Beware of little expenses; a small leak will sink a great ship." to "Benjamin Franklin",
        "A budget is telling your money where to go instead of wondering where it went." to "Dave Ramsey",
        "Do not save what is left after spending, but spend what is left after saving." to "Warren Buffett",
        "Financial freedom is available to those who learn about it and work for it." to "Robert Kiyosaki",
        "Small daily improvements over time lead to stunning results." to "Robin Sharma",
        "The habit of saving is itself an education." to "T.T. Munger",
        "Consistency is what transforms average into excellence." to "Unknown",
        "Wealth consists not in having great possessions, but in having few wants." to "Epictetus",
        "It is not the man who has too little, but the man who craves more, that is poor." to "Seneca",
    )

    suspend fun fetchRandomQuote(excludeQuote: String? = null): DailyQuote = withContext(Dispatchers.IO) {
        val fetched = runCatching {
            val conn = (URL(ZEN_QUOTES_RANDOM_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "CasheroAI-Android/3.0")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val arr = json.parseToJsonElement(body).jsonArray
                    val item = arr.firstOrNull()?.jsonObject
                    val q = item?.get("q")?.jsonPrimitive?.content?.trim().orEmpty()
                    val a = item?.get("a")?.jsonPrimitive?.content?.trim().orEmpty()
                    if (q.isNotBlank()) {
                        DailyQuote(
                            quote = q,
                            author = a.ifBlank { "Unknown" },
                            date = LocalDate.now().toString()
                        )
                    } else null
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        if (fetched != null && !fetched.quote.equals(excludeQuote, ignoreCase = true)) {
            return@withContext fetched
        }
        return@withContext randomFallback(excludeQuote)
    }

    fun randomFallback(excludeQuote: String? = null): DailyQuote {
        val pool = fallbackQuotes.filter { !it.first.equals(excludeQuote, ignoreCase = true) }
            .ifEmpty { fallbackQuotes }
        val (quote, author) = pool[Random.nextInt(pool.size)]
        return DailyQuote(
            quote = quote,
            author = author,
            date = LocalDate.now().toString()
        )
    }
}
