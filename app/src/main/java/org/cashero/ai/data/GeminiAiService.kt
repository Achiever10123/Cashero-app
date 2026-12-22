package org.cashero.ai.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.PendingAssistantAction
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.domain.WorkspaceData

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "quota",
    "rate limit",
    "timeout",
    "deadline exceeded",
)

@Serializable
data class GeminiActionPayload(
    val type: String = "",
    val amountMinor: Long = 0,
    val description: String = "",
    val category: String = "Other",
    val date: String = "",
    val goalName: String = "",
)

@Serializable
data class GeminiChatEnvelope(
    val reply: String,
    val hasAction: Boolean = false,
    val action: GeminiActionPayload? = null,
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

class GeminiAiService {

    private val json = Json { ignoreUnknownKeys = true }

    private val responseSchema = Schema.obj(
        mapOf(
            "reply" to Schema.string("Friendly, concise, helpful response using the user's real financial context."),
            "hasAction" to Schema.boolean("True only when the user asks to record/update an expense, income, budget, category budget, goal, or goal contribution."),
            "action" to Schema.obj(
                properties = mapOf(
                    "type" to Schema.string("One of: expense, income, budget, category-budget, goal, goal-contribution"),
                    "amountMinor" to Schema.long("Amount in minor units (e.g., cents for USD, whole units for JPY). Must be > 0."),
                    "description" to Schema.string("Short note or description for the expense/income."),
                    "category" to Schema.string("Exact expense category label: Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other."),
                    "date" to Schema.string("ISO date YYYY-MM-DD (default today if unspecified)."),
                    "goalName" to Schema.string("Name of the savings goal when type is goal or goal-contribution."),
                ),
                optionalProperties = listOf("description", "category", "date", "goalName"),
            ),
        ),
        optionalProperties = listOf("action"),
    )

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@GeminiAiService.responseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text(
                    """
                    You are Cashero Intelligence, the warm, sharp financial assistant inside Cashero AI.
                    Always respond strictly in the required JSON schema.
                    Rules:
                    - Casual greetings ("hi", "hello", "hey"): greet warmly, share 1 concise live insight from the user's real numbers (spending, budget remaining, top category, or goal progress), and suggest 2-3 quick things they can ask.
                    - Natural language parsing: understand shorthand like "coffee 4.50", "paid 25 for uber yesterday", "lunch split 3 ways 90 total" (compute user's share: 30), "cap food at 400", "save 50 for laptop", "got paid 1200 client design", and relative dates ("today", "yesterday", "2 days ago").
                    - Whenever the user asks to log an expense, record income, set monthly budget, set category budget limit, create a goal, or add to a goal, set hasAction=true and populate action with exact minor units (x100 for 2-decimal currencies, x1 for JPY).
                    - Infer the closest category label from: Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other.
                    - Never claim a record is already saved; tell them to tap Approve below.
                    - Keep replies concise, crisp, and grounded only in the provided snapshot (no filler).
                    """.trimIndent()
                )
            }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@GeminiAiService.responseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    """
                    You are Cashero Intelligence, the warm, sharp financial assistant inside Cashero AI.
                    Always respond strictly in the required JSON schema.
                    Rules:
                    - Casual greetings ("hi", "hello", "hey"): greet warmly, share 1 concise live insight from the user's real numbers (spending, budget remaining, top category, or goal progress), and suggest 2-3 quick things they can ask.
                    - Natural language parsing: understand shorthand like "coffee 4.50", "paid 25 for uber yesterday", "lunch split 3 ways 90 total" (compute user's share: 30), "cap food at 400", "save 50 for laptop", "got paid 1200 client design", and relative dates ("today", "yesterday", "2 days ago").
                    - Whenever the user asks to log an expense, record income, set monthly budget, set category budget limit, create a goal, or add to a goal, set hasAction=true and populate action with exact minor units (x100 for 2-decimal currencies, x1 for JPY).
                    - Infer the closest category label from: Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other.
                    - Never claim a record is already saved; tell them to tap Approve below.
                    - Keep replies concise, crisp, and grounded only in the provided snapshot (no filler).
                    """.trimIndent()
                )
            }
        )
    }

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

        return try {
            val raw = streamModel(primaryModel, requestContent, PRIMARY_TIMEOUT_MS, onPartialText)
            parseEnvelope(raw, settings.currency, PRIMARY_MODEL)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
            val raw = streamModel(fallbackModel, requestContent, FALLBACK_TIMEOUT_MS, onPartialText)
            parseEnvelope(raw, settings.currency, FALLBACK_MODEL)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!shouldFailover(e)) {
                Log.e(TAG, "Non-transient Gemini error", e)
                throw e
            }
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model hit transient error (${e.message}); failing over to $FALLBACK_MODEL", e)
            val raw = streamModel(fallbackModel, requestContent, FALLBACK_TIMEOUT_MS, onPartialText)
            parseEnvelope(raw, settings.currency, FALLBACK_MODEL)
        }
    }

    private val receiptSchema = Schema.obj(
        mapOf(
            "merchant" to Schema.string("Store, restaurant, or vendor name."),
            "amountMinor" to Schema.long("Final total paid in minor units (x100 for USD/EUR/GBP/INR/etc., x1 for JPY)."),
            "currency" to Schema.string("3-letter currency code such as USD, EUR, GBP, NGN, INR, JPY."),
            "date" to Schema.string("ISO date YYYY-MM-DD from the receipt, or today if unreadable."),
            "category" to Schema.string("Exact category label: Food & Dining, Transport, Software & Tools, Entertainment, Health, Housing, Shopping, Education, Other."),
            "note" to Schema.string("Concise summary of the receipt or invoice (merchant + key items)."),
        ),
        optionalProperties = listOf("merchant", "currency", "date", "category", "note"),
    )

    private val receiptPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = receiptSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val receiptFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = receiptSchema
                maxOutputTokens = 2048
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
            streamModel(receiptPrimaryModel, input, PRIMARY_TIMEOUT_MS, null)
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
        if (error is ServerException) {
            val msg = error.message.orEmpty().lowercase()
            if (NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return true
            return TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        val msg = error.message.orEmpty().lowercase()
        if (NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)
    }

    private fun parseEnvelope(raw: String, currency: String, modelUsed: String): GeminiChatResult {
        if (raw.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response. Please try again.")
        }
        val envelope = json.decodeFromString<GeminiChatEnvelope>(raw)
        val validAction = if (envelope.hasAction && envelope.action != null && envelope.action.amountMinor > 0L) {
            val a = envelope.action
            val allowedTypes = setOf("expense", "income", "budget", "category-budget", "goal", "goal-contribution")
            if (a.type in allowedTypes) {
                PendingAssistantAction(
                    type = a.type,
                    amountMinor = a.amountMinor,
                    description = a.description.trim(),
                    category = ExpenseCategory.fromLabel(a.category).label,
                    date = if (MoneyUtils.isValidIsoDate(a.date)) a.date else MoneyUtils.todayIso(),
                    goalName = a.goalName.trim(),
                )
            } else null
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
