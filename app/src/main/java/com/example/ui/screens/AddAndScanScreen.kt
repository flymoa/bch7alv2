package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Bch7alFormat
import com.example.data.CompressedImageResult
import com.example.data.ScanStage
import com.example.ui.components.Bch7alPanel
import com.example.ui.components.Bch7alPrimaryButton
import com.example.ui.components.Bch7alSecondaryButton
import com.example.ui.components.StatusTag
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.MonoAmountBody
import com.example.ui.theme.MonoAmountSupporting
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import com.example.viewmodel.ScanFlowState

@Composable
fun AddAndScanScreen(
    scanState: ScanFlowState,
    isOnline: Boolean,
    onTakePhoto: () -> Unit,
    onPickImage: () -> Unit,
    onStartManual: (attachedImagePath: String?) -> Unit,
    onAnalyzeCompressed: (CompressedImageResult) -> Unit,
    onCancelAnalysis: () -> Unit,
    onResetScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Bch7alTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = Spacing.standard,
                end = Spacing.standard,
                top = Spacing.tight,
                bottom = 96.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(Spacing.standard),
    ) {
        when (scanState) {
            is ScanFlowState.Idle -> {
                Text(
                    text = "Ajouter un ticket",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary,
                )
                Text(
                    text = "Scannez un ticket français ou arabe avec Gemini gratuit (45 s max), ou saisissez-le manuellement.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                )

                Image(
                    painter = painterResource(id = R.drawable.img_scan_hero),
                    contentDescription = stringResource(R.string.cd_scan_hero_art),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(Radii.panel))
                        .border(1.dp, colors.border, RoundedCornerShape(Radii.panel)),
                )

                Surface(
                    shape = RoundedCornerShape(Radii.panel),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        AddChoiceRow(
                            icon = Icons.Outlined.PhotoCamera,
                            title = "Prendre une photo",
                            subtitle = if (isOnline) {
                                "Capture rapide et compression JPEG automatique"
                            } else {
                                "Hors ligne : photo enregistrée, analyse IA dès retour réseau"
                            },
                            highlight = true,
                            onClick = onTakePhoto,
                            testTag = "scan_take_photo_button",
                        )
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = Spacing.standard))
                        AddChoiceRow(
                            icon = Icons.Outlined.PhotoLibrary,
                            title = "Importer depuis la galerie",
                            subtitle = "Sélection sécurisée sans permission de stockage",
                            highlight = false,
                            onClick = onPickImage,
                            testTag = "scan_pick_gallery_button",
                        )
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = Spacing.standard))
                        AddChoiceRow(
                            icon = Icons.Outlined.EditNote,
                            title = "Saisir manuellement",
                            subtitle = "Autocomplétion instantanée depuis votre catalogue local",
                            highlight = false,
                            onClick = { onStartManual(null) },
                            testTag = "scan_manual_entry_button",
                        )
                    }
                }

                Bch7alPanel(padding = PaddingValues(Spacing.standard)) {
                    Text(
                        text = "Bascule automatique entre modèles gratuits",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(Spacing.fine))
                    Text(
                        text = "Gemini 4 Hydrogen → Gemini 3.8 Flash → Gemini 3.5 Flash-Lite. Les produits déjà connus sont reconnus hors ligne dans Firestore.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }

            is ScanFlowState.Compressing -> {
                Bch7alPanel {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = colors.primary,
                            strokeWidth = 2.5.dp,
                        )
                        Column {
                            Text(
                                text = "Compression de la photo…",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Réorientation EXIF et réduction de taille sans perte OCR.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            is ScanFlowState.PreviewReady -> {
                val c = scanState.compressed
                Text(
                    text = "Prêt pour l'analyse",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary,
                )

                Image(
                    bitmap = c.bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_receipt_photo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(Radii.panel))
                        .background(colors.elevatedSurface)
                        .border(1.dp, colors.border, RoundedCornerShape(Radii.panel)),
                )

                Bch7alPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Compression terminée",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        StatusTag(
                            label = "-${c.savingsPercent} %",
                            icon = Icons.Outlined.CheckCircle,
                            tint = colors.success,
                            containerColor = colors.successContainer,
                        )
                    }
                    Spacer(Modifier.height(Spacing.tight))
                    Text(
                        text = "${Bch7alFormat.fileSize(c.originalBytes)} → ${Bch7alFormat.fileSize(c.compressedBytes)} · ${c.width}×${c.height} px · JPEG ${c.qualityUsed}%",
                        style = MonoAmountSupporting,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(Spacing.fine))
                    Text(
                        text = "Enregistrée uniquement sur votre appareil (non envoyée vers Firebase Storage).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }

                Bch7alPrimaryButton(
                    label = "Analyser avec Gemini (≤ 45 s)",
                    leadingIcon = Icons.Outlined.AutoAwesome,
                    enabled = isOnline,
                    onClick = { onAnalyzeCompressed(c) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "start_gemini_scan_button",
                )
                Bch7alSecondaryButton(
                    label = "Saisir manuellement avec cette photo",
                    leadingIcon = Icons.Outlined.EditNote,
                    onClick = { onStartManual(c.localFile.absolutePath) },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = onResetScan,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = "Choisir une autre image",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary,
                    )
                }
            }

            is ScanFlowState.Analyzing -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Analyse en cours",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    StatusTag(
                        label = "${scanState.elapsedSeconds} s / ${scanState.maxSeconds} s",
                        icon = Icons.Outlined.HourglassTop,
                        tint = if (scanState.elapsedSeconds >= 32) colors.warning else colors.info,
                        containerColor = if (scanState.elapsedSeconds >= 32) colors.warningContainer else colors.infoContainer,
                    )
                }

                LinearProgressIndicator(
                    progress = { (scanState.elapsedSeconds.toFloat() / scanState.maxSeconds.toFloat()).coerceIn(0.06f, 1f) },
                    color = colors.primary,
                    trackColor = colors.elevatedSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )

                Image(
                    painter = painterResource(id = R.drawable.img_scan_hero),
                    contentDescription = stringResource(R.string.cd_scan_hero_art),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(RoundedCornerShape(Radii.panel))
                        .border(1.dp, colors.border, RoundedCornerShape(Radii.panel)),
                )

                Bch7alPanel {
                    StatusTag(
                        label = scanState.activeModelLabel,
                        icon = if (scanState.isFallback) Icons.Outlined.SwapHoriz else Icons.Outlined.AutoAwesome,
                        tint = if (scanState.isFallback) colors.warning else colors.primary,
                        containerColor = if (scanState.isFallback) colors.warningContainer else colors.primaryContainer,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = scanState.detailText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(Spacing.standard))
                    HorizontalDivider(color = colors.border)
                    Spacer(Modifier.height(12.dp))
                    StageStatusRow(
                        label = "1. Extraction prix, unités et timbre fiscal",
                        state = when (scanState.stage) {
                            ScanStage.EXTRACTING -> StageVisual.ACTIVE
                            else -> StageVisual.DONE
                        },
                    )
                    Spacer(Modifier.height(Spacing.tight))
                    StageStatusRow(
                        label = "2. Reconnaissance locale (catalogue Firestore)",
                        state = when (scanState.stage) {
                            ScanStage.EXTRACTING -> StageVisual.PENDING
                            ScanStage.MATCHING_LOCAL -> StageVisual.ACTIVE
                            ScanStage.RESOLVING_UNKNOWN -> StageVisual.DONE
                        },
                    )
                    Spacer(Modifier.height(Spacing.tight))
                    StageStatusRow(
                        label = "3. Traduction arabe→français des nouveaux articles",
                        state = when (scanState.stage) {
                            ScanStage.RESOLVING_UNKNOWN -> StageVisual.ACTIVE
                            else -> StageVisual.PENDING
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                ) {
                    Bch7alSecondaryButton(
                        label = "Annuler",
                        onClick = onCancelAnalysis,
                        modifier = Modifier.weight(1f),
                        testTag = "cancel_scan_button",
                    )
                    Bch7alSecondaryButton(
                        label = "Saisir à la main",
                        onClick = {
                            val path = scanState.compressed.localFile.absolutePath
                            onCancelAnalysis()
                            onStartManual(path)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            is ScanFlowState.Error -> {
                Bch7alPanel {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = colors.error,
                        )
                        Text(
                            text = "Analyse interrompue",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                    }
                    Spacer(Modifier.height(Spacing.tight))
                    Text(
                        text = scanState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                    )
                }
                if (scanState.compressed != null) {
                    Bch7alPrimaryButton(
                        label = "Réessayer l'analyse",
                        leadingIcon = Icons.Outlined.Refresh,
                        onClick = { onAnalyzeCompressed(scanState.compressed) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Bch7alSecondaryButton(
                        label = "Saisir manuellement avec cette photo",
                        leadingIcon = Icons.Outlined.EditNote,
                        onClick = { onStartManual(scanState.compressed.localFile.absolutePath) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Bch7alPrimaryButton(
                        label = "Saisir manuellement",
                        leadingIcon = Icons.Outlined.EditNote,
                        onClick = { onStartManual(null) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TextButton(
                    onClick = onResetScan,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Retour", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun AddChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlight: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = Bch7alTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(Spacing.standard)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(Radii.control))
                .background(if (highlight) colors.primaryContainer else colors.elevatedSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlight) colors.primary else colors.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
        )
    }
}

private enum class StageVisual { PENDING, ACTIVE, DONE }

@Composable
private fun StageStatusRow(label: String, state: StageVisual) {
    val colors = Bch7alTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (state) {
            StageVisual.ACTIVE -> CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.primary,
            )
            StageVisual.DONE -> Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = colors.success,
                modifier = Modifier.size(18.dp),
            )
            StageVisual.PENDING -> Box(
                modifier = Modifier
                    .size(16.dp)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.disabled),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (state == StageVisual.ACTIVE) FontWeight.Bold else FontWeight.Normal,
            ),
            color = when (state) {
                StageVisual.PENDING -> colors.textSecondary
                else -> colors.textPrimary
            },
        )
    }
}
