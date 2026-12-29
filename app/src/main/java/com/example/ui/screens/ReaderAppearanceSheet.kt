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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.FooterDisplayMode
import com.example.data.local.PalmaButtonSettings
import com.example.data.local.ReaderCanvasTheme
import com.example.data.local.ReaderDisplaySettings
import com.example.data.local.ReaderFontChoice
import com.example.data.local.ReadingLayoutMode
import com.example.data.local.TapZonePreset
import com.example.ui.components.EInkCard
import com.example.ui.theme.LocalInkwellColors
import java.util.Locale
import kotlin.math.roundToInt

private val WarmthAmberColor = Color(0xFFD99A4E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderDisplaySheet(
    display: ReaderDisplaySettings,
    buttons: PalmaButtonSettings,
    isPdf: Boolean,
    onUpdateDisplay: ((ReaderDisplaySettings) -> ReaderDisplaySettings) -> Unit,
    onUpdateButtons: ((PalmaButtonSettings) -> PalmaButtonSettings) -> Unit,
    onTriggerRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val tabs = remember(isPdf) {
        if (isPdf) listOf("Themes & PDF", "More") else listOf("Themes", "Font", "Layout", "More")
    }
    var selectedTab by remember(isPdf) { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(
                            text = "Aa",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (isPdf) "PDF Display" else "Reading Settings",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                TextButton(
                    onClick = onTriggerRefresh,
                    modifier = Modifier.testTag("sheet_eink_refresh_btn")
                ) {
                    Text("REFRESH", color = inkColors.accentRibbon)
                }
            }

            // Live Typography & Theme Preview Strip (EPUB)
            if (!isPdf) {
                LiveTypographyPreviewCard(
                    display = display,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            // Kindle-style Tab Bar
            TabRow(
                selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("aa_tab_${label.lowercase().replace(" ", "_")}")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isPdf) {
                    when (selectedTab) {
                        0 -> ThemesAndPdfTab(
                            display = display,
                            isPdf = true,
                            onUpdateDisplay = onUpdateDisplay
                        )
                        else -> MoreReaderTab(
                            display = display,
                            buttons = buttons,
                            onUpdateDisplay = onUpdateDisplay,
                            onUpdateButtons = onUpdateButtons
                        )
                    }
                } else {
                    when (selectedTab) {
                        0 -> ThemesAndPdfTab(
                            display = display,
                            isPdf = false,
                            onUpdateDisplay = onUpdateDisplay
                        )
                        1 -> FontCustomizationTab(
                            display = display,
                            onUpdateDisplay = onUpdateDisplay
                        )
                        2 -> LayoutCustomizationTab(
                            display = display,
                            onUpdateDisplay = onUpdateDisplay
                        )
                        else -> MoreReaderTab(
                            display = display,
                            buttons = buttons,
                            onUpdateDisplay = onUpdateDisplay,
                            onUpdateButtons = onUpdateButtons
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun LiveTypographyPreviewCard(
    display: ReaderDisplaySettings,
    modifier: Modifier = Modifier
) {
    val theme = display.readerTheme
    val previewSizeSp = display.fontSizeSp.coerceIn(13f, 24f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, theme.border, RoundedCornerShape(6.dp))
            .background(theme.background)
    ) {
        Text(
            text = "Call me Ishmael. Some years ago—never mind how long precisely—having little or no money in my purse, I thought I would sail about a little.",
            fontFamily = display.fontChoice.toFontFamily(),
            fontWeight = display.toFontWeight(),
            fontSize = previewSizeSp.sp,
            lineHeight = (previewSizeSp * display.lineHeightMultiplier).sp,
            letterSpacing = display.letterSpacingSp.sp,
            textAlign = if (display.justifyText) TextAlign.Justify else TextAlign.Start,
            style = MaterialTheme.typography.bodyLarge.copy(
                textIndent = if (display.firstLineIndent) TextIndent(firstLine = (previewSizeSp * 1.3f).sp) else TextIndent.None
            ),
            color = theme.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = (display.horizontalMarginDp * 0.65f).coerceIn(10f, 28f).dp, vertical = 10.dp)
        )
        if (display.warmthOverlayAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(WarmthAmberColor.copy(alpha = display.warmthOverlayAlpha))
            )
        }
    }
}

@Composable
private fun ThemesAndPdfTab(
    display: ReaderDisplaySettings,
    isPdf: Boolean,
    onUpdateDisplay: ((ReaderDisplaySettings) -> ReaderDisplaySettings) -> Unit
) {
    val inkColors = LocalInkwellColors.current

    // 5 Kindle-style Page Color Swatches
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("PAGE COLOR THEME", style = MaterialTheme.typography.labelSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ReaderCanvasTheme.entries.forEach { theme ->
                val selected = display.readerTheme == theme
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onUpdateDisplay {
                                it.copy(
                                    readerTheme = theme,
                                    themeMode = theme.toAppThemeMode()
                                )
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("theme_swatch_${theme.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(theme.background)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) inkColors.accentRibbon else theme.border,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Aa",
                            color = theme.text,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = theme.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // 1-Tap Kindle Reading Presets (EPUB)
    if (!isPdf) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("QUICK PRESETS", style = MaterialTheme.typography.labelSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetTile(
                    title = "Compact",
                    subtitle = "16sp • Tight",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onUpdateDisplay {
                            it.copy(
                                fontChoice = ReaderFontChoice.LITERATA,
                                fontSizeSp = 16f,
                                fontWeightLevel = 1,
                                lineHeightMultiplier = 1.32f,
                                horizontalMarginDp = 12,
                                verticalMarginDp = 12,
                                paragraphSpacingDp = 8,
                                letterSpacingSp = 0f
                            )
                        }
                    }
                )
                PresetTile(
                    title = "Standard",
                    subtitle = "19sp • Book",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onUpdateDisplay {
                            it.copy(
                                readerTheme = ReaderCanvasTheme.PURE_PAPER,
                                themeMode = ReaderCanvasTheme.PURE_PAPER.toAppThemeMode(),
                                fontChoice = ReaderFontChoice.LITERATA,
                                fontSizeSp = 19f,
                                fontWeightLevel = 1,
                                lineHeightMultiplier = 1.55f,
                                horizontalMarginDp = 20,
                                verticalMarginDp = 18,
                                paragraphSpacingDp = 12,
                                letterSpacingSp = 0f,
                                warmthOverlayAlpha = 0f
                            )
                        }
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetTile(
                    title = "Large Print",
                    subtitle = "25sp • Bold",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onUpdateDisplay {
                            it.copy(
                                fontChoice = ReaderFontChoice.ATKINSON,
                                fontSizeSp = 25f,
                                fontWeightLevel = 2,
                                lineHeightMultiplier = 1.68f,
                                horizontalMarginDp = 16,
                                verticalMarginDp = 16,
                                paragraphSpacingDp = 14,
                                letterSpacingSp = 0.2f
                            )
                        }
                    }
                )
                PresetTile(
                    title = "Night Ink",
                    subtitle = "Dark • Warm",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onUpdateDisplay {
                            it.copy(
                                readerTheme = ReaderCanvasTheme.NIGHT_INK,
                                themeMode = ReaderCanvasTheme.NIGHT_INK.toAppThemeMode(),
                                fontSizeSp = 20f,
                                fontWeightLevel = 1,
                                lineHeightMultiplier = 1.6f,
                                warmthOverlayAlpha = 0.06f
                            )
                        }
                    }
                )
            }
        }
    }

    // Warmth / Amber Night Filter Slider
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Warmth Tint", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${(display.warmthOverlayAlpha / 0.35f * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium
                )
                if (display.warmthOverlayAlpha > 0.01f) {
                    TextButton(onClick = { onUpdateDisplay { it.copy(warmthOverlayAlpha = 0f) } }) {
                        Text("Off")
                    }
                }
            }
        }
        Slider(
            value = display.warmthOverlayAlpha,
            onValueChange = { v -> onUpdateDisplay { it.copy(warmthOverlayAlpha = v) } },
            valueRange = 0f..0.35f,
            modifier = Modifier.testTag("warmth_tint_slider")
        )
    }

    // PDF-specific tuning
    if (isPdf) {
        EInkCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Crop White Margins", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Trims borders to enlarge text on Palma's narrow display",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = display.pdfAutoCropMargins,
                        onCheckedChange = { v -> onUpdateDisplay { it.copy(pdfAutoCropMargins = v) } },
                        modifier = Modifier.testTag("pdf_autocrop_switch")
                    )
                }

                HorizontalDivider(color = inkColors.borderSubtle)

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("E-Ink Contrast Boost", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${(display.pdfContrastBoost * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Slider(
                        value = display.pdfContrastBoost,
                        onValueChange = { v -> onUpdateDisplay { it.copy(pdfContrastBoost = v) } },
                        valueRange = 0.95f..1.65f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Invert PDF in Night Theme", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = display.pdfInvertInDark,
                        onCheckedChange = { v -> onUpdateDisplay { it.copy(pdfInvertInDark = v) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, inkColors.borderSubtle),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FontCustomizationTab(
    display: ReaderDisplaySettings,
    onUpdateDisplay: ((ReaderDisplaySettings) -> ReaderDisplaySettings) -> Unit
) {
    val inkColors = LocalInkwellColors.current

    // 8 Literary Typefaces Grid
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("TYPEFACE (${ReaderFontChoice.entries.size} BUNDLED)", style = MaterialTheme.typography.labelSmall)
        ReaderFontChoice.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { font ->
                    val selected = display.fontChoice == font
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) inkColors.accentRibbon else inkColors.borderSubtle,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .background(
                                if (selected) MaterialTheme.colorScheme.surfaceVariant
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable { onUpdateDisplay { it.copy(fontChoice = font) } }
                            .padding(horizontal = 11.dp, vertical = 9.dp)
                            .testTag("font_choice_${font.name.lowercase()}")
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = font.displayName,
                                    fontFamily = font.toFontFamily(),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = inkColors.accentRibbon,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${font.category} • ${font.subtitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    // Font Size Slider + Fine 0.5sp Steppers
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Font Size", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        onUpdateDisplay { it.copy(fontSizeSp = (it.fontSizeSp - 0.5f).coerceAtLeast(12f)) }
                    },
                    modifier = Modifier.testTag("font_size_decrease")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease font size")
                }
                Text(
                    text = String.format(Locale.US, "%.1f sp", display.fontSizeSp),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                IconButton(
                    onClick = {
                        onUpdateDisplay { it.copy(fontSizeSp = (it.fontSizeSp + 0.5f).coerceAtMost(36f)) }
                    },
                    modifier = Modifier.testTag("font_size_increase")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase font size")
                }
            }
        }
        Slider(
            value = display.fontSizeSp,
            onValueChange = { v ->
                val snapped = (v * 2f).roundToInt() / 2f
                onUpdateDisplay { it.copy(fontSizeSp = snapped) }
            },
            valueRange = 12f..36f,
            modifier = Modifier.testTag("font_size_slider")
        )
    }

    // Kindle-style Boldness (0..4)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Boldness (Ink Weight)", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${display.fontWeightLevel} • ${display.weightLabel()}",
                style = MaterialTheme.typography.labelMedium,
                color = inkColors.accentRibbon
            )
        }
        Slider(
            value = display.fontWeightLevel.toFloat(),
            onValueChange = { v -> onUpdateDisplay { it.copy(fontWeightLevel = v.roundToInt()) } },
            valueRange = 0f..4f,
            steps = 3,
            modifier = Modifier.testTag("font_weight_slider")
        )
    }

    // Letter Spacing (Tracking)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Letter Spacing", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = String.format(Locale.US, "%+.2f sp", display.letterSpacingSp),
                    style = MaterialTheme.typography.labelMedium
                )
                if (kotlin.math.abs(display.letterSpacingSp) > 0.04f) {
                    TextButton(onClick = { onUpdateDisplay { it.copy(letterSpacingSp = 0f) } }) {
                        Text("Reset")
                    }
                }
            }
        }
        Slider(
            value = display.letterSpacingSp,
            onValueChange = { v ->
                val snapped = (v * 10f).roundToInt() / 10f
                onUpdateDisplay { it.copy(letterSpacingSp = snapped) }
            },
            valueRange = -0.5f..2.0f,
            modifier = Modifier.testTag("letter_spacing_slider")
        )
    }
}

