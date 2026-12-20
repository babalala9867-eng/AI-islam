package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

data class KeyedOption(val key: String, val label: String)

val EMBLEM_ICON_OPTIONS: List<KeyedOption> = listOf(
    KeyedOption("rosette", "Rosette"),
    KeyedOption("crescent", "Crescent"),
    KeyedOption("book", "Book"),
    KeyedOption("mosque", "Mosque"),
    KeyedOption("spark", "Star")
)

val THEME_PRESET_OPTIONS: List<KeyedOption> = listOf(
    KeyedOption("emerald_gold", "Emerald & Gold"),
    KeyedOption("royal_navy", "Royal Navy"),
    KeyedOption("desert_amber", "Desert Amber"),
    KeyedOption("slate_teal", "Slate Teal"),
    KeyedOption("burgundy_gold", "Burgundy & Gold")
)

val LIBRARY_ICON_OPTIONS: List<KeyedOption> = listOf(
    KeyedOption("book", "Book"),
    KeyedOption("quran", "Quran"),
    KeyedOption("hadith", "Hadith"),
    KeyedOption("fiqh", "Fiqh"),
    KeyedOption("star", "Aqeedah"),
    KeyedOption("history", "History"),
    KeyedOption("dua", "Duas"),
    KeyedOption("arabic", "Arabic")
)

fun emblemIconForKey(key: String): ImageVector = when (key) {
    "crescent" -> Icons.Outlined.Bedtime
    "book" -> Icons.AutoMirrored.Outlined.MenuBook
    "mosque" -> Icons.Outlined.Mosque
    "spark" -> Icons.Outlined.AutoAwesome
    else -> Icons.Outlined.AutoStories
}

fun libraryIconForKey(key: String): ImageVector = when (key) {
    "quran" -> Icons.AutoMirrored.Outlined.MenuBook
    "hadith" -> Icons.Outlined.AutoStories
    "fiqh" -> Icons.Outlined.Balance
    "star" -> Icons.Outlined.Shield
    "history" -> Icons.Outlined.HistoryEdu
    "dua" -> Icons.Outlined.FavoriteBorder
    "arabic" -> Icons.Outlined.Translate
    else -> Icons.Outlined.MenuBook
}

@Composable
fun AppEmblem(
    iconKey: String,
    size: Dp,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    borderWidth: Dp = 1.dp
) {
    if (iconKey == "rosette") {
        Image(
            painter = painterResource(id = R.drawable.img_shamela_emblem_1797789308811),
            contentDescription = contentDescription,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(borderWidth, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f), CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary
                        )
                    )
                )
                .border(borderWidth, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = emblemIconForKey(iconKey),
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxSize(0.54f)
            )
        }
    }
}
