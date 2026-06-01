/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.organizer.creation.screen.ui.spacecreator.chooselayout

import androidx.compose.ui.unit.Dp

/** Encapsulates computed outer and inner dimensions of the Choose Layout preview card. */
data class ChooseLayoutCardSize(
    val outerWidth: Dp,
    val outerHeight: Dp,
    val innerWidth: Dp,
    val innerHeight: Dp,
)

/**
 * Math utility to compute dynamic, mathematically perfect cell aspect-ratio height scaling with
 * split-screen capping safety constraints.
 */
// TODO(b/514401179): Implement a long-term approach that better handles widget previews,
// grid size changes, and capping safety constraints.
object ChooseLayoutMath {

    fun calculateCardSize(
        screenWidth: Dp,
        cellAspectRatio: Float,
        gridColumns: Int,
        gridRows: Int,
        cellLayoutBorderSpaceHorizontal: Dp,
        cellLayoutBorderSpaceVertical: Dp,
    ): ChooseLayoutCardSize {
        // 1. Compute responsive target card dimensions (width locked to 75.7% of screen)
        val targetCardWidth = screenWidth * ChooseLayoutDimens.outerCardWidthRatio
        val targetInnerWidth = targetCardWidth - (ChooseLayoutDimens.previewInsetHorizontal * 2)

        // 2. Compute preview cell height using the active cell aspect ratio
        val previewCellWidth =
            (targetInnerWidth - cellLayoutBorderSpaceHorizontal * (gridColumns - 1)) / gridColumns
        val previewCellHeight = previewCellWidth / cellAspectRatio

        // 3. Calculate dynamic target inner height to fit all rows perfectly
        val targetInnerHeight =
            (previewCellHeight * gridRows) + cellLayoutBorderSpaceVertical * (gridRows - 1)
        val targetOuterHeight = targetInnerHeight + (ChooseLayoutDimens.previewInsetVertical * 2)

        return ChooseLayoutCardSize(
            outerWidth = targetCardWidth,
            outerHeight = targetOuterHeight,
            innerWidth = targetInnerWidth,
            innerHeight = targetInnerHeight,
        )
    }
}
