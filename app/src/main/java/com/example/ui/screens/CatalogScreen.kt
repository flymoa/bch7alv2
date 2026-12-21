package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Bch7alFormat
import com.example.data.DataUiState
import com.example.data.Product
import com.example.data.ProductCategories
import com.example.data.ProductMatcher
import com.example.data.ProductUnits
import com.example.data.SupportedCurrencies
import com.example.data.parseLocalizedNumber
import com.example.ui.components.Bch7alEmptyState
import com.example.ui.components.Bch7alLabeledField
import com.example.ui.components.Bch7alPanel
import com.example.ui.components.Bch7alPrimaryButton
import com.example.ui.components.Bch7alSecondaryButton
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.SelectablePill
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.MonoAmountBody
import com.example.ui.theme.MonoAmountSupporting
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    productsState: DataUiState<List<Product>>,
    onSaveProduct: (
        productId: String?,
        frenchName: String,
        category: String,
        defaultUnit: String,
        lastPrice: Double,
        lastCurrency: String,
        lastStoreName: String?,
        displayAliases: List<String>,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) -> Unit,
    onDeleteProduct: (String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Bch7alTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var deletingProduct by remember { mutableStateOf<Product?>(null) }

    when (productsState) {
        is DataUiState.Loading -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(Spacing.standard),
                verticalArrangement = Arrangement.spacedBy(Spacing.standard),
            ) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.primary)
                repeat(3) {
                    Surface(
                        shape = RoundedCornerShape(Radii.panel),
                        color = colors.elevatedSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp),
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
                        Text("Erreur du catalogue", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    }
                    Spacer(Modifier.height(Spacing.tight))
                    Text(productsState.message, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
                }
            }
        }

        is DataUiState.Success -> {
            val allProducts = productsState.data

            if (allProducts.isEmpty()) {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    item {
                        Bch7alEmptyState(
                            imageRes = R.drawable.img_empty_catalog,
                            imageContentDescription = stringResource(R.string.cd_empty_catalog_art),
                            title = "Votre catalogue est vide",
                            message = "Chaque ticket scanné ou saisi enrichit automatiquement ce dictionnaire pour reconnaître vos articles arabes et français hors ligne.",
                            primaryLabel = "Ajouter un produit",
                            onPrimaryClick = { showCreateSheet = true },
                        )
                    }
                }
            } else {
                val filtered by remember(allProducts, searchQuery, selectedCategory) {
                    derivedStateOf {
                        ProductMatcher.filterProducts(searchQuery, selectedCategory, allProducts)
                    }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Catalogue",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "${allProducts.size} produits · reconnu hors ligne",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                            }
                            Bch7alPrimaryButton(
                                label = "Ajouter",
                                leadingIcon = Icons.Outlined.Add,
                                onClick = { showCreateSheet = true },
                                testTag = "catalog_add_button",
                            )
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "Chercher un produit ou alias arabe",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textSecondary.copy(alpha = 0.7f),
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
                                .testTag("catalog_search_input"),
                        )
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                            item {
                                SelectablePill(
                                    label = "Toutes",
                                    selected = selectedCategory == null,
                                    onClick = { selectedCategory = null },
                                )
                            }
                            items(ProductCategories.ALL) { cat ->
                                SelectablePill(
                                    label = cat,
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                )
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            Bch7alPanel {
                                Text(
                                    text = "Aucun produit ne correspond à votre recherche.",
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
                                    filtered.forEachIndexed { idx, prod ->
                                        CatalogProductRow(
                                            product = prod,
                                            onClick = { editingProduct = prod },
                                        )
                                        if (idx < filtered.lastIndex) {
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

    val activeProduct = editingProduct
    if (showCreateSheet || activeProduct != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showCreateSheet = false
                editingProduct = null
            },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = Radii.sheet, topEnd = Radii.sheet),
        ) {
            ProductEditorSheetContent(
                initial = activeProduct,
                onSave = { name, cat, unit, price, currency, store, aliases, onDone, onErr ->
                    onSaveProduct(
                        activeProduct?.id,
                        name,
                        cat,
                        unit,
                        price,
                        currency,
                        store,
                        aliases,
                        {
                            onDone()
                            showCreateSheet = false
                            editingProduct = null
                        },
                        onErr,
                    )
                },
                onRequestDelete = activeProduct?.let { prod ->
                    {
                        editingProduct = null
                        deletingProduct = prod
                    }
                },
                onClose = {
                    showCreateSheet = false
                    editingProduct = null
                },
            )
        }
    }

    deletingProduct?.let { prod ->
        ConfirmDeleteDialog(
            title = "Supprimer ce produit ?",
            message = "« ${prod.frenchName} » et ses ${prod.displayAliases.size} alias seront retirés du catalogue local.",
            onConfirm = {
                onDeleteProduct(prod.id) { deletingProduct = null }
                deletingProduct = null
            },
            onDismiss = { deletingProduct = null },
        )
    }
}

@Composable
private fun CatalogProductRow(
    product: Product,
    onClick: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    val decimals = SupportedCurrencies.decimalsFor(product.lastCurrency)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(Spacing.standard),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = product.frenchName,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${product.category} · ${product.defaultUnit} · ${product.matchCount}× reconnu",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (product.displayAliases.isNotEmpty()) {
                val preview = product.displayAliases.take(2).joinToString(" · ")
                val isRtl = ProductMatcher.containsArabic(preview)
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Text(
                        text = preview + if (product.displayAliases.size > 2) " (+${product.displayAliases.size - 2})" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Bch7alFormat.amountOnly(product.lastPrice, decimals),
                style = MonoAmountBody,
                color = colors.textPrimary,
                textAlign = TextAlign.End,
            )
            Text(
                text = product.lastCurrency,
                style = MonoAmountSupporting,
                color = colors.textSecondary,
                textAlign = TextAlign.End,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductEditorSheetContent(
    initial: Product?,
    onSave: (
        frenchName: String,
        category: String,
        unit: String,
        price: Double,
        currency: String,
        store: String?,
        aliases: List<String>,
        onDone: () -> Unit,
        onErr: (String) -> Unit,
    ) -> Unit,
    onRequestDelete: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    var frenchName by remember { mutableStateOf(initial?.frenchName ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "Épicerie") }
    var unit by remember { mutableStateOf(initial?.defaultUnit ?: "pièce") }
    var currency by remember { mutableStateOf(initial?.lastCurrency ?: "TND") }
    var priceText by remember {
        mutableStateOf(
            if (initial != null && initial.lastPrice > 0.0) {
                Bch7alFormat.amountOnly(initial.lastPrice, SupportedCurrencies.decimalsFor(initial.lastCurrency))
            } else "",
        )
    }
    var storeName by remember { mutableStateOf(initial?.lastStoreName ?: "") }
    var aliases by remember { mutableStateOf(initial?.displayAliases ?: emptyList()) }
    var newAliasInput by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var generalError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.group)
            .padding(bottom = Spacing.section),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (initial == null) "Nouveau produit" else "Modifier le produit",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            if (onRequestDelete != null) {
                IconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = colors.error,
                    )
                }
            }
        }

        Bch7alLabeledField(
            label = "Nom français canonique",
            value = frenchName,
            onValueChange = {
                frenchName = it
                nameError = null
            },
            placeholder = "Ex. Lait demi-écrémé Délice 1L",
            required = true,
            errorText = nameError,
            testTag = "product_name_input",
        )

        // Alias manager (Arabic & ticket variants)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Alias reconnus hors ligne (arabe ou ticket brut)",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
            ) {
                OutlinedTextField(
                    value = newAliasInput,
                    onValueChange = { newAliasInput = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Ex. حليب دليس",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary.copy(alpha = 0.7f),
                        )
                    },
                    shape = RoundedCornerShape(Radii.control),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Spacing.minTouch)
                        .testTag("alias_input"),
                )
                Bch7alSecondaryButton(
                    label = "Ajouter",
                    onClick = {
                        val cleaned = newAliasInput.trim()
                        if (cleaned.isNotEmpty() && aliases.none { ProductMatcher.normalize(it) == ProductMatcher.normalize(cleaned) }) {
                            aliases = aliases + cleaned
                        }
                        newAliasInput = ""
                    },
                    testTag = "add_alias_button",
                )
            }
            if (aliases.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                    verticalArrangement = Arrangement.spacedBy(Spacing.tight),
                    modifier = Modifier.padding(top = Spacing.fine),
                ) {
                    aliases.forEach { alias ->
                        val isRtl = ProductMatcher.containsArabic(alias)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(Radii.inner))
                                .background(colors.elevatedSurface)
                                .border(1.dp, colors.border, RoundedCornerShape(Radii.inner))
                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                            ) {
                                Text(
                                    text = alias,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { aliases = aliases.filterNot { it == alias } },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Retirer l'alias $alias",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Bch7alLabeledField(
                label = "Dernier prix ($currency)",
                value = priceText,
                onValueChange = { priceText = it },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            Bch7alLabeledField(
                label = "Magasin (optionnel)",
                value = storeName,
                onValueChange = { storeName = it },
                modifier = Modifier.weight(1f),
            )
        }

        Text("Devise", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
            items(SupportedCurrencies.ALL) { spec ->
                SelectablePill(label = spec.code, selected = currency == spec.code, onClick = { currency = spec.code })
            }
        }

        Text("Unité par défaut", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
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

        if (!generalError.isNullOrBlank()) {
            Text(text = generalError!!, style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        ) {
            Bch7alSecondaryButton(
                label = "Annuler",
                onClick = onClose,
                modifier = Modifier.weight(1f),
            )
            Bch7alPrimaryButton(
                label = "Enregistrer",
                isLoading = isSaving,
                onClick = {
                    val clean = frenchName.trim()
                    if (clean.isEmpty()) {
                        nameError = "Veuillez saisir le nom du produit."
                        return@Bch7alPrimaryButton
                    }
                    val price = parseLocalizedNumber(priceText) ?: 0.0
                    isSaving = true
                    generalError = null
                    onSave(
                        clean,
                        category,
                        unit,
                        price,
                        currency,
                        storeName.trim().ifBlank { null },
                        aliases,
                        { isSaving = false },
                        { msg ->
                            isSaving = false
                            generalError = msg
                        },
                    )
                },
                modifier = Modifier.weight(1f),
                testTag = "save_product_button",
            )
        }
    }
}
