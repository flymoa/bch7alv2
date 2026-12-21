package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOutUser
import com.example.data.Bch7alRepository
import com.example.data.DataUiState
import com.example.data.ImageCompressor
import com.example.data.Receipt
import com.example.data.observeIsOnline
import com.example.ui.components.Bch7alSecondaryButton
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SelectablePill
import com.example.ui.screens.AddAndScanScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.ReceiptDetailScreen
import com.example.ui.screens.ReceiptEditorScreen
import com.example.ui.screens.SpendingScreen
import com.example.ui.screens.TicketsScreen
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.Bch7alViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class Bch7alTab(
    val label: String,
    val iconUnselected: ImageVector,
    val iconSelected: ImageVector,
    val testTag: String,
) {
    TICKETS("Tickets", Icons.Outlined.ReceiptLong, Icons.Filled.ReceiptLong, "nav_tickets"),
    ADD("Ajouter", Icons.Outlined.AddCircleOutline, Icons.Filled.AddCircle, "nav_add"),
    CATALOG("Catalogue", Icons.Outlined.Inventory2, Icons.Filled.Inventory2, "nav_catalog"),
    SPENDING("Dépenses", Icons.Outlined.BarChart, Icons.Filled.BarChart, "nav_spending"),
}

@Composable
fun Bch7alRoot(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        // Key by uid so switching Google accounts disposes old Firestore listeners cleanly
        key(uid) {
            Bch7alAuthenticatedShell(
                uid = uid,
                displayName = user.displayName ?: "Compte Google",
                email = user.email ?: "",
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Bch7alAuthenticatedShell(
    uid: String,
    displayName: String,
    email: String,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = Bch7alTheme.colors
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: Bch7alViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                Bch7alViewModel(
                    uid = uid,
                    repository = Bch7alRepository(context.applicationContext),
                )
            }
        },
    )

    val receiptsState by viewModel.receiptsState.collectAsStateWithLifecycle()
    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val draftReceipt by viewModel.draftReceipt.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isOnline by remember(context) { observeIsOnline(context) }.collectAsStateWithLifecycle(initialValue = true)

    var currentTab by remember { mutableStateOf(Bch7alTab.TICKETS) }
    var openedReceiptId by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Zero-permission Photo Picker launcher
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            currentTab = Bch7alTab.ADD
            viewModel.compressReceiptImage(context, uri)
        }
    }

    // Zero-permission System Camera Intent launcher via FileProvider
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            currentTab = Bch7alTab.ADD
            viewModel.compressReceiptImage(context, uri)
        }
    }

    fun launchCameraCapture() {
        try {
            val file = ImageCompressor.createCameraCaptureFile(context)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            viewModel.showMessage("Impossible d'ouvrir l'appareil photo sur cet appareil.")
        }
    }

    fun launchGalleryPicker() {
        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // Resolve active receipt from live stream
    val openedReceipt: Receipt? = remember(openedReceiptId, receiptsState) {
        val list = (receiptsState as? DataUiState.Success)?.data ?: return@remember null
        list.firstOrNull { it.id == openedReceiptId }
    }

    val recentStores = remember(receiptsState) {
        val list = (receiptsState as? DataUiState.Success)?.data ?: emptyList()
        list.map { it.storeName }.distinct().take(8)
    }

    // Full-screen routes (Unified Editor or Receipt Detail)
    val activeDraft = draftReceipt
    if (activeDraft != null) {
        ReceiptEditorScreen(
            draft = activeDraft,
            catalogProducts = viewModel.currentProducts(),
            recentStores = recentStores,
            isSaving = isSaving,
            onUpdateDraft = { viewModel.updateDraft(it) },
            onSave = {
                viewModel.saveDraft(
                    onSaved = { newId ->
                        openedReceiptId = newId
                        currentTab = Bch7alTab.TICKETS
                    },
                    onError = { /* Error surfaced via snackbar */ },
                )
            },
            onDiscard = { viewModel.discardDraft() },
        )
        return
    }

    if (openedReceipt != null) {
        ReceiptDetailScreen(
            receipt = openedReceipt,
            onBack = { openedReceiptId = null },
            onEdit = { viewModel.startEditDraft(openedReceipt) },
            onDelete = {
                viewModel.deleteReceipt(openedReceipt) {
                    openedReceiptId = null
                }
            },
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = colors.background,
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.background(colors.background)) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = colors.background,
                            titleContentColor = colors.textPrimary,
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(Radii.inner),
                                    color = colors.primary,
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.DocumentScanner,
                                            contentDescription = stringResource(R.string.cd_app_logo),
                                            tint = colors.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "Bch7al",
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showAccountSheet = true },
                                modifier = Modifier.testTag("account_menu_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccountCircle,
                                    contentDescription = stringResource(R.string.cd_account_menu),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        },
                    )
                    OfflineBanner(visible = !isOnline)
                    HorizontalDivider(color = colors.border)
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column(modifier = Modifier.background(colors.surface)) {
                        HorizontalDivider(color = colors.border)
                        NavigationBar(
                            containerColor = colors.surface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            Bch7alTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.iconSelected else tab.iconUnselected,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            ),
                                            maxLines = 1,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.primary,
                                        selectedTextColor = colors.primary,
                                        unselectedIconColor = colors.textSecondary,
                                        unselectedTextColor = colors.textSecondary,
                                        indicatorColor = colors.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .let { if (useRail) it.windowInsetsPadding(WindowInsets.navigationBars) else it },
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = colors.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(Spacing.standard))
                        Bch7alTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.iconSelected else tab.iconUnselected,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.primary,
                                    selectedTextColor = colors.primary,
                                    unselectedIconColor = colors.textSecondary,
                                    unselectedTextColor = colors.textSecondary,
                                    indicatorColor = colors.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(colors.border),
                    )
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp),
                    ) {
                        when (currentTab) {
                            Bch7alTab.TICKETS -> TicketsScreen(
                                receiptsState = receiptsState,
                                onOpenReceipt = { receipt -> openedReceiptId = receipt.id },
                                onOpenAddSheet = { showAddSheet = true },
                                onStartManualEntry = { viewModel.startManualDraft() },
                            )
                            Bch7alTab.ADD -> AddAndScanScreen(
                                scanState = scanState,
                                isOnline = isOnline,
                                onTakePhoto = { launchCameraCapture() },
                                onPickImage = { launchGalleryPicker() },
                                onStartManual = { imgPath -> viewModel.startManualDraft(imgPath) },
                                onAnalyzeCompressed = { compressed ->
                                    viewModel.startReceiptScan(compressed) {
                                        // Draft ready -> Root swaps automatically to ReceiptEditorScreen
                                    }
                                },
                                onCancelAnalysis = { viewModel.cancelScan() },
                                onResetScan = { viewModel.resetScan(deleteTempFile = true) },
                            )
                            Bch7alTab.CATALOG -> CatalogScreen(
                                productsState = productsState,
                                onSaveProduct = { id, name, cat, unit, price, curr, store, aliases, onDone, onErr ->
                                    viewModel.upsertProduct(
                                        productId = id,
                                        frenchName = name,
                                        category = cat,
                                        defaultUnit = unit,
                                        lastPrice = price,
                                        lastCurrency = curr,
                                        lastStoreName = store,
                                        displayAliases = aliases,
                                        onSuccess = onDone,
                                        onError = onErr,
                                    )
                                },
                                onDeleteProduct = { id, onDone ->
                                    viewModel.deleteProduct(id, onDone)
                                },
                            )
                            Bch7alTab.SPENDING -> SpendingScreen(
                                receiptsState = receiptsState,
                                onOpenAddSheet = { showAddSheet = true },
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom sheet for quick Add choice
    if (showAddSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = Radii.sheet, topEnd = Radii.sheet),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.group)
                    .padding(bottom = Spacing.section),
                verticalArrangement = Arrangement.spacedBy(Spacing.tight),
            ) {
                Text(
                    text = "Ajouter un ticket",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(Spacing.fine))
                SheetActionItem(
                    icon = Icons.Outlined.PhotoCamera,
                    title = "Prendre une photo",
                    subtitle = "Ouvre l'appareil photo et compresse automatiquement",
                    onClick = {
                        showAddSheet = false
                        launchCameraCapture()
                    },
                )
                SheetActionItem(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = "Importer depuis la galerie",
                    subtitle = "Sélectionne une photo de ticket existante",
                    onClick = {
                        showAddSheet = false
                        launchGalleryPicker()
                    },
                )
                SheetActionItem(
                    icon = Icons.Outlined.EditNote,
                    title = "Saisir manuellement",
                    subtitle = "Avec autocomplétion depuis votre catalogue",
                    onClick = {
                        showAddSheet = false
                        viewModel.startManualDraft()
                    },
                )
            }
        }
    }

    // Account & Appearance bottom sheet
    if (showAccountSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = Radii.sheet, topEnd = Radii.sheet),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.group)
                    .padding(bottom = Spacing.section),
                verticalArrangement = Arrangement.spacedBy(Spacing.standard),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = displayName.firstOrNull()?.uppercase() ?: "B",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onPrimaryContainer,
                        )
                    }
                    Column {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        if (email.isNotBlank()) {
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border)

                Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                    Text(
                        text = "Apparence",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                        ThemeMode.entries.forEach { mode ->
                            SelectablePill(
                                label = mode.labelFr,
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border)

                Bch7alSecondaryButton(
                    label = "Se déconnecter",
                    leadingIcon = Icons.Outlined.Logout,
                    isDestructive = true,
                    onClick = {
                        showAccountSheet = false
                        signOutUser(credentialManager, scope) {}
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "sign_out_button",
                )
            }
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    Surface(
        shape = RoundedCornerShape(Radii.control),
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.standard),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(24.dp),
            )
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
        }
    }
}
