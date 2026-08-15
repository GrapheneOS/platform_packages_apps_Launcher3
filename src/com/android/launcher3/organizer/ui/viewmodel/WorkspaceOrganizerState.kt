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

package com.android.launcher3.organizer.ui.viewmodel

import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/** State used by the [OrganizerActivity] and its composables. */
data class WorkspaceOrganizerUiState(
    val pages: List<WorkspacePage> = emptyList(),
    val selectedPageId: Int = -1,
    val hasPendingAction: Boolean = false,
)

/** State for the drag and drop reordering of workspace pages. */
class DragAndDropWorkspaceState {
    /** The stable ID of the item currently being dragged, or null if no drag is in progress. */
    var draggedItemPageId by mutableStateOf<Int?>(null)

    /** The current visual offset of the dragged item. */
    var dragOffset by mutableStateOf(Offset.Zero)

    /** The local reordered list of pages for visual feedback. */
    private var internalReorderedPages by mutableStateOf<List<WorkspacePage>?>(null)

    /** The index of the item currently being dragged within the transient list. */
    private var currentDraggingIndex: Int = -1

    /**
     * Returns the list of pages to be displayed in the grid.
     *
     * If a drag is in progress, it returns the transient reordered list. Otherwise, it returns the
     * original list from the ViewModel.
     *
     * @param originalPages The current list of pages from the ViewModel's state.
     */
    fun getDisplayPages(originalPages: List<WorkspacePage>): List<WorkspacePage> {
        return if (draggedItemPageId != null) {
            internalReorderedPages ?: originalPages
        } else {
            originalPages
        }
    }

    /**
     * Checks if the current drag position warrants a reorder and performs it if so.
     *
     * @param gridState The state of the grid to calculate item positions.
     * @param originalPages The list of pages from the ViewModel.
     */
    fun reorderItemForDrag(gridState: LazyGridState, originalPages: List<WorkspacePage>) {
        if (draggedItemPageId == null || currentDraggingIndex == -1) return
        if (currentDraggingIndex == 0) return
        val pages = getDisplayPages(originalPages)

        val layoutInfo = gridState.layoutInfo
        val currentItemInfo =
            layoutInfo.visibleItemsInfo.find { it.index == currentDraggingIndex } ?: return

        val targetItem =
            getItemAtCurrentDragPosition(layoutInfo, currentItemInfo, pages.size) ?: return

        if (isThresholdExceeded(targetItem) && targetItem.index != currentDraggingIndex) {
            moveDraggedItem(targetItem, currentItemInfo, currentDraggingIndex, pages, originalPages)
        }
    }

    /**
     * Returns true if the current drag offset exceeds the overlap threshold for the target item.
     *
     * Hysteresis: Only swap if the drag has crossed a significant portion (60%) of the target.
     */
    private fun isThresholdExceeded(targetItem: LazyGridItemInfo): Boolean {
        val thresholdX = targetItem.size.width * 0.6f
        val thresholdY = targetItem.size.height * 0.6f
        return abs(dragOffset.x) > thresholdX || abs(dragOffset.y) > thresholdY
    }

    /**
     * Performs a visual swap of the dragged item and updates the transient state.
     *
     * This method recalculates the reordered list and adjusts the [dragOffset] to maintain visual
     * continuity (ensuring the item stays under the finger after the swap).
     */
    private fun moveDraggedItem(
        targetItem: LazyGridItemInfo,
        currentItemInfo: LazyGridItemInfo,
        currentIndex: Int,
        currentPages: List<WorkspacePage>,
        originalPages: List<WorkspacePage>,
    ) {
        val targetIndex = targetItem.index
        val slotIds = originalPages.map { it.screenId }
        internalReorderedPages = currentPages.reorderedWithSlots(currentIndex, targetIndex, slotIds)
        currentDraggingIndex = targetIndex

        val deltaX = (targetItem.offset.x - currentItemInfo.offset.x).toFloat()
        val deltaY = (targetItem.offset.y - currentItemInfo.offset.y).toFloat()
        // Adjust offset to maintain visual continuity instead of resetting to zero.
        dragOffset = Offset(dragOffset.x - deltaX, dragOffset.y - deltaY)
    }

    /**
     * Finds the item currently positioned under the dragged center point.
     *
     * @param layoutInfo Information about the current grid layout.
     * @param currentItemInfo Information about the item being dragged.
     * @param maxIndex The maximum valid index for reordering (excludes "Add Page").
     * @return The item under the drag point, or null if no valid target is found.
     */
    private fun getItemAtCurrentDragPosition(
        layoutInfo: LazyGridLayoutInfo,
        currentItemInfo: LazyGridItemInfo,
        maxIndex: Int,
    ): LazyGridItemInfo? {
        val currentCenterX =
            currentItemInfo.offset.x + currentItemInfo.size.width / 2 + dragOffset.x
        val currentCenterY =
            currentItemInfo.offset.y + currentItemInfo.size.height / 2 + dragOffset.y

        val targetItem =
            layoutInfo.visibleItemsInfo.find { item ->
                item.isPointWithinItemBounds(currentCenterX, currentCenterY)
            }

        // Limit dragging to the reorderable range: [1, maxIndex - 1].
        // This automatically excludes the fixed first page (index 0) and the "Add Page" placeholder (index >= maxIndex).
        return targetItem?.takeIf { it.index in 1 until maxIndex }
    }

    /** Returns true if the given [x], [y] coordinates are within this item's bounds. */
    private fun LazyGridItemInfo.isPointWithinItemBounds(x: Float, y: Float): Boolean {
        val itemLeft = offset.x
        val itemTop = offset.y
        val itemRight = itemLeft + size.width
        val itemBottom = itemTop + size.height

        return x > itemLeft && x < itemRight && y > itemTop && y < itemBottom
    }

    /** Initializes the drag interaction state. */
    fun onDragStart(pageId: Int, originalPages: List<WorkspacePage>) {
        draggedItemPageId = pageId
        dragOffset = Offset.Zero
        internalReorderedPages = originalPages
        currentDraggingIndex = originalPages.indexOfFirst { it.pageId == pageId }
    }

    /** Updates the visual offset as the user moves their finger. */
    fun onDrag(offset: Offset) {
        dragOffset += offset
    }

    /**
     * Finalizes the drag interaction and notifies the listener of the new index.
     *
     * @param onResult Callback invoked with the final target index if a valid move occurred.
     */
    fun onDragEnd(onResult: (Int) -> Unit) {
        val finalIndex = currentDraggingIndex
        clearInteractionState()
        if (finalIndex != -1) {
            onResult(finalIndex)
        }
    }

    /** Cancels the drag interaction and reverts all transient UI changes. */
    fun onDragCancel() {
        clearInteractionState()
    }

    /** Resets all internal interaction variables to their baseline state. */
    private fun clearInteractionState() {
        draggedItemPageId = null
        dragOffset = Offset.Zero
        internalReorderedPages = null
        currentDraggingIndex = -1
    }
}
