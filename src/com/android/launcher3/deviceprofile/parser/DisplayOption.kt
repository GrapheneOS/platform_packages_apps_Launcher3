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
package com.android.launcher3.deviceprofile.parser

import android.content.Context
import android.content.res.TypedArray
import android.graphics.PointF
import android.text.TextUtils
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.deviceprofile.parser.DeviceTypedMap.COUNT_SIZES
import com.android.launcher3.deviceprofile.parser.DeviceTypedMap.INDEX_DEFAULT
import com.android.launcher3.deviceprofile.parser.DeviceTypedMap.parsePointMap
import com.android.launcher3.deviceprofile.parser.DeviceTypedMap.parsePointMapFromDefaults
import com.android.launcher3.deviceprofile.parser.DeviceTypedMap.parseTypedMap
import com.android.launcher3.display.LauncherDisplayInfo
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow

class DisplayOption
private constructor(@JvmField val grid: GridOption, context: Context, ta: TypedArray) {

    @JvmField val minWidthDps: Float = ta.getFloat(R.styleable.ProfileDisplayOption_minWidthDps, 0f)
    @JvmField
    val minHeightDps: Float = ta.getFloat(R.styleable.ProfileDisplayOption_minHeightDps, 0f)
    @JvmField
    val canBeDefault: Boolean = ta.getBoolean(R.styleable.ProfileDisplayOption_canBeDefault, false)

    @JvmField
    val minCellSize: Array<PointF> =
        ta.parsePointMap(
            R.styleable.ProfileDisplayOption_minCellWidth,
            R.styleable.ProfileDisplayOption_minCellHeight,
            R.styleable.ProfileDisplayOption_minCellWidthLandscape,
            R.styleable.ProfileDisplayOption_minCellHeightLandscape,
            R.styleable.ProfileDisplayOption_minCellWidthTwoPanelPortrait,
            R.styleable.ProfileDisplayOption_minCellHeightTwoPanelPortrait,
            R.styleable.ProfileDisplayOption_minCellWidthTwoPanelLandscape,
            R.styleable.ProfileDisplayOption_minCellHeightTwoPanelLandscape,
        )

    private val defaultBorderSpace =
        ta.parseTypedMap(
            0f,
            R.styleable.ProfileDisplayOption_borderSpace,
            R.styleable.ProfileDisplayOption_borderSpaceLandscape,
            R.styleable.ProfileDisplayOption_borderSpaceTwoPanelPortrait,
            R.styleable.ProfileDisplayOption_borderSpaceTwoPanelLandscape,
        ) { index, v ->
            getFloat(index, v)
        }

    @JvmField
    val borderSpaces: Array<PointF> =
        ta.parsePointMapFromDefaults(
            defaultBorderSpace,
            R.styleable.ProfileDisplayOption_borderSpaceHorizontal,
            R.styleable.ProfileDisplayOption_borderSpaceVertical,
            R.styleable.ProfileDisplayOption_borderSpaceLandscapeHorizontal,
            R.styleable.ProfileDisplayOption_borderSpaceLandscapeVertical,
            R.styleable.ProfileDisplayOption_borderSpaceTwoPanelPortraitHorizontal,
            R.styleable.ProfileDisplayOption_borderSpaceTwoPanelPortraitVertical,
            R.styleable.ProfileDisplayOption_borderSpaceTwoPanelLandscapeHorizontal,
            R.styleable.ProfileDisplayOption_borderSpaceTwoPanelLandscapeVertical,
        )

    @JvmField
    val horizontalMargin: FloatArray =
        ta.parseTypedMap(
                0f,
                R.styleable.ProfileDisplayOption_horizontalMargin,
                R.styleable.ProfileDisplayOption_horizontalMarginLandscape,
                R.styleable.ProfileDisplayOption_horizontalMarginTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_horizontalMarginTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    @JvmField
    val hotseatBarBottomSpace: FloatArray =
        ta.parseTypedMap(
                context.resources.getFloat(R.dimen.hotseat_bar_bottom_space_default),
                R.styleable.ProfileDisplayOption_hotseatBarBottomSpace,
                R.styleable.ProfileDisplayOption_hotseatBarBottomSpaceLandscape,
                R.styleable.ProfileDisplayOption_hotseatBarBottomSpaceTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_hotseatBarBottomSpaceTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    @JvmField
    val hotseatQsbSpace: FloatArray =
        ta.parseTypedMap(
                context.resources.getFloat(R.dimen.hotseat_qsb_space_default),
                R.styleable.ProfileDisplayOption_hotseatQsbSpace,
                R.styleable.ProfileDisplayOption_hotseatQsbSpaceLandscape,
                R.styleable.ProfileDisplayOption_hotseatQsbSpaceTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_hotseatQsbSpaceTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    @JvmField
    val iconSizes: FloatArray =
        ta.parseTypedMap(
                0f,
                R.styleable.ProfileDisplayOption_iconImageSize,
                R.styleable.ProfileDisplayOption_iconSizeLandscape,
                R.styleable.ProfileDisplayOption_iconSizeTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_iconSizeTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    @JvmField
    val textSizes: FloatArray =
        ta.parseTypedMap(
                0f,
                R.styleable.ProfileDisplayOption_iconTextSize,
                R.styleable.ProfileDisplayOption_iconTextSizeLandscape,
                R.styleable.ProfileDisplayOption_iconTextSizeTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_iconTextSizeTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    @JvmField
    val allAppsCellSize: Array<PointF> =
        ta.parsePointMap(
            R.styleable.ProfileDisplayOption_allAppsCellWidth,
            R.styleable.ProfileDisplayOption_allAppsCellHeight,
            R.styleable.ProfileDisplayOption_allAppsCellWidthLandscape,
            R.styleable.ProfileDisplayOption_allAppsCellHeightLandscape,
            R.styleable.ProfileDisplayOption_allAppsCellWidthTwoPanelPortrait,
            R.styleable.ProfileDisplayOption_allAppsCellHeightTwoPanelPortrait,
            R.styleable.ProfileDisplayOption_allAppsCellWidthTwoPanelLandscape,
            R.styleable.ProfileDisplayOption_allAppsCellHeightTwoPanelLandscape,
        )

    @JvmField
    val allAppsIconSizes: FloatArray =
        ta.parseTypedMap(
                iconSizes[INDEX_DEFAULT],
                R.styleable.ProfileDisplayOption_allAppsIconSize,
                R.styleable.ProfileDisplayOption_allAppsIconSizeLandscape,
                R.styleable.ProfileDisplayOption_allAppsIconSizeTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_allAppsIconSizeTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    @JvmField
    val allAppsIconTextSizes: FloatArray =
        ta.parseTypedMap(
                textSizes[INDEX_DEFAULT],
                R.styleable.ProfileDisplayOption_allAppsIconTextSize,
                R.styleable.ProfileDisplayOption_allAppsIconTextSize,
                R.styleable.ProfileDisplayOption_allAppsIconTextSizeTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_allAppsIconTextSizeTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    @JvmField
    val allAppsBorderSpaces: Array<PointF> =
        ta.parsePointMapFromDefaults(
            defaults =
                ta.parseTypedMap(
                    defaultBorderSpace[INDEX_DEFAULT],
                    R.styleable.ProfileDisplayOption_allAppsBorderSpace,
                    R.styleable.ProfileDisplayOption_allAppsBorderSpaceLandscape,
                    R.styleable.ProfileDisplayOption_allAppsBorderSpaceTwoPanelPortrait,
                    R.styleable.ProfileDisplayOption_allAppsBorderSpaceTwoPanelLandscape,
                ) { index, v ->
                    getFloat(index, v)
                },
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceHorizontal,
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceVertical,
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceLandscapeHorizontal,
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceLandscapeVertical,
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceTwoPanelPortraitHorizontal,
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceTwoPanelPortraitVertical,
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceTwoPanelLandscapeHorizontal,
            R.styleable.ProfileDisplayOption_allAppsBorderSpaceTwoPanelLandscapeVertical,
        )

    @JvmField
    val transientTaskbarIconSize: FloatArray =
        ta.parseTypedMap(
                context.resources.getFloat(R.dimen.taskbar_icon_size),
                R.styleable.ProfileDisplayOption_transientTaskbarIconSize,
                R.styleable.ProfileDisplayOption_transientTaskbarIconSizeLandscape,
                R.styleable.ProfileDisplayOption_transientTaskbarIconSizeTwoPanelPortrait,
                R.styleable.ProfileDisplayOption_transientTaskbarIconSizeTwoPanelLandscape,
            ) { i, v ->
                getFloat(i, v)
            }
            .toFloatArray()

    /** Update current values by performing [op] on current and [other] value */
    fun merge(other: DisplayOption, op: (Float, Float) -> Float) {
        for (i in 0..<COUNT_SIZES) {
            iconSizes[i] = op(iconSizes[i], other.iconSizes[i])
            textSizes[i] = op(textSizes[i], other.textSizes[i])
            hotseatQsbSpace[i] = op(hotseatQsbSpace[i], other.hotseatQsbSpace[i])
            allAppsIconSizes[i] = op(allAppsIconSizes[i], other.allAppsIconSizes[i])
            allAppsIconTextSizes[i] = op(allAppsIconTextSizes[i], other.allAppsIconTextSizes[i])
            transientTaskbarIconSize[i] =
                op(transientTaskbarIconSize[i], other.transientTaskbarIconSize[i])
            hotseatBarBottomSpace[i] = op(hotseatBarBottomSpace[i], other.hotseatBarBottomSpace[i])
            horizontalMargin[i] = op(horizontalMargin[i], other.horizontalMargin[i])

            borderSpaces[i].x = op(borderSpaces[i].x, other.borderSpaces[i].x)
            borderSpaces[i].y = op(borderSpaces[i].y, other.borderSpaces[i].y)

            minCellSize[i].x = op(minCellSize[i].x, other.minCellSize[i].x)
            minCellSize[i].y = op(minCellSize[i].y, other.minCellSize[i].y)

            allAppsCellSize[i].x = op(allAppsCellSize[i].x, other.allAppsCellSize[i].x)
            allAppsCellSize[i].y = op(allAppsCellSize[i].y, other.allAppsCellSize[i].y)

            allAppsBorderSpaces[i].x = op(allAppsBorderSpaces[i].x, other.allAppsBorderSpaces[i].x)
            allAppsBorderSpaces[i].y = op(allAppsBorderSpaces[i].y, other.allAppsBorderSpaces[i].y)
        }
    }

    companion object {

        /**
         * Returns the list of [DisplayOption] defined for the [displayInfo]. If [gridName] is
         * provided, it filters the list the matching grid name, falling back to the full list if
         * nothing matches. If it's not provided, it returns the grids with
         * [DisplayOption.canBeDefault].
         */
        private fun getPredefinedDisplayOptions(
            displayInfo: LauncherDisplayInfo,
            gridName: String? = null,
            isFixedLandscapeMode: Boolean = false,
        ): List<DisplayOption> {
            val deviceType = displayInfo.deviceType
            val context = displayInfo.context
            val allOptions =
                GridOption.parseAllDefined(
                        context,
                        displayInfo,
                        filter = {
                            it.isEnabled(deviceType) &&
                                it.filterByFlag(deviceType, isFixedLandscapeMode)
                        },
                        mapper = { option, el ->
                            el.children("display-option")
                                .map {
                                    val ta =
                                        it.obtainAttrs(context, R.styleable.ProfileDisplayOption)
                                    DisplayOption(option, context, ta).also { ta.recycle() }
                                }
                                .toList()
                        },
                    )
                    .flatten()

            val filteredList =
                if (TextUtils.isEmpty(gridName)) {
                    allOptions.filter { it.canBeDefault }
                } else {
                    // Do not filter by [canBeDefault]. Since a previously set grid is no longer
                    // supported, use all enabled profiles to find the best alternative and not just
                    // the default setting. Once the best grid is fount, the grid name in
                    // preferences will be updated for next time.
                    allOptions.filter { it.grid.name == gridName }.ifEmpty { allOptions }
                }
            require(filteredList.isNotEmpty()) { "No display option with canBeDefault=true" }
            return filteredList
        }

        // Constants that affects the interpolation curve between statically defined device profile
        // buckets.
        private const val KNEARESTNEIGHBOR = 3
        private const val WEIGHT_POWER: Float = 5f

        // used to offset float not being able to express extremely small weights in extreme cases.
        private const val WEIGHT_EFFICIENT: Float = 100000f

        private fun determineGridSizeInDPs(displayInfo: LauncherDisplayInfo): Pair<Float, Float> {
            val deviceType = displayInfo.deviceType

            var minWidthPx = Int.MAX_VALUE
            var minHeightPx = Int.MAX_VALUE
            for (bounds in displayInfo.supportedBounds) {
                val isLargeScreen = displayInfo.isLargeScreen(bounds)
                if (isLargeScreen && deviceType == InvariantDeviceProfile.TYPE_MULTI_DISPLAY) {
                    // For split displays, take half width per page
                    minWidthPx = min(minWidthPx, (bounds.availableSize.x / 2))
                    minHeightPx = min(minHeightPx, bounds.availableSize.y)
                } else if (!isLargeScreen && bounds.isLandscape) {
                    // We will use transposed layout in this case
                    minWidthPx = min(minWidthPx, bounds.availableSize.y)
                    minHeightPx = min(minHeightPx, bounds.availableSize.x)
                } else {
                    minWidthPx = min(minWidthPx, bounds.availableSize.x)
                    minHeightPx = min(minHeightPx, bounds.availableSize.y)
                }
            }

            return Utilities.dpiFromPx(minWidthPx.toFloat(), displayInfo.densityDpi) to
                Utilities.dpiFromPx(minHeightPx.toFloat(), displayInfo.densityDpi)
        }

        /**
         * Parses all the predefined DisplayOption and returns a weighted DisplayOption based on the
         * [displayInfo] in [isFixedLandscapeMode]
         *
         * @param gridName, if provided filters the list to matching name
         * @param filterColumnCount, filters the options to match the exact column count. If none
         *   match, this filtering is ignored
         */
        @JvmStatic
        fun parseWeightedPredefinedDisplayOption(
            displayInfo: LauncherDisplayInfo,
            gridName: String?,
            isFixedLandscapeMode: Boolean,
            filterColumnCount: Int,
        ): DisplayOption {
            val (width, height) = determineGridSizeInDPs(displayInfo)

            // Distance from the device size
            fun DisplayOption.distance() = hypot((minWidthDps - width), (minHeightDps - height))

            val allOptions =
                getPredefinedDisplayOptions(displayInfo, gridName, isFixedLandscapeMode)

            // Sort the profiles based on the closeness to the device size
            val points =
                allOptions
                    .filter { it.grid.numColumns == filterColumnCount }
                    .ifEmpty { allOptions }
                    .sortedBy { it.distance() }

            val closestPoint = points[0]
            if (closestPoint.distance() == 0f) return closestPoint

            val closestOption = closestPoint.grid
            var combinedWeight = 0f

            // Calculate the weighted average as
            // out = (w1 * p1 + w2 * p2 + w3 * p3...) / (w1 + w2 + w3...)
            val out = createEmpty(displayInfo.context, closestOption)
            for (i in 0..<min(points.size, KNEARESTNEIGHBOR)) {
                val p = points[i]
                val w = WEIGHT_EFFICIENT / p.distance().pow(WEIGHT_POWER)
                combinedWeight += w
                // out = out + w * p
                out.merge(p) { f1, f2 -> f1 + w * f2 }
            }
            // out = out / combinedWeight
            out.merge(out) { f1, _ -> f1 / combinedWeight }

            // Since the bitmaps are persisted, ensure that all bitmap sizes are not larger than
            // predefined size to avoid cache invalidation
            for (i in out.iconSizes.indices) {
                out.iconSizes[i] = min(out.iconSizes[i], closestPoint.iconSizes[i])
            }
            return out
        }

        private fun createEmpty(context: Context, grid: GridOption): DisplayOption {
            val ta = context.obtainStyledAttributes(R.styleable.ProfileDisplayOption)
            return DisplayOption(grid, context, ta).also {
                it.merge(it) { _, _ -> 0f }
                ta.recycle()
            }
        }
    }
}
