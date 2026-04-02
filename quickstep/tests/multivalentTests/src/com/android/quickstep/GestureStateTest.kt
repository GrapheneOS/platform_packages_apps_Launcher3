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

package com.android.quickstep

import android.view.Display.DEFAULT_DISPLAY
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.statehandlers.DesktopVisibilityController
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.quickstep.TopTaskTracker.CachedTaskInfo
import com.android.quickstep.window.RecentsWindowManager
import com.android.wm.shell.shared.desktopmode.DesktopState
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
class GestureStateTest {

    private val componentObserver: OverviewComponentObserver = mock()
    private val containerInterface: BaseContainerInterface<*, *> = mock()
    private val desktopState: DesktopState = mock()
    private val desktopVisibilityController: DesktopVisibilityController = mock()
    private val runningTask: CachedTaskInfo = mock()

    private val displayId = DEFAULT_DISPLAY
    private val gestureId = 1

    @Before
    fun setUp() {
        whenever(componentObserver.getContainerInterface(any())).thenReturn(containerInterface)
    }

    @Test
    fun useSyntheticRecentsTransition_fromEmptyDesk_onPrimaryDisplay_noHomeBehindDesk_returnsFalse() {
        whenever(runningTask.isHomeTask).thenReturn(true)
        whenever(desktopVisibilityController.isInDesktopMode(eq(DEFAULT_DISPLAY))).thenReturn(true)
        whenever(containerInterface.createdContainer).thenReturn(mock<QuickstepLauncher>())
        whenever(desktopState.shouldShowHomeBehindDesktop).thenReturn(false)

        val gestureState =
            GestureState(
                componentObserver,
                DEFAULT_DISPLAY,
                gestureId,
                desktopState,
                desktopVisibilityController,
            )
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isFalse()
    }

    @Test
    fun useSyntheticRecentsTransition_fromEmptyDesk_onPrimaryDisplay_homeBehindDesk_returnsTrue() {
        whenever(runningTask.isHomeTask).thenReturn(true)
        whenever(desktopVisibilityController.isInDesktopMode(eq(DEFAULT_DISPLAY))).thenReturn(true)
        whenever(containerInterface.createdContainer).thenReturn(mock<QuickstepLauncher>())
        whenever(desktopState.shouldShowHomeBehindDesktop).thenReturn(true)

        val gestureState =
            GestureState(
                componentObserver,
                DEFAULT_DISPLAY,
                gestureId,
                desktopState,
                desktopVisibilityController,
            )
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isTrue()
    }

    @Test
    fun useSyntheticRecentsTransition_fromEmptyDesk_onExternalDisplay_returnsTrue() {
        whenever(runningTask.isHomeTask).thenReturn(true)
        whenever(desktopVisibilityController.isInDesktopMode(eq(SECONDARY_DISPLAY)))
            .thenReturn(true)
        whenever(containerInterface.createdContainer).thenReturn(mock<RecentsWindowManager>())

        val gestureState =
            GestureState(
                componentObserver,
                SECONDARY_DISPLAY,
                gestureId,
                desktopState,
                desktopVisibilityController,
            )
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isTrue()
    }

    @Test
    fun useSyntheticRecentsTransition_fromNonEmptyDesk_returnsFalse() {
        whenever(runningTask.isHomeTask).thenReturn(false)
        whenever(desktopVisibilityController.isInDesktopMode(displayId)).thenReturn(true)

        val gestureState =
            GestureState(
                componentObserver,
                displayId,
                gestureId,
                desktopState,
                desktopVisibilityController,
            )
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isFalse()
    }

    private companion object {
        const val SECONDARY_DISPLAY = 10
    }
}
