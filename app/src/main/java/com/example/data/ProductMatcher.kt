package com.example.data

import java.text.Normalizer
import java.util.Locale

data class ProductMatchResult(
    val product: Product,
    val score: Double,
)

object ProductMatcher {
    private val arabicDiacritics = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val latinCombiningMarks = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonWordChars = Regex("[^\\p{L}\\p{N}\\s]")
    private val multiSpaces = Regex("\\s+")
    private val arabicBlock = Regex("[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]")

    fun containsArabic(text: String): Boolean = arabicBlock.containsMatchIn(text)

    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        val noMarks = latinCombiningMarks.replace(decomposed, "")
        val noArabicDiacritics = arabicDiacritics.replace(noMarks, "")
        val unifiedArabic = noArabicDiacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
        val cleanPunct = nonWordChars.replace(unifiedArabic, " ")
        return multiSpaces.replace(cleanPunct, " ").trim().lowercase(Locale.ROOT)
    }

    fun findMatch(rawName: String, products: List<Product>): ProductMatchResult? {
        val target = normalize(rawName)
        if (target.length < 2 || products.isEmpty()) return null

        // 1. Exact match on canonical French name or any stored normalized alias
        for (product in products) {
            if (product.normalizedName == target || product.aliases.any { it == target }) {
                return ProductMatchResult(product = product, score = 1.0)
            }
        }

        // 2. Strong token-set overlap fallback for minor thermal-OCR noise
        val targetTokens = target.split(" ").filter { it.length >= 2 }.toSet()
        if (targetTokens.isEmpty()) return null

        var bestProduct: Product? = null
        var bestScore = 0.0

        for (product in products) {
            val candidates = buildList {
                add(product.normalizedName)
                addAll(product.aliases)
            }
            for (cand in candidates) {
                if (cand.length < 3) continue
                val candTokens = cand.split(" ").filter { it.length >= 2 }.toSet()
                if (candTokens.isEmpty()) continue
                val intersection = targetTokens.intersect(candTokens).size.toDouble()
                val union = targetTokens.union(candTokens).size.toDouble()
                val jaccard = if (union > 0) intersection / union else 0.0
                if (jaccard > bestScore) {
                    bestScore = jaccard
                    bestProduct = product
                }
            }
        }

        return if (bestProduct != null && bestScore >= 0.78) {
            ProductMatchResult(product = bestProduct, score = bestScore)
        } else {
            null
        }
    }

    fun filterProducts(query: String, category: String?, products: List<Product>): List<Product> {
        val normQuery = normalize(query)
        return products.filter { p ->
            val catOk = category == null || p.category == category
            val qOk = normQuery.isEmpty() ||
                p.normalizedName.contains(normQuery) ||
                p.aliases.any { it.contains(normQuery) } ||
                p.displayAliases.any { normalize(it).contains(normQuery) }
            catOk && qOk
        }
    }
}
