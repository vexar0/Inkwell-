package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ZLibrarySettings
import com.example.ui.components.BookCoverThumbnail
import com.example.ui.components.EInkCard
import com.example.ui.components.FormatBadge
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.BookDetailModalState
import kotlin.math.roundToInt

/**
 * Editorial Book Detail Bottom Sheet combining Z-Library EAPI edition specifics
 * with Open Library high-res covers, synopses, and subject tags.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailSheet(
    detail: BookDetailModalState,
    isSignedIn: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onDownload: () -> Unit,
    onOpenInReader: () -> Unit,
    onSearchOnZLibrary: (String) -> Unit,
    onRequestSignIn: () -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val book = detail.book
    val enriched = detail.enrichment

    val bestCover = enriched?.coverLargeUrl ?: enriched?.coverMediumUrl ?: book.coverUrl
    val bestSynopsis = book.description?.takeIf { it.length >= 40 }
        ?: enriched?.description
        ?: book.description
    val bestYear = book.year ?: enriched?.firstPublishYear ?: "—"
    val bestPages = book.pages ?: enriched?.pageCount?.toString() ?: "—"
    val bestIsbn = book.isbn ?: enriched?.matchedIsbn

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("book_detail_sheet")
        ) {
            // Top Jacket + Title Hero
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                BookCoverThumbnail(
                    title = book.title,
                    author = book.author,
                    format = book.normalizedFormat,
                    coverModel = bestCover,
                    width = 96.dp,
                    height = 142.dp
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FormatBadge(
                            format = if (book.isPreviewOnly) "PREVIEW" else book.normalizedFormat,
                            accent = !book.isPreviewOnly
                        )
                        if (enriched != null) {
                            Text(
                                text = "OPEN LIBRARY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    book.publisher?.let { pub ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = pub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 4-Column Architectural Stat Strip
            EInkCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatCell("FORMAT", book.normalizedFormat.uppercase())
                    StatCell("SIZE", book.filesizeString ?: "—")
                    StatCell("PAGES", bestPages)
                    StatCell("YEAR", bestYear)
                }
            }

            // Open Library Subject Tags
            if (!enriched?.subjects.isNullOrEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    enriched!!.subjects.forEach { subject ->
                        Box(
                            modifier = Modifier
                                .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(3.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = subject,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = inkColors.borderSubtle)
            Spacer(Modifier.height(12.dp))

            // Synopsis / Description
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ABOUT THIS EDITION",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon
                )
                if (detail.isLoadingDetails) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = bestSynopsis?.take(900)
                    ?: if (detail.isLoadingDetails) "Fetching synopsis from Z-Library & Open Library…"
                    else "No editorial synopsis available for this edition.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!bestIsbn.isNullOrBlank() || !book.language.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                val metaLine = listOfNotNull(
                    bestIsbn?.let { "ISBN $it" },
                    book.language?.replaceFirstChar { it.uppercase() }
                ).joinToString("  •  ")
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(18.dp))

            // Primary Action CTA
            when {
                downloadProgress != null -> {
                    val pct = (downloadProgress * 100).roundToInt()
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = inkColors.accentRibbon,
                        trackColor = inkColors.borderSubtle
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Streaming ${book.normalizedFormat.uppercase()} from Z-Library… $pct%",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                isDownloaded -> {
                    Button(
                        onClick = onOpenInReader,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detail_open_reader_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in Reader")
                    }
                }
                book.isPreviewOnly && !isSignedIn -> {
                    Button(
                        onClick = onRequestSignIn,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detail_signin_to_download_button")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign In to Z-Library to Download")
                    }
                }
                book.isPreviewOnly && isSignedIn -> {
                    Button(
                        onClick = { onSearchOnZLibrary(book.title) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text("Find Downloadable Edition on Z-Library")
                    }
                }
                else -> {
                    Button(
                        onClick = onDownload,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detail_download_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download ${book.normalizedFormat.uppercase()} to Palma")
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Dual-mode Z-Library EAPI Sign-In Sheet supporting Email + Password login
 * and Manual Token paste (remix_userid & remix_userkey).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZLibraryAuthSheet(
    currentSettings: ZLibrarySettings,
    isBusy: Boolean,
    errorMessage: String?,
    onEmailSignIn: (domain: String, email: String, password: String) -> Unit,
    onManualTokenSignIn: (domain: String, userId: String, userKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    var authTab by remember { mutableIntStateOf(0) }
    var domain by remember { mutableStateOf(currentSettings.domainUrl) }
    var email by remember { mutableStateOf(currentSettings.accountEmail) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var manualUserId by remember { mutableStateOf(currentSettings.remixUserId) }
    var manualUserKey by remember { mutableStateOf(currentSettings.remixUserKey) }
    var showUserKey by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("zlibrary_auth_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "DIRECT Z-LIBRARY EAPI",
                style = MaterialTheme.typography.labelSmall,
                color = inkColors.accentRibbon
            )
            Text(
                text = "Connect Your Z-Library Account",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Inkwell speaks directly to Z-Library's mobile JSON API—no external server needed. Your password is never saved; only session tokens are stored locally.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Domain input + quick mirror presets
            OutlinedTextField(
                value = domain,
                onValueChange = { domain = it },
                label = { Text("Z-Library Domain") },
                placeholder = { Text("https://z-library.sk") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_domain_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("https://z-library.sk", "https://z-lib.gd", "https://1lib.sk").forEach { preset ->
                    FilterChip(
                        selected = domain.trim().equals(preset, ignoreCase = true),
                        onClick = { domain = preset },
                        label = { Text(preset.removePrefix("https://")) }
                    )
                }
            }

            TabRow(
                selectedTabIndex = authTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = authTab == 0,
                    onClick = { authTab = 0 },
                    text = { Text("Email Login") },
                    modifier = Modifier.testTag("auth_tab_email")
                )
                Tab(
                    selected = authTab == 1,
                    onClick = { authTab = 1 },
                    text = { Text("Manual Tokens") },
                    modifier = Modifier.testTag("auth_tab_tokens")
                )
            }

            if (authTab == 0) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Account Email") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_email_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_password_input")
                )
            } else {
                OutlinedTextField(
                    value = manualUserId,
                    onValueChange = { manualUserId = it },
                    label = { Text("remix_userid") },
                    placeholder = { Text("Numeric user ID from browser cookie") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_userid_input")
                )
                OutlinedTextField(
                    value = manualUserKey,
                    onValueChange = { manualUserKey = it },
                    label = { Text("remix_userkey") },
                    placeholder = { Text("Session key from browser cookie") },
                    singleLine = true,
                    visualTransformation = if (showUserKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showUserKey = !showUserKey }) {
                            Icon(
                                imageVector = if (showUserKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle token visibility"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_userkey_input")
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, inkColors.accentRibbon, RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(4.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = inkColors.accentRibbon
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, inkColors.borderSubtle),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (authTab == 0) {
                            val pw = password
                            password = ""
                            onEmailSignIn(domain, email, pw)
                        } else {
                            onManualTokenSignIn(domain, manualUserId, manualUserKey)
                        }
                    },
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("auth_submit_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = if (authTab == 0) Icons.Default.Lock else Icons.Default.Key,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (authTab == 0) "Sign In" else "Verify & Save")
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
        }
    }
}
