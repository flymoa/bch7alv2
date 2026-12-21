package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

class Bch7alRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Connexion Google requise pour accéder aux données.")
    }

    private fun receiptsCollection(uid: String) =
        db.collection("users").document(uid).collection("receipts")

    private fun productsCollection(uid: String) =
        db.collection("users").document(uid).collection("products")

    fun observeReceipts(uid: String): Flow<List<Receipt>> = flow {
        if (uid.isBlank()) throw IllegalStateException("Identifiant utilisateur manquant.")
        val path = "users/$uid/receipts"
        emitAll(
            receiptsCollection(uid)
                .orderBy("receiptDateMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Receipt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeProducts(uid: String): Flow<List<Product>> = flow {
        if (uid.isBlank()) throw IllegalStateException("Identifiant utilisateur manquant.")
        val path = "users/$uid/products"
        emitAll(
            productsCollection(uid)
                .orderBy("frenchName", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Product::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun saveReceiptAndSyncCatalog(
        draft: DraftReceipt,
        existingProducts: List<Product>,
    ): Result<String> {
        val currentUid = auth.currentUser?.uid ?: "unauthenticated"
        var path = "users/$currentUid/receipts"
        return try {
            val uid = requireUserId()
            val cleanStore = draft.storeName.trim().take(120)
            require(cleanStore.isNotEmpty()) { "Veuillez indiquer le nom du magasin." }
            require(draft.items.isNotEmpty()) { "Ajoutez au moins un article au ticket." }

            val currency = SupportedCurrencies.normalizeCode(draft.currencyCode)
            val decimals = draft.currencyDecimals.coerceIn(0, 3)

            // Build items & track catalog learning
            var locallyMatched = 0
            var aiResolved = 0
            val productsById = existingProducts.associateBy { it.id }.toMutableMap()
            val resolvedItems = mutableListOf<ReceiptItem>()

            for (item in draft.items.take(200)) {
                val french = item.frenchName.trim().ifEmpty { item.rawName.trim() }.take(120)
                if (french.isEmpty()) continue
                val raw = item.rawName.trim().ifEmpty { french }.take(120)
                val unit = item.unit.trim().ifEmpty { "pièce" }.take(30)
                val category = item.category.trim().ifEmpty { "Épicerie" }.take(60)
                val qty = item.quantity.coerceAtLeast(0.001)
                val unitPrice = item.unitPrice.coerceAtLeast(0.0)
                val lineTotal = qty * unitPrice

                var linkedId = item.linkedProductId
                if (item.matchSource == "local_catalog") locallyMatched++
                if (item.matchSource == "ai_resolved") aiResolved++

                if (item.saveToCatalog) {
                    val existing = linkedId.takeIf { it.isNotBlank() }?.let { productsById[it] }
                        ?: ProductMatcher.findMatch(french, productsById.values.toList())?.product
                        ?: ProductMatcher.findMatch(raw, productsById.values.toList())?.product

                    if (existing != null && existing.id.isNotBlank()) {
                        linkedId = existing.id
                        val updatedNormAliases = (existing.aliases + ProductMatcher.normalize(raw) + ProductMatcher.normalize(french))
                            .filter { it.isNotBlank() }
                            .distinct()
                            .take(50)
                        val updatedDisplayAliases = (existing.displayAliases + raw)
                            .map { it.trim() }
                            .filter { it.isNotBlank() && !it.equals(existing.frenchName, ignoreCase = true) }
                            .distinctBy { ProductMatcher.normalize(it) }
                            .take(50)

                        val priceChanged = abs(existing.lastPrice - unitPrice) > 0.0001
                        val updateMap = mutableMapOf<String, Any?>(
                            "aliases" to updatedNormAliases,
                            "displayAliases" to updatedDisplayAliases,
                            "lastPrice" to unitPrice,
                            "lastCurrency" to currency,
                            "lastStoreName" to cleanStore,
                            "matchCount" to (existing.matchCount + 1).coerceAtMost(1_000_000),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ).filterValues { it != null }

                        if (priceChanged || updatedNormAliases.size != existing.aliases.size || item.matchSource == "local_catalog") {
                            productsCollection(uid).document(existing.id).update(updateMap).await()
                            productsById[existing.id] = existing.copy(
                                aliases = updatedNormAliases,
                                displayAliases = updatedDisplayAliases,
                                lastPrice = unitPrice,
                                lastCurrency = currency,
                                lastStoreName = cleanStore,
                                matchCount = existing.matchCount + 1,
                            )
                        }
                    } else {
                        val normName = ProductMatcher.normalize(french).ifEmpty { "produit" }.take(120)
                        val normAliases = listOf(ProductMatcher.normalize(raw), normName)
                            .filter { it.isNotBlank() }
                            .distinct()
                            .take(50)
                        val displayAliases = if (!raw.equals(french, ignoreCase = true)) listOf(raw) else emptyList()
                        val newProdRef = productsCollection(uid).document()
                        val prodPayload = mutableMapOf<String, Any?>(
                            "userId" to uid,
                            "frenchName" to french,
                            "normalizedName" to normName,
                            "aliases" to normAliases,
                            "displayAliases" to displayAliases,
                            "category" to category,
                            "defaultUnit" to unit,
                            "lastPrice" to unitPrice,
                            "lastCurrency" to currency,
                            "lastStoreName" to cleanStore,
                            "matchCount" to 1,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ).filterValues { it != null }

                        newProdRef.set(prodPayload).await()
                        linkedId = newProdRef.id
                        productsById[newProdRef.id] = Product(
                            id = newProdRef.id,
                            userId = uid,
                            frenchName = french,
                            normalizedName = normName,
                            aliases = normAliases,
                            displayAliases = displayAliases,
                            category = category,
                            defaultUnit = unit,
                            lastPrice = unitPrice,
                            lastCurrency = currency,
                            lastStoreName = cleanStore,
                            matchCount = 1,
                        )
                    }
                }

                resolvedItems.add(
                    ReceiptItem(
                        rawName = raw,
                        frenchName = french,
                        unit = unit,
                        quantity = qty,
                        unitPrice = unitPrice,
                        lineTotal = lineTotal,
                        category = category,
                        matchSource = item.matchSource,
                        linkedProductId = linkedId,
                    ),
                )
            }

            val subtotal = resolvedItems.sumOf { it.lineTotal }
            val stampTax = if (draft.hasStampTax) draft.stampTaxAmount.coerceAtLeast(0.0) else 0.0
            val total = subtotal + stampTax

            val itemsPayload = resolvedItems.map { item ->
                mapOf(
                    "rawName" to item.rawName,
                    "frenchName" to item.frenchName,
                    "unit" to item.unit,
                    "quantity" to item.quantity,
                    "unitPrice" to item.unitPrice,
                    "lineTotal" to item.lineTotal,
                    "category" to item.category,
                    "matchSource" to item.matchSource,
                    "linkedProductId" to item.linkedProductId,
                )
            }

            val isEdit = !draft.editingReceiptId.isNullOrBlank()
            val docRef = if (isEdit) {
                receiptsCollection(uid).document(draft.editingReceiptId!!)
            } else {
                receiptsCollection(uid).document()
            }
            path = docRef.path

            val baseFields = mutableMapOf<String, Any?>(
                "storeName" to cleanStore,
                "storeNameNormalized" to ProductMatcher.normalize(cleanStore).take(120),
                "receiptDateMs" to draft.receiptDateMs.coerceAtLeast(0L),
                "currencyCode" to currency,
                "currencyDecimals" to decimals,
                "subtotalAmount" to subtotal,
                "hasStampTax" to draft.hasStampTax,
                "stampTaxAmount" to stampTax,
                "totalAmount" to total,
                "entrySource" to if (draft.entrySource == "scan") "scan" else "manual",
                "detectedLanguage" to draft.detectedLanguage.takeIf { it in setOf("fr", "ar", "mixed", "manual") }.orEmpty().ifEmpty { "manual" },
                "localImagePath" to draft.localImagePath?.takeIf { it.isNotBlank() }?.take(500),
                "itemCount" to resolvedItems.size,
                "locallyMatchedCount" to locallyMatched,
                "aiResolvedCount" to aiResolved,
                "items" to itemsPayload,
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            if (isEdit) {
                docRef.update(baseFields).await()
            } else {
                val createFields = baseFields.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createFields).await()
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (draft.editingReceiptId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReceipt(receipt: Receipt): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/receipts/${receipt.id}"
        return try {
            val uid = requireUserId()
            require(receipt.id.isNotBlank()) { "Identifiant du ticket invalide." }
            val docRef = receiptsCollection(uid).document(receipt.id)
            path = docRef.path
            docRef.delete().await()
            ImageCompressor.deleteLocalFileSafely(receipt.localImagePath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertProduct(
        productId: String?,
        frenchName: String,
        category: String,
        defaultUnit: String,
        lastPrice: Double,
        lastCurrency: String,
        lastStoreName: String?,
        displayAliases: List<String>,
        existingCreatedAtMatchCount: Int = 0,
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products"
        return try {
            val uid = requireUserId()
            val cleanName = frenchName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Le nom du produit est requis." }
            val normName = ProductMatcher.normalize(cleanName).ifEmpty { "produit" }.take(120)
            val cleanDisplayAliases = displayAliases
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { ProductMatcher.normalize(it) }
                .take(50)
            val normAliases = (cleanDisplayAliases.map { ProductMatcher.normalize(it) } + normName)
                .filter { it.isNotBlank() }
                .distinct()
                .take(50)

            val isEdit = !productId.isNullOrBlank()
            val docRef = if (isEdit) {
                productsCollection(uid).document(productId!!)
            } else {
                productsCollection(uid).document()
            }
            path = docRef.path

            val base = mutableMapOf<String, Any?>(
                "frenchName" to cleanName,
                "normalizedName" to normName,
                "aliases" to normAliases,
                "displayAliases" to cleanDisplayAliases,
                "category" to category.trim().ifEmpty { "Épicerie" }.take(60),
                "defaultUnit" to defaultUnit.trim().ifEmpty { "pièce" }.take(30),
                "lastPrice" to lastPrice.coerceAtLeast(0.0),
                "lastCurrency" to SupportedCurrencies.normalizeCode(lastCurrency),
                "lastStoreName" to lastStoreName?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            if (isEdit) {
                docRef.update(base).await()
            } else {
                val createFields = base.toMutableMap().apply {
                    put("userId", uid)
                    put("matchCount", existingCreatedAtMatchCount.coerceAtLeast(0))
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createFields).await()
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (productId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$productId"
        return try {
            val uid = requireUserId()
            require(productId.isNotBlank()) { "Identifiant du produit invalide." }
            val docRef = productsCollection(uid).document(productId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
