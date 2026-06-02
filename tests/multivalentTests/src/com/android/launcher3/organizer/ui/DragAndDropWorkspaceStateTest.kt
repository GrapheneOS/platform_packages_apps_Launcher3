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

package com.android.launcher3.organizer.ui

import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.organizer.creation.screen.ui.workspaceorganizer.DragAndDropWorkspaceState
import com.android.launcher3.organizer.creation.screen.ui.workspaceorganizer.WorkspacePage
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class DragAndDropWorkspaceStateTest {

    private lateinit var state: DragAndDropWorkspaceState
    private val originalPages =
        listOf(
            WorkspacePage(screenId = 0, pageId = 0),
            WorkspacePage(screenId = 1, pageId = 1),
            WorkspacePage(screenId = 2, pageId = 2),
        )

    @Before
    fun setUp() {
        state = DragAndDropWorkspaceState()
    }

    @Test
    fun reorderItemForDrag_belowHysteresisThreshold_doesNotTriggerMove() {
        state.onDragStart(1, originalPages)

        val gridState =
            mockGridState(currentIndex = 1, targetIndex = 2, itemSize = IntSize(100, 100))

        state.onDrag(Offset(20f, 0f))
        state.reorderItemForDrag(gridState, originalPages)

        val displayPages = state.getDisplayPages(originalPages)
        assertThat(displayPages[1].pageId).isEqualTo(1)
    }

    @Test
    fun reorderItemForDrag_aboveHysteresisThreshold_triggersMoveAndAdjustsOffset() {
        state.onDragStart(1, originalPages)

        val gridState =
            mockGridState(currentIndex = 1, targetIndex = 2, itemSize = IntSize(100, 100))

        state.onDrag(Offset(65f, 0f))
        state.reorderItemForDrag(gridState, originalPages)

        val displayPages = state.getDisplayPages(originalPages)
        assertThat(displayPages[0].pageId).isEqualTo(0)
        assertThat(displayPages[1].pageId).isEqualTo(2)
        assertThat(displayPages[2].pageId).isEqualTo(1)

        assertThat(state.dragOffset.x).isEqualTo(-35f)
    }

    @Test
    fun reorderItemForDrag_dragFixedFirstPage_doesNotTriggerMove() {
        state.onDragStart(0, originalPages)

        val gridState =
            mockGridState(currentIndex = 0, targetIndex = 1, itemSize = IntSize(100, 100))

        state.onDrag(Offset(70f, 0f))
        state.reorderItemForDrag(gridState, originalPages)

        val displayPages = state.getDisplayPages(originalPages)
        assertThat(displayPages.map { it.pageId }).containsExactly(0, 1, 2).inOrder()
    }

    @Test
    fun reorderItemForDrag_dragTargetIsIndex0_doesNotTriggerMove() {
        state.onDragStart(1, originalPages)

        val currentItem =
            mock<LazyGridItemInfo> {
                on { index } doReturn 1
                on { offset } doReturn IntOffset(100, 0)
                on { size } doReturn IntSize(100, 100)
            }
        val targetItem =
            mock<LazyGridItemInfo> {
                on { index } doReturn 0
                on { offset } doReturn IntOffset(0, 0)
                on { size } doReturn IntSize(100, 100)
            }
        val layoutInfo =
            mock<LazyGridLayoutInfo> {
                on { visibleItemsInfo } doReturn listOf(currentItem, targetItem)
            }
        val gridState = mock<LazyGridState> { on { this.layoutInfo } doReturn layoutInfo }

        state.onDrag(Offset(-70f, 0f))
        state.reorderItemForDrag(gridState, originalPages)

        val displayPages = state.getDisplayPages(originalPages)
        assertThat(displayPages.map { it.pageId }).containsExactly(0, 1, 2).inOrder()
    }

    @Test
    fun onDragEnd_invokesCallbackWithFinalIndex_andClearsTransientState() {
        state.onDragStart(1, originalPages)

        val gridState =
            mockGridState(currentIndex = 1, targetIndex = 2, itemSize = IntSize(100, 100))
        state.onDrag(Offset(70f, 0f))
        state.reorderItemForDrag(gridState, originalPages)

        // Capture result via callback
        var capturedIndex = -1
        state.onDragEnd { capturedIndex = it }

        assertThat(capturedIndex).isEqualTo(2)

        assertThat(state.draggedItemPageId).isNull()
        assertThat(state.dragOffset).isEqualTo(Offset.Zero)

        assertThat(state.getDisplayPages(originalPages)).isSameInstanceAs(originalPages)
    }

    @Test
    fun onDragCancel_returnsToOriginalOrder_immediately() {
        state.onDragStart(1, originalPages)

        val gridState = mockGridState(1, 2, IntSize(100, 100))
        state.onDrag(Offset(70f, 0f))
        state.reorderItemForDrag(gridState, originalPages)

        assertThat(state.getDisplayPages(originalPages).map { it.pageId })
            .containsExactly(0, 2, 1)
            .inOrder()

        state.onDragCancel()

        assertThat(state.getDisplayPages(originalPages).map { it.pageId })
            .containsExactly(0, 1, 2)
            .inOrder()
        assertThat(state.draggedItemPageId).isNull()
        assertThat(state.dragOffset).isEqualTo(Offset.Zero)
    }

    private fun mockGridState(
        currentIndex: Int,
        targetIndex: Int,
        itemSize: IntSize,
    ): LazyGridState {
        val currentItem =
            mock<LazyGridItemInfo> {
                on { index } doReturn currentIndex
                on { offset } doReturn IntOffset(0, 0)
                on { size } doReturn itemSize
            }
        val targetItem =
            mock<LazyGridItemInfo> {
                on { index } doReturn targetIndex
                on { offset } doReturn IntOffset(itemSize.width, 0)
                on { size } doReturn itemSize
            }

        val layoutInfo =
            mock<LazyGridLayoutInfo> {
                on { visibleItemsInfo } doReturn listOf(currentItem, targetItem)
            }

        return mock<LazyGridState> { on { this.layoutInfo } doReturn layoutInfo }
    }
}
