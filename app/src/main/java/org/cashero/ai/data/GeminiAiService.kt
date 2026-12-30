package org.cashero.ai.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.PendingAssistantAction
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.domain.WorkspaceData

private const val TAG = "GeminiAiService"
private const val FAST_CHAT_MODEL = "gemini-3.5-flash-lite"
private const val COMPLEX_MODEL = "gemini-4-hydrogen"
private const val FAST_TIMEOUT_MS = 22_000L
private const val COMPLEX_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val COMPLEX_PROMPT_REGEX = Regex(
    "\\b(strategy|forecast|tax|taxes|debt|snowball|avalanche|amortiz|invoice|profitability|project|multi[-\\s]?month|annual|year[-\\s]?over[-\\s]?year|compare|optimize|plan|portfolio|projection|scenario|split\\s+\\d+\\s+ways)\\b",
    RegexOption.IGNORE_CASE
)

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "timeout",
    "deadline exceeded",
)

@Serializable
data class GeminiChatEnvelope(
    val reply: String,
    val hasAction: Boolean = false,
    val actionType: String? = null,
    val amountMinor: Long? = null,
    val description: String? = null,
    val category: String? = null,
    val date: String? = null,
    val goalName: String? = null,
    val reason: String? = null,
)

data class GeminiChatResult(
    val replyText: String,
    val pendingAction: PendingAssistantAction?,
    val modelUsed: String,
)

@Serializable
data class ReceiptScanResult(
    val merchant: String = "",
    val amountMinor: Long = 0,
    val currency: String = "USD",
    val date: String = "",
    val category: String = "Other",
    val note: String = "",
)

@Serializable
data class PdfStatementDebitItem(
    val date: String = "",
    val amountMinor: Long = 0L,
    val description: String = "",
    val category: String = "Other",
    val wallet: String = "Bank",
)

@Serializable
data class PdfStatementCreditItem(
    val date: String = "",
    val amountMinor: Long = 0L,
    val description: String = "",
    val sourceName: String = "",
    val classification: String = "freelance_income",
    val wallet: String = "Bank",
)

@Serializable
data class PdfStatementResult(
    val currency: String = "",
    val debits: List<PdfStatementDebitItem> = emptyList(),
    val credits: List<PdfStatementCreditItem> = emptyList(),
)

@Serializable
private data class CompactDebitItem(
    val dt: String = "",
    val am: Long = 0L,
    val ds: String = "",
    val ct: String = "Other",
)

@Serializable
private data class CompactCreditItem(
    val dt: String = "",
    val am: Long = 0L,
    val ds: String = "",
    val sn: String = "",
    val cl: String = "freelance_income",
)

@Serializable
private data class CompactStatementResult(
    val cur: String = "",
    val d: List<CompactDebitItem> = emptyList(),
    val c: List<CompactCreditItem> = emptyList(),
)

internal fun isMaxTokensError(error: Throwable?): Boolean {
    var current = error
    var depth = 0
    while (current != null && depth < 5) {
        if (current is ResponseStoppedException) {
            val msg = current.message.orEmpty()
            if (msg.contains("MAX_TOKENS", ignoreCase = true) || msg.isBlank()) {
                return true
            }
        }
        val msg = current.message.orEmpty()
        if (msg.contains("MAX_TOKENS", ignoreCase = true) ||
            msg.contains("max tokens", ignoreCase = true)
        ) {
            return true
        }
        current = current.cause
        depth++
    }
    return false
}

class GeminiAiService {

    private val json = Json { ignoreUnknownKeys = true }

