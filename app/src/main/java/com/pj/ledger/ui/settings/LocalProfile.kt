package com.pj.ledger.ui.settings

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.preferences.DisplaySettings
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keep only a small, re-encoded portrait, without the original URI or image metadata. */
internal suspend fun profileThumbnail(resolver: ContentResolver, uri: Uri): String = withContext(Dispatchers.IO) {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        val width = info.size.width
        val height = info.size.height
        val side = minOf(width, height)
        require(side > 0 && maxOf(width, height).toLong() <= side * 12L)
        val scale = minOf(1.0, 256.0 / side)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSize((width * scale).toInt(), (height * scale).toInt())
    }
    val side = minOf(bitmap.width, bitmap.height)
    val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    val bytes = ByteArrayOutputStream()
    check(square.compress(Bitmap.CompressFormat.JPEG, 90, bytes))
    Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
}

@Composable
internal fun ProfileHeader(settings: DisplaySettings, edit: () -> Unit) {
    if (settings.hidden) return
    val image by produceState<Bitmap?>(null, settings.photo) {
        value = null
        value = settings.photo?.let {
            withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = Base64.decode(it, Base64.NO_WRAP)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
        }
    }
    val name = settings.displayName
    val initials = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
    Card(onClick = edit, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(Modifier.size(60.dp), shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary) {
                Box(contentAlignment = Alignment.Center) {
                    val photo = image
                    if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop)
                    else Text(initials.ifBlank { "PJ" }, style = MaterialTheme.typography.titleLarge)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(name.ifBlank { "My profile" }, style = MaterialTheme.typography.titleLarge)
                Text("Local profile", style = MaterialTheme.typography.bodySmall)
            }
            Text("Edit", style = MaterialTheme.typography.labelLarge)
        }
    }
}
