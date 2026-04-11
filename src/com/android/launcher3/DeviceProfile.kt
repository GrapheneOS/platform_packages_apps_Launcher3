/*
 * Copyright (C) 2008 The Android Open Source Project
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
package com.android.launcher3

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.PointF
import android.graphics.Rect
import android.util.DisplayMetrics
import android.view.Surface
import com.android.launcher3.CellLayout.ContainerType
import com.android.launcher3.DeviceProfile.ViewScaleProvider
import com.android.launcher3.deviceprofile.AllAppsProfile
import com.android.launcher3.deviceprofile.AllAppsProfile.Factory.createAllAppsWithResponsive
import com.android.launcher3.deviceprofile.BottomSheetProfile
import com.android.launcher3.deviceprofile.BottomSheetProfile.Factory.createBottomSheetProfile
import com.android.launcher3.deviceprofile.DeviceConfiguration
import com.android.launcher3.deviceprofile.DeviceProperties
import com.android.launcher3.deviceprofile.DeviceProperties.Factory.createDeviceProperties
import com.android.launcher3.deviceprofile.DropTargetProfile
import com.android.launcher3.deviceprofile.DropTargetProfile.Factory.createDropTargetProfile
import com.android.launcher3.deviceprofile.FolderProfile
import com.android.launcher3.deviceprofile.FolderProfile.Factory.createFolderProfile
import com.android.launcher3.deviceprofile.HotseatProfile
import com.android.launcher3.deviceprofile.HotseatProfile.Factory.createHotseatProfile
import com.android.launcher3.deviceprofile.HotseatProfileInitialValues.Factory.createHotseatProfileInitialValues
import com.android.launcher3.deviceprofile.OverviewProfile
import com.android.launcher3.deviceprofile.OverviewProfile.Factory.createOverviewProfile
import com.android.launcher3.deviceprofile.SysuiProfile
import com.android.launcher3.deviceprofile.SysuiProfile.Factory.createSysuiProfile
import com.android.launcher3.deviceprofile.TaskbarProfile
import com.android.launcher3.deviceprofile.TaskbarProfile.Factory.createTaskbarProfile
import com.android.launcher3.deviceprofile.WorkspaceProfile
import com.android.launcher3.deviceprofile.WorkspaceProfile.Factory.createWorkspaceProfile
import com.android.launcher3.deviceprofile.parser.DisplayOptionSpec
import com.android.launcher3.display.DisplayController.Companion.getNavigationMode
import com.android.launcher3.display.LauncherDisplayInfo
import com.android.launcher3.icons.IconNormalizer
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.responsive.CalculatedCellSpec
import com.android.launcher3.responsive.CalculatedHotseatSpec
import com.android.launcher3.responsive.CalculatedResponsiveSpec
import com.android.launcher3.responsive.HotseatSpecsProvider
import com.android.launcher3.responsive.ResponsiveCellSpecsProvider
import com.android.launcher3.responsive.ResponsiveSpec.Companion.ResponsiveSpecType.AllApps
import com.android.launcher3.responsive.ResponsiveSpec.Companion.ResponsiveSpecType.Folder
import com.android.launcher3.responsive.ResponsiveSpec.Companion.ResponsiveSpecType.Workspace
import com.android.launcher3.responsive.ResponsiveSpec.DimensionType.HEIGHT
import com.android.launcher3.responsive.ResponsiveSpec.DimensionType.WIDTH
import com.android.launcher3.responsive.ResponsiveSpecsProvider.Companion.create
import com.android.launcher3.util.IconSizeSteps
import com.android.launcher3.util.PrettyPrinter
import com.android.launcher3.util.ResourceHelper
import com.android.launcher3.util.WindowBounds
import com.android.launcher3.util.window.WindowManagerProxy
import com.android.systemui.shared.Flags
import java.io.PrintWriter
import java.util.function.Consumer
import java.util.function.Supplier
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

@SuppressLint("NewApi")
class DeviceProfile
internal constructor(
    @JvmField val inv: InvariantDeviceProfile,
    val displayInfo: LauncherDisplayInfo,
    val deviceProperties: DeviceProperties,
    private val viewScaleProvider: ViewScaleProvider,
    dimensionOverrideProvider: Consumer<DeviceProfile?>,
    val displayOptionSpec: DisplayOptionSpec,
) {
    private val iconSizeSteps: IconSizeSteps

    // Variables used only when creating the DeviceProfile.
    private val isScalableGrid: Boolean
    private val typeIndex: Int
    private val metrics: DisplayMetrics

    // Responsive grid
    private val responsiveWorkspaceWidthSpec: CalculatedResponsiveSpec
    private val responsiveWorkspaceHeightSpec: CalculatedResponsiveSpec
    private val responsiveAllAppsWidthSpec: CalculatedResponsiveSpec
    private val responsiveAllAppsHeightSpec: CalculatedResponsiveSpec
    private val responsiveFolderWidthSpec: CalculatedResponsiveSpec
    private val responsiveFolderHeightSpec: CalculatedResponsiveSpec
    private val responsiveHotseatSpec: CalculatedHotseatSpec
    private val responsiveWorkspaceCellSpec: CalculatedCellSpec
    private val responsiveAllAppsCellSpec: CalculatedCellSpec

    var workspaceProfile: WorkspaceProfile
    val bottomSheetProfile: BottomSheetProfile
    var folderProfile: FolderProfile
    var allAppsProfile: AllAppsProfile
    val overviewProfile: OverviewProfile

    // Hotseat
    var hotseatProfile: HotseatProfile

    val sysuiProfile: SysuiProfile

    val dropTargetProfile: DropTargetProfile

    // Taskbar
    var taskbarProfile: TaskbarProfile

    @Deprecated(
        """TODO(B/477295763) Properties of an immutable object shouldn't be updated, this
      change doesn't ensure that the update values get propagated through the system. This
      functionality has been here since 2021, this function was created as part of a refactor and
      is kept to prevent altering the behaviour."""
    )
    fun updateIsTaskbarPresentInApps(value: Boolean) {
        taskbarProfile = taskbarProfile.updateIsTaskbarPresentInApps(value)
    }

    private val isLandscapeOrientation: Boolean
        get() =
            inv.isFixedLandscape ||
                isVerticalBarLayout ||
                (deviceProperties.isLargeScreen && deviceProperties.isLandscape)

    val maxAllAppsRowCount: Int
        /**
         * Return maximum of all apps row count displayed on screen. Note that 1) Partially
         * displayed row is counted as 1 row, and 2) we don't exclude the space of floating search
         * bar. This method is used for calculating number of [BubbleTextView] we need to
         * pre-inflate. Thus reasonable over estimation is fine.
         */
        get() =
            (ceil(
                    ((deviceProperties.availableHeightPx - allAppsProfile.padding.top) /
                        allAppsProfile.cellHeightPx.toFloat())
                ))
                .toInt()

    /**
     * Calculates the width of the hotseat, changing spaces between the icons and removing icons if
     * necessary.
     */
    fun recalculateHotseatWidthAndBorderSpace(hotseatIcons: Int) {
        hotseatProfile.recalculateHotseatWidthAndBorderSpace(inv, this, hotseatIcons)
    }

    /** Creates a builder with the current properties filled in */
    fun toBuilder(): Builder {
        val bounds = deviceProperties.createWindowBounds()
        bounds.bounds.offsetTo(deviceProperties.windowX, deviceProperties.windowY)
        bounds.insets.set(deviceProperties.insets)

        return inv.newDPBuilder(displayInfo)
            .setWindowBounds(bounds)
            .setIsMultiDisplay(deviceProperties.deviceConfiguration.isMultiDisplay)
            .setExternalDisplay(deviceProperties.deviceConfiguration.isExternalDisplay)
            .setGestureMode(deviceProperties.deviceConfiguration.isGestureMode)
            .setDisplayOptionSpec(displayOptionSpec)
    }

    /** Creates a copy of the current device profile */
    fun copy(): DeviceProfile = toBuilder().build()

    /** Creates a taskbar profile based on this device profiles. */
    fun updateTaskbarProfile(res: Resources, isTransient: Boolean): TaskbarProfile =
        createTaskbarProfile(
            res,
            isTransient,
            deviceProperties.taskbarConfiguration.isTaskbarPresent,
            displayOptionSpec,
        )

    /** Recreates the FolderProfile using current calculations */
    fun recreateFolderProfile(res: Resources): FolderProfile {
        return createFolderProfile(
            metrics,
            inv,
            typeIndex,
            res,
            responsiveFolderHeightSpec,
            responsiveWorkspaceCellSpec,
            responsiveFolderWidthSpec,
            iconSizeSteps,
            workspaceProfile,
        )
    }

    fun updateInsets(insets: Rect) = deviceProperties.insets.set(insets)

    /**
     * The current device insets. This is generally same as the insets being dispatched to
     * [Insettable] elements, but can differ if the element is using a different profile.
     */
    val insets: Rect
        get() = deviceProperties.insets

    /** Gets the number of panels within the workspace. */
    val panelCount: Int
        get() = if (deviceProperties.isTwoPanels) 2 else 1

    /**
     * Gets the space in px from the bottom of last item in the vertical-bar hotseat to the bottom
     * of the screen.
     */
    private fun getVerticalHotseatLastItemBottomOffset(context: Context): Int {
        val hotseatBarPadding = getHotseatLayoutPadding(context)
        val cellHeight =
            calculateCellHeight(
                (deviceProperties.heightPx - hotseatBarPadding.top - hotseatBarPadding.bottom),
                hotseatProfile.borderSpace,
                hotseatProfile.numShownIcons,
            )
        val extraIconEndSpacing = (cellHeight - workspaceProfile.iconSizePx) / 2
        return extraIconEndSpacing + hotseatBarPadding.bottom
    }

    /** Gets the scaled top of the workspace in px for the spring-loaded edit state. */
    val cellLayoutSpringLoadShrunkTop: Float
        get() =
            (deviceProperties.insets.top +
                    dropTargetProfile.barTopMarginPx +
                    dropTargetProfile.barSizePx +
                    dropTargetProfile.barBottomMarginPx)
                .toFloat()

    /**
     * Returns the total height of the drop target bar, including its top and bottom margins and the
     * padding below it.
     */
    val dropTargetBarHeight: Float
        get() =
            (dropTargetProfile.barSizePx +
                    dropTargetProfile.barTopMarginPx +
                    dropTargetProfile.barBottomMarginPx +
                    dropTargetProfile.buttonWorkspaceEdgeGapPx)
                .toFloat()

    /** Gets the scaled bottom of the workspace in px for the spring-loaded edit state. */
    fun getCellLayoutSpringLoadShrunkBottom(context: Context): Float {
        val topOfHotseat = (hotseatProfile.barSizePx + hotseatProfile.springLoadedBarTopMarginPx)
        return (deviceProperties.heightPx -
                (if (isVerticalBarLayout) getVerticalHotseatLastItemBottomOffset(context)
                else topOfHotseat))
            .toFloat()
    }

    /** Gets the scale of the workspace for the spring-loaded edit state. */
    fun getWorkspaceSpringLoadScale(context: Context): Float {
        var scale =
            ((getCellLayoutSpringLoadShrunkBottom(context) - cellLayoutSpringLoadShrunkTop) /
                cellLayoutHeight)
        scale = min(scale, 1.0f)

        // Reduce scale if next pages would not be visible after scaling the workspace.
        val workspaceWidth = deviceProperties.availableWidthPx
        val scaledWorkspaceWidth = workspaceWidth * scale
        val maxAvailableWidth =
            (workspaceWidth - (2 * workspaceProfile.workspaceSpringLoadedMinNextPageVisiblePx))
        if (scaledWorkspaceWidth > maxAvailableWidth) {
            scale *= maxAvailableWidth / scaledWorkspaceWidth
        }
        return scale
    }

    /**
     * Gets the width of a single Cell Layout, aka a single panel within a Workspace.
     *
     * This is the width of a Workspace, less its horizontal padding. Note that two-panel layouts
     * have two Cell Layouts per workspace.
     */
    val cellLayoutWidth: Int
        get() =
            (deviceProperties.availableWidthPx - workspaceProfile.getTotalWorkspacePadding().x) /
                panelCount

    /**
     * Gets the height of a single Cell Layout, aka a single panel within a Workspace.
     *
     * This is the height of a Workspace, less its vertical padding.
     */
    val cellLayoutHeight: Int
        get() = (deviceProperties.availableHeightPx - workspaceProfile.getTotalWorkspacePadding().y)

    /**
     * Returns the new border space that should be used between hotseat icons after adjusting it to
     * the bubble bar.
     *
     * Does not check for visible bubbles persistence, so caller should call
     * [.shouldAdjustHotseatOrQsbForBubbleBar] first.
     *
     * If there's no adjustment needed, this method returns `0`.
     *
     * @see .shouldAdjustHotseatOrQsbForBubbleBar
     */
    fun getHotseatAdjustedBorderSpaceForBubbleBar(context: Context): Float {
        if (shouldAlignBubbleBarWithQSB() || !shouldAdjustHotseatOrQsbForBubbleBar(context)) {
            return 0f
        }
        // The adjustment is shrinking the hotseat's width by 1 icon on either side.
        val iconsWidth =
            (workspaceProfile.iconSizePx * hotseatProfile.numShownIcons +
                hotseatProfile.borderSpace * (hotseatProfile.numShownIcons - 1))
        val newWidth = iconsWidth - 2 * workspaceProfile.iconSizePx
        // Evenly space the icons within the boundaries of the new width.
        return (newWidth - workspaceProfile.iconSizePx * hotseatProfile.numShownIcons).toFloat() /
            (hotseatProfile.numShownIcons - 1)
    }

    /**
     * Returns the hotseat icon translation X for the cellX index.
     *
     * Does not check for visible bubbles persistence, so caller should call
     * [.shouldAdjustHotseatOrQsbForBubbleBar] first.
     *
     * If there's no adjustment needed, this method returns `0`.
     *
     * @see .shouldAdjustHotseatOrQsbForBubbleBar
     */
    fun getHotseatAdjustedTranslation(context: Context, cellX: Int): Float {
        val borderSpace = getHotseatAdjustedBorderSpaceForBubbleBar(context)
        if (borderSpace == 0f) return borderSpace
        val borderSpaceDelta = borderSpace - hotseatProfile.borderSpace
        return workspaceProfile.iconSizePx + cellX * borderSpaceDelta
    }

    /** Returns whether hotseat should be adjusted for the bubble bar. */
    fun shouldAdjustHotseatForBubbleBar(context: Context, hasBubbles: Boolean): Boolean {
        return hasBubbles &&
            shouldAlignBubbleBarWithHotseat() &&
            shouldAdjustHotseatOrQsbForBubbleBar(context)
    }

    /** Returns whether hotseat or QSB should be adjusted for the bubble bar. */
    fun shouldAdjustHotseatOrQsbForBubbleBar(context: Context): Boolean {
        // only need to adjust if QSB is on top of the hotseat and there's not enough space for the
        // bubble bar to either side of the hotseat.
        if (hotseatProfile.isQsbInline) return false
        val hotseatPadding = getHotseatLayoutPadding(context)
        val hotseatMinHorizontalPadding = min(hotseatPadding.left, hotseatPadding.right)
        return hotseatMinHorizontalPadding <= sysuiProfile.mBubbleBarSpaceThresholdPx
    }

    /** Returns the padding for hotseat view */
    fun getHotseatLayoutPadding(context: Context): Rect {
        val hotseatBarPadding = Rect()
        if (isVerticalBarLayout) {
            // The hotseat icons will be placed in the middle of the hotseat cells.
            // Changing the hotseatCellHeightPx is not affecting hotseat icon positions
            // in vertical bar layout.
            val paddingTop =
                max((deviceProperties.insets.top + workspaceProfile.cellLayoutPaddingPx.top), 0)
            val paddingBottom =
                max(
                    (deviceProperties.insets.bottom + workspaceProfile.cellLayoutPaddingPx.bottom),
                    0,
                )

            if (isSeascape) {
                hotseatBarPadding[
                    deviceProperties.insets.left + hotseatProfile.barEdgePaddingPx,
                    paddingTop,
                    hotseatProfile.barWorkspaceSpacePx] = paddingBottom
            } else {
                hotseatBarPadding[
                    hotseatProfile.barWorkspaceSpacePx,
                    paddingTop,
                    deviceProperties.insets.right + hotseatProfile.barEdgePaddingPx] = paddingBottom
            }
        } else if (inv.isFixedLandscape) {
            // Center the QSB vertically with hotseat
            val hotseatBarBottomPadding = hotseatBarBottomPadding
            val hotseatPlusQSBWidth = workspaceProfile.getIconToIconWidthForColumns(inv.numColumns)

            // This is needed because of b/235886078 since QSB needs to span to the icon borders
            val iconExtraSpacePx =
                workspaceProfile.iconSizePx - getIconVisibleSizePx(workspaceProfile.iconSizePx)
            val qsbWidth = additionalQsbSpace + iconExtraSpacePx / 2

            val availableWidthPxForHotseat =
                ((deviceProperties.availableWidthPx -
                    abs(workspaceProfile.workspacePadding.width()) -
                    abs(workspaceProfile.cellLayoutPaddingPx.width())))
            val remainingSpaceOnSide = (availableWidthPxForHotseat - hotseatPlusQSBWidth) / 2

            hotseatBarPadding[
                (remainingSpaceOnSide +
                    deviceProperties.insets.left +
                    workspaceProfile.workspacePadding.left +
                    workspaceProfile.cellLayoutPaddingPx.left),
                (hotseatProfile.barSizePx - hotseatBarBottomPadding - hotseatProfile.cellHeightPx),
                (remainingSpaceOnSide +
                    deviceProperties.insets.right +
                    workspaceProfile.workspacePadding.right +
                    workspaceProfile.cellLayoutPaddingPx.right)] = hotseatBarBottomPadding
            if (Utilities.isRtl(context.resources)) {
                hotseatBarPadding.right += qsbWidth
            } else {
                hotseatBarPadding.left += qsbWidth
            }
        } else if (deviceProperties.taskbarConfiguration.isTaskbarPresent) {
            // Center the QSB vertically with hotseat
            val hotseatBarBottomPadding = hotseatBarBottomPadding
            val hotseatBarTopPadding =
                (hotseatProfile.barSizePx - hotseatBarBottomPadding - hotseatProfile.cellHeightPx)

            val hotseatWidth = hotseatRequiredWidth
            var startSpacing: Int
            val endSpacing: Int
            // Hotseat aligns to the left with nav buttons
            if (hotseatProfile.barEndOffset > 0) {
                startSpacing = hotseatProfile.inlineNavButtonsEndSpacingPx
                endSpacing =
                    (deviceProperties.availableWidthPx - hotseatWidth - startSpacing +
                        hotseatProfile.borderSpace)
            } else {
                startSpacing = (deviceProperties.availableWidthPx - hotseatWidth) / 2
                endSpacing = startSpacing
            }
            startSpacing += additionalQsbSpace

            hotseatBarPadding.top = hotseatBarTopPadding
            hotseatBarPadding.bottom = hotseatBarBottomPadding
            val isRtl = Utilities.isRtl(context.resources)
            if (isRtl) {
                hotseatBarPadding.left = endSpacing
                hotseatBarPadding.right = startSpacing
            } else {
                hotseatBarPadding.left = startSpacing
                hotseatBarPadding.right = endSpacing
            }
        } else if (isScalableGrid) {
            val iconExtraSpacePx =
                workspaceProfile.iconSizePx - getIconVisibleSizePx(workspaceProfile.iconSizePx)
            val sideSpacing =
                ((deviceProperties.availableWidthPx -
                    (hotseatProfile.qsbWidth + iconExtraSpacePx)) / 2)
            hotseatBarPadding[sideSpacing, 0, sideSpacing] = hotseatBarBottomPadding
        } else {
            // We want the edges of the hotseat to line up with the edges of the workspace, but the
            // icons in the hotseat are a different size, and so don't line up perfectly. To account
            // for this, we pad the left and right of the hotseat with half of the difference of a
            // workspace cell vs a hotseat cell.
            val workspaceCellWidth = deviceProperties.widthPx.toFloat() / inv.numColumns
            val hotseatCellWidth = deviceProperties.widthPx.toFloat() / hotseatProfile.numShownIcons
            val hotseatAdjustment = Math.round((workspaceCellWidth - hotseatCellWidth) / 2)
            hotseatBarPadding[
                (hotseatAdjustment +
                    workspaceProfile.workspacePadding.left +
                    workspaceProfile.cellLayoutPaddingPx.left +
                    deviceProperties.insets.left),
                0,
                (hotseatAdjustment +
                    workspaceProfile.workspacePadding.right +
                    workspaceProfile.cellLayoutPaddingPx.right +
                    deviceProperties.insets.right)] = hotseatBarBottomPadding
        }
        return hotseatBarPadding
    }

    /** The margin between the edge of all apps and the edge of the first icon. */
    fun getAllAppsIconStartMargin(context: Context): Int {
        val allAppsSpacing =
            if (isVerticalBarLayout) {
                // On phones, the landscape layout uses a different setup.
                (workspaceProfile.workspacePadding.left + workspaceProfile.workspacePadding.right)
            } else {
                (allAppsProfile.padding.left +
                    allAppsProfile.padding.right +
                    allAppsProfile.leftRightMargin * 2)
            }

        val cellWidth =
            calculateCellWidth(
                deviceProperties.availableWidthPx - allAppsSpacing,
                0, /* borderSpace */
                allAppsProfile.numShownAllAppsColumns,
            )
        val iconAlignmentMargin = (cellWidth - getIconVisibleSizePx(allAppsProfile.iconSizePx)) / 2

        return (if (Utilities.isRtl(context.resources)) allAppsProfile.padding.right
        else allAppsProfile.padding.left) + iconAlignmentMargin
    }

    /**
     * TODO(b/235886078): workaround needed because of this bug Icons are 10% larger on XML than
     *   their visual size, so remove that extra space to get some dimensions correct.
     *
     * When this bug is resolved this method will no longer be needed and we would be able to
     * replace all instances where this method is called with iconSizePx.
     */
    private fun getIconVisibleSizePx(iconSizePx: Int): Int {
        return Math.round(IconNormalizer.ICON_VISIBLE_AREA_FACTOR * iconSizePx)
    }

    private val additionalQsbSpace: Int
        get() =
            if (hotseatProfile.isQsbInline) (hotseatProfile.qsbWidth + hotseatProfile.borderSpace)
            else 0

    /** Calculate how much space the hotseat needs to be shown completely */
    private val hotseatRequiredWidth: Int
        get() =
            hotseatProfile.run {
                val additionalQsbSpace = additionalQsbSpace
                return (workspaceProfile.iconSizePx * numShownIcons +
                    borderSpace * (numShownIcons - (if (areNavButtonsInline) 0 else 1)) +
                    additionalQsbSpace)
            }

    /** Returns the number of pixels the QSB is translated from the bottom of the screen. */
    val qsbOffsetY: Int
        get() =
            hotseatProfile.run {
                if (isQsbInline) {
                    (hotseatBarBottomPadding - ((qsbHeight - cellHeightPx) / 2))
                } else if (deviceProperties.taskbarConfiguration.isTaskbarPresent) { // QSB on top
                    (barSizePx - qsbHeight + qsbShadowHeight)
                } else {
                    barBottomSpacePx - qsbShadowHeight
                }
            }

    /** Returns the number of pixels the hotseat is translated from the bottom of the screen. */
    private val hotseatBarBottomPadding: Int
        get() =
            hotseatProfile.run {
                // QSB on top or inline
                if (deviceProperties.taskbarConfiguration.isTaskbarPresent || isQsbInline) {
                    (barBottomSpacePx - (abs((cellHeightPx - workspaceProfile.iconSizePx)) / 2))
                } else {
                    barSizePx - cellHeightPx
                }
            }

    /**
     * Returns the number of pixels the hotseat icons or QSB vertical center is translated from the
     * bottom of the screen.
     */
    val bubbleBarVerticalCenterForHome: Int
        get() =
            hotseatProfile.run {
                if (shouldAlignBubbleBarWithHotseat()) {
                    ((barSizePx -
                        (if (isQsbInline) 0 else qsbVisualHeight) -
                        qsbSpace -
                        (cellHeightPx / 2)) + ((cellHeightPx - workspaceProfile.iconSizePx) / 2))
                } else {
                    barSizePx - (qsbVisualHeight / 2)
                }
            }

    /** Returns whether bubble bar should be aligned with the hotseat. */
    fun shouldAlignBubbleBarWithQSB(): Boolean = !shouldAlignBubbleBarWithHotseat()

    /** Returns whether bubble bar should be aligned with the hotseat. */
    fun shouldAlignBubbleBarWithHotseat(): Boolean =
        hotseatProfile.isQsbInline || deviceProperties.deviceConfiguration.isGestureMode

    /** Returns the number of pixels the taskbar is translated from the bottom of the screen. */
    val taskbarOffsetY: Int
        get() {
            val taskbarIconBottomSpace = (taskbarProfile.height - workspaceProfile.iconSizePx) / 2
            val launcherIconBottomSpace =
                min(
                    ((hotseatProfile.cellHeightPx - workspaceProfile.iconSizePx) / 2),
                    workspaceProfile.gridVisualizationPaddingY,
                )
            // Taskbar Icon Alignment Animation is On
            // We need this for taskbar icons to softly land on hotseat icons.
            if (taskbarProfile.isTransientTaskbar && !Flags.enableRecentsInTaskbar()) {
                return hotseatBarBottomPadding + launcherIconBottomSpace - taskbarIconBottomSpace
            } else {
                // when icon alignment animation is not on, we only use taskbar activity device
                // profile,
                // so we need to add the hot seat bottom padding + half of the hot seat cell item
                // and
                // subtract half of nav button container height for it to center.
                val hotSeatIconHalf = hotseatProfile.cellHeightPx / 2
                val navButtonContainerHalf = taskbarProfile.height / 2
                return hotseatProfile.barBottomSpacePx + hotSeatIconHalf - navButtonContainerHalf
            }
        }

    /** Returns the number of pixels required below OverviewActions. */
    val overviewActionsClaimedSpaceBelow: Int
        get() =
            if (deviceProperties.taskbarConfiguration.isTaskbarPresent)
                taskbarProfile.transientTaskbarClaimedSpace
            else deviceProperties.insets.bottom

    /** Gets the space that the overview actions will take, including bottom margin. */
    val overviewActionsClaimedSpace: Int
        get() {
            val overviewActionsSpace =
                if (deviceProperties.isLargeScreen) 0
                else (overviewProfile.actionsTopMarginPx + overviewProfile.actionsHeight)
            return overviewActionsSpace + overviewActionsClaimedSpaceBelow
        }

    /**
     * Takes the View and return the scales of width and height depending on the DeviceProfile
     * specifications
     *
     * @param itemInfo The tag of the widget view
     * @return A PointF instance with the x set to be the scale of width, and y being the scale of
     *   height
     */
    fun getAppWidgetScale(itemInfo: ItemInfo?): PointF =
        viewScaleProvider.getScaleFromItemInfo(itemInfo)

    /** @return the bounds for which the open folders should be contained within */
    val absoluteOpenFolderBounds: Rect
        get() {
            if (isVerticalBarLayout) {
                // Folders should only appear right of the drop target bar and left of the hotseat
                return Rect(
                    (deviceProperties.insets.left +
                        dropTargetProfile.barSizePx +
                        workspaceProfile.edgeMarginPx),
                    deviceProperties.insets.top,
                    ((deviceProperties.insets.left + deviceProperties.availableWidthPx) -
                        hotseatProfile.barSizePx -
                        workspaceProfile.edgeMarginPx),
                    deviceProperties.insets.top + deviceProperties.availableHeightPx,
                )
            } else {
                // Folders should only appear below the drop target bar and above the hotseat
                val hotseatTop =
                    if (deviceProperties.taskbarConfiguration.isTaskbarPresent)
                        taskbarProfile.height
                    else hotseatProfile.barSizePx
                return Rect(
                    deviceProperties.insets.left + workspaceProfile.edgeMarginPx,
                    (deviceProperties.insets.top +
                        dropTargetProfile.barSizePx +
                        workspaceProfile.edgeMarginPx),
                    deviceProperties.insets.left + deviceProperties.availableWidthPx -
                        workspaceProfile.edgeMarginPx,
                    ((deviceProperties.insets.top + deviceProperties.availableHeightPx) -
                        hotseatTop -
                        workspaceProfile.workspacePageIndicatorHeight -
                        workspaceProfile.edgeMarginPx),
                )
            }
        }

    /**
     * When `true`, the device is in landscape mode and the hotseat is on the right column. When
     * `false`, either device is in portrait mode or the device is in landscape mode and the hotseat
     * is on the bottom row.
     */
    val isVerticalBarLayout: Boolean
        get() =
            deviceProperties.isLandscape &&
                deviceProperties.deviceConfiguration.transposeLayoutWithOrientation

    val isSeascape: Boolean
        get() =
            deviceProperties.rotationHint == Surface.ROTATION_270 &&
                (isVerticalBarLayout || inv.isFixedLandscape)

    init {
        isScalableGrid =
            !isVerticalBarLayout && !deviceProperties.deviceConfiguration.isExternalDisplay
        val context =
            displayInfo.context.createConfigurationContext(
                Configuration(displayInfo.context.resources.configuration).apply {
                    orientation =
                        if (isLandscapeOrientation) Configuration.ORIENTATION_LANDSCAPE
                        else Configuration.ORIENTATION_PORTRAIT
                    densityDpi = displayInfo.densityDpi
                    smallestScreenWidthDp =
                        displayInfo.smallestSizeDp(deviceProperties.createWindowBounds()).toInt()
                }
            )

        val res = context.resources
        overviewProfile = createOverviewProfile(res)
        metrics = res.displayMetrics
        iconSizeSteps = IconSizeSteps(res)
        typeIndex = displayOptionSpec.typeIndex
        taskbarProfile =
            createTaskbarProfile(
                res,
                inv.taskbarModeUtil.isTransient(displayInfo),
                deviceProperties.taskbarConfiguration.isTaskbarPresent,
                displayOptionSpec,
            )
        val shouldApplyWidePortraitDimens =
            deviceProperties.isLargeScreen &&
                !deviceProperties.isLandscape &&
                deviceProperties.aspectRatio < MAX_ASPECT_RATIO_FOR_ALTERNATE_EDIT_STATE
        val responsiveAspectRatio = deviceProperties.widthPx.toFloat() / deviceProperties.heightPx
        val hotseatSpecsProvider =
            HotseatSpecsProvider.create(ResourceHelper(context, displayOptionSpec.hotseatSpecsId))
        responsiveHotseatSpec =
            if (isVerticalBarLayout)
                hotseatSpecsProvider.getCalculatedSpec(
                    responsiveAspectRatio,
                    WIDTH,
                    deviceProperties.widthPx,
                )
            else
                hotseatSpecsProvider.getCalculatedSpec(
                    responsiveAspectRatio,
                    HEIGHT,
                    deviceProperties.heightPx,
                )
        val workspaceCellSpecs =
            ResponsiveCellSpecsProvider.create(
                ResourceHelper(context, displayOptionSpec.workspaceCellSpecsId)
            )
        responsiveWorkspaceCellSpec =
            workspaceCellSpecs.getCalculatedSpec(responsiveAspectRatio, deviceProperties.heightPx)
        val qsbHeight = res.getDimensionPixelSize(R.dimen.qsb_widget_height)
        val hotseatProfileInitialValues =
            createHotseatProfileInitialValues(
                /*deviceProperties*/
                this.deviceProperties, /*res*/
                res, /*inv*/
                inv, /*shouldApplyWidePortraitDimens*/
                shouldApplyWidePortraitDimens, /*responsiveHotseatSpec*/
                responsiveHotseatSpec, /*typeIndex*/
                typeIndex, /*isVerticalBarLayout*/
                isVerticalBarLayout, /*responsiveWorkspaceCellSpec*/
                responsiveWorkspaceCellSpec,
                qsbHeight,
            )
        var allAppsTopPadding = deviceProperties.insets.top
        val numFolderRows = inv.numFolderRows[typeIndex]
        val numFolderColumns = inv.numFolderColumns[typeIndex]
        val availableResponsiveWidth =
            deviceProperties.availableWidthPx -
                (if (isVerticalBarLayout) hotseatProfileInitialValues.barSizePx else 0)
        val numWorkspaceColumns = panelCount * inv.numColumns
        val availableResponsiveHeight =
            (deviceProperties.heightPx -
                deviceProperties.insets.top -
                (if (isVerticalBarLayout) 0 else hotseatProfileInitialValues.barSizePx))
        val workspaceSpecs =
            create(ResourceHelper(context, displayOptionSpec.workspaceSpecsId), Workspace)
        responsiveWorkspaceWidthSpec =
            workspaceSpecs.getCalculatedSpec(
                responsiveAspectRatio,
                WIDTH,
                numWorkspaceColumns,
                availableResponsiveWidth,
            )
        responsiveWorkspaceHeightSpec =
            workspaceSpecs.getCalculatedSpec(
                responsiveAspectRatio,
                HEIGHT,
                inv.numRows,
                availableResponsiveHeight,
            )
        val allAppsSpecs =
            create(ResourceHelper(context, displayOptionSpec.allAppsSpecsId), AllApps)
        responsiveAllAppsWidthSpec =
            allAppsSpecs.getCalculatedSpec(
                responsiveAspectRatio,
                WIDTH,
                displayOptionSpec.numAllAppsColumns,
                deviceProperties.availableWidthPx,
                responsiveWorkspaceWidthSpec,
            )
        if (
            !deviceProperties.deviceConfiguration.isExternalDisplay &&
                inv.appListAlignedWithWorkspaceRow >= 0
        ) {
            allAppsTopPadding +=
                (responsiveWorkspaceHeightSpec.startPaddingPx +
                    inv.appListAlignedWithWorkspaceRow *
                        (responsiveWorkspaceHeightSpec.cellSizePx +
                            responsiveWorkspaceHeightSpec.gutterPx))
        }
        responsiveAllAppsHeightSpec =
            allAppsSpecs.getCalculatedSpec(
                responsiveAspectRatio,
                HEIGHT,
                inv.numAllAppsRowsForCellHeightCalculation,
                deviceProperties.heightPx - allAppsTopPadding,
                responsiveWorkspaceHeightSpec,
            )
        val folderSpecs = create(ResourceHelper(context, displayOptionSpec.folderSpecsId), Folder)
        responsiveFolderWidthSpec =
            folderSpecs.getCalculatedSpec(
                responsiveAspectRatio,
                WIDTH,
                numFolderColumns,
                responsiveWorkspaceWidthSpec.availableSpace,
                responsiveWorkspaceWidthSpec,
            )
        responsiveFolderHeightSpec =
            folderSpecs.getCalculatedSpec(
                responsiveAspectRatio,
                HEIGHT,
                numFolderRows,
                responsiveWorkspaceHeightSpec.availableSpace,
                responsiveWorkspaceHeightSpec,
            )
        val allAppsCellSpecs =
            ResponsiveCellSpecsProvider.create(
                ResourceHelper(context, displayOptionSpec.allAppsCellSpecsId)
            )
        responsiveAllAppsCellSpec =
            allAppsCellSpecs.getCalculatedSpec(
                responsiveAspectRatio,
                responsiveAllAppsHeightSpec.availableSpace,
                responsiveWorkspaceCellSpec,
            )
        workspaceProfile =
            createWorkspaceProfile(
                /*res*/
                context.resources, /*deviceProperties*/
                this.deviceProperties, /*inv*/
                inv, /*iconSizeSteps*/
                iconSizeSteps, /*isVerticalLayout*/
                isVerticalBarLayout, /*isScalableGrid*/
                isScalableGrid, /*isQsbInline*/
                hotseatProfileInitialValues.isQsbInline, /*mResponsiveWorkspaceWidthSpec*/
                responsiveWorkspaceWidthSpec, /*mResponsiveWorkspaceHeightSpec*/
                responsiveWorkspaceHeightSpec, /*mResponsiveWorkspaceCellSpec*/
                responsiveWorkspaceCellSpec, /*metrics*/
                metrics, /*panelCount*/
                panelCount, /*isSeascape*/
                isSeascape, /*hotseatProfile*/
                hotseatProfileInitialValues,
            )
        allAppsProfile =
            createAllAppsWithResponsive(
                /*deviceProperties*/
                this.deviceProperties, /*responsiveAllAppsCellSpec*/
                responsiveAllAppsCellSpec, /*responsiveAllAppsWidthSpec*/
                responsiveAllAppsWidthSpec, /*responsiveAllAppsHeightSpec*/
                responsiveAllAppsHeightSpec, /*iconSizeSteps*/
                iconSizeSteps, /*isVerticalBarLayout*/
                isVerticalBarLayout, /*res*/
                res, /*displayOptionSpec*/
                displayOptionSpec, /*allAppsTopPadding*/
                allAppsTopPadding,
            )
        if (inv.enableTwoLinesInAllApps && allAppsProfile.maxAllAppsTextLineCount != 2) {
            // Add extra textHeight to the existing allAppsCellHeight.
            allAppsProfile =
                allAppsProfile.copyWithCellHeightPx(
                    allAppsProfile.cellHeightPx +
                        Utilities.calculateTextHeight(allAppsProfile.iconTextSizePx)
                )
        }
        bottomSheetProfile =
            createBottomSheetProfile(
                this.deviceProperties,
                res,
                workspaceProfile.edgeMarginPx,
                workspaceProfile,
            )
        folderProfile = recreateFolderProfile(res)
        hotseatProfile =
            createHotseatProfile(
                hotseatProfileInitialValues,
                workspaceProfile,
                isVerticalBarLayout, /*inv*/
                inv, /*displayOptionSpec*/
                displayOptionSpec, /*deviceProperties*/
                this.deviceProperties, /*panelCount*/
                panelCount, /*mIsScalableGrid*/
                isScalableGrid,
            )
        dropTargetProfile = createDropTargetProfile(res, shouldApplyWidePortraitDimens)
        sysuiProfile = createSysuiProfile(res, deviceProperties)
        dimensionOverrideProvider.accept(this)
    }

    fun shouldFadeAdjacentWorkspaceScreens(): Boolean = isVerticalBarLayout

    fun getCellContentHeight(@ContainerType containerType: Int): Int {
        return when (containerType) {
            CellLayout.WORKSPACE -> workspaceProfile.cellHeightPx
            CellLayout.FOLDER -> folderProfile.cellHeightPx
            CellLayout
                .HOTSEAT -> // The hotseat is the only container where the cell height is going to
                // be
                // different from the content within that cell.
                workspaceProfile.iconSizePx

            else -> // ??
            0
        }
    }

    private fun pxToDpStr(value: Float): String {
        return value.toString() + "px (" + pxToDp(value) + "dp)"
    }

    /**
     * Converts from px to dp.
     *
     * @param value is the px value that we want to convert.
     * @return the dp of value based on the current density.
     */
    fun pxToDp(value: Float): Float {
        return Utilities.dpiFromPx(value, metrics.densityDpi)
    }

    /** Dumps various DeviceProfile variables to the specified writer. */
    fun dump(context: Context, prefix: String, writer: PrintWriter) {
        writer.println(prefix + "DeviceProfile:")
        val printer = PrettyPrinter(writer, prefix + "\t")
        printer.print("1 dp", metrics.density.toString() + " px")
        printer.print("isScalableGrid", isScalableGrid)
        printer.print("inv.numRows", inv.numRows)
        printer.print("inv.numColumns", inv.numColumns)
        printer.print("inv.numSearchContainerColumns", inv.numSearchContainerColumns)

        printer.printDataObject("DeviceProperties", deviceProperties)
        printer.printDataObject("WorkspaceProfile", workspaceProfile)
        printer.printDataObject("FolderProfile", folderProfile)
        printer.printDataObject("BottomSheetProfile", bottomSheetProfile)
        printer.printDataObject("HotseatProfile", hotseatProfile)
        printer.printDataObject("hotseatLayoutPadding", getHotseatLayoutPadding(context))

        printer.printDataObject("TaskbarProfile", taskbarProfile)
        printer.printDataObject("OverviewProfile", overviewProfile)
        printer.printDataObject("DropTargetProfile", dropTargetProfile)

        printer.print(
            "getCellLayoutSpringLoadShrunkTop()",
            pxToDpStr(cellLayoutSpringLoadShrunkTop),
        )
        printer.print(
            "getCellLayoutSpringLoadShrunkBottom()",
            pxToDpStr(getCellLayoutSpringLoadShrunkBottom(context)),
        )
        printer.print(
            "getWorkspaceSpringLoadScale()",
            pxToDpStr(getWorkspaceSpringLoadScale(context)),
        )

        printer.printDataObject("ResponsiveWorkspaceHeightSpec", responsiveWorkspaceHeightSpec)
        printer.printDataObject("ResponsiveWorkspaceWidthSpec", responsiveWorkspaceWidthSpec)
        printer.printDataObject("ResponsiveAllAppsHeightSpec", responsiveAllAppsHeightSpec)
        printer.printDataObject("ResponsiveAllAppsWidthSpec", responsiveAllAppsWidthSpec)
        printer.printDataObject("ResponsiveFolderHeightSpec", responsiveFolderHeightSpec)
        printer.printDataObject("ResponsiveFolderWidthSpec", responsiveFolderWidthSpec)
        printer.printDataObject("ResponsiveHotseatSpec", responsiveHotseatSpec)
        printer.printDataObject("ResponsiveWorkspaceCellSpec", responsiveWorkspaceCellSpec)
        printer.printDataObject("ResponsiveAllAppsCellSpec", responsiveAllAppsCellSpec)
    }

    /** Returns a reduced representation of this DeviceProfile. */
    fun toSmallString(): String {
        return ("isTablet:" +
            deviceProperties.isLargeScreen +
            ", " +
            "mDeviceProperties.isMultiDisplay():" +
            deviceProperties.deviceConfiguration.isMultiDisplay +
            ", " +
            "widthPx:" +
            deviceProperties.widthPx +
            ", " +
            "heightPx:" +
            deviceProperties.heightPx +
            ", " +
            "insets:" +
            deviceProperties.insets +
            ", " +
            "rotationHint:" +
            deviceProperties.rotationHint)
    }

    /** Returns hotseat translation X for the bubble bar position. */
    fun getHotseatTranslationXForNavBar(context: Context, isBubblesOnLeft: Boolean): Int {
        if (shouldAdjustHotseatOnNavBarLocationUpdate(context)) {
            val isRtl = Utilities.isRtl(context.resources)
            return if (isBubblesOnLeft) {
                if (isRtl) -hotseatProfile.navButtonsLayoutWidthPx else 0
            } else {
                if (isRtl) 0 else hotseatProfile.navButtonsLayoutWidthPx
            }
        } else {
            return 0
        }
    }

    /**
     * Callback when a component changes the DeviceProfile associated with it, as a result of
     * configuration change
     */
    fun interface OnDeviceProfileChangeListener {
        /**
         * Called when the device profile is reassigned. Note that for layout and measurements, it
         * is sufficient to listen for inset changes. Use this callback when you need to perform a
         * one time operation.
         */
        fun onDeviceProfileChanged(dp: DeviceProfile)
    }

    /** Handler that deals with ItemInfo of the views for the DeviceProfile */
    fun interface ViewScaleProvider {
        /**
         * Get the scales from the view
         *
         * @param itemInfo The tag of the widget view
         * @return PointF instance containing the scale information, or null if using the default
         *   app widget scale of this device profile.
         */
        fun getScaleFromItemInfo(itemInfo: ItemInfo?): PointF
    }

    class Builder(
        private val inv: InvariantDeviceProfile,
        private val info: LauncherDisplayInfo,
        private val wmProxy: WindowManagerProxy,
    ) {
        private var windowBounds: WindowBounds? = null
        private var isMultiDisplay = false
        private var isExternalDisplay = false
        private var transposeLayoutWithOrientation: Boolean? = null
        private var isGestureMode: Boolean? = null
        private var isWorkspaceItemsLabelHidden = false
        private var viewScaleProvider: ViewScaleProvider? = null
        private var overrideProvider: Consumer<DeviceProfile?>? = null
        private var displayOptionSpec: DisplayOptionSpec? = null

        fun setExternalDisplay(isExternalDisplay: Boolean) = apply {
            this.isExternalDisplay = isExternalDisplay
        }

        fun setIsMultiDisplay(isMultiDisplay: Boolean) = apply {
            this.isMultiDisplay = isMultiDisplay
        }

        fun setWindowBounds(bounds: WindowBounds?) = apply { windowBounds = bounds }

        fun setTransposeLayoutWithOrientation(transposeLayoutWithOrientation: Boolean) = apply {
            this.transposeLayoutWithOrientation = transposeLayoutWithOrientation
        }

        /** Sets whether the DeviceProfile hides workspace app icon labels. */
        fun setIsWorkspaceItemsLabelHidden(isWorkspaceItemsLabelHidden: Boolean) = apply {
            this.isWorkspaceItemsLabelHidden = isWorkspaceItemsLabelHidden
        }

        fun setGestureMode(isGestureMode: Boolean) = apply { this.isGestureMode = isGestureMode }

        fun withDimensionsOverride(overrideProvider: Consumer<DeviceProfile?>?) = apply {
            this.overrideProvider = overrideProvider
        }

        /** Set the [ViewScaleProvider] for the builder */
        fun setViewScaleProvider(viewScaleProvider: ViewScaleProvider?) = apply {
            this.viewScaleProvider = viewScaleProvider
        }

        /** Sets the [DisplayOptionSpec] for the builder */
        fun setDisplayOptionSpec(displayOptionSpec: DisplayOptionSpec?) = apply {
            this.displayOptionSpec = displayOptionSpec
        }

        fun build(): DeviceProfile {
            val bounds = requireNotNull(windowBounds) { "Window bounds not set" }
            val displaySpec =
                displayOptionSpec
                    ?: let {
                        val isTwoPanels = info.isLargeScreen(bounds) && isMultiDisplay
                        (if (isTwoPanels) inv.twoPanelDisplayOptionSpec else inv.displayOptionSpec)
                            .mapTypeIndex(bounds.isLandscape, isTwoPanels)
                    }

            return DeviceProfile(
                inv,
                info,
                createDeviceProperties(
                    info,
                    bounds,
                    DeviceConfiguration(
                        isExternalDisplay,
                        transposeLayoutWithOrientation
                            ?: (!(info.isLargeScreen(bounds) || inv.isFixedLandscape)),
                        isMultiDisplay,
                        isGestureMode ?: info.navigationMode.hasGestures,
                        isWorkspaceItemsLabelHidden,
                    ),
                    wmProxy.isTaskbarDrawnInProcess,
                ),
                viewScaleProvider ?: DEFAULT_PROVIDER,
                overrideProvider ?: DEFAULT_DIMENSION_PROVIDER,
                displaySpec.ensureValid(),
            )
        }
    }

    class Getter @Inject constructor(private val deviceProfileSupplier: Supplier<DeviceProfile>) {

        fun get(): DeviceProfile = deviceProfileSupplier.get()
    }

    companion object {
        private const val MAX_ASPECT_RATIO_FOR_ALTERNATE_EDIT_STATE = 1.5f

        val DEFAULT_SCALE: PointF = PointF(1.0f, 1.0f)
        val DEFAULT_PROVIDER: ViewScaleProvider = ViewScaleProvider { DEFAULT_SCALE }
        val DEFAULT_DIMENSION_PROVIDER: Consumer<DeviceProfile?> = Consumer {}

        @JvmStatic
        fun calculateCellWidth(width: Int, borderSpacing: Int, countX: Int): Int =
            (width - ((countX - 1) * borderSpacing)) / countX

        @JvmStatic
        fun calculateCellHeight(height: Int, borderSpacing: Int, countY: Int): Int =
            (height - ((countY - 1) * borderSpacing)) / countY

        /**
         * Returns whether Taskbar and Hotseat should adjust horizontally on bubble bar location
         * update.
         */
        @JvmStatic
        fun shouldAdjustHotseatOnNavBarLocationUpdate(context: Context): Boolean =
            com.android.wm.shell.Flags.enableBubbleBar() && !getNavigationMode(context).hasGestures
    }
}
