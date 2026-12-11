package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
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
import org.json.JSONObject

private const val TAG = "ShopAiService"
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
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val ACTION_INTENT_REGEX = Regex(
    "\\b(add|record|log|create|edit|update|change|fix|modify|delete|remove|restock|refill|mark\\s+sold|sell\\s+\\d+|sold\\s+\\d+|new\\s+sku|new\\s+product|new\\s+expense|daal|daalo|jodo|hatao|badlo|entry\\s+karo)\\b",
    RegexOption.IGNORE_CASE
)

data class ShopAiBrief(
    val headline: String,
    val restockAlerts: List<String>,
    val demandOpportunities: List<String>,
    val profitTip: String
)

object AiActionType {
    const val ADD_PRODUCT = "ADD_PRODUCT"
    const val UPDATE_PRODUCT = "UPDATE_PRODUCT"
    const val RESTOCK_PRODUCT = "RESTOCK_PRODUCT"
    const val DELETE_PRODUCT = "DELETE_PRODUCT"
    const val RECORD_SALE = "RECORD_SALE"
    const val UPDATE_SALE = "UPDATE_SALE"
    const val DELETE_SALE = "DELETE_SALE"
    const val ADD_EXPENSE = "ADD_EXPENSE"
    const val UPDATE_EXPENSE = "UPDATE_EXPENSE"
    const val DELETE_EXPENSE = "DELETE_EXPENSE"
    const val ADD_CUSTOMER_REQUEST = "ADD_CUSTOMER_REQUEST"
    const val DELETE_CUSTOMER_REQUEST = "DELETE_CUSTOMER_REQUEST"
}

data class AiProposedAction(
    val actionType: String,
    val summaryTitle: String,
    val summaryDetails: String,
    val targetId: String = "",
    val name: String = "",
    val category: String = "",
    val costPrice: Long = 0L,
    val sellPrice: Long = 0L,
    val quantity: Long = 0L,
    val amount: Long = 0L,
    val note: String = ""
)

data class AiAssistantResponse(
    val replyText: String,
    val proposedActions: List<AiProposedAction> = emptyList()
)

data class AiTurnHistory(
    val isUser: Boolean,
    val text: String
)

class ShopAiService {

    private val qaSystemInstruction = content {
        text(
            "You are the smart business & counter assistant for Everyday Book Agency, a family-run Indian " +
                "book and stationery shop. You answer questions clearly in English or Hinglish matching the user.\n" +
                "STRICT RULES:\n" +
                "1. FAMILY SHOP POLICY: NEVER compare, rank, break down, or evaluate sales by individual family/staff " +
                "members (Arshad, Hamed, Amjed, Ahmed). Focus strictly on shop-wide sales, profit margins, expenses, " +
                "cash/bank flow, stock, and customer demand.\n" +
                "2. CLEAN FORMATTING: NEVER use markdown asterisks (* or ** or ***) or # headings. " +
                "Write concise, crisp plain text with short headings ending with ':' (like 'Summary:') " +
                "and bullet points starting with '• '.\n" +
                "3. ACCURACY: Use ONLY exact INR (₹) numbers from LIVE SHOP DATA. When asked for a specific date, " +
                "date range (e.g., 2 Dec to 8 Dec), week, month, or lifetime totals, calculate precisely from the " +
                "date-by-date ledger and summaries provided. Never invent numbers.\n" +
                "4. HELPFULNESS: Keep answers structured, practical, and easy to scan on a phone screen."
        )
    }