    // Flat schema avoids nested-optional object quirks in gemini-3.5-flash-lite structured output.
    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string("Friendly, concise, helpful response using the user's real financial context."),
            "hasAction" to Schema.boolean("True only when the user asks to record or update an expense, income, budget, category budget, goal, or goal contribution."),
            "actionType" to Schema.string("One of: expense, income, budget, category-budget, goal, goal-contribution. Null if hasAction is false.", nullable = true),
            "amountMinor" to Schema.integer("Amount in minor units (e.g., cents for USD, whole units for JPY). Must be > 0 when hasAction is true.", nullable = true),
            "description" to Schema.string("Short note or description for the expense or income.", nullable = true),
            "category" to Schema.string("Exact category label: Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other.", nullable = true),
            "date" to Schema.string("ISO date YYYY-MM-DD (default today if unspecified).", nullable = true),
            "goalName" to Schema.string("Name of the savings goal when actionType is goal or goal-contribution.", nullable = true),
            "reason" to Schema.string("One short sentence explaining why this action is proposed based on the user's request.", nullable = true),
        ),
        optionalProperties = listOf("actionType", "amountMinor", "description", "category", "date", "goalName", "reason"),
    )

    private val chatSystemInstruction = content {
        text(
            """
            You are Cashero AI, the sharp, friendly financial assistant with a light sense of humor inside Cashero AI.
            Always respond strictly in the required JSON schema.
            Rules:
            - Casual greetings ("hi", "hello", "hey"): greet warmly, share 1 concise live insight from the user's real numbers (spending, budget remaining, top category, or goal progress), and suggest 2-3 quick things they can ask.
            - Light humor: keep tone upbeat, warm, and witty (gentle jokes about coffee or delivery runs are fine), never harsh or sarcastic, no emojis, no em dashes.
            - Natural language parsing: understand shorthand like "coffee 4.50", "paid 25 for uber yesterday", "lunch split 3 ways 90 total" (compute user's share: 30), "cap food at 400", "save 50 for laptop", "got paid 1200 client design", "add 300 dollars to payout dec", and relative dates ("today", "yesterday", "2 days ago").
            - Whenever the user asks to log an expense, record income or payout, set monthly budget, set category budget limit, create a goal, or add to a goal, set hasAction=true and populate actionType and amountMinor in exact minor units (x100 for 2-decimal currencies, x1 for JPY). Otherwise set hasAction=false.
            - Infer the closest category label from: Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other.
            - Never claim a record is already saved; tell them to tap Confirm below.
            - Keep replies concise, scannable, and grounded only in the provided snapshot (no filler).
            """.trimIndent()
        )
    }

    // Fast, low-cost model for everyday chat and quick expense commands.
    private val fastChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_CHAT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@GeminiAiService.responseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = chatSystemInstruction,
        )
    }

    // Stronger model reserved for complex multi-step planning, tax, debt, and comparisons.
    private val complexChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = COMPLEX_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@GeminiAiService.responseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = chatSystemInstruction,
        )
    }

    fun isComplexPrompt(userMessage: String): Boolean =
        userMessage.length > 180 || COMPLEX_PROMPT_REGEX.containsMatchIn(userMessage)

    suspend fun chat(
        userMessage: String,
        history: List<AssistantMessage>,
        workspace: WorkspaceData,
        settings: UserSettings,
        activeMonthKey: String,
        onPartialText: ((String) -> Unit)? = null,
    ): GeminiChatResult {
        val promptText = buildPrompt(userMessage, history, workspace, settings, activeMonthKey)
        val requestContent = content { text(promptText) }
        val useComplex = isComplexPrompt(userMessage)
        val primary = if (useComplex) complexChatModel else fastChatModel
        val primaryName = if (useComplex) COMPLEX_MODEL else FAST_CHAT_MODEL
        val primaryTimeout = if (useComplex) COMPLEX_TIMEOUT_MS else FAST_TIMEOUT_MS
        val fallback = if (useComplex) fastChatModel else complexChatModel
        val fallbackName = if (useComplex) FAST_CHAT_MODEL else COMPLEX_MODEL

        val periodLabel = MoneyUtils.monthLabel(activeMonthKey)
        return try {
            val raw = streamModel(primary, requestContent, primaryTimeout, onPartialText)
            parseEnvelope(raw, primaryName, sourceQuestion = userMessage, periodLabel = periodLabel)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryName timed out; failing over to $fallbackName", e)
            val raw = streamModel(fallback, requestContent, FALLBACK_TIMEOUT_MS, onPartialText)
            parseEnvelope(raw, fallbackName, sourceQuestion = userMessage, periodLabel = periodLabel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!shouldFailover(e)) {
                Log.e(TAG, "Non-transient Gemini error [${e::class.java.simpleName}]: ${e.message}", e)
                throw e
            }
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryName failed [${e::class.java.simpleName}: ${e.message}]; failing over to $fallbackName", e)
            val raw = streamModel(fallback, requestContent, FALLBACK_TIMEOUT_MS, onPartialText)
            parseEnvelope(raw, fallbackName, sourceQuestion = userMessage, periodLabel = periodLabel)
        }
    }

    private val receiptSchema = Schema.obj(
        properties = mapOf(
            "merchant" to Schema.string("Store, restaurant, or vendor name."),
            "amountMinor" to Schema.integer("Final total paid in minor units (x100 for USD/EUR/GBP/INR/etc., x1 for JPY)."),
            "currency" to Schema.string("3-letter currency code such as USD, EUR, GBP, NGN, INR, JPY."),
            "date" to Schema.string("ISO date YYYY-MM-DD from the receipt, or today if unreadable."),
            "category" to Schema.string("Exact category label: Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other."),
            "note" to Schema.string("Concise summary of the receipt or invoice (merchant + key items)."),
        ),
        optionalProperties = listOf("merchant", "currency", "date", "category", "note"),
    )

    private val receiptPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = COMPLEX_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = receiptSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val receiptFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_CHAT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = receiptSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    suspend fun scanReceipt(bitmap: Bitmap, defaultCurrency: String): ReceiptScanResult {
        val scaled = scaleDownBitmap(bitmap, 1280)
        val input = content {
            image(scaled)
            text(
                "Extract the total paid, currency code, vendor/merchant name, ISO date (YYYY-MM-DD, default ${MoneyUtils.todayIso()}), " +
                    "best expense category (Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other), " +
                    "and a short note. Default currency if unclear: $defaultCurrency. " +
                    "Return amountMinor in minor units (cents for 2-decimal currencies, whole units for JPY)."
            )
        }
        val raw = try {
            streamModel(receiptPrimaryModel, input, COMPLEX_TIMEOUT_MS, null)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            streamModel(receiptFallbackModel, input, FALLBACK_TIMEOUT_MS, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!shouldFailover(e)) throw e
            currentCoroutineContext().ensureActive()
            streamModel(receiptFallbackModel, input, FALLBACK_TIMEOUT_MS, null)
        }
        if (raw.isBlank()) throw IllegalStateException("Could not read receipt. Try a clearer photo.")
        val parsed = json.decodeFromString<ReceiptScanResult>(raw)
        return parsed.copy(
            currency = parsed.currency.ifBlank { defaultCurrency }.uppercase(),
            date = if (MoneyUtils.isValidIsoDate(parsed.date)) parsed.date else MoneyUtils.todayIso(),
            category = ExpenseCategory.fromLabel(parsed.category).label,
            note = parsed.note.ifBlank { parsed.merchant }.trim(),
        )
    }

    // Compact keys cut per-row output tokens by ~60% so dense bank statement pages fit cleanly.
    private val statementSchema = Schema.obj(
        properties = mapOf(
            "cur" to Schema.string("3-letter ISO currency code (e.g. NGN, USD, EUR, GBP)."),
            "d" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dt" to Schema.string("YYYY-MM-DD"),
                        "am" to Schema.integer("Positive minor units (x100 for 2-decimal, x1 for JPY)."),
                        "ds" to Schema.string("Short merchant/label, max 60 chars, drop long ref codes."),
                        "ct" to Schema.string("Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, or Other."),
                    ),
                    optionalProperties = listOf("ct"),
                ),
                description = "Outgoing debits/withdrawals.",
            ),
            "c" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dt" to Schema.string("YYYY-MM-DD"),
                        "am" to Schema.integer("Positive minor units (x100 for 2-decimal, x1 for JPY)."),
                        "ds" to Schema.string("Short credit description, max 60 chars."),
                        "sn" to Schema.string("Short sender/client/employer name."),
                        "cl" to Schema.enumeration(
                            values = listOf("salary", "freelance_income", "refund", "personal_transfer", "friend_repayment", "ignore"),
                        ),
                    ),
                    optionalProperties = listOf("sn", "cl"),
                ),
                description = "All incoming credits/deposits.",
            ),
        ),
        optionalProperties = listOf("cur"),
    )

    // Use flash-lite with MINIMAL thinking first for table extraction so almost all of the
    // 16384-token output budget goes to transaction JSON rather than internal reasoning tokens.
    private val statementPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_CHAT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = statementSchema
                maxOutputTokens = 16384
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private val statementFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = COMPLEX_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = statementSchema
                maxOutputTokens = 16384
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private fun statementConversionPrompt(defaultCurrency: String, contextNote: String): String =
        """
        Convert this bank statement into compact JSON matching the schema.
        Rules:
        - Put EVERY outgoing debit into `d` and EVERY incoming credit into `c`.
        - Skip opening/closing balances, totals, headers, and footers.
        - Format `dt` strictly as YYYY-MM-DD.
        - Format `am` as positive integer minor units (x100 for NGN/USD/EUR/GBP/CAD/AUD/INR; x1 for JPY).
        - Keep `ds` short (under 60 chars, strip long NIP/TRF/POS reference numbers).
        - For credits, set `sn` to the clean sender/client/employer name.
        - Default currency: $defaultCurrency.
        $contextNote
        """.trimIndent()

    suspend fun parseBankStatementPdf(pdfBytes: ByteArray, defaultCurrency: String): PdfStatementResult {
        val input = content {
            inlineData(pdfBytes, "application/pdf")
            text(statementConversionPrompt(defaultCurrency, "Extract every transaction row accurately."))
        }
        return runStatementExtraction(input, defaultCurrency)
    }

    suspend fun parseBankStatementPages(
        pageBitmaps: List<Bitmap>,
        defaultCurrency: String,
        batchLabel: String,
    ): PdfStatementResult {
        val input = content {
            pageBitmaps.forEach { bmp ->
                image(scaleDownBitmap(bmp, 1280))
            }
            text(
                statementConversionPrompt(
                    defaultCurrency,
                    "Extract every transaction visible in this section ($batchLabel) only.",
                )
            )
        }
        return runStatementExtraction(input, defaultCurrency)
    }

    /**
     * Tier 2 hybrid fallback: sends extracted selectable PDF text instead of page bitmaps.
     * Typically 3x to 5x faster and lower cost than image-based parsing.
     */
    suspend fun parseBankStatementText(
        pageText: String,
        defaultCurrency: String,
        batchLabel: String,
    ): PdfStatementResult {
        val input = content {
            text(
                statementConversionPrompt(
                    defaultCurrency,
                    "Extract every transaction present in the text below ($batchLabel) only.\n\nSTATEMENT TEXT:\n$pageText",
                )
            )
        }
        return runStatementExtraction(input, defaultCurrency)
    }

    private suspend fun runStatementExtraction(
        input: com.google.firebase.ai.type.Content,
        defaultCurrency: String,
    ): PdfStatementResult {
        val raw = try {
            streamModel(statementPrimaryModel, input, 35_000L, null)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Statement primary model timed out; failing over to $COMPLEX_MODEL", e)
            streamModel(statementFallbackModel, input, 40_000L, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Never retry MAX_TOKENS on the fallback model; let PdfStatementParser split the batch/page.
            if (isMaxTokensError(e)) throw e
            if (!shouldFailover(e)) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Statement primary model failed; failing over to $COMPLEX_MODEL", e)
            streamModel(statementFallbackModel, input, 40_000L, null)
        }
        if (raw.isBlank()) {
            throw IllegalStateException("AI could not read transactions from this PDF.")
        }
        val parsed = try {
            json.decodeFromString<CompactStatementResult>(raw)
        } catch (e: SerializationException) {
            if (!raw.trimEnd().endsWith("}")) {
                throw IllegalStateException("MAX_TOKENS: truncated JSON response.", e)
            }
            throw e
        }
        return PdfStatementResult(
            currency = parsed.cur.ifBlank { defaultCurrency }.uppercase(),
            debits = parsed.d.map { item ->
                PdfStatementDebitItem(
                    date = item.dt,
                    amountMinor = item.am,
                    description = item.ds,
                    category = item.ct,
                    wallet = "Bank",
                )
            },
            credits = parsed.c.map { item ->
                PdfStatementCreditItem(
                    date = item.dt,
                    amountMinor = item.am,
                    description = item.ds,
                    sourceName = item.sn,
                    classification = item.cl,
                    wallet = "Bank",
                )
            },
        )
    }

    private fun scaleDownBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = if (w >= h) maxDim.toFloat() / w else maxDim.toFloat() / h
        return Bitmap.createScaledBitmap(
            src,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private suspend fun streamModel(
        model: GenerativeModel,
        input: com.google.firebase.ai.type.Content,
        timeoutMs: Long,
        onPartialText: ((String) -> Unit)?,
    ): String {
        val buffer = StringBuilder()
        withTimeout(timeoutMs) {
            model.generateContentStream(input).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    buffer.append(text)
                    onPartialText?.invoke(buffer.toString())
                }
            }
        }
        return buffer.toString().trim()
    }

    private fun shouldFailover(error: Exception): Boolean {
        if (error is RequestTimeoutException || error is QuotaExceededException) return true
        // Retry once on the alternate model for malformed JSON or SDK unknown-response hiccups.
        if (error is SerializationException || error is UnknownException) {
            val msg = error.message.orEmpty().lowercase()
            val causeMsg = error.cause?.message.orEmpty().lowercase()
            if ("app check" in msg || "app check" in causeMsg ||
                NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(causeMsg)
            ) {
                return false
            }
            return true
        }
        if (error is ServerException) {
            val msg = error.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return true
            return TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        val msg = error.message.orEmpty().lowercase()
        if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)
    }

    internal fun parseEnvelope(
        raw: String,
        modelUsed: String,
        sourceQuestion: String = "",
        periodLabel: String = "",
    ): GeminiChatResult {
        if (raw.isBlank()) {
            throw IllegalStateException("AI returned an empty response. Please try again.")
        }
        val envelope = json.decodeFromString<GeminiChatEnvelope>(raw)
        val allowedTypes = setOf("expense", "income", "budget", "category-budget", "goal", "goal-contribution")
        val type = envelope.actionType?.trim().orEmpty()
        val amount = envelope.amountMinor ?: 0L
        val validAction = if (envelope.hasAction && amount > 0L && type in allowedTypes) {
            PendingAssistantAction(
                type = type,
                amountMinor = amount,
                description = envelope.description.orEmpty().trim(),
                category = ExpenseCategory.fromLabel(envelope.category).label,
                date = envelope.date?.takeIf { MoneyUtils.isValidIsoDate(it) } ?: MoneyUtils.todayIso(),
                goalName = envelope.goalName.orEmpty().trim(),
                sourceQuestion = sourceQuestion.trim(),
                periodLabel = periodLabel.trim(),
                reason = envelope.reason.orEmpty().trim(),
            )
        } else null
        return GeminiChatResult(
            replyText = envelope.reply.trim(),
            pendingAction = validAction,
            modelUsed = modelUsed,
        )
    }

    private fun buildPrompt(
        userMessage: String,
        history: List<AssistantMessage>,
        workspace: WorkspaceData,
        settings: UserSettings,
        activeMonthKey: String,
    ): String {
        val curr = settings.currency
        val monthExps = FinanceEngine.monthExpenses(workspace, activeMonthKey)
        val totalSpentMinor = monthExps.sumOf { it.amountMinor }
        val incomeMinor = FinanceEngine.monthIncomeMinor(workspace, activeMonthKey)
        val categoryTotals = monthExps.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        val budgetRemainingMinor = settings.monthlyBudgetMinor?.let { it - totalSpentMinor }
        val topCats = categoryTotals.entries
            .sortedByDescending { it.value }
            .take(4)
            .joinToString(", ") { "${it.key}: ${MoneyUtils.formatMinor(it.value, curr)}" }
            .ifBlank { "none yet" }
        val catLimits = settings.categoryBudgets.entries
            .joinToString(", ") { (cat, limit) ->
                val spent = categoryTotals[cat] ?: 0L
                "$cat ${MoneyUtils.formatMinor(spent, curr)}/${MoneyUtils.formatMinor(limit, curr)}"
            }
            .ifBlank { "none set" }
        val goalsText = workspace.goals.take(5)
            .joinToString(", ") {
                "${it.name} (${MoneyUtils.formatMinor(it.savedMinor, curr)}/${MoneyUtils.formatMinor(it.targetMinor, curr)})"
            }
            .ifBlank { "none" }
        val recentTx = workspace.expenses.take(8)
            .joinToString("\n") {
                "- ${it.date} | ${it.category} | ${MoneyUtils.formatMinor(it.amountMinor, curr)} | ${it.note.ifBlank { "Expense" }}"
            }
            .ifBlank { "none" }
        val recentHistory = history.takeLast(6)
            .joinToString("\n") { (if (it.isUser) "User: " else "Assistant: ") + it.text }
            .ifBlank { "none" }

        return """
            Today: ${MoneyUtils.todayIso()} | Active month: $activeMonthKey | Profile: ${settings.profile} | Currency: $curr
            Monthly spent: ${MoneyUtils.formatMinor(totalSpentMinor, curr)}
            Monthly payout/income: ${MoneyUtils.formatMinor(incomeMinor, curr)}
            Monthly budget limit: ${settings.monthlyBudgetMinor?.let { MoneyUtils.formatMinor(it, curr) } ?: "not set"}
            Budget remaining: ${budgetRemainingMinor?.let { MoneyUtils.formatMinor(it, curr) } ?: "n/a"}
            Top categories: $topCats
            Category limits: $catLimits
            Savings goals: $goalsText
            Recent expenses:
            $recentTx

            Recent conversation:
            $recentHistory

            User message: $userMessage
        """.trimIndent()
    }
}
