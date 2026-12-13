package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.finsayColors

/**
 * Resolves the contrast-safe dynamic brand tint for the Finsay wordmark and house-with-infinity emblem.
 * - On colored brand/gradient surfaces ([onBrandSurface] = true): uses crisp White for maximum contrast.
 * - On dark neutral surfaces: lifts very dark saturated brand colors gently toward white so they remain legible.
 * - On light neutral surfaces: uses the active theme's [brandColor] directly.
 */
fun resolveFinsayBrandTint(
    brandColor: Color,
    onBrandSurface: Boolean = false,
    isDarkSurface: Boolean = false
): Color {
    if (onBrandSurface) return Color.White
    if (isDarkSurface && brandColor.luminance() < 0.16f) {
        return lerp(brandColor, Color.White, 0.28f)
    }
    return brandColor
}

/**
 * Dynamic Finsay house-with-infinity emblem:
 * Uses the monochrome alpha-cutout silhouette tinted dynamically with the user's active app brand color
 * while preserving 100% identical shape, chimney, and infinity cutout proportions.
 */
@Composable
fun OikoNomosLogo(
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = false,
    size: Dp = 36.dp,
    tint: Color? = null,
    onBrandBackground: Boolean = false
) {
    val colors = MaterialTheme.finsayColors
    val resolvedTint = tint ?: resolveFinsayBrandTint(
        brandColor = colors.brand,
        onBrandSurface = onBrandBackground || isDarkTheme,
        isDarkSurface = colors.isDark
    )
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.finsay_logo_white),
            contentDescription = "Finsay Logo",
            colorFilter = ColorFilter.tint(resolvedTint, BlendMode.SrcIn),
            modifier = Modifier.fillMaxSize()
        )
    }
}
