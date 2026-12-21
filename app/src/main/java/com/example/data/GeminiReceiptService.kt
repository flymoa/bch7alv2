package com.example.data

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.min

private const val TAG = "GeminiReceiptService"
const val SCAN_GLOBAL_BUDGET_MS = 45_000L
private const val MIN_ATTEMPT_BUDGET_MS = 3_500L

class ScanTimeoutException(message: String) : Exception(message)

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ExtractedLineRaw(
    val rawName: String,
    val unit: String,
    val quantity: Double,
    val unitPrice: Double,
    val lineTotal: Double,
    val suggestedCategory: String,
)

data class ExtractedReceiptRaw(
    val storeName: String,
    val receiptDateMs: Long,
    val currencyCode: String,
    val currencyDecimals: Int,
    val subtotalAmount: Double,
    val hasStampTax: Boolean,
    val stampTaxAmount: Double,
    val totalAmount: Double,
    val detectedLanguage: String,
    val items: List<ExtractedLineRaw>,
)

data class ResolvedProductSuggestion(
    val index: Int,
    val frenchName: String,
    val category: String,
    val standardUnit: String,
)

data class ModelAttemptSpec(
    val modelName: String,
    val displayLabel: String,
    val thinkingLevel: ThinkingLevel,
    val maxTimeoutMs: Long,
)

data class ScanProgressEvent(
    val stage: ScanStage,
    val activeModelLabel: String,
    val isFallback: Boolean,
    val detailText: String,
)

enum class ScanStage {
    EXTRACTING,
    MATCHING_LOCAL,
    RESOLVING_UNKNOWN,
}

class GeminiReceiptService {

    // Free-tier / no-billing Gemini models ONLY
    private val extractionChain = listOf(
        ModelAttemptSpec("gemini-4-hydrogen", "Gemini 4 Hydrogen", ThinkingLevel.LOW, 15_000L),
        ModelAttemptSpec("gemini-3.8-flash", "Gemini 3.8 Flash", ThinkingLevel.LOW, 15_000L),
        ModelAttemptSpec("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", ThinkingLevel.MINIMAL, 12_000L),
    )

