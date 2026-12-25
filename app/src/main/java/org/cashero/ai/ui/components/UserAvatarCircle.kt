package org.cashero.ai.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.cashero.ai.ui.theme.CasheroTheme

@Composable
fun UserAvatarCircle(
    bitmap: Bitmap?,
    displayName: String,
    isGuest: Boolean,
    size: Dp = 40.dp,
    showBorder: Boolean = false,
    contentDescription: String = "Profile photo",
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val initials = remember(displayName, isGuest) {
        if (isGuest) "" else {
            displayName
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .take(2)
        }
    }

    Surface(
        shape = CircleShape,
        color = c.cardHigh,
        border = if (showBorder || c.isHighContrast) BorderStroke(1.dp, c.borderStrong) else null,
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (initials.isNotEmpty()) {
                Text(
                    text = initials,
                    style = if (size >= 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = c.accent,
                )
            } else {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = contentDescription,
                    tint = c.accent,
                    modifier = Modifier.size(size * 0.5f),
                )
            }
        }
    }
}
