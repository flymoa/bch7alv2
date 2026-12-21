package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object ProductCategories {
    val ALL = listOf(
        "Épicerie",
        "Produits laitiers",
        "Boissons",
        "Fruits & Légumes",
        "Boulangerie",
        "Viande & Poisson",
        "Hygiène & Maison",
        "Pharmacie",
        "Café & Resto",
        "Autres",
    )
}

object ProductUnits {
    val ALL = listOf("pièce", "kg", "g", "L", "mL", "pack", "boîte", "bouteille", "sac")
}

data class CurrencySpec(
    val code: String,
    val labelFr: String,
    val decimals: Int,
)

object SupportedCurrencies {
    val ALL = listOf(
        CurrencySpec("TND", "Dinar tunisien", 3),
        CurrencySpec("DZD", "Dinar algérien", 2),
        CurrencySpec("MAD", "Dirham marocain", 2),
        CurrencySpec("EUR", "Euro", 2),
        CurrencySpec("USD", "Dollar US", 2),
    )

    fun decimalsFor(code: String): Int =
        ALL.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }?.decimals ?: 2

    fun normalizeCode(raw: String?): String {
        val cleaned = raw.orEmpty().trim().uppercase()
        return when {
            cleaned in setOf("TND", "DT", "DINAR TUNISIEN", "د.ت", "د.ت.") -> "TND"
            cleaned in setOf("DZD", "DA", "DINAR ALGERIEN", "د.ج") -> "DZD"
            cleaned in setOf("MAD", "DH", "DHS", "DIRHAM", "د.م") -> "MAD"
            cleaned in setOf("EUR", "€", "EURO") -> "EUR"
            cleaned in setOf("USD", "$") -> "USD"
            cleaned.length in 2..6 -> cleaned
            else -> "TND"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ReceiptItem(
    val rawName: String = "",
    val frenchName: String = "",
    val unit: String = "pièce",
    val quantity: Double = 1.0,
    val unitPrice: Double = 0.0,
    val lineTotal: Double = 0.0,
    val category: String = "Épicerie",
    val matchSource: String = "manual", // "local_catalog" | "ai_resolved" | "manual"
    val linkedProductId: String = "",
)

@Keep
@IgnoreExtraProperties
data class Receipt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val storeName: String = "",
    val storeNameNormalized: String = "",
    val receiptDateMs: Long = 0L,
    val currencyCode: String = "TND",
    val currencyDecimals: Int = 3,
    val subtotalAmount: Double = 0.0,
    val hasStampTax: Boolean = false,
    val stampTaxAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val entrySource: String = "scan", // "scan" | "manual"
    val detectedLanguage: String = "fr", // "fr" | "ar" | "mixed" | "manual"
    val localImagePath: String? = null,
    val itemCount: Int = 0,
    val locallyMatchedCount: Int = 0,
    val aiResolvedCount: Int = 0,
    val items: List<ReceiptItem> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val frenchName: String = "",
    val normalizedName: String = "",
    val aliases: List<String> = emptyList(),
    val displayAliases: List<String> = emptyList(),
    val category: String = "Épicerie",
    val defaultUnit: String = "pièce",
    val lastPrice: Double = 0.0,
    val lastCurrency: String = "TND",
    val lastStoreName: String? = null,
    val matchCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// Draft model used in the unified Review & Manual Editor UI
data class DraftReceiptItem(
    val localId: String,
    val rawName: String,
    val frenchName: String,
    val unit: String,
    val quantityText: String,
    val unitPriceText: String,
    val category: String,
    val matchSource: String, // "local_catalog" | "ai_resolved" | "manual"
    val linkedProductId: String = "",
    val saveToCatalog: Boolean = true,
) {
    val quantity: Double get() = parseLocalizedNumber(quantityText) ?: 1.0
    val unitPrice: Double get() = parseLocalizedNumber(unitPriceText) ?: 0.0
    val lineTotal: Double get() = quantity * unitPrice
}

data class DraftReceipt(
    val editingReceiptId: String? = null,
    val storeName: String = "",
    val receiptDateMs: Long = System.currentTimeMillis(),
    val currencyCode: String = "TND",
    val currencyDecimals: Int = 3,
    val hasStampTax: Boolean = false,
    val stampTaxAmountText: String = "",
    val printedTotalHint: Double? = null,
    val entrySource: String = "manual", // "scan" | "manual"
    val detectedLanguage: String = "manual",
    val localImagePath: String? = null,
    val originalCreatedAt: Timestamp? = null,
    val items: List<DraftReceiptItem> = emptyList(),
    val scanWarning: String? = null,
) {
    val subtotalAmount: Double get() = items.sumOf { it.lineTotal }
    val stampTaxAmount: Double
        get() = if (hasStampTax) parseLocalizedNumber(stampTaxAmountText) ?: 0.0 else 0.0
    val computedTotal: Double get() = subtotalAmount + stampTaxAmount
}

fun parseLocalizedNumber(raw: String): Double? {
    val cleaned = raw.trim().replace(" ", "").replace(',', '.')
    if (cleaned.isEmpty()) return null
    return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
}

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}
