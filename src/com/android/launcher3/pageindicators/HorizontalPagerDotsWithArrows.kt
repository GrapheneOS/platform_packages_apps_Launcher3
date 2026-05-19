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

package com.android.launcher3.pageindicators

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.launcher3.R

/**
 * A Jetpack Compose implementation of a page indicator that includes left and right arrows for
 * navigation.
 *
 * @param numPages Total number of pages.
 * @param pagerState The current state of the pager.
 * @param onPrevClick Callback when the previous arrow is clicked.
 * @param onNextClick Callback when the next arrow is clicked.
 * @param modifier Modifier for the container.
 * @param dotsModifier Modifier specifically for the dots section.
 * @param dotStyle Style for the dots.
 * @param alpha Alpha for the entire component.
 * @param arrowColor Color of the arrow icons.
 * @param arrowBgColor Background color of the arrows when pressed/hovered.
 * @param showArrows Whether the arrows should be shown.
 */
@Composable
fun HorizontalPagerDotsWithArrows(
    numPages: Int,
    pagerState: PagerState,
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier,
    dotsModifier: Modifier = Modifier,
    dotStyle: DotStyle = DotStyle.default(),
    alpha: Float = 1f,
    getScalingFactor: ((Int) -> Float)? = null,
    onActiveDotBoundsChanged: ((Rect) -> Unit)? = null,
    arrowColor: Color = Color.Unspecified,
    arrowBgColor: Color = Color.Transparent,
    showArrows: Boolean = true,
) {
    val touchboxSize = IndicatorDimens.touchboxSize
    val compensation = IndicatorDimens.compensation
    // Effective width replicates legacy negative margins (e.g. 48dp - 8dp - 8dp = 32dp)
    val effectiveWidth = touchboxSize + compensation + compensation

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showArrows) {
            Box(modifier = Modifier.width(effectiveWidth), contentAlignment = Alignment.Center) {
                PaginationArrowCompose(
                    direction = Direction.START,
                    enabled = pagerState.finalPosition > 0,
                    onClick = onPrevClick,
                    color = arrowColor,
                    backgroundColor = arrowBgColor,
                    modifier = Modifier.alpha(alpha).wrapContentSize(unbounded = true),
                )
            }
        }

        HorizontalPagerDotsCompose(
            numPages = numPages,
            pagerState = pagerState,
            dotStyle = dotStyle,
            getScalingFactor = getScalingFactor,
            alpha = alpha,
            onActiveDotBoundsChanged = onActiveDotBoundsChanged,
            modifier = dotsModifier,
        )

        if (showArrows) {
            Box(modifier = Modifier.width(effectiveWidth), contentAlignment = Alignment.Center) {
                PaginationArrowCompose(
                    direction = Direction.END,
                    enabled = pagerState.finalPosition < numPages - 1,
                    onClick = onNextClick,
                    color = arrowColor,
                    backgroundColor = arrowBgColor,
                    modifier = Modifier.alpha(alpha).wrapContentSize(unbounded = true),
                )
            }
        }
    }
}

private object IndicatorDimens {
    val touchboxSize: Dp
        @Composable get() = dimensionResource(R.dimen.folder_arrow_touchbox_length)

    val compensation: Dp
        @Composable get() = dimensionResource(R.dimen.folder_arrow_margin_compensation)
}
