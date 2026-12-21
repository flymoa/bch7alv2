package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Bch7alFormat
import com.example.data.DraftReceipt
import com.example.data.DraftReceiptItem
import com.example.data.Product
import com.example.data.ProductCategories
import com.example.data.ProductMatcher
import com.example.data.ProductUnits
import com.example.data.SupportedCurrencies
import com.example.data.parseLocalizedNumber
import com.example.ui.components.Bch7alLabeledField
import com.example.ui.components.Bch7alPanel
import com.example.ui.components.Bch7alPrimaryButton
import com.example.ui.components.Bch7alSecondaryButton
import com.example.ui.components.QuantityStepper
import com.example.ui.components.SelectablePill
import com.example.ui.components.StatusTag
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.MonoAmountBody
import com.example.ui.theme.MonoAmountSupporting
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import java.util.UUID
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptEditorScreen(
    draft: DraftReceipt,
    catalogProducts: List<Product>,
    recentStores: List<String>,
    isSaving: Boolean,
    onUpdateDraft: ((DraftReceipt) -> DraftReceipt) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    var showDatePicker by remember { mutableStateOf(false) }
    var storeError by remember { mutableStateOf<String?>(null) }
    var itemsError by remember { mutableStateOf<String?>(null) }
    var expandedItemId by remember { mutableStateOf<String?>(null) }
    var showAddItemSheet by remember { mutableStateOf(false) }

    BackHandler(onBack = onDiscard)

    val titleText = when {
        draft.editingReceiptId != null -> "Modifier le ticket"
        draft.entrySource == "scan" -> "Vérifier le ticket"
        else -> "Saisie manuelle"
    }

    val totalDiffers = draft.printedTotalHint != null &&
        abs(draft.printedTotalHint - draft.computedTotal) > 0.01

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.textPrimary,
                ),
                title = {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDiscard) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = colors.textPrimary,
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.standard, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Total calculé (${draft.items.size} art.)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            if (draft.hasStampTax) {
                                Text(
                                    text = "Dont timbre : ${Bch7alFormat.money(draft.stampTaxAmount, draft.currencyCode, draft.currencyDecimals)}",
                                    style = MonoAmountSupporting,
                                    color = colors.warning,
                                )
                            }
                        }
                        Text(
                            text = Bch7alFormat.money(draft.computedTotal, draft.currencyCode, draft.currencyDecimals),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = MonoAmountBody.fontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            color = colors.textPrimary,
                        )
                    }
                    Bch7alPrimaryButton(
                        label = if (draft.editingReceiptId != null) "Enregistrer les modifications" else "Enregistrer le ticket",
                        isLoading = isSaving,
                        onClick = {
                            var valid = true
                            if (draft.storeName.trim().isEmpty()) {
                                storeError = "Veuillez indiquer le nom du magasin."
                                valid = false
                            } else {
                                storeError = null
                            }
                            if (draft.items.isEmpty()) {
                                itemsError = "Ajoutez au moins un article avant d'enregistrer."
                                valid = false
                            } else {
                                itemsError = null
                            }
                            if (valid) onSave()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "save_receipt_button",
                    )
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(
                start = Spacing.standard,
                end = Spacing.standard,
                top = Spacing.tight,
                bottom = Spacing.group,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.standard),
        ) {
            if (!draft.scanWarning.isNullOrBlank()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radii.control))
                            .background(colors.warningContainer)
                            .border(1.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(Radii.control))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = colors.warning,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = draft.scanWarning,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.warning,
                        )
                    }
                }
            }

            if (totalDiffers) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radii.control))
                            .background(colors.infoContainer)
                            .border(1.dp, colors.info.copy(alpha = 0.35f), RoundedCornerShape(Radii.control))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = colors.info,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Écart détecté : total imprimé lu à ${
                                Bch7alFormat.money(draft.printedTotalHint!!, draft.currencyCode, draft.currencyDecimals)
                            }. Vérifiez les lignes et le timbre fiscal.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.info,
                        )
                    }
                }
            }

            // Receipt header form
            item {
                Bch7alPanel {
                    Bch7alLabeledField(
                        label = "Magasin",
                        value = draft.storeName,
                        onValueChange = { v ->
                            storeError = null
                            onUpdateDraft { it.copy(storeName = v) }
                        },
                        placeholder = "Ex. Carrefour Market, Monoprix…",
                        required = true,
                        errorText = storeError,
                        testTag = "editor_store_input",
                    )

                    if (recentStores.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.tight))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                            items(recentStores.take(6)) { store ->
                                SelectablePill(
                                    label = store,
                                    selected = draft.storeName.equals(store, ignoreCase = true),
                                    onClick = {
                                        storeError = null
                                        onUpdateDraft { it.copy(storeName = store) }
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(Spacing.standard))

                    // Date picker row
                    Text(
                        text = "Date d'achat",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(Radii.control),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Spacing.minTouch)
                            .clickable { showDatePicker = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.standard, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = Bch7alFormat.dateShort(draft.receiptDateMs),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary,
                            )
                        }
                    }

                    Spacer(Modifier.height(Spacing.standard))

                    // Currency selector
                    Text(
                        text = "Devise",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                        items(SupportedCurrencies.ALL) { spec ->
                            SelectablePill(
                                label = spec.code,
                                selected = draft.currencyCode.equals(spec.code, ignoreCase = true),
                                onClick = {
                                    onUpdateDraft {
                                        it.copy(
                                            currencyCode = spec.code,
                                            currencyDecimals = spec.decimals,
                                        )
                                    }
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(Spacing.standard))
                    HorizontalDivider(color = colors.border)
                    Spacer(Modifier.height(12.dp))

                    // Stamp tax toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Timbre fiscal",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Détecté automatiquement ou ajustable ici",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = draft.hasStampTax,
                            onCheckedChange = { checked ->
                                onUpdateDraft {
                                    it.copy(
                                        hasStampTax = checked,
                                        stampTaxAmountText = if (checked && it.stampTaxAmountText.isBlank()) {
                                            if (it.currencyCode == "TND") "0,100" else "1,00"
                                        } else {
                                            it.stampTaxAmountText
                                        },
                                    )
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimary,
                                checkedTrackColor = colors.warning,
                            ),
                            modifier = Modifier.testTag("stamp_tax_switch"),
                        )
                    }

                    AnimatedVisibility(visible = draft.hasStampTax) {
                        Column {
                            Spacer(Modifier.height(12.dp))
                            Bch7alLabeledField(
                                label = "Montant du timbre (${draft.currencyCode})",
                                value = draft.stampTaxAmountText,
                                onValueChange = { v -> onUpdateDraft { it.copy(stampTaxAmountText = v) } },
                                placeholder = if (draft.currencyDecimals == 3) "0,100" else "1,00",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                testTag = "stamp_tax_amount_input",
                            )
                        }
                    }
                }
            }

            // Items section header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Articles (${draft.items.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    TextButton(
                        onClick = { showAddItemSheet = true },
                        modifier = Modifier
                            .heightIn(min = Spacing.minTouch)
                            .testTag("add_item_button"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Spacing.fine))
                        Text("Ajouter", style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (!itemsError.isNullOrBlank()) {
                    Text(
                        text = itemsError!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.error,
                    )
                }
            }

            if (draft.items.isEmpty()) {
                item {
                    Bch7alPanel {
                        Text(
                            text = "Aucun article pour le moment.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        Bch7alSecondaryButton(
                            label = "Ajouter un article",
                            leadingIcon = Icons.Outlined.Add,
                            onClick = { showAddItemSheet = true },
                            modifier = Modifier.fillMaxWidth(),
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
                            draft.items.forEachIndexed { idx, line ->
                                val isExpanded = expandedItemId == line.localId
                                EditableDraftItemRow(
                                    item = line,
                                    currencyCode = draft.currencyCode,
                                    decimals = draft.currencyDecimals,
                                    expanded = isExpanded,
                                    onToggleExpand = {
                                        expandedItemId = if (isExpanded) null else line.localId
                                    },
                                    onUpdate = { updated ->
                                        onUpdateDraft { cur ->
                                            cur.copy(
                                                items = cur.items.map {
                                                    if (it.localId == updated.localId) updated else it
                                                },
                                            )
                                        }
                                    },
                                    onDelete = {
                                        onUpdateDraft { cur ->
                                            cur.copy(items = cur.items.filterNot { it.localId == line.localId })
                                        }
                                    },
                                )
                                if (idx < draft.items.lastIndex) {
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

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = draft.receiptDateMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            onUpdateDraft { it.copy(receiptDateMs = ms) }
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Choisir", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Annuler", style = MaterialTheme.typography.labelLarge)
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showAddItemSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddItemSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = Radii.sheet, topEnd = Radii.sheet),
        ) {
            AddReceiptItemSheetContent(
                catalogProducts = catalogProducts,
                currencyCode = draft.currencyCode,
                decimals = draft.currencyDecimals,
                onAdd = { newItem ->
                    itemsError = null
                    onUpdateDraft { cur -> cur.copy(items = cur.items + newItem) }
                    showAddItemSheet = false
                },
                onClose = { showAddItemSheet = false },
            )
        }
    }
}

@Composable
private fun EditableDraftItemRow(
    item: DraftReceiptItem,
    currencyCode: String,
    decimals: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onUpdate: (DraftReceiptItem) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.standard),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.frenchName.ifBlank { item.rawName },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.rawName.isNotBlank() && !item.rawName.equals(item.frenchName, ignoreCase = true)) {
                    val isRtl = ProductMatcher.containsArabic(item.rawName)
                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    ) {
                        Text(
                            text = item.rawName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.fine))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                ) {
                    Text(
                        text = "${Bch7alFormat.quantity(item.quantity)} ${item.unit} · ${item.category}",
                        style = MonoAmountSupporting,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    when (item.matchSource) {
                        "local_catalog" -> StatusTag(
                            label = "Catalogue",
                            icon = Icons.Outlined.CheckCircle,
                            tint = colors.success,
                            containerColor = colors.successContainer,
                        )
                        "ai_resolved" -> StatusTag(
                            label = "IA",
                            icon = Icons.Outlined.AutoAwesome,
                            tint = colors.warning,
                            containerColor = colors.warningContainer,
                        )
                        else -> StatusTag(
                            label = "Manuel",
                            icon = Icons.Outlined.EditNote,
                            tint = colors.info,
                            containerColor = colors.infoContainer,
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Bch7alFormat.amountOnly(item.lineTotal, decimals),
                    style = MonoAmountBody,
                    color = colors.textPrimary,
                    textAlign = TextAlign.End,
                )
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.standard),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Bch7alLabeledField(
                    label = "Nom en français",
                    value = item.frenchName,
                    onValueChange = { onUpdate(item.copy(frenchName = it)) },
                    required = true,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quantité",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        QuantityStepper(
                            quantityText = item.quantityText.ifBlank { "1" },
                            onDecrease = {
                                val next = (item.quantity - 1.0).coerceAtLeast(1.0)
                                onUpdate(item.copy(quantityText = Bch7alFormat.quantity(next)))
                            },
                            onIncrease = {
                                val next = item.quantity + 1.0
                                onUpdate(item.copy(quantityText = Bch7alFormat.quantity(next)))
                            },
                        )
                    }
                    Bch7alLabeledField(
                        label = "Prix unitaire ($currencyCode)",
                        value = item.unitPriceText,
                        onValueChange = { onUpdate(item.copy(unitPriceText = it)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = "Unité",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                    items(ProductUnits.ALL) { unit ->
                        SelectablePill(
                            label = unit,
                            selected = item.unit == unit,
                            onClick = { onUpdate(item.copy(unit = unit)) },
                        )
                    }
                }

                Text(
                    text = "Catégorie",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                    items(ProductCategories.ALL) { cat ->
                        SelectablePill(
                            label = cat,
                            selected = item.category == cat,
                            onClick = { onUpdate(item.copy(category = cat)) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onUpdate(item.copy(saveToCatalog = !item.saveToCatalog)) },
                    ) {
                        Checkbox(
                            checked = item.saveToCatalog,
                            onCheckedChange = { onUpdate(item.copy(saveToCatalog = it)) },
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                        )
                        Text(
                            text = "Mémoriser dans le catalogue",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = colors.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddReceiptItemSheetContent(
    catalogProducts: List<Product>,
    currencyCode: String,
    decimals: Int,
    onAdd: (DraftReceiptItem) -> Unit,
    onClose: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    var nameInput by remember { mutableStateOf("") }
    var rawAliasInput by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var priceText by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("pièce") }
    var category by remember { mutableStateOf("Épicerie") }
    var matchedProductId by remember { mutableStateOf("") }
    var matchSource by remember { mutableStateOf("manual") }
    var saveToCatalog by remember { mutableStateOf(true) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var priceError by remember { mutableStateOf<String?>(null) }

    val suggestions = remember(nameInput, catalogProducts) {
        if (nameInput.trim().length < 2) emptyList()
        else ProductMatcher.filterProducts(nameInput, null, catalogProducts).take(5)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.group)
            .padding(bottom = Spacing.section),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Ajouter un article",
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
        )

        Bch7alLabeledField(
            label = "Nom du produit (français ou arabe)",
            value = nameInput,
            onValueChange = {
                nameInput = it
                nameError = null
                matchedProductId = ""
                matchSource = "manual"
            },
            placeholder = "Ex. Lait Délice, حليب…",
            required = true,
            errorText = nameError,
            testTag = "sheet_item_name_input",
        )

        // Instant autocomplete suggestions from Firestore catalog
        if (suggestions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(Radii.control),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    suggestions.forEachIndexed { idx, prod ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    nameInput = prod.frenchName
                                    category = prod.category
                                    unit = prod.defaultUnit
                                    if (prod.lastPrice > 0.0) {
                                        priceText = Bch7alFormat.amountOnly(prod.lastPrice, decimals)
                                    }
                                    matchedProductId = prod.id
                                    matchSource = "local_catalog"
                                    nameError = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prod.frenchName,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "${prod.category} · ${prod.defaultUnit}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                            }
                            Text(
                                text = Bch7alFormat.money(prod.lastPrice, prod.lastCurrency, SupportedCurrencies.decimalsFor(prod.lastCurrency)),
                                style = MonoAmountSupporting,
                                color = colors.primary,
                            )
                        }
                        if (idx < suggestions.lastIndex) {
                            HorizontalDivider(color = colors.border)
                        }
                    }
                }
            }
        }

        Bch7alLabeledField(
            label = "Alias ticket / arabe (optionnel)",
            value = rawAliasInput,
            onValueChange = { rawAliasInput = it },
            placeholder = "Ex. حليب دليس",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Bch7alLabeledField(
                label = "Quantité",
                value = qtyText,
                onValueChange = { qtyText = it },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            Bch7alLabeledField(
                label = "Prix unit. ($currencyCode)",
                value = priceText,
                onValueChange = {
                    priceText = it
                    priceError = null
                },
                required = true,
                errorText = priceError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                testTag = "sheet_item_price_input",
            )
        }

        Text("Unité", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
            items(ProductUnits.ALL) { u ->
                SelectablePill(label = u, selected = unit == u, onClick = { unit = u })
            }
        }

        Text("Catégorie", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
            items(ProductCategories.ALL) { c ->
                SelectablePill(label = c, selected = category == c, onClick = { category = c })
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { saveToCatalog = !saveToCatalog },
        ) {
            Checkbox(
                checked = saveToCatalog,
                onCheckedChange = { saveToCatalog = it },
                colors = CheckboxDefaults.colors(checkedColor = colors.primary),
            )
            Text(
                text = "Enregistrer dans le catalogue pour les futurs scans",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        ) {
            Bch7alSecondaryButton(
                label = "Fermer",
                onClick = onClose,
                modifier = Modifier.weight(1f),
            )
            Bch7alPrimaryButton(
                label = "Ajouter",
                onClick = {
                    val cleanName = nameInput.trim()
                    val parsedPrice = parseLocalizedNumber(priceText)
                    val parsedQty = parseLocalizedNumber(qtyText)?.takeIf { it > 0.0 } ?: 1.0
                    var ok = true
                    if (cleanName.isEmpty()) {
                        nameError = "Nom requis."
                        ok = false
                    }
                    if (parsedPrice == null) {
                        priceError = "Prix invalide."
                        ok = false
                    }
                    if (ok && parsedPrice != null) {
                        onAdd(
                            DraftReceiptItem(
                                localId = UUID.randomUUID().toString(),
                                rawName = rawAliasInput.trim().ifEmpty { cleanName },
                                frenchName = cleanName,
                                unit = unit,
                                quantityText = Bch7alFormat.quantity(parsedQty),
                                unitPriceText = Bch7alFormat.amountOnly(parsedPrice, decimals),
                                category = category,
                                matchSource = matchSource,
                                linkedProductId = matchedProductId,
                                saveToCatalog = saveToCatalog,
                            ),
                        )
                    }
                },
                modifier = Modifier.weight(1f),
                testTag = "sheet_confirm_add_item_button",
            )
        }
    }
}
