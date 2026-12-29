package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.UserProfileEntity
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.theme.NewsreaderFontFamily

data class ProfileEmblemSpec(
    val label: String,
    val icon: ImageVector
)

data class ProfileToneSpec(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    val ribbonColor: Color
)

/**
 * 8 literary bookplate emblems for Inkwell multi-user profiles.
 * Note: Uses standard Material Extended icons guaranteed to exist in material-icons-extended.
 */
val ProfileEmblems: List<ProfileEmblemSpec> = listOf(
    ProfileEmblemSpec("Book", Icons.AutoMirrored.Filled.MenuBook),
    ProfileEmblemSpec("Compass", Icons.Default.Explore),
    ProfileEmblemSpec("Crescent", Icons.Default.NightsStay),
    ProfileEmblemSpec("Sun", Icons.Default.LightMode),
    ProfileEmblemSpec("Prism", Icons.Default.Diamond),
    ProfileEmblemSpec("Leaf", Icons.Default.Eco),
    ProfileEmblemSpec("Spark", Icons.Default.AutoAwesome),
    ProfileEmblemSpec("Quill", Icons.Default.Edit)
)

/**
 * 6 E-Ink-friendly high-contrast bookplate tones (sharp on both Carta monochrome & Kaleido color).
 */
val ProfileTones: List<ProfileToneSpec> = listOf(
    ProfileToneSpec("Ink", Color(0xFF141414), Color(0xFFFAFAFA), Color(0xFFB71C1C)),
    ProfileToneSpec("Oxblood", Color(0xFF7B1B1B), Color(0xFFFDF8F5), Color(0xFF141414)),
    ProfileToneSpec("Forest", Color(0xFF1E4631), Color(0xFFF5FAF6), Color(0xFF141414)),
    ProfileToneSpec("Navy", Color(0xFF1B3556), Color(0xFFF5F8FC), Color(0xFF9C2B1E)),
    ProfileToneSpec("Sepia", Color(0xFF6B4C2A), Color(0xFFFBF7EE), Color(0xFF2B2118)),
    ProfileToneSpec("Slate", Color(0xFF3E4852), Color(0xFFF6F8FA), Color(0xFFB71C1C))
)

fun resolveEmblem(index: Int): ProfileEmblemSpec =
    ProfileEmblems[index.coerceIn(0, ProfileEmblems.lastIndex)]

fun resolveTone(index: Int): ProfileToneSpec =
    ProfileTones[index.coerceIn(0, ProfileTones.lastIndex)]

/**
 * Square Netflix-style bookplate avatar tile rendered in Inkwell's crisp E-Ink editorial style.
 */
@Composable
fun ProfileAvatarTile(
    name: String,
    iconIndex: Int,
    colorIndex: Int,
    size: Dp,
    isLocked: Boolean = false,
    isEditOverlayVisible: Boolean = false,
    isActiveHighlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    val emblem = resolveEmblem(iconIndex)
    val tone = resolveTone(colorIndex)
    val shape = RoundedCornerShape(if (size >= 72.dp) 10.dp else 6.dp)
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "R"

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tone.containerColor)
            .border(
                width = if (isActiveHighlight) 2.5.dp else 1.5.dp,
                color = if (isActiveHighlight) inkColors.accentRibbon else inkColors.borderStrong,
                shape = shape
            )
    ) {
        // Subtle inner fine-press frame line on larger tiles
        if (size >= 64.dp) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .border(
                        width = 1.dp,
                        color = tone.contentColor.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(6.dp)
                    )
            )
            // Corner monogram watermark
            Text(
                text = initial,
                fontFamily = NewsreaderFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall,
                color = tone.contentColor.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 8.dp)
            )
        }

        // Centered literary emblem
        Icon(
            imageVector = emblem.icon,
            contentDescription = null,
            tint = tone.contentColor,
            modifier = Modifier
                .align(Alignment.Center)
                .size(size * 0.44f)
        )

        // PIN Lock Badge (bottom-right)
        if (isLocked && !isEditOverlayVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(if (size >= 64.dp) 8.dp else 3.dp)
                    .size(if (size >= 64.dp) 24.dp else 14.dp)
                    .clip(CircleShape)
                    .background(tone.contentColor)
                    .border(1.dp, tone.containerColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "PIN protected profile",
                    tint = tone.containerColor,
                    modifier = Modifier.size(if (size >= 64.dp) 13.dp else 9.dp)
                )
            }
        }

        // Netflix-style Edit Overlay when in Manage Profiles mode
        if (isEditOverlayVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (size >= 72.dp) 44.dp else 28.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.5.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit profile",
                        tint = Color.Black,
                        modifier = Modifier.size(if (size >= 72.dp) 22.dp else 14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact 48.dp-tall tactile header switcher pill for LibraryScreen & NavigationRail.
 */
@Composable
fun ProfileHeaderChip(
    profile: UserProfileEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, inkColors.borderStrong),
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("profile_switcher_chip")
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            ProfileAvatarTile(
                name = profile.name,
                iconIndex = profile.avatarIconIndex,
                colorIndex = profile.avatarColorIndex,
                size = 28.dp,
                isLocked = profile.isPinLocked
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = profile.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Switch reader profile",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
