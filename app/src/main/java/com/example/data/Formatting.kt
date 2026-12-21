package com.example.data

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Bch7alFormat {
    private val frenchLocale = Locale.FRANCE

    fun money(amount: Double, currencyCode: String, decimals: Int = SupportedCurrencies.decimalsFor(currencyCode)): String {
        val safeDecimals = decimals.coerceIn(0, 3)
        val nf = NumberFormat.getNumberInstance(frenchLocale).apply {
            minimumFractionDigits = safeDecimals
            maximumFractionDigits = safeDecimals
            isGroupingUsed = true
        }
        return "${nf.format(amount)} ${currencyCode.uppercase()}"
    }

    fun amountOnly(amount: Double, decimals: Int): String {
        val safeDecimals = decimals.coerceIn(0, 3)
        val nf = NumberFormat.getNumberInstance(frenchLocale).apply {
            minimumFractionDigits = safeDecimals
            maximumFractionDigits = safeDecimals
            isGroupingUsed = false
        }
        return nf.format(amount)
    }

    fun quantity(qty: Double): String {
        return if (qty % 1.0 == 0.0) {
            qty.toLong().toString()
        } else {
            val nf = NumberFormat.getNumberInstance(frenchLocale).apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 3
                isGroupingUsed = false
            }
            nf.format(qty)
        }
    }

    fun dateShort(epochMs: Long): String {
        val sdf = SimpleDateFormat("d MMM yyyy", frenchLocale)
        return sdf.format(Date(epochMs))
    }

    fun dateNumeric(epochMs: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", frenchLocale)
        return sdf.format(Date(epochMs))
    }

    fun fileSize(bytes: Long): String {
        return when {
            bytes >= 1_048_576L -> {
                val mb = bytes / 1_048_576.0
                val nf = NumberFormat.getNumberInstance(frenchLocale).apply {
                    minimumFractionDigits = 1
                    maximumFractionDigits = 1
                }
                "${nf.format(mb)} Mo"
            }
            bytes >= 1_024L -> "${bytes / 1_024L} Ko"
            else -> "$bytes o"
        }
    }
}
