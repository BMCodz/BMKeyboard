/*
 * BM Keyboard - the Store row's glyph
 * Copyright (C) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

/*
 * The glyph on the Store row's tile.
 *
 * It lives in its own file so the drawing can be swapped without touching anything else: replace
 * the two path blocks below (or return any other ImageVector) and the Store row, and any other row
 * whose English title is "Store", picks it up. Everything else about the row stays where it is:
 * the tile size, the corner radius, the blue and the 60% glyph size come from
 * bmk_settings_v7_style.kt, not from here.
 *
 * Drawn on the same 24 x 24 grid as the Material glyphs the other rows use, as an outline with a
 * 2 unit stroke and round joins, so it sits at the same weight as the gear and the rest. A plain
 * shopping bag: body plus handle, no storefront, no lettering, nothing borrowed from another
 * company's mark.
 */

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A plain shopping bag, outlined, for the Store row. */
val BmkStoreBagIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BmkStoreBag",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val ink = SolidColor(Color.Black)

        // Handle: a half circle sitting on the body's top edge, 6.4 wide, apex at y 4.6.
        path(
            name = "handle",
            stroke = ink,
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8.2f, 8.4f)
            arcTo(
                horizontalEllipseRadius = 3.8f,
                verticalEllipseRadius = 3.8f,
                theta = 0f,
                isMoreThanHalf = false,
                isPositiveArc = true,
                x1 = 15.8f,
                y1 = 8.4f
            )
        }

        // Body: 12.6 x 11.1 with 2.5 corners. With the stroke the ink box is x 4.7..19.3 and
        // y 3.6..20.5, so it sits centred in the square rather than on its baseline.
        path(
            name = "body",
            stroke = ink,
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8.2f, 8.4f)
            lineTo(15.8f, 8.4f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 18.3f, y1 = 10.9f)
            lineTo(18.3f, 17f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15.8f, y1 = 19.5f)
            lineTo(8.2f, 19.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 5.7f, y1 = 17f)
            lineTo(5.7f, 10.9f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 8.2f, y1 = 8.4f)
            close()
        }
    }.build()
}
