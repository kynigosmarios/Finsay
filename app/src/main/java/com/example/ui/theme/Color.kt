package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Core Finsay Minimalist Palette (3-color system: Neutral Canvas, Clean Surface, Finsay Green Accent)
val LogoGreen = Color(0xFF059669) // Exact primary green from Finsay logo
val FinsayGreen = LogoGreen
val FinsayGreenDark = Color(0xFF10B981)
val FinsayGreenSoftLight = Color(0xFFE6F5EF)
val FinsayGreenSoftDark = Color(0xFF0F2D22)

// Light Neutrals
val AppBackgroundLight = Color(0xFFF7F8FA)
val AppSurfaceLight = Color(0xFFFFFFFF)
val AppSurfaceSubtleLight = Color(0xFFF0F2F5)
val AppInkPrimaryLight = Color(0xFF111827)
val AppInkSecondaryLight = Color(0xFF6B7280)
val AppDividerLight = Color(0xFFE5E7EB)

// Dark Neutrals
val AppBackgroundDark = Color(0xFF0E1116)
val AppSurfaceDark = Color(0xFF171B22)
val AppSurfaceSubtleDark = Color(0xFF21262E)
val AppInkPrimaryDark = Color(0xFFF3F4F6)
val AppInkSecondaryDark = Color(0xFF9CA3AF)
val AppDividerDark = Color(0xFF262C36)

// Brand Emerald Scale (kept for compatibility across secondary screens)
val Emerald950 = Color(0xFF022C22)
val Emerald900 = Color(0xFF064E3B)
val Emerald850 = Color(0xFF065440)
val Emerald800 = Color(0xFF065F46)
val Emerald700 = LogoGreen
val Emerald600 = Color(0xFF059669)
val Emerald500 = Color(0xFF10B981)
val Emerald400 = Color(0xFF34D399)
val Emerald300 = Color(0xFF6EE7B7)
val Emerald200 = Color(0xFFA7F3D0)
val Emerald100 = Color(0xFFD1FAE5)
val Emerald50 = Color(0xFFECFDF5)

val Teal700 = Color(0xFF0F766E)
val Teal600 = Color(0xFF0D9488)
val Teal500 = Color(0xFF14B8A6)
val Teal100 = Color(0xFFCCFBF1)

val Gold600 = Color(0xFFD97706)
val Gold500 = Color(0xFFF59E0B)
val Gold400 = Color(0xFFFBBF24)
val Gold100 = Color(0xFFFEF3C7)

val Amber700 = Color(0xFFB45309)
val Amber600 = Gold600
val Amber500 = Gold500
val Amber100 = Gold100

val FintechIndigo = Color(0xFF6366F1)
val FintechIndigoLight = Color(0xFFEEF2FF)
val FintechRose = Color(0xFFF43F5E)
val FintechRoseLight = Color(0xFFFFF1F2)
val FintechCyan = Color(0xFF06B6D4)
val FintechCyanLight = Color(0xFFECFEFF)
val FintechPurple = Color(0xFF8B5CF6)
val FintechPurpleLight = Color(0xFFF5F3FF)
val FintechLime = Color(0xFF84CC16)
val FintechLimeLight = Color(0xFFF7FEE7)

val Slate950 = Color(0xFF0E1116)
val Slate900 = Color(0xFF111827)
val Slate850 = Color(0xFF171B22)
val Slate800 = Color(0xFF1F2937)
val Slate700 = Color(0xFF374151)
val Slate600 = Color(0xFF4B5563)
val Slate500 = Color(0xFF6B7280)
val Slate400 = Color(0xFF9CA3AF)
val Slate300 = Color(0xFFD1D5DB)
val Slate200 = Color(0xFFE5E7EB)
val Slate100 = Color(0xFFF0F2F5)
val Slate50 = Color(0xFFF7F8FA)

val SurfaceBorderLight = AppDividerLight
val SurfaceBorderDark = AppDividerDark
val CardBackgroundLight = AppSurfaceLight
val CardBackgroundDark = AppSurfaceDark
val CrimsonError = Color(0xFFDC2626)
val CrimsonErrorDark = Color(0xFFF87171)
val CrimsonContainer = Color(0xFFFEE2E2)
val CrimsonContainerDark = Color(0xFF3B1518)
val WarningOrange = Color(0xFFD97706)
val WarningContainer = Color(0xFFFEF3C7)
val SuccessGreen = FinsayGreen

// Legacy brushes retained for untouched screens
val FintechNavyHero = Brush.verticalGradient(listOf(AppSurfaceDark, AppBackgroundDark))
val FintechCardMint = Brush.linearGradient(listOf(Emerald600, Emerald600))
val FintechCardIndigo = Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFF4F46E5)))
val FintechCardSky = Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0284C7)))
val HeroEmeraldGradient = Brush.verticalGradient(listOf(Emerald900, AppBackgroundDark))
val GlowPillGradient = Brush.horizontalGradient(listOf(Emerald600, Emerald500))
val PrimaryEmeraldGradient = Brush.horizontalGradient(listOf(Emerald600, Emerald600))
val SoftMintGradient = Brush.verticalGradient(listOf(Emerald50, Color.White))
val GlassBorderBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.1f)))
val SubtleCardBorderLight = AppDividerLight
val SubtleCardBorderDark = AppDividerDark
