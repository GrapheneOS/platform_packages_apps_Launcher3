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

import android.content.ComponentName
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.quickstep.TopTaskTracker.CachedTaskInfo
import com.android.quickstep.util.FakeTaskFactory
import com.android.quickstep.window.RecentsWindowManager
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
class GestureStateTest {

    private val componentObserver: OverviewComponentObserver = mock()
    private val containerInterface: BaseContainerInterface<*, *> = mock()
    private val runningTask: CachedTaskInfo = mock()

    @Before
    fun setUp() {
        whenever(componentObserver.getContainerInterface(DISPLAY_ID)).thenReturn(containerInterface)
    }

    @Test
    fun doNotUseSyntheticTransitionOverApps() {
        whenever(runningTask.legacyBaseTask)
            .thenReturn(FakeTaskFactory.newTaskInfo(1, APP_COMPONENT))
        whenever(componentObserver.getHomeIntent(DISPLAY_ID))
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(componentObserver.overviewIntent)
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(containerInterface.createdContainer).thenReturn(mock<QuickstepLauncher>())

        val gestureState = GestureState(componentObserver, DISPLAY_ID, GESTURE_ID)
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isFalse()
    }

    @Test
    fun useSyntheticTransitionOver1pHome() {
        whenever(runningTask.legacyBaseTask)
            .thenReturn(FakeTaskFactory.newTaskInfo(1, SYSTEM_HOME_COMPONENT))
        whenever(componentObserver.getHomeIntent(DISPLAY_ID))
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(componentObserver.overviewIntent)
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(containerInterface.createdContainer).thenReturn(mock<QuickstepLauncher>())

        val gestureState = GestureState(componentObserver, DISPLAY_ID, GESTURE_ID)
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isTrue()
    }

    @Test
    fun doNotUeSyntheticTransitionOver3pHome() {
        whenever(runningTask.legacyBaseTask)
            .thenReturn(FakeTaskFactory.newTaskInfo(1, THIRD_PARTY_HOME_COMPONENT))
        whenever(componentObserver.getHomeIntent(DISPLAY_ID))
            .thenReturn(Intent().apply { component = THIRD_PARTY_HOME_COMPONENT })
        whenever(componentObserver.overviewIntent)
            .thenReturn(Intent().apply { component = FALLBACK_OVERVIEW_COMPONENT })
        whenever(containerInterface.createdContainer).thenReturn(mock<QuickstepLauncher>())

        val gestureState = GestureState(componentObserver, DISPLAY_ID, GESTURE_ID)
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isFalse()
    }

    @Test
    fun doNotUseSyntheticTransitionOverAppsForRecentsWindow() {
        whenever(runningTask.legacyBaseTask)
            .thenReturn(FakeTaskFactory.newTaskInfo(1, APP_COMPONENT))
        whenever(componentObserver.getHomeIntent(DISPLAY_ID))
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(componentObserver.overviewIntent)
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(containerInterface.createdContainer).thenReturn(mock<RecentsWindowManager>())

        val gestureState = GestureState(componentObserver, DISPLAY_ID, GESTURE_ID)
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isFalse()
    }

    @Test
    fun useSyntheticTransitionOver1pHomeForRecentsWindow() {
        whenever(runningTask.legacyBaseTask)
            .thenReturn(FakeTaskFactory.newTaskInfo(1, SYSTEM_HOME_COMPONENT))
        whenever(componentObserver.getHomeIntent(DISPLAY_ID))
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(componentObserver.overviewIntent)
            .thenReturn(Intent().apply { component = SYSTEM_HOME_COMPONENT })
        whenever(containerInterface.createdContainer).thenReturn(mock<RecentsWindowManager>())

        val gestureState = GestureState(componentObserver, DISPLAY_ID, GESTURE_ID)
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isTrue()
    }

    @Test
    fun useSyntheticTransitionOver3pHomeForRecentsWindow() {
        whenever(runningTask.legacyBaseTask)
            .thenReturn(FakeTaskFactory.newTaskInfo(1, THIRD_PARTY_HOME_COMPONENT))
        whenever(componentObserver.getHomeIntent(DISPLAY_ID))
            .thenReturn(Intent().apply { component = THIRD_PARTY_HOME_COMPONENT })
        whenever(componentObserver.overviewIntent)
            .thenReturn(Intent().apply { component = FALLBACK_OVERVIEW_COMPONENT })
        whenever(containerInterface.createdContainer).thenReturn(mock<RecentsWindowManager>())

        val gestureState = GestureState(componentObserver, DISPLAY_ID, GESTURE_ID)
        gestureState.updateRunningTask(runningTask)

        assertThat(gestureState.useSyntheticRecentsTransition()).isTrue()
    }

    private companion object {
        const val GESTURE_ID = 1
        const val DISPLAY_ID = 10
        val FALLBACK_OVERVIEW_COMPONENT =
            ComponentName("com.android.quickstep", "com.android.quickstep.RecentsActivity")
        val SYSTEM_HOME_COMPONENT =
            ComponentName(
                "com.android.quickstep",
                "com.android.launcher3.uioverrides.QuickstepLauncher",
            )
        val THIRD_PARTY_HOME_COMPONENT =
            ComponentName("com.example.launcher", "com.example.abc.LauncherActivity")
        val APP_COMPONENT = ComponentName("com.example.abc", "com.example.abc.WelcomeActivity")
    }
}