    private val translationChain = listOf(
        ModelAttemptSpec("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", ThinkingLevel.MINIMAL, 12_000L),
        ModelAttemptSpec("gemini-4-hydrogen", "Gemini 4 Hydrogen", ThinkingLevel.LOW, 12_000L),
        ModelAttemptSpec("gemini-3.8-flash", "Gemini 3.8 Flash", ThinkingLevel.LOW, 10_000L),
    )

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "storeName" to Schema.string(description = "Nom du magasin ou enseigne"),
            "receiptDate" to Schema.string(description = "Date au format YYYY-MM-DD si lisible", nullable = true),
            "currencyCode" to Schema.string(description = "Code devise détecté: TND, DZD, MAD, EUR, USD"),
            "currencyDecimals" to Schema.integer(description = "Nombre de décimales (3 pour TND, 2 sinon)"),
            "subtotalAmount" to Schema.double(description = "Sous-total hors timbre fiscal"),
            "hasStampTax" to Schema.boolean(description = "true si une ligne timbre fiscal / droit de timbre / طابع جبائي est présente"),
            "stampTaxAmount" to Schema.double(description = "Montant du timbre fiscal (0 si absent)"),
            "totalAmount" to Schema.double(description = "Total final imprimé TTC"),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("fr", "ar", "mixed"),
                description = "Langue dominante des articles du ticket",
            ),
            "items" to Schema.array(
                description = "Articles achetés uniquement (exclure le timbre fiscal, les totaux, rendu monnaie, TVA récapitulative)",
                items = Schema.obj(
                    properties = mapOf(
                        "rawName" to Schema.string(description = "Libellé exact imprimé sur le ticket (conserver l'arabe si en arabe)"),
                        "unit" to Schema.string(description = "Unité: pièce, kg, g, L, mL, pack, boîte, bouteille ou sac"),
                        "quantity" to Schema.double(description = "Quantité achetée (> 0)"),
                        "unitPrice" to Schema.double(description = "Prix unitaire dans la devise du ticket"),
                        "lineTotal" to Schema.double(description = "Prix total de la ligne"),
                        "suggestedCategory" to Schema.string(description = "Catégorie parmi: Épicerie, Produits laitiers, Boissons, Fruits & Légumes, Boulangerie, Viande & Poisson, Hygiène & Maison, Pharmacie, Café & Resto, Autres"),
                    ),
                    optionalProperties = listOf("unit", "suggestedCategory"),
                ),
            ),
        ),
        optionalProperties = listOf("receiptDate", "subtotalAmount"),
    )

    private val resolutionSchema = Schema.obj(
        properties = mapOf(
            "products" to Schema.array(
                description = "Produits normalisés en français correspondant aux articles fournis",
                items = Schema.obj(
                    properties = mapOf(
                        "index" to Schema.integer(description = "Index exact de l'article d'entrée"),
                        "frenchName" to Schema.string(description = "Nom commercial clair et précis du produit en français (ex: Lait demi-écrémé Délice 1L)"),
                        "category" to Schema.string(description = "Catégorie parmi: Épicerie, Produits laitiers, Boissons, Fruits & Légumes, Boulangerie, Viande & Poisson, Hygiène & Maison, Pharmacie, Café & Resto, Autres"),
                        "standardUnit" to Schema.string(description = "Unité standard: pièce, kg, g, L, mL, pack, boîte, bouteille ou sac"),
                    ),
                ),
            ),
        ),
    )

    // Lazy cached model maps keyed by model name + purpose
    private val extractionModels: Map<String, GenerativeModel> by lazy {
        extractionChain.associate { spec ->
            spec.modelName to Firebase.ai.generativeModel(
                modelName = spec.modelName,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = extractionSchema
                    maxOutputTokens = 8192
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = spec.thinkingLevel
                    }
                },
            )
        }
    }

    private val resolutionModels: Map<String, GenerativeModel> by lazy {
        translationChain.associate { spec ->
            spec.modelName to Firebase.ai.generativeModel(
                modelName = spec.modelName,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = resolutionSchema
                    maxOutputTokens = 4096
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = spec.thinkingLevel
                    }
                },
            )
        }
    }

    suspend fun extractReceiptFromImage(
        bitmap: Bitmap,
        deadlineElapsedMs: Long,
        onProgress: (ScanProgressEvent) -> Unit,
    ): ExtractedReceiptRaw {
        val prompt = content {
            image(bitmap)
            text(
                """
                Analyse ce ticket de caisse avec rigueur (peut être en français, en arabe ou bilingue).
                Extrais :
                - Le nom exact du magasin.
                - La date au format YYYY-MM-DD si lisible.
                - La devise réelle (TND/DT -> TND avec 3 décimales, DZD/DA -> DZD avec 2, MAD/DH -> MAD avec 2, EUR -> EUR avec 2).
                - Détecte impérativement la présence d'un timbre fiscal ("TIMBRE", "TIMBRE FISCAL", "DROIT DE TIMBRE", "طابع جبائي", "طابع") et son montant exact.
                - Chaque ligne d'article avec son libellé brut exact (garde l'arabe tel quel sans traduire encore), quantité, unité, prix unitaire et total ligne.
                - N'inclus PAS les lignes de total, sous-total, TVA, remise globale, espèces, rendu monnaie ou timbre fiscal dans la liste items.
                - Si seul le total de ligne est visible, déduis unitPrice = lineTotal / quantity.
                """.trimIndent(),
            )
        }

        val jsonText = runCascadeWithDeadline(
            specs = extractionChain,
            modelProvider = { extractionModels.getValue(it.modelName) },
            prompt = prompt,
            deadlineElapsedMs = deadlineElapsedMs,
            stage = ScanStage.EXTRACTING,
            stageDetail = "Lecture du ticket et détection du timbre fiscal…",
            onProgress = onProgress,
        )

        return parseExtractedReceipt(jsonText)
    }

    suspend fun resolveUnknownItemsToFrench(
        unknownLines: List<Pair<Int, ExtractedLineRaw>>,
        detectedLanguage: String,
        deadlineElapsedMs: Long,
        onProgress: (ScanProgressEvent) -> Unit,
    ): List<ResolvedProductSuggestion> {
        if (unknownLines.isEmpty()) return emptyList()
        val remaining = deadlineElapsedMs - SystemClock.elapsedRealtime()
        if (remaining < MIN_ATTEMPT_BUDGET_MS) {
            return emptyList()
        }

        val itemsBlock = unknownLines.joinToString("\n") { (idx, line) ->
            "- [$idx] rawName=\"${line.rawName}\" | unit=\"${line.unit}\" | qty=${line.quantity} | price=${line.unitPrice}"
        }

        val prompt = content {
            text(
                """
                Pour chaque article de ticket ci-dessous (langue détectée: $detectedLanguage), identifie le vrai produit correspondant et donne un nom clair et naturel en français.
                - Si le libellé est en arabe, traduis-le et associe-le au nom produit français usuel (ex: "حليب دليس" -> "Lait Délice", "خبز" -> "Pain", "ماء صفية 1.5" -> "Eau minérale Safia 1,5 L").
                - Si c'est une abréviation de caisse en français (ex: "YAOURT NAT 110G"), développe-la proprement en français.
                - Assigne la catégorie la plus juste parmi : ${ProductCategories.ALL.joinToString(", ")}.
                - Assigne l'unité standard parmi : ${ProductUnits.ALL.joinToString(", ")}.
                - Conserve exactement le même index pour chaque produit.

                Articles :
                $itemsBlock
                """.trimIndent(),
            )
        }

        val jsonText = runCascadeWithDeadline(
            specs = translationChain,
            modelProvider = { resolutionModels.getValue(it.modelName) },
            prompt = prompt,
            deadlineElapsedMs = deadlineElapsedMs,
            stage = ScanStage.RESOLVING_UNKNOWN,
            stageDetail = "Traduction arabe→français des ${unknownLines.size} nouveaux articles…",
            onProgress = onProgress,
        )

        return parseResolutionSuggestions(jsonText)
    }

    private suspend fun runCascadeWithDeadline(
        specs: List<ModelAttemptSpec>,
        modelProvider: (ModelAttemptSpec) -> GenerativeModel,
        prompt: Content,
        deadlineElapsedMs: Long,
        stage: ScanStage,
        stageDetail: String,
        onProgress: (ScanProgressEvent) -> Unit,
    ): String {
        var lastTransientError: Exception? = null

        for ((index, spec) in specs.withIndex()) {
            val remainingMs = deadlineElapsedMs - SystemClock.elapsedRealtime()
            if (remainingMs < MIN_ATTEMPT_BUDGET_MS) {
                throw ScanTimeoutException("Délai global de scan (${SCAN_GLOBAL_BUDGET_MS / 1000} s) atteint.")
            }
            val attemptTimeoutMs = min(spec.maxTimeoutMs, remainingMs)
            val isFallback = index > 0
            onProgress(
                ScanProgressEvent(
                    stage = stage,
                    activeModelLabel = spec.displayLabel,
                    isFallback = isFallback,
                    detailText = if (isFallback) {
                        "Modèle précédent occupé, bascule vers ${spec.displayLabel}…"
                    } else {
                        stageDetail
                    },
                ),
            )

            try {
                val model = modelProvider(spec)
                val result = withTimeout(attemptTimeoutMs) {
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }
                if (result.isNotBlank()) {
                    return result
                }
                lastTransientError = IllegalStateException("Réponse vide du modèle ${spec.displayLabel}.")
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "${spec.modelName} timed out after ${attemptTimeoutMs}ms", e)
                lastTransientError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) {
                    Log.e(TAG, "Non-transient AI error on ${spec.modelName}", e)
                    throw e
                }
                Log.w(TAG, "Transient AI error on ${spec.modelName}; trying next free model", e)
                lastTransientError = e
            }
        }

        throw lastTransientError ?: IllegalStateException("Aucun modèle Gemini gratuit n'est disponible pour le moment.")
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun parseExtractedReceipt(jsonString: String): ExtractedReceiptRaw {
        val json = JSONObject(jsonString)
        val currencyCode = SupportedCurrencies.normalizeCode(json.optString("currencyCode", "TND"))
        val rawDecimals = json.optInt("currencyDecimals", SupportedCurrencies.decimalsFor(currencyCode))
        val decimals = rawDecimals.coerceIn(0, 3)

        val dateMs = parseIsoDate(json.optString("receiptDate", "")) ?: System.currentTimeMillis()
        val hasStamp = json.optBoolean("hasStampTax", false)
        val stampAmt = json.optDouble("stampTaxAmount", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0

        val itemsArr = json.optJSONArray("items") ?: JSONArray()
        val parsedItems = buildList {
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                val rawName = obj.optString("rawName", "").trim()
                if (rawName.isEmpty()) continue
                val qty = obj.optDouble("quantity", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
                val lineTotalRaw = obj.optDouble("lineTotal", Double.NaN)
                val unitPriceRaw = obj.optDouble("unitPrice", Double.NaN)
                val unitPrice = when {
                    unitPriceRaw.isFinite() && unitPriceRaw >= 0.0 -> unitPriceRaw
                    lineTotalRaw.isFinite() && lineTotalRaw >= 0.0 -> lineTotalRaw / qty
                    else -> 0.0
                }
                val lineTotal = if (lineTotalRaw.isFinite() && lineTotalRaw >= 0.0) lineTotalRaw else unitPrice * qty
                val unit = obj.optString("unit", "pièce").trim().ifEmpty { "pièce" }
                val category = obj.optString("suggestedCategory", "Épicerie").trim().let {
                    if (it in ProductCategories.ALL) it else "Autres"
                }
                add(
                    ExtractedLineRaw(
                        rawName = rawName,
                        unit = unit,
                        quantity = qty,
                        unitPrice = unitPrice,
                        lineTotal = lineTotal,
                        suggestedCategory = category,
                    ),
                )
            }
        }

        val subtotalFallback = parsedItems.sumOf { it.lineTotal }
        val subtotal = json.optDouble("subtotalAmount", Double.NaN)
            .takeIf { it.isFinite() && it >= 0.0 } ?: subtotalFallback
        val total = json.optDouble("totalAmount", Double.NaN)
            .takeIf { it.isFinite() && it >= 0.0 } ?: (subtotal + if (hasStamp) stampAmt else 0.0)
        val lang = json.optString("detectedLanguage", "fr").let {
            if (it in setOf("fr", "ar", "mixed")) it else "fr"
        }

        return ExtractedReceiptRaw(
            storeName = json.optString("storeName", "").trim().ifEmpty { "Magasin non précisé" },
            receiptDateMs = dateMs,
            currencyCode = currencyCode,
            currencyDecimals = decimals,
            subtotalAmount = subtotal,
            hasStampTax = hasStamp || stampAmt > 0.0,
            stampTaxAmount = if (hasStamp || stampAmt > 0.0) stampAmt else 0.0,
            totalAmount = total,
            detectedLanguage = lang,
            items = parsedItems,
        )
    }

    private fun parseResolutionSuggestions(jsonString: String): List<ResolvedProductSuggestion> {
        val json = JSONObject(jsonString)
        val arr = json.optJSONArray("products") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val index = obj.optInt("index", -1)
                val frenchName = obj.optString("frenchName", "").trim()
                if (index < 0 || frenchName.isEmpty()) continue
                val category = obj.optString("category", "Épicerie").trim().let {
                    if (it in ProductCategories.ALL) it else "Autres"
                }
                val unit = obj.optString("standardUnit", "pièce").trim().ifEmpty { "pièce" }
                add(ResolvedProductSuggestion(index, frenchName, category, unit))
            }
        }
    }

    private fun parseIsoDate(raw: String): Long? {
        if (raw.isBlank() || raw.equals("null", ignoreCase = true)) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getDefault()
                isLenient = false
            }
            sdf.parse(raw.trim())?.time
        } catch (_: Exception) {
            null
        }
    }
}
