package com.homa.sms.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homa.sms.ui.theme.HomaAvatarColors
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Contact photo with a monogram fallback. The circle clip is symmetric, so it
 * stays correct in RTL layouts.
 */
@Composable
fun ContactAvatar(
    address: String,
    label: String,
    size: Dp = 44.dp,
    loadPhoto: Boolean = true,
) {
    val context = LocalContext.current
    val cached = remember(address) { ContactUtils.cachedPhoto(address)?.asImageBitmap() }
    val photo by produceState<ImageBitmap?>(initialValue = cached, address, loadPhoto) {
        if (!loadPhoto) return@produceState
        value = withContext(Dispatchers.IO) {
            ContactUtils.photo(context, address)?.asImageBitmap()
        }
    }
    val image = photo
    val fallbackColor = HomaAvatarColors[
        (label.hashCode() and Int.MAX_VALUE) % HomaAvatarColors.size
    ]

    Box(
        modifier = Modifier.size(size).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(fallbackColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    AvatarInitials.of(label),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
