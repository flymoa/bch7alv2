package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Bch7alFormat
import com.example.data.DataUiState
import com.example.data.Receipt
import com.example.data.SupportedCurrencies
import com.example.ui.components.Bch7alEmptyState
import com.example.ui.components.Bch7alPanel
import com.example.ui.components.SelectablePill
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.MonoAmountBody
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountSupporting
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import java.util.Calendar
import kotlin.math.roundToInt

private data class SpendingSlice(
    val label: String,
    val amount: Double,
    val share: Float,
)

@Composable
fun SpendingScreen(
    receiptsState: DataUiState<List<Receipt>>,
    onOpenAddSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Bch7alTheme.colors
    var periodIndex by remember { mutableIntStateOf(0) } // 0 = Ce mois, 1 = 3 mois, 2 = Tout
    var selectedCurrency by remember { mutableStateOf<String?>(null) }

    when (receiptsState) {
        is DataUiState.Loading -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(Spacing.standard),
            ) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.primary)
            }
        }

        is DataUiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(Spacing.group),
                contentAlignment = Alignment.Center,
            ) {
                Bch7alPanel {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                    ) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = colors.error)
                        Text("Erreur des statistiques", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    }
                    Spacer(Modifier.height(Spacing.tight))
                    Text(receiptsState.message, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
                }
            }
        }

        is DataUiState.Success -> {
            val allReceipts = receiptsState.data
            if (allReceipts.isEmpty()) {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    item {
                        Bch7alEmptyState(
                            imageRes = R.drawable.img_empty_receipts,
                            imageContentDescription = stringResource(R.string.cd_empty_receipts_art),
                            title = "Pas encore de statistiques",
                            message = "Ajoutez vos premiers tickets pour visualiser la répartition de vos dépenses par catégorie et par magasin.",
                            primaryLabel = "Ajouter un ticket",
                            onPrimaryClick = onOpenAddSheet,
                        )
                    }
                }
                return
            }

            val periodLabels = listOf("Ce mois", "3 mois", "Tout")
            val cutoffMs = remember(periodIndex) {
                val cal = Calendar.getInstance()
                when (periodIndex) {
                    0 -> {
                        cal.set(Calendar.DAY_OF_MONTH, 1)
                        cal.set(Calendar.HOUR_OF_DAY, 0)
                        cal.set(Calendar.MINUTE, 0)
                        cal.set(Calendar.SECOND, 0)
                        cal.set(Calendar.MILLISECOND, 0)
                        cal.timeInMillis
                    }
                    1 -> {
                        cal.add(Calendar.MONTH, -3)
                        cal.timeInMillis
                    }
                    else -> 0L
                }
            }

            val inPeriod = remember(allReceipts, cutoffMs) {
                allReceipts.filter { it.receiptDateMs >= cutoffMs }
            }

            val availableCurrencies = remember(allReceipts) {
                allReceipts.map { it.currencyCode }.distinct().sorted()
            }
            val activeCurrency = selectedCurrency?.takeIf { it in availableCurrencies }
                ?: inPeriod.groupingBy { it.currencyCode }.eachCount().maxByOrNull { it.value }?.key
                ?: availableCurrencies.first()
            val decimals = SupportedCurrencies.decimalsFor(activeCurrency)

            val scoped = remember(inPeriod, activeCurrency) {
                inPeriod.filter { it.currencyCode == activeCurrency }
            }

            val totalSpent = remember(scoped) { scoped.sumOf { it.totalAmount } }
            val stampTaxTotal = remember(scoped) { scoped.sumOf { if (it.hasStampTax) it.stampTaxAmount else 0.0 } }
            val avgReceipt = remember(scoped, totalSpent) {
                if (scoped.isNotEmpty()) totalSpent / scoped.size else 0.0
            }

            val byCategory = remember(scoped) {
                val totals = mutableMapOf<String, Double>()
                for (r in scoped) {
                    for (item in r.items) {
                        val cat = item.category.ifBlank { "Autres" }
                        totals[cat] = (totals[cat] ?: 0.0) + item.lineTotal
                    }
                }
                val sum = totals.values.sum().takeIf { it > 0.0 } ?: 1.0
                totals.entries
                    .sortedByDescending { it.value }
                    .map { (cat, amt) -> SpendingSlice(cat, amt, (amt / sum).toFloat()) }
            }

            val byStore = remember(scoped) {
                val totals = mutableMapOf<String, Double>()
                for (r in scoped) {
                    totals[r.storeName] = (totals[r.storeName] ?: 0.0) + r.totalAmount
                }
                val maxAmt = totals.values.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
                totals.entries
                    .sortedByDescending { it.value }
                    .take(8)
                    .map { (store, amt) -> SpendingSlice(store, amt, (amt / maxAmt).toFloat()) }
            }

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.standard,
                    end = Spacing.standard,
                    top = Spacing.tight,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.standard),
            ) {
                item {
                    Column {
                        Text(
                            text = "Dépenses",
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Période : ${periodLabels[periodIndex]} · $activeCurrency",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }

                // Period + Currency filters
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                            items(periodLabels.indices.toList()) { idx ->
                                SelectablePill(
                                    label = periodLabels[idx],
                                    selected = periodIndex == idx,
                                    onClick = { periodIndex = idx },
                                )
                            }
                        }
                        if (availableCurrencies.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                                items(availableCurrencies) { code ->
                                    SelectablePill(
                                        label = code,
                                        selected = activeCurrency == code,
                                        onClick = { selectedCurrency = code },
                                    )
                                }
                            }
                        }
                    }
                }

                // Dominant total + 3 secondary metrics
                item {
                    Bch7alPanel {
                        Text(
                            text = "Total dépensé (${periodLabels[periodIndex]})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(Spacing.fine))
                        Text(
                            text = Bch7alFormat.money(totalSpent, activeCurrency, decimals),
                            style = MonoAmountLarge,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(Spacing.standard))
                        HorizontalDivider(color = colors.border)
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            SecondaryMetric("Tickets", "${scoped.size}")
                            SecondaryMetric("Panier moyen", Bch7alFormat.amountOnly(avgReceipt, decimals))
                            SecondaryMetric(
                                "Timbre fiscal",
                                Bch7alFormat.amountOnly(stampTaxTotal, decimals),
                                accentColor = if (stampTaxTotal > 0.0) colors.warning else colors.textSecondary,
                            )
                        }
                    }
                }

                if (scoped.isEmpty()) {
                    item {
                        Bch7alPanel {
                            Text(
                                text = "Aucun ticket enregistré pour cette période.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                            )
                        }
                    }
                } else {
                    // Category Donut Chart
                    item {
                        Bch7alPanel {
                            Text(
                                text = "Par catégorie",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                            )
                            Spacer(Modifier.height(Spacing.standard))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.group),
                            ) {
                                Box(
                                    modifier = Modifier.size(136.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val palette = colors.chartColors
                                    val trackColor = colors.elevatedSurface
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val strokePx = 22.dp.toPx()
                                        drawCircle(
                                            color = trackColor,
                                            style = Stroke(width = strokePx),
                                        )
                                        var startAngle = -90f
                                        byCategory.forEachIndexed { idx, slice ->
                                            val sweep = (slice.share * 360f).coerceAtLeast(1f)
                                            drawArc(
                                                color = palette[idx % palette.size],
                                                startAngle = startAngle,
                                                sweepAngle = (sweep - 2f).coerceAtLeast(0.5f),
                                                useCenter = false,
                                                style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                                            )
                                            startAngle += sweep
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${byCategory.size}",
                                            style = MonoAmountBody,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = "catégories",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val palette = colors.chartColors
                                    byCategory.take(5).forEachIndexed { idx, slice ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(palette[idx % palette.size]),
                                            )
                                            Text(
                                                text = slice.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = "${(slice.share * 100f).roundToInt()}%",
                                                style = MonoAmountSupporting,
                                                color = colors.textSecondary,
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(Spacing.standard))
                            HorizontalDivider(color = colors.border)
                            Spacer(Modifier.height(8.dp))
                            byCategory.forEachIndexed { idx, slice ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = Bch7alFormat.money(slice.amount, activeCurrency, decimals),
                                        style = MonoAmountSupporting.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.End,
                                    )
                                }
                                if (idx < byCategory.lastIndex) {
                                    HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }

                    // Store Horizontal Bars (zero vertical gridlines)
                    item {
                        Bch7alPanel {
                            Text(
                                text = "Par magasin",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                            )
                            Spacer(Modifier.height(Spacing.standard))
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                byStore.forEach { slice ->
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = slice.label,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = Bch7alFormat.money(slice.amount, activeCurrency, decimals),
                                                style = MonoAmountSupporting.copy(fontWeight = FontWeight.Bold),
                                                color = colors.textPrimary,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.elevatedSurface),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(slice.share.coerceIn(0.03f, 1f))
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(colors.primary),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryMetric(
    label: String,
    value: String,
    accentColor: androidx.compose.ui.graphics.Color = Bch7alTheme.colors.textPrimary,
) {
    val colors = Bch7alTheme.colors
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = MonoAmountBody,
            color = accentColor,
        )
    }
}
