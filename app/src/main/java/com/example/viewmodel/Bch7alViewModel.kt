package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Bch7alFormat
import com.example.data.Bch7alRepository
import com.example.data.CompressedImageResult
import com.example.data.DataUiState
import com.example.data.DraftReceipt
import com.example.data.DraftReceiptItem
import com.example.data.GeminiReceiptService
import com.example.data.ImageCompressor
import com.example.data.Product
import com.example.data.ProductMatcher
import com.example.data.Receipt
import com.example.data.SCAN_GLOBAL_BUDGET_MS
import com.example.data.ScanStage
import com.example.data.ScanTimeoutException
import com.example.data.SupportedCurrencies
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "Bch7alViewModel"

sealed interface ScanFlowState {
    data object Idle : ScanFlowState
    data object Compressing : ScanFlowState
    data class PreviewReady(val compressed: CompressedImageResult) : ScanFlowState
    data class Analyzing(
        val compressed: CompressedImageResult,
        val stage: ScanStage,
        val activeModelLabel: String,
        val isFallback: Boolean,
        val detailText: String,
        val elapsedSeconds: Int,
        val maxSeconds: Int = (SCAN_GLOBAL_BUDGET_MS / 1000L).toInt(),
    ) : ScanFlowState
    data class Error(
        val message: String,
        val compressed: CompressedImageResult? = null,
    ) : ScanFlowState
}

