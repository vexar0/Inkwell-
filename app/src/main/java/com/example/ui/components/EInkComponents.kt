package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.theme.NewsreaderFontFamily
import kotlinx.coroutines.delay
import java.io.File

/**
 * High-contrast, zero-elevation E-Ink card using crisp 1.dp hairline borders
 * to prevent muddy gray dithering on Carta / Kaleido displays.
 */
@Composable
fun EInkCard(
    modifier: Modifier = Modifier,
    strongBorder: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(
            width = if (strongBorder) 1.5.dp else 1.dp,
            color = if (strongBorder) inkColors.borderStrong else inkColors.borderSubtle
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        content = content
    )
}

@Composable
fun FormatBadge(
    format: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    val inkColors = LocalInkwellColors.current
    val bg = if (accent) inkColors.accentRibbon else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (accent) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (accent) inkColors.accentRibbon else inkColors.borderSubtle,
                shape = RoundedCornerShape(3.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = format.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Renders either a real extracted/remote book cover via Coil AsyncImage or a fine-press
 * Swiss typographic book jacket when no artwork is embedded.
 */
@Composable
fun BookCoverThumbnail(
    title: String,
    author: String,
    format: String,
    coverModel: Any?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    val hasValidLocalFile = coverModel is String && coverModel.startsWith("/") && File(coverModel).exists()
    val hasRemoteUrl = coverModel is String && coverModel.startsWith("http")
    val resolvedModel = when {
        hasValidLocalFile -> File(coverModel as String)
        hasRemoteUrl -> coverModel
        else -> null
    }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
    ) {
        if (resolvedModel != null) {
            AsyncImage(
                model = resolvedModel,
                contentDescription = "$title cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Fine-Press Typographic Book Jacket
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(3.dp)
                            .background(inkColors.accentRibbon)
                    )
                    Text(
                        text = format.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = title,
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (width >= 80.dp) 12.sp else 10.sp,
                    lineHeight = if (width >= 80.dp) 14.sp else 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = author,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Crisp black-to-white full-frame refresh pulse designed to clear residual ghosting
 * on Boox Palma 2 Pro Carta / Kaleido E-Ink panels when triggered manually or every N pages.
 */
@Composable
fun EInkFullRefreshOverlay(
    triggerToken: Int,
    onCompleted: () -> Unit = {}
) {
    var phase by remember { mutableIntStateOf(0) }

    LaunchedEffect(triggerToken) {
        if (triggerToken > 0) {
            phase = 1 // Black frame
            delay(85)
            phase = 2 // White frame
            delay(75)
            phase = 0
            onCompleted()
        }
    }

    if (phase != 0) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (phase == 1) Color.Black else Color.White)
        )
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format("%.1f MB", mb)
        kb >= 1.0 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}
