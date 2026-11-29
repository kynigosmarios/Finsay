package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom designer-grade duotone & crisp geometric vector icons for Finsay.
 * Uses alpha-layered paths so Material 3 Icon(tint = ...) renders cohesive duotone
 * depth in both Light and Dark themes across any accent color.
 */
object FinsayCustomIcons {

    private val BlackFill = SolidColor(Color.Black)

    private fun buildIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun PathBuilder.roundedRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float
    ) {
        val r = radius.coerceAtMost((right - left) / 2f).coerceAtMost((bottom - top) / 2f)
        moveTo(left + r, top)
        lineTo(right - r, top)
        quadTo(right, top, right, top + r)
        lineTo(right, bottom - r)
        quadTo(right, bottom, right - r, bottom)
        lineTo(left + r, bottom)
        quadTo(left, bottom, left, bottom - r)
        lineTo(left, top + r)
        quadTo(left, top, left + r, top)
        close()
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx, cy - r)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx, cy + r)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, cx, cy - r)
        close()
    }

    // =========================================================================
    // 1. HOME QUICK ACTION CIRCLE ICONS (4 sleek thin-line duotone fintech icons)
    // =========================================================================

    /** Modern outgoing expense icon: sleek thin descending trend with airy duotone glow */
    val QuickExpense: ImageVector by lazy {
        buildIcon("FinsayQuickExpense") {
            // Subtle airy duotone glow beneath descending trend
            path(fill = BlackFill, fillAlpha = 0.12f) {
                moveTo(4.2f, 7.8f)
                lineTo(9.5f, 13.1f)
                lineTo(13.2f, 9.4f)
                lineTo(19.4f, 15.6f)
                lineTo(19.4f, 18.8f)
                lineTo(4.2f, 18.8f)
                close()
            }
            // Refined thin descending trend line
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.2f, 7.8f)
                lineTo(9.5f, 13.1f)
                lineTo(13.2f, 9.4f)
                lineTo(19.4f, 15.6f)
            }
            // Sleek arrowhead
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.0f, 15.6f)
                lineTo(19.4f, 15.6f)
                lineTo(19.4f, 11.2f)
            }
            // Delicate baseline anchor
            path(
                stroke = BlackFill,
                strokeAlpha = 0.35f,
                strokeLineWidth = 1.25f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4.6f, 19.2f)
                lineTo(19.4f, 19.2f)
            }
        }
    }

    /** Modern incoming income icon: sleek thin ascending trend with airy duotone glow */
    val QuickIncome: ImageVector by lazy {
        buildIcon("FinsayQuickIncome") {
            // Subtle airy duotone glow beneath ascending trend
            path(fill = BlackFill, fillAlpha = 0.12f) {
                moveTo(4.2f, 15.8f)
                lineTo(9.5f, 10.5f)
                lineTo(13.2f, 14.2f)
                lineTo(19.4f, 8.0f)
                lineTo(19.4f, 18.8f)
                lineTo(4.2f, 18.8f)
                close()
            }
            // Refined thin ascending trend line
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.2f, 15.8f)
                lineTo(9.5f, 10.5f)
                lineTo(13.2f, 14.2f)
                lineTo(19.4f, 8.0f)
            }
            // Sleek arrowhead
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.0f, 8.0f)
                lineTo(19.4f, 8.0f)
                lineTo(19.4f, 12.4f)
            }
            // Delicate baseline anchor
            path(
                stroke = BlackFill,
                strokeAlpha = 0.35f,
                strokeLineWidth = 1.25f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4.6f, 19.2f)
                lineTo(19.4f, 19.2f)
            }
        }
    }

    /** Modern receipt scanner icon: delicate thin viewfinder corners + airy receipt + scan line */
    val QuickReceipt: ImageVector by lazy {
        buildIcon("FinsayQuickReceipt") {
            // Airy duotone receipt body inside scanner frame
            path(fill = BlackFill, fillAlpha = 0.13f) {
                roundedRect(left = 7.4f, top = 5.8f, right = 16.6f, bottom = 18.2f, radius = 1.8f)
            }
            // 4 sleek thin viewfinder corner brackets
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Top-left
                moveTo(4.2f, 7.8f)
                lineTo(4.2f, 5.8f)
                quadTo(4.2f, 4.2f, 5.8f, 4.2f)
                lineTo(7.8f, 4.2f)
                // Top-right
                moveTo(16.2f, 4.2f)
                lineTo(18.2f, 4.2f)
                quadTo(19.8f, 4.2f, 19.8f, 5.8f)
                lineTo(19.8f, 7.8f)
                // Bottom-left
                moveTo(4.2f, 16.2f)
                lineTo(4.2f, 18.2f)
                quadTo(4.2f, 19.8f, 5.8f, 19.8f)
                lineTo(7.8f, 19.8f)
                // Bottom-right
                moveTo(16.2f, 19.8f)
                lineTo(18.2f, 19.8f)
                quadTo(19.8f, 19.8f, 19.8f, 18.2f)
                lineTo(19.8f, 16.2f)
            }
            // Subtle thin receipt lines
            path(
                stroke = BlackFill,
                strokeAlpha = 0.55f,
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(9.5f, 9.0f)
                lineTo(14.5f, 9.0f)
                moveTo(9.5f, 15.2f)
                lineTo(13.0f, 15.2f)
            }
            // Clean horizontal scan line
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(5.8f, 12.1f)
                lineTo(18.2f, 12.1f)
            }
        }
    }

    /** Modern voice microphone icon: refined thin capsule + cradle + delicate sound waves */
    val QuickVoice: ImageVector by lazy {
        buildIcon("FinsayQuickVoice") {
            // Subtle duotone microphone capsule fill
            path(fill = BlackFill, fillAlpha = 0.14f) {
                roundedRect(left = 9.4f, top = 4.2f, right = 14.6f, bottom = 13.2f, radius = 2.6f)
            }
            // Sleek capsule outline
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                roundedRect(left = 9.4f, top = 4.2f, right = 14.6f, bottom = 13.2f, radius = 2.6f)
            }
            // Thin cradle arc + stem + base
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.8f, 10.6f)
                curveTo(6.8f, 13.9f, 9.1f, 16.2f, 12.0f, 16.2f)
                curveTo(14.9f, 16.2f, 17.2f, 13.9f, 17.2f, 10.6f)
                moveTo(12.0f, 16.2f)
                lineTo(12.0f, 19.6f)
                moveTo(9.2f, 19.6f)
                lineTo(14.8f, 19.6f)
            }
            // Delicate flanking sound waves
            path(
                stroke = BlackFill,
                strokeAlpha = 0.55f,
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4.6f, 7.2f)
                quadTo(3.4f, 8.8f, 4.6f, 10.4f)
                moveTo(19.4f, 7.2f)
                quadTo(20.6f, 8.8f, 19.4f, 10.4f)
            }
        }
    }

    // =========================================================================
    // 2. BOTTOM NAVIGATION BAR ICONS (Sleek thin-line Selected & Unselected)
    // =========================================================================

    private fun PathBuilder.modernHouseBody() {
        moveTo(10.8f, 4.3f)
        quadTo(12.0f, 3.4f, 13.2f, 4.3f)
        lineTo(19.2f, 9.1f)
        quadTo(20.0f, 9.8f, 20.0f, 11.0f)
        lineTo(20.0f, 17.8f)
        quadTo(20.0f, 19.8f, 18.0f, 19.8f)
        lineTo(6.0f, 19.8f)
        quadTo(4.0f, 19.8f, 4.0f, 17.8f)
        lineTo(4.0f, 11.0f)
        quadTo(4.0f, 9.8f, 4.8f, 9.1f)
        close()
    }

    /** Modern refined Home icon — Selected */
    val NavHomeSelected: ImageVector by lazy {
        buildIcon("FinsayNavHomeSelected") {
            path(fill = BlackFill, fillAlpha = 0.16f) {
                modernHouseBody()
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                modernHouseBody()
            }
            // Sleek doorway arch with subtle duotone accent
            path(
                fill = BlackFill,
                fillAlpha = 0.24f,
                stroke = BlackFill,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10.0f, 19.8f)
                lineTo(10.0f, 15.2f)
                quadTo(10.0f, 13.7f, 11.5f, 13.7f)
                lineTo(12.5f, 13.7f)
                quadTo(14.0f, 13.7f, 14.0f, 15.2f)
                lineTo(14.0f, 19.8f)
            }
        }
    }

    /** Modern refined Home icon — Unselected */
    val NavHomeUnselected: ImageVector by lazy {
        buildIcon("FinsayNavHomeUnselected") {
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.35f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                modernHouseBody()
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.35f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10.0f, 19.8f)
                lineTo(10.0f, 15.2f)
                quadTo(10.0f, 13.7f, 11.5f, 13.7f)
                lineTo(12.5f, 13.7f)
                quadTo(14.0f, 13.7f, 14.0f, 15.2f)
                lineTo(14.0f, 19.8f)
            }
        }
    }

    private fun PathBuilder.statsMainSector() {
        // 270-degree circular pie sector centered at (11.0, 13.0), radius 6.9
        moveTo(11.0f, 6.1f)
        arcTo(6.9f, 6.9f, 0f, isMoreThanHalf = true, isPositiveArc = false, 17.9f, 13.0f)
        lineTo(12.0f, 13.0f)
        quadTo(11.0f, 13.0f, 11.0f, 12.0f)
        close()
    }

    private fun PathBuilder.statsDetachedWedge() {
        // Offset 90-degree top-right wedge centered at (13.3, 10.7), radius 6.2
        moveTo(13.3f, 4.5f)
        arcTo(6.2f, 6.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19.5f, 10.7f)
        lineTo(14.3f, 10.7f)
        quadTo(13.3f, 10.7f, 13.3f, 9.7f)
        close()
    }

    /** Modern refined Analytics icon — Selected */
    val NavStatsSelected: ImageVector by lazy {
        buildIcon("FinsayNavStatsSelected") {
            path(fill = BlackFill, fillAlpha = 0.14f) {
                statsMainSector()
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                statsMainSector()
            }
            // Detached top-right slice with clean medium duotone tint (never bulky)
            path(
                fill = BlackFill,
                fillAlpha = 0.34f,
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                statsDetachedWedge()
            }
        }
    }

    /** Modern refined Analytics icon — Unselected */
    val NavStatsUnselected: ImageVector by lazy {
        buildIcon("FinsayNavStatsUnselected") {
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.35f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                statsMainSector()
                statsDetachedWedge()
            }
        }
    }

    /** Modern refined dual-person Members icon — Selected */
    val NavMembersSelected: ImageVector by lazy {
        buildIcon("FinsayNavMembersSelected") {
            // Subtle airy duotone fills
            path(fill = BlackFill, fillAlpha = 0.16f) {
                circle(cx = 9.6f, cy = 8.0f, r = 3.0f)
                moveTo(3.8f, 19.2f)
                curveTo(3.8f, 16.0f, 6.3f, 14.2f, 9.6f, 14.2f)
                curveTo(12.9f, 14.2f, 15.4f, 16.0f, 15.4f, 19.2f)
                close()
                circle(cx = 16.1f, cy = 8.8f, r = 2.3f)
            }
            // Sleek thin outlines
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                circle(cx = 9.6f, cy = 8.0f, r = 3.0f)
                moveTo(3.8f, 19.2f)
                curveTo(3.8f, 16.0f, 6.3f, 14.2f, 9.6f, 14.2f)
                curveTo(12.9f, 14.2f, 15.4f, 16.0f, 15.4f, 19.2f)
                circle(cx = 16.1f, cy = 8.8f, r = 2.3f)
                moveTo(16.1f, 14.4f)
                curveTo(18.5f, 14.7f, 20.2f, 16.2f, 20.2f, 18.8f)
            }
        }
    }

    /** Modern refined dual-person Members icon — Unselected */
    val NavMembersUnselected: ImageVector by lazy {
        buildIcon("FinsayNavMembersUnselected") {
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.35f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                circle(cx = 9.6f, cy = 8.0f, r = 3.0f)
                moveTo(3.8f, 19.2f)
                curveTo(3.8f, 16.0f, 6.3f, 14.2f, 9.6f, 14.2f)
                curveTo(12.9f, 14.2f, 15.4f, 16.0f, 15.4f, 19.2f)
                circle(cx = 16.1f, cy = 8.8f, r = 2.3f)
                moveTo(16.1f, 14.4f)
                curveTo(18.5f, 14.7f, 20.2f, 16.2f, 20.2f, 18.8f)
            }
        }
    }

    /** Modern refined 2x2 Bento Categories icon — Selected */
    val NavCategoriesSelected: ImageVector by lazy {
        buildIcon("FinsayNavCategoriesSelected") {
            // Subtle duotone fill for the 3 squircles
            path(fill = BlackFill, fillAlpha = 0.14f) {
                roundedRect(left = 4.0f, top = 4.0f, right = 10.4f, bottom = 10.4f, radius = 2.0f)
                roundedRect(left = 4.0f, top = 13.6f, right = 10.4f, bottom = 20.0f, radius = 2.0f)
                roundedRect(left = 13.6f, top = 13.6f, right = 20.0f, bottom = 20.0f, radius = 2.0f)
            }
            // Refined thin outlines for the 3 squircles
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                roundedRect(left = 4.0f, top = 4.0f, right = 10.4f, bottom = 10.4f, radius = 2.0f)
                roundedRect(left = 4.0f, top = 13.6f, right = 10.4f, bottom = 20.0f, radius = 2.0f)
                roundedRect(left = 13.6f, top = 13.6f, right = 20.0f, bottom = 20.0f, radius = 2.0f)
            }
            // Delicate accented circle in top-right slot
            path(
                fill = BlackFill,
                fillAlpha = 0.34f,
                stroke = BlackFill,
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                circle(cx = 16.8f, cy = 7.2f, r = 3.2f)
            }
        }
    }

    /** Modern refined 2x2 Bento Categories icon — Unselected */
    val NavCategoriesUnselected: ImageVector by lazy {
        buildIcon("FinsayNavCategoriesUnselected") {
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.35f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                roundedRect(left = 4.0f, top = 4.0f, right = 10.4f, bottom = 10.4f, radius = 2.0f)
                circle(cx = 16.8f, cy = 7.2f, r = 3.2f)
                roundedRect(left = 4.0f, top = 13.6f, right = 10.4f, bottom = 20.0f, radius = 2.0f)
                roundedRect(left = 13.6f, top = 13.6f, right = 20.0f, bottom = 20.0f, radius = 2.0f)
            }
        }
    }

    // =========================================================================
    // 3. STATISTICS SCREEN SECTION HEADER ICONS (Designer Duotone Suite)
    // =========================================================================

    /** Statistical Analysis Overview (KPI Card) */
    val StatsOverview: ImageVector get() = NavStatsSelected

    /** Budget Alerts — Healthy (Modern notification bell with active pulse dot) */
    val StatsBellCheck: ImageVector by lazy {
        buildIcon("FinsayStatsBellCheck") {
            path(fill = BlackFill, fillAlpha = 0.22f) {
                moveTo(6.2f, 10.2f)
                curveTo(6.2f, 6.8f, 8.6f, 4.4f, 12.0f, 4.4f)
                curveTo(15.4f, 4.4f, 17.8f, 6.8f, 17.8f, 10.2f)
                lineTo(17.8f, 14.2f)
                lineTo(19.6f, 16.8f)
                lineTo(4.4f, 16.8f)
                lineTo(6.2f, 14.2f)
                close()
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.2f, 10.2f)
                curveTo(6.2f, 6.8f, 8.6f, 4.4f, 12.0f, 4.4f)
                curveTo(15.4f, 4.4f, 17.8f, 6.8f, 17.8f, 10.2f)
                lineTo(17.8f, 14.2f)
                lineTo(19.4f, 16.4f)
                quadTo(19.8f, 17.0f, 19.0f, 17.0f)
                lineTo(5.0f, 17.0f)
                quadTo(4.2f, 17.0f, 4.6f, 16.4f)
                lineTo(6.2f, 14.2f)
                close()
                // Bell clapper
                moveTo(9.6f, 17.2f)
                curveTo(9.9f, 19.0f, 10.8f, 20.0f, 12.0f, 20.0f)
                curveTo(13.2f, 20.0f, 14.1f, 19.0f, 14.4f, 17.2f)
                // Top crown
                moveTo(12.0f, 2.8f)
                lineTo(12.0f, 4.4f)
            }
            // Subtle sound wave
            path(
                stroke = BlackFill,
                strokeAlpha = 0.65f,
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(19.8f, 6.4f)
                quadTo(21.2f, 8.2f, 20.4f, 10.2f)
            }
        }
    }

    /** Budget Alerts — Warning (Modern rounded triangle with duotone fill) */
    val StatsAlertTriangle: ImageVector by lazy {
        buildIcon("FinsayStatsAlertTriangle") {
            path(fill = BlackFill, fillAlpha = 0.22f) {
                moveTo(10.6f, 4.6f)
                quadTo(12.0f, 2.4f, 13.4f, 4.6f)
                lineTo(20.6f, 17.4f)
                quadTo(21.6f, 19.4f, 19.4f, 19.4f)
                lineTo(4.6f, 19.4f)
                quadTo(2.4f, 19.4f, 3.4f, 17.4f)
                close()
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10.6f, 4.6f)
                quadTo(12.0f, 2.4f, 13.4f, 4.6f)
                lineTo(20.6f, 17.4f)
                quadTo(21.6f, 19.4f, 19.4f, 19.4f)
                lineTo(4.6f, 19.4f)
                quadTo(2.4f, 19.4f, 3.4f, 17.4f)
                close()
                moveTo(12.0f, 9.2f)
                lineTo(12.0f, 13.5f)
            }
            path(fill = BlackFill) {
                circle(cx = 12.0f, cy = 16.4f, r = 1.1f)
            }
        }
    }

    /** Budget Alerts — Exceeded (Modern octagon/circle alert badge with duotone fill) */
    val StatsAlertCircle: ImageVector by lazy {
        buildIcon("FinsayStatsAlertCircle") {
            path(fill = BlackFill, fillAlpha = 0.22f) {
                circle(cx = 12.0f, cy = 12.0f, r = 8.8f)
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                circle(cx = 12.0f, cy = 12.0f, r = 8.8f)
                moveTo(12.0f, 7.6f)
                lineTo(12.0f, 12.8f)
            }
            path(fill = BlackFill) {
                circle(cx = 12.0f, cy = 16.1f, r = 1.15f)
            }
        }
    }

    /** Monthly Comparison & Forecast (Modern pulse/forecast chart with highlighted endpoint) */
    val StatsForecast: ImageVector by lazy {
        buildIcon("FinsayStatsForecast") {
            // Soft duotone area under curve
            path(fill = BlackFill, fillAlpha = 0.18f) {
                moveTo(3.5f, 16.5f)
                lineTo(8.2f, 11.4f)
                lineTo(12.4f, 14.2f)
                lineTo(19.2f, 6.8f)
                lineTo(19.2f, 19.5f)
                lineTo(3.5f, 19.5f)
                close()
            }
            // Crisp axes
            path(
                stroke = BlackFill,
                strokeAlpha = 0.45f,
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3.5f, 19.5f)
                lineTo(20.5f, 19.5f)
            }
            // Smooth trend line
            path(
                stroke = BlackFill,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 16.5f)
                lineTo(8.2f, 11.4f)
                lineTo(12.4f, 14.2f)
                lineTo(18.6f, 7.4f)
            }
            // Glowing solid forecast target node
            path(fill = BlackFill) {
                circle(cx = 19.2f, cy = 6.8f, r = 2.1f)
            }
            // Subtle data vertex dot
            path(fill = BlackFill, fillAlpha = 0.7f) {
                circle(cx = 8.2f, cy = 11.4f, r = 1.25f)
            }
        }
    }

    /** Family Income (Modern rising fintech bar chart with upward arrow) */
    val StatsIncomeGrowth: ImageVector by lazy {
        buildIcon("FinsayStatsIncomeGrowth") {
            // Duotone ascending bars
            path(fill = BlackFill, fillAlpha = 0.24f) {
                roundedRect(left = 3.5f, top = 14.0f, right = 7.3f, bottom = 20.0f, radius = 1.2f)
                roundedRect(left = 10.1f, top = 10.8f, right = 13.9f, bottom = 20.0f, radius = 1.2f)
            }
            // Solid focal highest bar
            path(fill = BlackFill) {
                roundedRect(left = 16.7f, top = 7.5f, right = 20.5f, bottom = 20.0f, radius = 1.3f)
            }
            // Crisp bar outlines for first two bars
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                roundedRect(left = 3.5f, top = 14.0f, right = 7.3f, bottom = 20.0f, radius = 1.2f)
                roundedRect(left = 10.1f, top = 10.8f, right = 13.9f, bottom = 20.0f, radius = 1.2f)
            }
            // Sleek upward spark arrow above bars
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.2f, 9.8f)
                lineTo(13.6f, 4.0f)
                moveTo(9.8f, 3.8f)
                lineTo(13.8f, 3.9f)
                lineTo(12.6f, 7.6f)
            }
        }
    }

    /** Member Income Deficit Alert (Modern rounded warning shield) */
    val StatsDeficitAlert: ImageVector by lazy {
        buildIcon("FinsayStatsDeficitAlert") {
            path(fill = BlackFill, fillAlpha = 0.22f) {
                moveTo(12.0f, 3.2f)
                lineTo(19.5f, 6.2f)
                lineTo(19.5f, 11.8f)
                curveTo(19.5f, 16.4f, 16.3f, 19.4f, 12.0f, 20.8f)
                curveTo(7.7f, 19.4f, 4.5f, 16.4f, 4.5f, 11.8f)
                lineTo(4.5f, 6.2f)
                close()
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12.0f, 3.2f)
                lineTo(19.5f, 6.2f)
                lineTo(19.5f, 11.8f)
                curveTo(19.5f, 16.4f, 16.3f, 19.4f, 12.0f, 20.8f)
                curveTo(7.7f, 19.4f, 4.5f, 16.4f, 4.5f, 11.8f)
                lineTo(4.5f, 6.2f)
                close()
                moveTo(12.0f, 8.2f)
                lineTo(12.0f, 12.8f)
            }
            path(fill = BlackFill) {
                circle(cx = 12.0f, cy = 15.8f, r = 1.1f)
            }
        }
    }

    /** Expense Distribution Family vs Kids (Modern sleek balance/scale or family emblem) */
    val StatsFamilySplit: ImageVector by lazy {
        buildIcon("FinsayStatsFamilySplit") {
            // Adult + Child silhouettes (clean modern geometric proportions)
            path(fill = BlackFill, fillAlpha = 0.24f) {
                moveTo(3.2f, 19.6f)
                curveTo(3.2f, 15.8f, 5.8f, 13.8f, 9.0f, 13.8f)
                curveTo(12.2f, 13.8f, 14.8f, 15.8f, 14.8f, 19.6f)
                close()
                moveTo(14.5f, 19.6f)
                curveTo(14.5f, 17.0f, 16.1f, 15.6f, 18.0f, 15.6f)
                curveTo(19.9f, 15.6f, 21.2f, 17.0f, 21.2f, 19.6f)
                close()
            }
            path(fill = BlackFill) {
                circle(cx = 9.0f, cy = 7.4f, r = 3.2f)
                circle(cx = 17.8f, cy = 11.2f, r = 2.2f)
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.2f, 19.6f)
                curveTo(3.2f, 15.8f, 5.8f, 13.8f, 9.0f, 13.8f)
                curveTo(12.2f, 13.8f, 14.8f, 15.8f, 14.8f, 19.6f)
                moveTo(15.2f, 19.6f)
                curveTo(15.2f, 17.2f, 16.4f, 15.8f, 18.0f, 15.8f)
                curveTo(19.8f, 15.8f, 21.0f, 17.2f, 21.0f, 19.6f)
            }
        }
    }

    /** Parents' Expenses for Children (Modern sleek heart-care badge) */
    val StatsKidsCare: ImageVector by lazy {
        buildIcon("FinsayStatsKidsCare") {
            path(fill = BlackFill, fillAlpha = 0.24f) {
                moveTo(12.0f, 19.8f)
                curveTo(12.0f, 19.8f, 4.0f, 14.8f, 4.0f, 9.2f)
                curveTo(4.0f, 6.2f, 6.4f, 4.4f, 8.8f, 4.4f)
                curveTo(10.4f, 4.4f, 11.4f, 5.3f, 12.0f, 6.4f)
                curveTo(12.6f, 5.3f, 13.6f, 4.4f, 15.2f, 4.4f)
                curveTo(17.6f, 4.4f, 20.0f, 6.2f, 20.0f, 9.2f)
                curveTo(20.0f, 14.8f, 12.0f, 19.8f, 12.0f, 19.8f)
                close()
            }
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12.0f, 19.8f)
                curveTo(12.0f, 19.8f, 4.0f, 14.8f, 4.0f, 9.2f)
                curveTo(4.0f, 6.2f, 6.4f, 4.4f, 8.8f, 4.4f)
                curveTo(10.4f, 4.4f, 11.4f, 5.3f, 12.0f, 6.4f)
                curveTo(12.6f, 5.3f, 13.6f, 4.4f, 15.2f, 4.4f)
                curveTo(17.6f, 4.4f, 20.0f, 6.2f, 20.0f, 9.2f)
                curveTo(20.0f, 14.8f, 12.0f, 19.8f, 12.0f, 19.8f)
                close()
            }
            // Subtle inner highlight sparkle arc
            path(
                stroke = BlackFill,
                strokeAlpha = 0.65f,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.4f, 8.4f)
                curveTo(7.6f, 7.4f, 8.3f, 6.9f, 9.2f, 6.9f)
            }
        }
    }

    /** Breakdown by Member */
    val StatsMembers: ImageVector get() = NavMembersSelected

    /** Budget Monitoring (Modern sleek fintech wallet with rounded clasp) */
    val StatsWalletBudget: ImageVector by lazy {
        buildIcon("FinsayStatsWalletBudget") {
            // Soft duotone wallet body
            path(fill = BlackFill, fillAlpha = 0.22f) {
                roundedRect(left = 3.2f, top = 6.2f, right = 20.4f, bottom = 19.4f, radius = 3.0f)
            }
            // Wallet body + subtle top flap line
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                roundedRect(left = 3.2f, top = 6.2f, right = 20.4f, bottom = 19.4f, radius = 3.0f)
                // Upper tucked card flap edge
                moveTo(6.2f, 6.2f)
                lineTo(15.6f, 3.8f)
                quadTo(17.4f, 3.4f, 17.9f, 5.2f)
                lineTo(18.2f, 6.2f)
            }
            // Clasp pocket on right side
            path(
                fill = BlackFill,
                fillAlpha = 0.20f,
                stroke = BlackFill,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                roundedRect(left = 14.6f, top = 10.6f, right = 21.0f, bottom = 15.2f, radius = 2.0f)
            }
            // Solid clasp dot
            path(fill = BlackFill) {
                circle(cx = 17.2f, cy = 12.9f, r = 1.05f)
            }
        }
    }

    /** Savings Goals (Modern sleek concentric goal bullseye with precision arrow) */
    val StatsSavingsTarget: ImageVector by lazy {
        buildIcon("FinsayStatsSavingsTarget") {
            // Soft duotone outer target ring
            path(fill = BlackFill, fillAlpha = 0.18f) {
                circle(cx = 11.4f, cy = 12.6f, r = 8.0f)
            }
            // Outer open target ring & middle ring
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Outer circle arc leaving room for dart at top-right
                moveTo(19.2f, 11.0f)
                arcTo(8.0f, 8.0f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13.0f, 4.8f)
                // Inner ring
                circle(cx = 11.4f, cy = 12.6f, r = 4.3f)
            }
            // Solid bullseye center
            path(fill = BlackFill) {
                circle(cx = 11.4f, cy = 12.6f, r = 1.65f)
            }
            // Crisp goal arrow hitting center from top-right
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11.4f, 12.6f)
                lineTo(19.6f, 4.4f)
                moveTo(16.6f, 4.4f)
                lineTo(19.6f, 4.4f)
                lineTo(19.6f, 7.4f)
            }
        }
    }

    /** Expense Settle-Up (Modern sleek dual horizontal transfer arrows with duotone pill) */
    val StatsSettleSwap: ImageVector by lazy {
        buildIcon("FinsayStatsSettleSwap") {
            // Soft duotone center badge
            path(fill = BlackFill, fillAlpha = 0.16f) {
                roundedRect(left = 3.2f, top = 5.4f, right = 20.8f, bottom = 18.6f, radius = 4.0f)
            }
            // Top right-pointing arrow
            path(
                stroke = BlackFill,
                strokeLineWidth = 2.05f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.6f, 9.0f)
                lineTo(19.2f, 9.0f)
                moveTo(15.6f, 5.4f)
                lineTo(19.2f, 9.0f)
                lineTo(15.6f, 12.6f)
            }
            // Bottom left-pointing arrow
            path(
                stroke = BlackFill,
                strokeLineWidth = 2.05f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.4f, 15.2f)
                lineTo(4.8f, 15.2f)
                moveTo(8.4f, 11.6f)
                lineTo(4.8f, 15.2f)
                lineTo(8.4f, 18.8f)
            }
        }
    }

    /** Data Export (Modern rounded document sheet with sleek upward export arrow) */
    val StatsDataExport: ImageVector by lazy {
        buildIcon("FinsayStatsDataExport") {
            // Soft duotone document sheet
            path(fill = BlackFill, fillAlpha = 0.20f) {
                roundedRect(left = 4.2f, top = 4.2f, right = 17.8f, bottom = 20.2f, radius = 2.6f)
            }
            // Document outline (open at top-right for export arrow)
            path(
                stroke = BlackFill,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13.0f, 4.2f)
                lineTo(6.8f, 4.2f)
                quadTo(4.2f, 4.2f, 4.2f, 6.8f)
                lineTo(4.2f, 17.6f)
                quadTo(4.2f, 20.2f, 6.8f, 20.2f)
                lineTo(15.2f, 20.2f)
                quadTo(17.8f, 20.2f, 17.8f, 17.6f)
                lineTo(17.8f, 12.4f)
            }
            // Crisp data lines inside document
            path(
                stroke = BlackFill,
                strokeAlpha = 0.65f,
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.8f, 12.8f)
                lineTo(13.2f, 12.8f)
                moveTo(7.8f, 16.2f)
                lineTo(14.2f, 16.2f)
            }
            // Sleek diagonal export arrow out of top-right
            path(
                stroke = BlackFill,
                strokeLineWidth = 2.05f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13.2f, 10.6f)
                lineTo(19.8f, 4.0f)
                moveTo(15.4f, 4.0f)
                lineTo(19.8f, 4.0f)
                lineTo(19.8f, 8.4f)
            }
        }
    }
}
