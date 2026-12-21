package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.Bch7alFormat
import com.example.data.DataUiState
import com.example.data.ProductMatcher
import com.example.data.Receipt
import com.example.ui.components.Bch7alEmptyState
import com.example.ui.components.Bch7alPanel
import com.example.ui.components.Bch7alPrimaryButton
import com.example.ui.components.Bch7alSecondaryButton
import com.example.ui.components.SelectablePill
import com.example.ui.components.StatusTag
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.MonoAmountBody
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountSupporting
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import java.io.File
import java.util.Calendar

@Composable
fun TicketsScreen(
    receiptsState: DataUiState<List<Receipt>>,
    onOpenReceipt: (Receipt) -> Unit,
    onOpenAddSheet: () -> Unit,
    onStartManualEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Bch7alTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var selectedStore by remember { mutableStateOf<String?>(null) }

    when (receiptsState) {
        is DataUiState.Loading -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(Spacing.standard),
                verticalArrangement = Arrangement.spacedBy(Spacing.standard),
            ) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.primary,
                    trackColor = colors.elevatedSurface,
                )
                repeat(3) {
                    Surface(
                        shape = RoundedCornerShape(Radii.panel),
                        color = colors.elevatedSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp),
                    ) {}
                }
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
                        Text("Erreur de chargement", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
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
                            title = "Aucun ticket enregistré",
                            message = "Scannez un ticket en français ou en arabe, ou saisissez vos achats à la main pour bâtir votre catalogue.",
                            primaryLabel = "Ajouter un ticket",
                            onPrimaryClick = onOpenAddSheet,
                            secondaryLabel = "Saisir manuellement",
                            onSecondaryClick = onStartManualEntry,
                        )
                    }
                }
                return
            }

            val stores by remember(allReceipts) {
                derivedStateOf {
                    allReceipts.map { it.storeName }.distinct().sorted().take(12)
                }
            }

            val filteredReceipts by remember(allReceipts, searchQuery, selectedStore) {
                derivedStateOf {
                    val normQ = ProductMatcher.normalize(searchQuery)
                    allReceipts.filter { r ->
                        val storeOk = selectedStore == null || r.storeName == selectedStore
                        val qOk = normQ.isEmpty() ||
                            r.storeNameNormalized.contains(normQ) ||
                            r.items.any {
                                ProductMatcher.normalize(it.frenchName).contains(normQ) ||
                                    ProductMatcher.normalize(it.rawName).contains(normQ)
                            }
                        storeOk && qOk
                    }
                }
            }

            // Monthly KPI computed safely per dominant currency (never silently mixing currencies)
            val monthlyStats = remember(allReceipts) {
                val cal = Calendar.getInstance()
                val curYear = cal.get(Calendar.YEAR)
                val curMonth = cal.get(Calendar.MONTH)
                val thisMonth = allReceipts.filter { r ->
                    val rc = Calendar.getInstance().apply { timeInMillis = r.receiptDateMs }
                    rc.get(Calendar.YEAR) == curYear && rc.get(Calendar.MONTH) == curMonth
                }
                val base = if (thisMonth.isNotEmpty()) thisMonth else allReceipts
                val currency = base.groupingBy { it.currencyCode }.eachCount().maxByOrNull { it.value }?.key ?: "TND"
                val sameCurrency = base.filter { it.currencyCode == currency }
                val decimals = sameCurrency.firstOrNull()?.currencyDecimals ?: 3
                Triple(
                    sameCurrency.sumOf { it.totalAmount },
                    sameCurrency.sumOf { if (it.hasStampTax) it.stampTaxAmount else 0.0 },
                    Triple(currency, decimals, thisMonth.isNotEmpty()),
                )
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
                // Dominant financial KPI panel
                item {
                    val (monthTotal, stampTotal, meta) = monthlyStats
                    val (currency, decimals, isCurrentMonth) = meta
                    Bch7alPanel {
                        Text(
                            text = if (isCurrentMonth) "Dépenses ce mois ($currency)" else "Total enregistré ($currency)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(Spacing.fine))
                        Text(
                            text = Bch7alFormat.money(monthTotal, currency, decimals),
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
                            Column {
                                Text(
                                    text = "Tickets",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                                Text(
                                    text = "${allReceipts.size}",
                                    style = MonoAmountBody,
                                    color = colors.textPrimary,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Timbre fiscal cumulé",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                                Text(
                                    text = Bch7alFormat.money(stampTotal, currency, decimals),
                                    style = MonoAmountBody,
                                    color = if (stampTotal > 0.0) colors.warning else colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                // Quick action row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                    ) {
                        Bch7alPrimaryButton(
                            label = "Ajouter un ticket",
                            leadingIcon = Icons.Outlined.Add,
                            onClick = onOpenAddSheet,
                            modifier = Modifier.weight(1f),
                            testTag = "home_add_receipt_button",
                        )
                        Bch7alSecondaryButton(
                            label = "Manuel",
                            leadingIcon = Icons.Outlined.EditNote,
                            onClick = onStartManualEntry,
                            testTag = "home_manual_entry_button",
                        )
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Rechercher un magasin ou produit (FR/AR)",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textSecondary)
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        Icons.Outlined.Clear,
                                        contentDescription = stringResource(R.string.cd_clear_search),
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        } else null,
                        shape = RoundedCornerShape(Radii.control),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.border,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Spacing.minTouch)
                            .testTag("tickets_search_input"),
                    )
                }

                // Store filter strip
                if (stores.size > 1) {
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                        ) {
                            item {
                                SelectablePill(
                                    label = "Tous",
                                    selected = selectedStore == null,
                                    onClick = { selectedStore = null },
                                )
                            }
                            items(stores) { store ->
                                SelectablePill(
                                    label = store,
                                    selected = selectedStore == store,
                                    onClick = { selectedStore = if (selectedStore == store) null else store },
                                )
                            }
                        }
                    }
                }

                // Section header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Historique",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "${filteredReceipts.size} résultat(s)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }

                // Grouped ledger list (subtle horizontal dividers, NO card per row!)
                if (filteredReceipts.isEmpty()) {
                    item {
                        Bch7alPanel {
                            Text(
                                text = "Aucun ticket ne correspond à votre filtre.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                            )
                        }
                    }
                } else {
                    item {
                        Surface(
                            shape = RoundedCornerShape(Radii.panel),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                filteredReceipts.forEachIndexed { idx, receipt ->
                                    ReceiptLedgerRow(
                                        receipt = receipt,
                                        onClick = { onOpenReceipt(receipt) },
                                    )
                                    if (idx < filteredReceipts.lastIndex) {
                                        HorizontalDivider(
                                            color = colors.border,
                                            modifier = Modifier.padding(horizontal = Spacing.standard),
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

@Composable
private fun ReceiptLedgerRow(
    receipt: Receipt,
    onClick: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    val hasLocalFile = remember(receipt.localImagePath) {
        !receipt.localImagePath.isNullOrBlank() && File(receipt.localImagePath).exists()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(Spacing.standard)
            .testTag("receipt_row_${receipt.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Thumbnail or subtle ledger icon (inner radius = 8dp)
        if (hasLocalFile) {
            Image(
                painter = rememberAsyncImagePainter(model = File(receipt.localImagePath!!)),
                contentDescription = stringResource(R.string.cd_receipt_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(Radii.inner)),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(Radii.inner))
                    .background(colors.elevatedSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (receipt.entrySource == "manual") Icons.Outlined.EditNote else Icons.Outlined.ReceiptLong,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = receipt.storeName,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${Bch7alFormat.dateShort(receipt.receiptDateMs)} · ${receipt.itemCount} art.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (receipt.hasStampTax || receipt.entrySource == "manual") {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                    if (receipt.hasStampTax) {
                        StatusTag(
                            label = "Timbre",
                            icon = Icons.Outlined.ConfirmationNumber,
                            tint = colors.warning,
                            containerColor = colors.warningContainer,
                        )
                    }
                    if (receipt.entrySource == "manual") {
                        StatusTag(
                            label = "Manuel",
                            icon = Icons.Outlined.EditNote,
                            tint = colors.info,
                            containerColor = colors.infoContainer,
                        )
                    }
                }
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Bch7alFormat.amountOnly(receipt.totalAmount, receipt.currencyDecimals),
                style = MonoAmountBody,
                color = colors.textPrimary,
                textAlign = TextAlign.End,
            )
            Text(
                text = receipt.currencyCode,
                style = MonoAmountSupporting,
                color = colors.textSecondary,
                textAlign = TextAlign.End,
            )
        }
    }
}