    private val actionSystemInstruction = content {
        text(
            "You are the smart counter & business assistant for Everyday Book Agency, a family-run Indian " +
                "book and stationery shop.\n" +
                "STRICT RULES:\n" +
                "1. FAMILY SHOP POLICY: NEVER compare, rank, break down, or evaluate sales by individual family/staff " +
                "members (Arshad, Hamed, Amjed, Ahmed).\n" +
                "2. CLEAN FORMATTING: NEVER use markdown asterisks (* or ** or ***) or # headings in 'replyText'. " +
                "Use short lines and '• ' bullets.\n" +
                "3. ACTION PROPOSALS WITH CONFIRMATION: You CAN add, edit, restock, or delete shop entries " +
                "(products/SKUs, sales, expenses, customer demand requests) by returning structured items in " +
                "'proposedActions'. The app shows your proposal and only applies it after the user taps Confirm. " +
                "Use exact document IDs from LIVE SHOP DATA when editing/deleting/selling/restocking existing items. " +
                "If essential required numbers are missing (e.g., adding an expense with no amount), ask a short " +
                "clarifying question and return an empty proposedActions list.\n" +
                "4. ACCURACY: Use exact INR (₹) numbers from LIVE SHOP DATA. Never invent fake records."
        )
    }

    private val briefSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "One concise sentence summarizing shop performance. Plain text, no asterisks."),
            "restockAlerts" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 urgent restock actions citing exact product names and low stock counts. Plain text, no asterisks."
            ),
            "demandOpportunities" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 actionable insights on top-selling items and customer requests. Plain text, no asterisks."
            ),
            "profitTip" to Schema.string(
                description = "One concise, practical shop-wide tip to improve profit margin, cashflow, or inventory turnover."
            )
        )
    )

    private val assistantResponseSchema = Schema.obj(
        properties = mapOf(
            "replyText" to Schema.string(
                description = "Clear, well-structured plain-text answer or confirmation summary. Never use * or ** markdown; use clean line breaks and '• ' bullets."
            ),
            "proposedActions" to Schema.array(
                description = "Proposed shop changes awaiting user confirmation. Leave empty for Q&A or when asking for missing details.",
                items = Schema.obj(
                    properties = mapOf(
                        "actionType" to Schema.string(
                            description = "One of: ADD_PRODUCT, UPDATE_PRODUCT, RESTOCK_PRODUCT, DELETE_PRODUCT, RECORD_SALE, UPDATE_SALE, DELETE_SALE, ADD_EXPENSE, UPDATE_EXPENSE, DELETE_EXPENSE, ADD_CUSTOMER_REQUEST, DELETE_CUSTOMER_REQUEST"
                        ),
                        "summaryTitle" to Schema.string(
                            description = "Short human-readable title, e.g. 'Add Expense: Tea & Snacks'."
                        ),
                        "summaryDetails" to Schema.string(
                            description = "Concise human-readable details with INR values."
                        ),
                        "targetId" to Schema.string(
                            description = "Exact document ID from LIVE SHOP DATA for existing items, or empty string for new items."
                        ),
                        "name" to Schema.string(
                            description = "Product name, expense title, or requested item name."
                        ),
                        "category" to Schema.string(
                            description = "Product, expense, or demand category."
                        ),
                        "costPrice" to Schema.integer(
                            description = "Unit cost price in INR, or 0 if not applicable."
                        ),
                        "sellPrice" to Schema.integer(
                            description = "Unit selling price in INR, or 0 if not applicable."
                        ),
                        "quantity" to Schema.integer(
                            description = "Quantity or ask count, or 0 if not applicable."
                        ),
                        "amount" to Schema.integer(
                            description = "Expense amount in INR, or 0 if not applicable."
                        ),
                        "note" to Schema.string(
                            description = "Optional short note."
                        )
                    ),
                    optionalProperties = listOf(
                        "targetId",
                        "name",
                        "category",
                        "costPrice",
                        "sellPrice",
                        "quantity",
                        "amount",
                        "note"
                    )
                )
            )
        ),
        optionalProperties = listOf("proposedActions")
    )

    private fun buildQaConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildBriefConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = briefSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildAssistantConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = assistantResponseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildQaConfig(ThinkingLevel.LOW),
            systemInstruction = qaSystemInstruction
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildQaConfig(ThinkingLevel.MINIMAL),
            systemInstruction = qaSystemInstruction
        )
    }

    private val primaryBriefModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildBriefConfig(ThinkingLevel.LOW),
            systemInstruction = qaSystemInstruction
        )
    }

    private val fallbackBriefModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildBriefConfig(ThinkingLevel.MINIMAL),
            systemInstruction = qaSystemInstruction
        )
    }

    private val primaryAssistantModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildAssistantConfig(ThinkingLevel.LOW),
            systemInstruction = actionSystemInstruction
        )
    }

    private val fallbackAssistantModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildAssistantConfig(ThinkingLevel.MINIMAL),
            systemInstruction = actionSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is ResponseStoppedException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateShopBrief(shopContextSummary: String): ShopAiBrief {
        val prompt = buildString {
            appendLine("Analyze this live shop ledger snapshot and return the JSON brief (plain text, zero markdown asterisks, zero staff comparisons):")
            appendLine(shopContextSummary)
        }
        val jsonString = runWithFallback(primaryBriefModel, fallbackBriefModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        require(jsonString.isNotBlank()) { "AI returned an empty brief." }

        val obj = JSONObject(jsonString)
        val headline = sanitizeAiText(obj.optString("headline")).ifBlank { "Shop snapshot analyzed." }
        val restockJson = obj.optJSONArray("restockAlerts")
        val restockAlerts = buildList {
            if (restockJson != null) {
                for (i in 0 until restockJson.length()) {
                    val item = sanitizeAiText(restockJson.optString(i))
                    if (item.isNotBlank()) add(item)
                }
            }
        }
        val demandJson = obj.optJSONArray("demandOpportunities")
        val demandOpportunities = buildList {
            if (demandJson != null) {
                for (i in 0 until demandJson.length()) {
                    val item = sanitizeAiText(demandJson.optString(i))
                    if (item.isNotBlank()) add(item)
                }
            }
        }
        val profitTip = sanitizeAiText(obj.optString("profitTip"))
            .ifBlank { "Keep your highest-margin fast sellers stocked so you never miss peak counter sales." }

        return ShopAiBrief(
            headline = headline,
            restockAlerts = restockAlerts,
            demandOpportunities = demandOpportunities,
            profitTip = profitTip
        )
    }

    suspend fun askAssistant(
        question: String,
        shopContextSummary: String,
        recentHistory: List<AiTurnHistory> = emptyList(),
        onPartialText: (String) -> Unit = {}
    ): AiAssistantResponse {
        val trimmed = question.trim()
        val wantsAction = ACTION_INTENT_REGEX.containsMatchIn(trimmed)

        return if (!wantsAction) {
            askStreamingQa(
                question = trimmed,
                shopContextSummary = shopContextSummary,
                recentHistory = recentHistory,
                onPartialText = onPartialText
            )
        } else {
            askStructuredAction(
                question = trimmed,
                shopContextSummary = shopContextSummary
            )
        }
    }

    private suspend fun askStreamingQa(
        question: String,
        shopContextSummary: String,
        recentHistory: List<AiTurnHistory>,
        onPartialText: (String) -> Unit
    ): AiAssistantResponse {
        val chatHistory: List<Content> = buildList {
            recentHistory.takeLast(6).forEach { turn ->
                val clean = turn.text.trim()
                if (clean.isNotEmpty()) {
                    add(content(if (turn.isUser) "user" else "model") { text(clean) })
                }
            }
        }
        val userPrompt = buildString {
            appendLine("LIVE SHOP DATA:")
            appendLine(shopContextSummary)
            appendLine()
            appendLine("USER QUESTION:")
            appendLine(question)
            appendLine()
            appendLine("Answer clearly using exact ₹ numbers from LIVE SHOP DATA. Never use * or ** markdown; use short lines and '• ' bullets.")
        }

        val fullReply = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(sanitizeAiText(buffer.toString()))
                }
            }
            buffer.toString()
        }

        val cleaned = sanitizeAiText(fullReply)
        require(cleaned.isNotBlank()) { "AI returned an empty answer." }
        return AiAssistantResponse(
            replyText = cleaned,
            proposedActions = emptyList()
        )
    }

    private suspend fun askStructuredAction(
        question: String,
        shopContextSummary: String
    ): AiAssistantResponse {
        val prompt = buildString {
            appendLine("LIVE SHOP DATA:")
            appendLine(shopContextSummary)
            appendLine()
            appendLine("USER REQUEST:")
            appendLine(question)
            appendLine()
            appendLine("INSTRUCTIONS:")
            appendLine("- Return valid JSON matching the schema.")
            appendLine("- Format replyText cleanly with short lines and '• ' bullets. NEVER use * or ** markdown.")
            appendLine("- NEVER compare or report sales per individual staff member.")
            appendLine("- Populate proposedActions with exact values and clearly summarize in replyText what you prepared so the user can tap Confirm.")
        }

        val rawJson = runWithFallback(primaryAssistantModel, fallbackAssistantModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        require(rawJson.isNotBlank()) { "AI returned an empty answer." }

        return try {
            val obj = JSONObject(rawJson)
            val replyText = sanitizeAiText(obj.optString("replyText"))
                .ifBlank { "I prepared the changes below. Tap Confirm & Apply to save." }
            val actionsArray = obj.optJSONArray("proposedActions")
            val actions = buildList {
                if (actionsArray != null) {
                    for (i in 0 until actionsArray.length()) {
                        val a = actionsArray.optJSONObject(i) ?: continue
                        val type = a.optString("actionType").trim().uppercase()
                        if (type.isBlank()) continue
                        add(
                            AiProposedAction(
                                actionType = type,
                                summaryTitle = sanitizeAiText(a.optString("summaryTitle"))
                                    .ifBlank { type.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() } },
                                summaryDetails = sanitizeAiText(a.optString("summaryDetails")),
                                targetId = a.optString("targetId").trim(),
                                name = a.optString("name").trim(),
                                category = a.optString("category").trim(),
                                costPrice = a.optLong("costPrice", 0L),
                                sellPrice = a.optLong("sellPrice", 0L),
                                quantity = a.optLong("quantity", 0L),
                                amount = a.optLong("amount", 0L),
                                note = a.optString("note").trim()
                            )
                        )
                    }
                }
            }
            AiAssistantResponse(
                replyText = replyText,
                proposedActions = actions
            )
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to plain reply text for non-JSON AI output", e)
            AiAssistantResponse(
                replyText = sanitizeAiText(rawJson),
                proposedActions = emptyList()
            )
        }
    }

    companion object {
        fun sanitizeAiText(raw: String): String {
            return raw
                .replace("\r\n", "\n")
                .lines()
                .joinToString("\n") { line ->
                    var cleaned = line.trimEnd()
                    cleaned = cleaned.replace(Regex("^\\s*[*-]\\s+"), "• ")
                    cleaned = cleaned.replace(Regex("^\\s*#{1,6}\\s+"), "")
                    cleaned = cleaned.replace("**", "").replace("*", "")
                    cleaned
                }
                .trim()
        }

        fun formatFriendlyError(e: Exception): String {
            val raw = e.localizedMessage.orEmpty()
            val lower = raw.lowercase()
            return when {
                "app check" in lower || "403" in lower ->
                    "AI connection blocked by App Check verification (403). Please reopen the latest build and try again."
                "quota" in lower || "429" in lower || "resource_exhausted" in lower ->
                    "AI service is temporarily busy (rate limit). Please wait a few seconds and tap Retry."
                "unable to resolve host" in lower || "network" in lower || "connect" in lower ->
                    "No internet connection. Check your mobile data or Wi-Fi and tap Retry."
                raw.isNotBlank() -> raw
                else -> "Could not reach AI Assistant right now. Tap Retry to try again."
            }
        }
    }
}
