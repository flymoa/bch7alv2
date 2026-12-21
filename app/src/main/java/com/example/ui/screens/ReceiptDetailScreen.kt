package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.Bch7alFormat
import com.example.data.ProductMatcher
import com.example.data.Receipt
import com.example.ui.components.Bch7alPanel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.StatusTag
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.MonoAmountBody
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountSupporting
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailScreen(
    receipt: Receipt,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPhotoZoom by remember { mutableStateOf(false) }
    var expandedIndex by remember { mutableStateOf<Int?>(null) }

    val imageFile = remember(receipt.localImagePath) {
        receipt.localImagePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }

    BackHandler(onBack = onBack)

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
                        text = receipt.storeName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = colors.textPrimary,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_edit),
                            tint = colors.textPrimary,
                        )
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = colors.error,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = Spacing.standard,
                end = Spacing.standard,
                top = Spacing.tight,
                bottom = Spacing.section,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.standard),
        ) {
            // Financial summary header
            item {
                Bch7alPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = Bch7alFormat.dateShort(receipt.receiptDateMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                            if (receipt.hasStampTax) {
                                StatusTag(
                                    label = "Timbre fiscal",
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

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = Bch7alFormat.money(receipt.totalAmount, receipt.currencyCode, receipt.currencyDecimals),
                        style = MonoAmountLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(Spacing.standard))
                    HorizontalDivider(color = colors.border)
                    Spacer(Modifier.height(12.dp))

                    SummaryValueRow(
                        label = "Sous-total articles",
                        value = Bch7alFormat.money(receipt.subtotalAmount, receipt.currencyCode, receipt.currencyDecimals),
                    )
                    Spacer(Modifier.height(6.dp))
                    SummaryValueRow(
                        label = "Timbre fiscal",
                        value = if (receipt.hasStampTax) {
                            Bch7alFormat.money(receipt.stampTaxAmount, receipt.currencyCode, receipt.currencyDecimals)
                        } else {
                            "Non présent"
                        },
                        valueColor = if (receipt.hasStampTax) colors.warning else colors.textSecondary,
                    )
                    if (receipt.entrySource == "scan") {
                        Spacer(Modifier.height(6.dp))
                        SummaryValueRow(
                            label = "Reconnaissance",
                            value = "${receipt.locallyMatchedCount} local · ${receipt.aiResolvedCount} IA",
                            valueColor = colors.success,
                        )
                    }
                }
            }

            // Local compressed photo preview
            if (imageFile != null) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(Radii.panel))
                            .clickable { showPhotoZoom = true },
                    ) {
                        Image(
                            painter = rememberAsyncImagePainter(model = imageFile),
                            contentDescription = stringResource(R.string.cd_receipt_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            shape = RoundedCornerShape(Radii.inner),
                            color = colors.surface.copy(alpha = 0.92f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.ZoomIn, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                Text("Agrandir", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                            }
                        }
                    }
                }
            }

            // Line items
            item {
                Text(
                    text = "Articles (${receipt.items.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(Radii.panel),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        receipt.items.forEachIndexed { idx, item ->
                            val expanded = expandedIndex == idx
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedIndex = if (expanded) null else idx }
                                    .padding(Spacing.standard),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.frenchName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = "${Bch7alFormat.quantity(item.quantity)} ${item.unit} × ${Bch7alFormat.amountOnly(item.unitPrice, receipt.currencyDecimals)}",
                                            style = MonoAmountSupporting,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    Text(
                                        text = Bch7alFormat.amountOnly(item.lineTotal, receipt.currencyDecimals),
                                        style = MonoAmountBody,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.End,
                                    )
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Column(
                                        modifier = Modifier.padding(top = Spacing.tight),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (item.rawName.isNotBlank() && !item.rawName.equals(item.frenchName, ignoreCase = true)) {
                                            val isRtl = ProductMatcher.containsArabic(item.rawName)
                                            CompositionLocalProvider(
                                                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                                            ) {
                                                Text(
                                                    text = "Texte ticket : ${item.rawName}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textSecondary,
                                                )
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = item.category,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textSecondary,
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
                                }
                            }
                            if (idx < receipt.items.lastIndex) {
                                HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = Spacing.standard))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        ConfirmDeleteDialog(
            title = "Supprimer ce ticket ?",
            message = "Le ticket « ${receipt.storeName} » et sa photo locale seront définitivement supprimés.",
            onConfirm = {
                showDeleteDialog = false
                onDelete()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }

    if (showPhotoZoom && imageFile != null) {
        Dialog(
            onDismissRequest = { showPhotoZoom = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offsetX by remember { mutableFloatStateOf(0f) }
            var offsetY by remember { mutableFloatStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                Image(
                    painter = rememberAsyncImagePainter(model = imageFile),
                    contentDescription = stringResource(R.string.cd_receipt_photo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                if (nextScale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        },
                )
                IconButton(
                    onClick = { showPhotoZoom = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Spacing.standard),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryValueRow(
    label: String,
    value: String,
    valueColor: Color = Bch7alTheme.colors.textPrimary,
) {
    val colors = Bch7alTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = MonoAmountSupporting,
            color = valueColor,
            textAlign = TextAlign.End,
        )
    }
}
