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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homa.sms.ui.theme.HomaAvatarColors
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Contact photo with a monogram fallback. The circle clip is symmetric, so it
 * stays correct in RTL layouts.
 *
 * Always shown next to the sender's name, so the avatar is decorative: without
 * [clearAndSetSemantics] TalkBack reads the monogram letter as a stray word
 * before the name.
 */
@Composable
fun ContactAvatar(
    address: String,
    label: String,
    size: Dp = 44.dp,
) {
    val context = LocalContext.current
    // Re-read the photo when contacts change, so a contact added while the app
    // is open gets its picture without a restart. The revision is collected
    // once by the app shell instead of once per avatar.
    val contactsVersion = rememberContactsVersion()
    var photo by remember(address) {
        mutableStateOf(ContactUtils.cachedPhoto(address)?.asImageBitmap())
    }

    LaunchedEffect(address, contactsVersion) {
        // Defer loading uncached photos until scrolling is idle (150ms debounce)
        if (photo == null) delay(150)
        val bitmap = withContext(Dispatchers.IO) {
            ContactUtils.photo(context, address)?.asImageBitmap()
        }
        photo = bitmap
    }

    val image = photo
    // Both depend only on the label, which stays stable across recompositions.
    val fallbackColor = remember(label) {
        HomaAvatarColors[(label.hashCode() and Int.MAX_VALUE) % HomaAvatarColors.size]
    }
    val initials = remember(label) { AvatarInitials.of(label) }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clearAndSetSemantics { },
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
                    initials,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
