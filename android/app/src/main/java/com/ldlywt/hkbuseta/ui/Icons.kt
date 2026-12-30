package com.ldlywt.hkbuseta.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Minimal outline icons drawn as vectors (24dp grid, 1.8 stroke),
 * matching the design mock. Avoids the material-icons-extended dependency.
 */
private fun outlineIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = SolidColor(Color.Transparent),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathFillType = PathFillType.NonZero,
        pathBuilder = block,
    ).build()

/** Filled variant of [outlineIcon], same 24dp grid. */
private fun filledIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = SolidColor(Color.Black),
        stroke = SolidColor(Color.Transparent),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathFillType = PathFillType.NonZero,
        pathBuilder = block,
    ).build()

object AppIcons {
    val Home: ImageVector = outlineIcon("Home") {
        moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
        lineTo(20f, 20f); lineTo(15f, 20f); lineTo(15f, 14f)
        lineTo(9f, 14f); lineTo(9f, 20f); lineTo(4f, 20f); close()
    }
    val Search: ImageVector = outlineIcon("Search") {
        // circle cx=11 cy=11 r=7, drawn as two arcs
        moveTo(18f, 11f)
        arcTo(7f, 7f, 0f, false, true, 4f, 11f)
        arcTo(7f, 7f, 0f, false, true, 18f, 11f)
        moveTo(20f, 20f); lineTo(16.5f, 16.5f)
    }
    val Pin: ImageVector = outlineIcon("Pin") {
        moveTo(12f, 21f)
        curveTo(12f, 21f, 5.5f, 15.6f, 5.5f, 10.8f)
        arcTo(6.5f, 6.5f, 0f, true, true, 18.5f, 10.8f)
        curveTo(18.5f, 15.6f, 12f, 21f, 12f, 21f)
        close()
        moveTo(14.3f, 10.5f)
        arcTo(2.3f, 2.3f, 0f, false, true, 9.7f, 10.5f)
        arcTo(2.3f, 2.3f, 0f, false, true, 14.3f, 10.5f)
    }
    val Plan: ImageVector = outlineIcon("Plan") {
        moveTo(8.6f, 19f)
        arcTo(2.6f, 2.6f, 0f, false, true, 3.4f, 19f)
        arcTo(2.6f, 2.6f, 0f, false, true, 8.6f, 19f)
        moveTo(20.6f, 5f)
        arcTo(2.6f, 2.6f, 0f, false, true, 15.4f, 5f)
        arcTo(2.6f, 2.6f, 0f, false, true, 20.6f, 5f)
        moveTo(8.6f, 19f); lineTo(15f, 19f)
        curveTo(16.9f, 19f, 18.5f, 17.4f, 18.5f, 15.5f)
        curveTo(18.5f, 13.6f, 16.9f, 12f, 15f, 12f)
        lineTo(9f, 12f)
        curveTo(7.1f, 12f, 5.5f, 10.4f, 5.5f, 8.5f)
        curveTo(5.5f, 6.6f, 7.1f, 5f, 9f, 5f)
        lineTo(15.4f, 5f)
    }
    /** Gear (cog) for Settings: toothed outline + centre hole. */
    val Settings: ImageVector = outlineIcon("Settings") {
        moveTo(10.07f, 5.27f)
        lineTo(10.56f, 2.91f); lineTo(13.44f, 2.91f); lineTo(13.93f, 5.27f)
        lineTo(15.39f, 5.88f); lineTo(17.41f, 4.56f); lineTo(19.44f, 6.59f); lineTo(18.12f, 8.61f)
        lineTo(18.73f, 10.07f); lineTo(21.09f, 10.56f); lineTo(21.09f, 13.44f); lineTo(18.73f, 13.93f)
        lineTo(18.12f, 15.39f); lineTo(19.44f, 17.41f); lineTo(17.41f, 19.44f); lineTo(15.39f, 18.12f)
        lineTo(13.93f, 18.73f); lineTo(13.44f, 21.09f); lineTo(10.56f, 21.09f); lineTo(10.07f, 18.73f)
        lineTo(8.61f, 18.12f); lineTo(6.59f, 19.44f); lineTo(4.56f, 17.41f); lineTo(5.88f, 15.39f)
        lineTo(5.27f, 13.93f); lineTo(2.91f, 13.44f); lineTo(2.91f, 10.56f); lineTo(5.27f, 10.07f)
        lineTo(5.88f, 8.61f); lineTo(4.56f, 6.59f); lineTo(6.59f, 4.56f); lineTo(8.61f, 5.88f)
        close()
        moveTo(15f, 12f)
        arcTo(3f, 3f, 0f, false, true, 9f, 12f)
        arcTo(3f, 3f, 0f, false, true, 15f, 12f)
    }
    val Star: ImageVector = outlineIcon("Star") {
        moveTo(12f, 20.5f)
        lineTo(4.5f, 15.9f)
        curveTo(2.6f, 13.9f, 2.6f, 10.9f, 4.5f, 9f)
        curveTo(6.4f, 7.1f, 9.4f, 7.1f, 12f, 9.4f)
        curveTo(14.6f, 7.1f, 17.6f, 7.1f, 19.5f, 9f)
        curveTo(21.4f, 10.9f, 21.4f, 13.9f, 19.5f, 15.9f)
        close()
    }
    /** Five-point star outline for the Favorites tab. */
    val StarOutline: ImageVector = outlineIcon("StarOutline") {
        moveTo(12f, 3.5f)
        lineTo(14.6f, 9f)
        lineTo(20.5f, 9.7f)
        lineTo(16.1f, 13.7f)
        lineTo(17.4f, 19.5f)
        lineTo(12f, 16.4f)
        lineTo(6.6f, 19.5f)
        lineTo(7.9f, 13.7f)
        lineTo(3.5f, 9.7f)
        lineTo(9.4f, 9f)
        close()
    }
    /** Filled five-point star, same path as [StarOutline]. */
    val StarFilled: ImageVector = filledIcon("StarFilled") {
        moveTo(12f, 3.5f)
        lineTo(14.6f, 9f)
        lineTo(20.5f, 9.7f)
        lineTo(16.1f, 13.7f)
        lineTo(17.4f, 19.5f)
        lineTo(12f, 16.4f)
        lineTo(6.6f, 19.5f)
        lineTo(7.9f, 13.7f)
        lineTo(3.5f, 9.7f)
        lineTo(9.4f, 9f)
        close()
    }
    /** Bus-stop sign board with a location pin, on a pole. */
    val SignPin: ImageVector = outlineIcon("SignPin") {
        // sign board, rounded rect x 5..19, y 3..13
        moveTo(7f, 3f); lineTo(17f, 3f)
        curveTo(18.1f, 3f, 19f, 3.9f, 19f, 5f)
        lineTo(19f, 11f)
        curveTo(19f, 12.1f, 18.1f, 13f, 17f, 13f)
        lineTo(7f, 13f)
        curveTo(5.9f, 13f, 5f, 12.1f, 5f, 11f)
        lineTo(5f, 5f)
        curveTo(5f, 3.9f, 5.9f, 3f, 7f, 3f)
        close()
        // location pin inside the board
        moveTo(12f, 11.5f)
        curveTo(9.8f, 9.7f, 9.2f, 8.5f, 9.2f, 7.4f)
        arcTo(2.8f, 2.8f, 0f, true, true, 14.8f, 7.4f)
        curveTo(14.8f, 8.5f, 14.2f, 9.7f, 12f, 11.5f)
        close()
        moveTo(12.9f, 7.3f)
        arcTo(0.9f, 0.9f, 0f, false, true, 11.1f, 7.3f)
        arcTo(0.9f, 0.9f, 0f, false, true, 12.9f, 7.3f)
        // pole and base
        moveTo(12f, 13f); lineTo(12f, 20.5f)
        moveTo(8f, 20.5f); lineTo(16f, 20.5f)
    }
    val Swap: ImageVector = outlineIcon("Swap") {
        moveTo(7f, 4f); lineTo(7f, 20f)
        moveTo(4f, 7f); lineTo(7f, 4f); lineTo(10f, 7f)
        moveTo(17f, 20f); lineTo(17f, 4f)
        moveTo(14f, 17f); lineTo(17f, 20f); lineTo(20f, 17f)
    }
    val Back: ImageVector = outlineIcon("Back") {
        moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
    }
    val Refresh: ImageVector = outlineIcon("Refresh") {
        moveTo(20f, 12f)
        arcTo(8f, 8f, 0f, true, true, 12f, 4f)
        moveTo(12f, 1.5f); lineTo(12f, 5.5f); lineTo(8.5f, 3.5f)
    }
    val Bus: ImageVector = outlineIcon("Bus") {
        moveTo(7f, 3f); lineTo(17f, 3f)
        curveTo(18.7f, 3f, 20f, 4.3f, 20f, 6f)
        lineTo(20f, 15f)
        curveTo(20f, 16.7f, 18.7f, 18f, 17f, 18f)
        lineTo(7f, 18f)
        curveTo(5.3f, 18f, 4f, 16.7f, 4f, 15f)
        lineTo(4f, 6f)
        curveTo(4f, 4.3f, 5.3f, 3f, 7f, 3f)
        close()
        // two decks: upper and lower windshield bands
        moveTo(4f, 8.5f); lineTo(20f, 8.5f)
        moveTo(4f, 13.5f); lineTo(20f, 13.5f)
        moveTo(12f, 3f); lineTo(12f, 13.5f)
        moveTo(8f, 21f); lineTo(9.5f, 18f)
        moveTo(16f, 21f); lineTo(14.5f, 18f)
    }
    val Check: ImageVector = outlineIcon("Check") {
        moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f)
    }
}
