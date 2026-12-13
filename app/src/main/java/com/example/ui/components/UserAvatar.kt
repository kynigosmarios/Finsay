package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.Emerald700
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object AvatarImageBitmapCache {
    private const val MAX_ENTRIES = 8
    private val cache = object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    @Synchronized
    fun get(key: String): ImageBitmap? = cache[key]

    @Synchronized
    fun put(key: String, bitmap: ImageBitmap) {
        cache[key] = bitmap
    }
}

private fun decodeDownsampledBase64Avatar(dataUri: String, maxDimensionPx: Int = 256): ImageBitmap? {
    return try {
        val base64Data = dataUri.substringAfter("base64,")
        val decodedBytes = Base64.decode(base64Data, Base64.DEFAULT)
        if (decodedBytes.isEmpty()) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size, boundsOpts)

        var sampleSize = 1
        val outW = boundsOpts.outWidth
        val outH = boundsOpts.outHeight
        if (outW > maxDimensionPx || outH > maxDimensionPx) {
            val halfW = outW / 2
            val halfH = outH / 2
            while ((halfW / sampleSize) >= maxDimensionPx && (halfH / sampleSize) >= maxDimensionPx) {
                sampleSize *= 2
            }
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size, decodeOpts)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

@Composable
fun UserAvatar(
    photoUrl: String?,
    displayName: String?,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Emerald700,
    textColor: Color = Color.White,
    fontSize: TextUnit = 16.sp
) {
    val trimmedPhoto = photoUrl?.trim().orEmpty()
    val isDataImage = trimmedPhoto.startsWith("data:image")

    val decodedImageBitmap by produceState<ImageBitmap?>(
        initialValue = if (isDataImage) AvatarImageBitmapCache.get(trimmedPhoto) else null,
        key1 = trimmedPhoto
    ) {
        if (!isDataImage) {
            value = null
            return@produceState
        }
        val cached = AvatarImageBitmapCache.get(trimmedPhoto)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val decoded = withContext(Dispatchers.Default) {
            decodeDownsampledBase64Avatar(trimmedPhoto)
        }
        if (decoded != null) {
            AvatarImageBitmapCache.put(trimmedPhoto, decoded)
        }
        value = decoded
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        when {
            decodedImageBitmap != null -> {
                Image(
                    bitmap = decodedImageBitmap!!,
                    contentDescription = displayName ?: "Avatar",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            trimmedPhoto.startsWith("http://") || trimmedPhoto.startsWith("https://") -> {
                AsyncImage(
                    model = trimmedPhoto,
                    contentDescription = displayName ?: "Avatar",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                val initial = displayName?.trim()?.firstOrNull()?.uppercase() ?: "O"
                Text(
                    text = initial,
                    color = textColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = fontSize
                )
            }
        }
    }
}
