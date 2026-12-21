package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.attemptSilentGoogleSignIn
import com.example.auth.launchGoogleSignIn
import com.example.ui.components.Bch7alPrimaryButton
import com.example.ui.theme.Bch7alTheme
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
) {
    val colors = Bch7alTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Connexion, 1 = Inscription
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Attempt silent Google auto sign-in once on startup
    LaunchedEffect(Unit) {
        attemptSilentGoogleSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Keep interactive button visible */ },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.group, vertical = Spacing.group),
            horizontalAlignment = Alignment.Start,
        ) {
            // Minimal brand header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
            ) {
                Surface(
                    shape = RoundedCornerShape(Radii.inner),
                    color = colors.primary,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.DocumentScanner,
                            contentDescription = stringResource(R.string.cd_app_logo),
                            tint = colors.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = "Bch7al",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
            }

            Spacer(Modifier.height(Spacing.group))

            // Compact Connexion / Inscription switch (Google handles both in one tap)
            Surface(
                shape = RoundedCornerShape(Radii.control),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(Spacing.fine),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.fine),
                ) {
                    listOf("Connexion", "Inscription").forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(Radii.inner))
                                .background(if (active) colors.surface else colors.elevatedSurface)
                                .clickable {
                                    selectedTab = idx
                                    errorMessage = null
                                }
                                .testTag(if (idx == 0) "auth_tab_signin" else "auth_tab_signup"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                ),
                                color = if (active) colors.textPrimary else colors.textSecondary,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.standard))

            // Compact editorial illustration matching Connexion / Inscription
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                label = "auth_art_switch",
            ) { tab ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(
                            id = if (tab == 0) R.drawable.img_auth_signin else R.drawable.img_auth_signup,
                        ),
                        contentDescription = stringResource(
                            if (tab == 0) R.string.cd_auth_signin_art else R.string.cd_auth_signup_art,
                        ),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(Radii.panel))
                            .border(1.dp, colors.border, RoundedCornerShape(Radii.panel)),
                    )
                    Spacer(Modifier.height(Spacing.group))
                    Text(
                        text = if (tab == 0) {
                            "Retrouvez vos tickets et vos prix"
                        } else {
                            "Créez votre carnet de courses intelligent"
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(Spacing.tight))
                    Text(
                        text = if (tab == 0) {
                            "Vos tickets, alias arabes/français et statistiques sont synchronisés en toute sécurité sur votre compte Google."
                        } else {
                            "Une seule connexion Google crée automatiquement votre espace personnel privé pour scanner vos tickets et bâtir votre catalogue."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(Spacing.group))

            // Quiet, factual capability list
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AuthCapabilityRow(
                    icon = Icons.Outlined.AutoAwesome,
                    text = "Extraction prix, unités et timbre fiscal via Gemini gratuit (45 s max)",
                )
                AuthCapabilityRow(
                    icon = Icons.Outlined.Translate,
                    text = "Traduction des libellés arabes vers des noms de produits français",
                )
                AuthCapabilityRow(
                    icon = Icons.Outlined.BookmarkAdded,
                    text = "Catalogue Firestore local + saisie manuelle disponible hors ligne",
                )
            }

            Spacer(Modifier.height(Spacing.group))

            if (!errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radii.control))
                        .background(colors.errorContainer)
                        .border(1.dp, colors.error.copy(alpha = 0.4f), RoundedCornerShape(Radii.control))
                        .padding(Spacing.standard),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.error,
                    )
                }
                Spacer(Modifier.height(Spacing.standard))
            }

            Bch7alPrimaryButton(
                label = "Continuer avec Google",
                leadingIcon = Icons.Outlined.Login,
                isLoading = isLoading,
                onClick = {
                    errorMessage = null
                    isLoading = true
                    launchGoogleSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        onAuthCancelled = {
                            isLoading = false
                        },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "google_sign_in_button",
            )

            Spacer(Modifier.height(Spacing.tight))
            Text(
                text = "Les photos de tickets restent compressées et enregistrées uniquement sur votre appareil.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun AuthCapabilityRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    val colors = Bch7alTheme.colors
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
        )
    }
}