class Bch7alViewModel(
    private val uid: String,
    private val repository: Bch7alRepository,
    private val geminiService: GeminiReceiptService = GeminiReceiptService(),
) : ViewModel() {

    val receiptsState: StateFlow<DataUiState<List<Receipt>>> = repository.observeReceipts(uid)
        .map<List<Receipt>, DataUiState<List<Receipt>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataUiState.Error(rootError.localizedMessage ?: "Impossible de charger vos tickets."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DataUiState.Loading,
        )

    val productsState: StateFlow<DataUiState<List<Product>>> = repository.observeProducts(uid)
        .map<List<Product>, DataUiState<List<Product>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataUiState.Error(rootError.localizedMessage ?: "Impossible de charger votre catalogue."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DataUiState.Loading,
        )

    private val _scanState = MutableStateFlow<ScanFlowState>(ScanFlowState.Idle)
    val scanState: StateFlow<ScanFlowState> = _scanState.asStateFlow()

    private val _draftReceipt = MutableStateFlow<DraftReceipt?>(null)
    val draftReceipt: StateFlow<DraftReceipt?> = _draftReceipt.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var scanJob: Job? = null
    private var timerJob: Job? = null

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun currentProducts(): List<Product> =
        (productsState.value as? DataUiState.Success)?.data ?: emptyList()

    fun currentReceipts(): List<Receipt> =
        (receiptsState.value as? DataUiState.Success)?.data ?: emptyList()

    fun compressReceiptImage(context: Context, uri: Uri) {
        scanJob?.cancel()
        timerJob?.cancel()
        _scanState.value = ScanFlowState.Compressing
        viewModelScope.launch {
            val result = ImageCompressor.compressAndSaveReceiptImage(context, uri)
            result.fold(
                onSuccess = { compressed ->
                    _scanState.value = ScanFlowState.PreviewReady(compressed)
                },
                onFailure = { error ->
                    Log.e(TAG, "Image compression failed", error)
                    _scanState.value = ScanFlowState.Error(
                        message = error.localizedMessage ?: "Impossible de compresser l'image.",
                    )
                },
            )
        }
    }

    fun startReceiptScan(compressed: CompressedImageResult, onDraftReady: () -> Unit) {
        scanJob?.cancel()
        timerJob?.cancel()

        val startMs = SystemClock.elapsedRealtime()
        val deadlineMs = startMs + SCAN_GLOBAL_BUDGET_MS

        _scanState.value = ScanFlowState.Analyzing(
            compressed = compressed,
            stage = ScanStage.EXTRACTING,
            activeModelLabel = "Gemini 4 Hydrogen",
            isFallback = false,
            detailText = "Lecture du ticket et détection du timbre fiscal…",
            elapsedSeconds = 0,
        )

        timerJob = viewModelScope.launch {
            while (true) {
                delay(500L)
                val current = _scanState.value
                if (current is ScanFlowState.Analyzing) {
                    val elapsed = ((SystemClock.elapsedRealtime() - startMs) / 1000L)
                        .toInt()
                        .coerceAtMost(current.maxSeconds)
                    _scanState.value = current.copy(elapsedSeconds = elapsed)
                } else {
                    break
                }
            }
        }

        scanJob = viewModelScope.launch {
            try {
                // PASS 1: Gemini vision OCR -> raw lines, units, prices, currency, stamp tax
                val extracted = geminiService.extractReceiptFromImage(
                    bitmap = compressed.bitmap,
                    deadlineElapsedMs = deadlineMs,
                    onProgress = { progress ->
                        val elapsed = ((SystemClock.elapsedRealtime() - startMs) / 1000L).toInt()
                        _scanState.value = ScanFlowState.Analyzing(
                            compressed = compressed,
                            stage = progress.stage,
                            activeModelLabel = progress.activeModelLabel,
                            isFallback = progress.isFallback,
                            detailText = progress.detailText,
                            elapsedSeconds = elapsed.coerceAtMost(45),
                        )
                    },
                )

                // PASS 2: Offline local Firestore catalog matching (zero online search for known items!)
                val elapsedAfterExtract = ((SystemClock.elapsedRealtime() - startMs) / 1000L).toInt()
                _scanState.value = ScanFlowState.Analyzing(
                    compressed = compressed,
                    stage = ScanStage.MATCHING_LOCAL,
                    activeModelLabel = "Catalogue local",
                    isFallback = false,
                    detailText = "Vérification des ${extracted.items.size} articles dans votre catalogue…",
                    elapsedSeconds = elapsedAfterExtract.coerceAtMost(45),
                )

                val catalogProducts = currentProducts()
                val localMatches = extracted.items.mapIndexed { idx, line ->
                    idx to ProductMatcher.findMatch(line.rawName, catalogProducts)
                }.toMap()

                val unknownLines = extracted.items.mapIndexedNotNull { idx, line ->
                    if (localMatches[idx] == null) idx to line else null
                }

                // PASS 3: Targeted Gemini Arabic->French resolution ONLY for unknown items
                var aiSuggestionsMap = emptyMap<Int, com.example.data.ResolvedProductSuggestion>()
                var partialWarning: String? = null

                if (unknownLines.isNotEmpty()) {
                    try {
                        val suggestions = geminiService.resolveUnknownItemsToFrench(
                            unknownLines = unknownLines,
                            detectedLanguage = extracted.detectedLanguage,
                            deadlineElapsedMs = deadlineMs,
                            onProgress = { progress ->
                                val elapsed = ((SystemClock.elapsedRealtime() - startMs) / 1000L).toInt()
                                _scanState.value = ScanFlowState.Analyzing(
                                    compressed = compressed,
                                    stage = progress.stage,
                                    activeModelLabel = progress.activeModelLabel,
                                    isFallback = progress.isFallback,
                                    detailText = progress.detailText,
                                    elapsedSeconds = elapsed.coerceAtMost(45),
                                )
                            },
                        )
                        aiSuggestionsMap = suggestions.associateBy { it.index }
                    } catch (e: ScanTimeoutException) {
                        partialWarning = "Le délai de 45 s a été atteint avant la traduction complète des nouveaux articles. Vérifiez leurs noms en français ci-dessous."
                    } catch (e: TimeoutCancellationException) {
                        partialWarning = "Le délai de 45 s a été atteint avant la traduction complète des nouveaux articles. Vérifiez leurs noms en français ci-dessous."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Pass 2 resolution skipped after error: ${e.message}")
                        partialWarning = "Certains nouveaux articles n'ont pas pu être traduits automatiquement. Vous pouvez les compléter ci-dessous."
                    }
                }

                val decimals = extracted.currencyDecimals.coerceIn(0, 3)
                val draftItems = extracted.items.mapIndexed { idx, line ->
                    val local = localMatches[idx]?.product
                    val ai = aiSuggestionsMap[idx]
                    when {
                        local != null -> DraftReceiptItem(
                            localId = UUID.randomUUID().toString(),
                            rawName = line.rawName,
                            frenchName = local.frenchName,
                            unit = line.unit.ifBlank { local.defaultUnit },
                            quantityText = Bch7alFormat.quantity(line.quantity),
                            unitPriceText = Bch7alFormat.amountOnly(line.unitPrice, decimals),
                            category = local.category,
                            matchSource = "local_catalog",
                            linkedProductId = local.id,
                            saveToCatalog = true,
                        )
                        ai != null -> DraftReceiptItem(
                            localId = UUID.randomUUID().toString(),
                            rawName = line.rawName,
                            frenchName = ai.frenchName,
                            unit = ai.standardUnit.ifBlank { line.unit },
                            quantityText = Bch7alFormat.quantity(line.quantity),
                            unitPriceText = Bch7alFormat.amountOnly(line.unitPrice, decimals),
                            category = ai.category,
                            matchSource = "ai_resolved",
                            linkedProductId = "",
                            saveToCatalog = true,
                        )
                        else -> DraftReceiptItem(
                            localId = UUID.randomUUID().toString(),
                            rawName = line.rawName,
                            frenchName = line.rawName,
                            unit = line.unit,
                            quantityText = Bch7alFormat.quantity(line.quantity),
                            unitPriceText = Bch7alFormat.amountOnly(line.unitPrice, decimals),
                            category = line.suggestedCategory,
                            matchSource = "manual",
                            linkedProductId = "",
                            saveToCatalog = true,
                        )
                    }
                }

                val draft = DraftReceipt(
                    storeName = extracted.storeName,
                    receiptDateMs = extracted.receiptDateMs,
                    currencyCode = extracted.currencyCode,
                    currencyDecimals = decimals,
                    hasStampTax = extracted.hasStampTax,
                    stampTaxAmountText = if (extracted.hasStampTax && extracted.stampTaxAmount > 0.0) {
                        Bch7alFormat.amountOnly(extracted.stampTaxAmount, decimals)
                    } else {
                        ""
                    },
                    printedTotalHint = extracted.totalAmount,
                    entrySource = "scan",
                    detectedLanguage = extracted.detectedLanguage,
                    localImagePath = compressed.localFile.absolutePath,
                    items = draftItems,
                    scanWarning = partialWarning,
                )

                timerJob?.cancel()
                _draftReceipt.value = draft
                _scanState.value = ScanFlowState.Idle
                onDraftReady()
            } catch (e: ScanTimeoutException) {
                timerJob?.cancel()
                _scanState.value = ScanFlowState.Error(
                    message = "L'analyse a dépassé la limite de 45 secondes. Essayez à nouveau avec une photo plus nette ou saisissez le ticket manuellement.",
                    compressed = compressed,
                )
            } catch (e: TimeoutCancellationException) {
                timerJob?.cancel()
                _scanState.value = ScanFlowState.Error(
                    message = "L'analyse a dépassé la limite de 45 secondes. Essayez à nouveau avec une photo plus nette ou saisissez le ticket manuellement.",
                    compressed = compressed,
                )
            } catch (e: CancellationException) {
                timerJob?.cancel()
                throw e
            } catch (e: Exception) {
                timerJob?.cancel()
                Log.e(TAG, "Receipt scan failed", e)
                _scanState.value = ScanFlowState.Error(
                    message = e.localizedMessage ?: "L'analyse du ticket a échoué. Vérifiez votre connexion et réessayez.",
                    compressed = compressed,
                )
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        timerJob?.cancel()
        val prev = _scanState.value
        val compressed = when (prev) {
            is ScanFlowState.Analyzing -> prev.compressed
            is ScanFlowState.PreviewReady -> prev.compressed
            is ScanFlowState.Error -> prev.compressed
            else -> null
        }
        _scanState.value = if (compressed != null) ScanFlowState.PreviewReady(compressed) else ScanFlowState.Idle
    }

    fun resetScan(deleteTempFile: Boolean = false) {
        scanJob?.cancel()
        timerJob?.cancel()
        if (deleteTempFile) {
            val prev = _scanState.value
            val path = when (prev) {
                is ScanFlowState.PreviewReady -> prev.compressed.localFile.absolutePath
                is ScanFlowState.Analyzing -> prev.compressed.localFile.absolutePath
                is ScanFlowState.Error -> prev.compressed?.localFile?.absolutePath
                else -> null
            }
            ImageCompressor.deleteLocalFileSafely(path)
        }
        _scanState.value = ScanFlowState.Idle
    }

    fun startManualDraft(attachedImagePath: String? = null) {
        val lastCurrency = currentReceipts().firstOrNull()?.currencyCode ?: "TND"
        val decimals = SupportedCurrencies.decimalsFor(lastCurrency)
        _draftReceipt.value = DraftReceipt(
            storeName = "",
            receiptDateMs = System.currentTimeMillis(),
            currencyCode = lastCurrency,
            currencyDecimals = decimals,
            hasStampTax = false,
            stampTaxAmountText = "",
            entrySource = "manual",
            detectedLanguage = "manual",
            localImagePath = attachedImagePath,
            items = emptyList(),
        )
    }

    fun startEditDraft(receipt: Receipt) {
        val decimals = receipt.currencyDecimals.coerceIn(0, 3)
        _draftReceipt.value = DraftReceipt(
            editingReceiptId = receipt.id,
            storeName = receipt.storeName,
            receiptDateMs = receipt.receiptDateMs,
            currencyCode = receipt.currencyCode,
            currencyDecimals = decimals,
            hasStampTax = receipt.hasStampTax,
            stampTaxAmountText = if (receipt.hasStampTax && receipt.stampTaxAmount > 0.0) {
                Bch7alFormat.amountOnly(receipt.stampTaxAmount, decimals)
            } else "",
            printedTotalHint = receipt.totalAmount,
            entrySource = receipt.entrySource,
            detectedLanguage = receipt.detectedLanguage,
            localImagePath = receipt.localImagePath,
            originalCreatedAt = receipt.createdAt,
            items = receipt.items.map { item ->
                DraftReceiptItem(
                    localId = UUID.randomUUID().toString(),
                    rawName = item.rawName,
                    frenchName = item.frenchName,
                    unit = item.unit,
                    quantityText = Bch7alFormat.quantity(item.quantity),
                    unitPriceText = Bch7alFormat.amountOnly(item.unitPrice, decimals),
                    category = item.category,
                    matchSource = item.matchSource,
                    linkedProductId = item.linkedProductId,
                    saveToCatalog = true,
                )
            },
        )
    }

    fun updateDraft(transform: (DraftReceipt) -> DraftReceipt) {
        val current = _draftReceipt.value ?: return
        _draftReceipt.value = transform(current)
    }

    fun discardDraft() {
        _draftReceipt.value = null
    }

    fun saveDraft(onSaved: (String) -> Unit, onError: (String) -> Unit) {
        val draft = _draftReceipt.value ?: return
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val res = repository.saveReceiptAndSyncCatalog(draft, currentProducts())
            _isSaving.value = false
            res.fold(
                onSuccess = { receiptId ->
                    _draftReceipt.value = null
                    _snackbarMessage.value = if (draft.editingReceiptId != null) {
                        "Ticket mis à jour"
                    } else {
                        "Ticket enregistré et catalogue mis à jour"
                    }
                    onSaved(receiptId)
                },
                onFailure = { error ->
                    val msg = error.localizedMessage ?: "Échec de l'enregistrement du ticket."
                    _snackbarMessage.value = msg
                    onError(msg)
                },
            )
        }
    }

    fun deleteReceipt(receipt: Receipt, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteReceipt(receipt)
            res.fold(
                onSuccess = {
                    _snackbarMessage.value = "Ticket supprimé"
                    onDeleted()
                },
                onFailure = { error ->
                    _snackbarMessage.value = error.localizedMessage ?: "Impossible de supprimer le ticket."
                },
            )
        }
    }

    fun upsertProduct(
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
    ) {
        viewModelScope.launch {
            val res = repository.upsertProduct(
                productId = productId,
                frenchName = frenchName,
                category = category,
                defaultUnit = defaultUnit,
                lastPrice = lastPrice,
                lastCurrency = lastCurrency,
                lastStoreName = lastStoreName,
                displayAliases = displayAliases,
            )
            res.fold(
                onSuccess = {
                    _snackbarMessage.value = if (productId == null) "Produit ajouté au catalogue" else "Produit mis à jour"
                    onSuccess()
                },
                onFailure = { e ->
                    onError(e.localizedMessage ?: "Échec de la sauvegarde du produit.")
                },
            )
        }
    }

    fun deleteProduct(productId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteProduct(productId)
            res.fold(
                onSuccess = {
                    _snackbarMessage.value = "Produit supprimé du catalogue"
                    onSuccess()
                },
                onFailure = { e ->
                    _snackbarMessage.value = e.localizedMessage ?: "Impossible de supprimer ce produit."
                },
            )
        }
    }
}