@Composable
private fun LayoutCustomizationTab(
    display: ReaderDisplaySettings,
    onUpdateDisplay: ((ReaderDisplaySettings) -> ReaderDisplaySettings) -> Unit
) {
    val inkColors = LocalInkwellColors.current

    // Line Spacing + Quick Chips
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Line Spacing", style = MaterialTheme.typography.titleSmall)
            Text(
                String.format(Locale.US, "%.2fx", display.lineHeightMultiplier),
                style = MaterialTheme.typography.labelMedium
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1.25f to "Tight", 1.55f to "Medium", 1.85f to "Airy").forEach { (valMult, lbl) ->
                FilterChip(
                    selected = kotlin.math.abs(display.lineHeightMultiplier - valMult) < 0.05f,
                    onClick = { onUpdateDisplay { it.copy(lineHeightMultiplier = valMult) } },
                    label = { Text(lbl) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Slider(
            value = display.lineHeightMultiplier,
            onValueChange = { v -> onUpdateDisplay { it.copy(lineHeightMultiplier = v) } },
            valueRange = 1.1f..2.3f,
            modifier = Modifier.testTag("line_spacing_slider")
        )
    }

    // Side Margins + Quick Chips
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Side Margins", style = MaterialTheme.typography.titleSmall)
            Text("${display.horizontalMarginDp} dp", style = MaterialTheme.typography.labelMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(10 to "Narrow", 20 to "Balanced", 34 to "Wide").forEach { (dpVal, lbl) ->
                FilterChip(
                    selected = kotlin.math.abs(display.horizontalMarginDp - dpVal) <= 2,
                    onClick = { onUpdateDisplay { it.copy(horizontalMarginDp = dpVal) } },
                    label = { Text(lbl) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Slider(
            value = display.horizontalMarginDp.toFloat(),
            onValueChange = { v -> onUpdateDisplay { it.copy(horizontalMarginDp = v.roundToInt()) } },
            valueRange = 6f..48f,
            modifier = Modifier.testTag("horizontal_margin_slider")
        )
    }

    // Top & Bottom Margins
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Top & Bottom Margins", style = MaterialTheme.typography.titleSmall)
            Text("${display.verticalMarginDp} dp", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = display.verticalMarginDp.toFloat(),
            onValueChange = { v -> onUpdateDisplay { it.copy(verticalMarginDp = v.roundToInt()) } },
            valueRange = 8f..44f,
            modifier = Modifier.testTag("vertical_margin_slider")
        )
    }

    // Paragraph Spacing
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Paragraph Spacing", style = MaterialTheme.typography.titleSmall)
            Text("${display.paragraphSpacingDp} dp", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = display.paragraphSpacingDp.toFloat(),
            onValueChange = { v -> onUpdateDisplay { it.copy(paragraphSpacingDp = v.roundToInt()) } },
            valueRange = 4f..28f,
            modifier = Modifier.testTag("paragraph_spacing_slider")
        )
    }

    HorizontalDivider(color = inkColors.borderSubtle)

    // Alignment & First-Line Indent
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Text Alignment", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onUpdateDisplay { it.copy(justifyText = true) } },
                modifier = Modifier.testTag("align_justify_btn")
            ) {
                Icon(
                    Icons.Default.FormatAlignJustify,
                    contentDescription = "Justify text",
                    tint = if (display.justifyText) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { onUpdateDisplay { it.copy(justifyText = false) } },
                modifier = Modifier.testTag("align_left_btn")
            ) {
                Icon(
                    Icons.Default.FormatAlignLeft,
                    contentDescription = "Align left",
                    tint = if (!display.justifyText) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("First-Line Book Indent", style = MaterialTheme.typography.titleSmall)
            Text(
                "Classic printed novel indentation on paragraphs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = display.firstLineIndent,
            onCheckedChange = { v -> onUpdateDisplay { it.copy(firstLineIndent = v) } },
            modifier = Modifier.testTag("first_line_indent_switch")
        )
    }

    // Page Turn Mode
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("PAGE TURN STYLE", style = MaterialTheme.typography.labelSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReadingLayoutMode.entries.forEach { mode ->
                FilterChip(
                    selected = display.layoutMode == mode,
                    onClick = { onUpdateDisplay { it.copy(layoutMode = mode) } },
                    label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreReaderTab(
    display: ReaderDisplaySettings,
    buttons: PalmaButtonSettings,
    onUpdateDisplay: ((ReaderDisplaySettings) -> ReaderDisplaySettings) -> Unit,
    onUpdateButtons: ((PalmaButtonSettings) -> PalmaButtonSettings) -> Unit
) {
    val inkColors = LocalInkwellColors.current

    // Kindle Tap-Zone Visual Diagram + Selector
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("TAP NAVIGATION ZONES", style = MaterialTheme.typography.labelSmall)

        TapZonePreviewBanner(preset = buttons.tapZonePreset)

        TapZonePreset.entries.forEach { preset ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onUpdateButtons { it.copy(tapZonePreset = preset) } }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = buttons.tapZonePreset == preset,
                    onClick = { onUpdateButtons { it.copy(tapZonePreset = preset) } }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(preset.label, style = MaterialTheme.typography.titleSmall)
                    Text(
                        preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    HorizontalDivider(color = inkColors.borderSubtle)

    // Swipe Page Turns
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Swipe Left / Right to Turn Pages", style = MaterialTheme.typography.titleSmall)
            Text(
                "Turn pages with horizontal swipes in addition to taps and Palma buttons",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = display.swipeToTurnPages,
            onCheckedChange = { v -> onUpdateDisplay { it.copy(swipeToTurnPages = v) } },
            modifier = Modifier.testTag("swipe_page_turn_switch")
        )
    }

    HorizontalDivider(color = inkColors.borderSubtle)

    // Reading Footer Mode (Kindle bottom-left progress cycling)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("READING PROGRESS FOOTER", style = MaterialTheme.typography.labelSmall)
        Text(
            "Tip: Tap the footer while reading to cycle modes instantly, just like Kindle.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FooterDisplayMode.entries.forEach { mode ->
                FilterChip(
                    selected = display.footerMode == mode,
                    onClick = {
                        onUpdateDisplay {
                            it.copy(
                                footerMode = mode,
                                showStatusFooter = mode != FooterDisplayMode.HIDDEN
                            )
                        }
                    },
                    label = { Text(mode.label) }
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Show Clock in Footer", style = MaterialTheme.typography.titleSmall)
        Switch(
            checked = display.showClockInFooter,
            onCheckedChange = { v -> onUpdateDisplay { it.copy(showClockInFooter = v) } }
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Keep Screen Awake While Reading", style = MaterialTheme.typography.titleSmall)
        Switch(
            checked = display.keepScreenOn,
            onCheckedChange = { v -> onUpdateDisplay { it.copy(keepScreenOn = v) } }
        )
    }

    HorizontalDivider(color = inkColors.borderSubtle)

    // Auto E-Ink Full Refresh Frequency
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("AUTO E-INK FULL REFRESH (ANTI-GHOSTING)", style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Off", 3 to "3 pg", 5 to "5 pg", 8 to "8 pg", 15 to "15 pg").forEach { (count, label) ->
                FilterChip(
                    selected = display.autoFullRefreshEveryPages == count,
                    onClick = { onUpdateDisplay { it.copy(autoFullRefreshEveryPages = count) } },
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
private fun TapZonePreviewBanner(preset: TapZonePreset) {
    val inkColors = LocalInkwellColors.current
    val leftLabel = when (preset) {
        TapZonePreset.KINDLE -> "← PREV"
        TapZonePreset.RIGHT_HANDED -> "TOP: PREV\nBOT: NEXT"
        TapZonePreset.LEFT_HANDED -> "NEXT →"
        TapZonePreset.BUTTONS_ONLY -> "OFF"
    }
    val centerLabel = "MENU"
    val rightLabel = when (preset) {
        TapZonePreset.KINDLE -> "NEXT →"
        TapZonePreset.RIGHT_HANDED -> "NEXT →"
        TapZonePreset.LEFT_HANDED -> "TOP: PREV\nBOT: NEXT"
        TapZonePreset.BUTTONS_ONLY -> "OFF"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, inkColors.borderStrong, RoundedCornerShape(6.dp))
    ) {
        Box(
            modifier = Modifier
                .weight(0.3f)
                .height(56.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(56.dp)
                .background(inkColors.borderSubtle)
        )
        Box(
            modifier = Modifier
                .weight(0.4f)
                .height(56.dp)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = inkColors.accentRibbon,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(56.dp)
                .background(inkColors.borderSubtle)
        )
        Box(
            modifier = Modifier
                .weight(0.3f)
                .height(56.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
