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

package com.android.launcher3.taskbar

import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.LauncherState
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.quickstep.fallback.RecentsState
import com.android.window.flags.Flags.FLAG_DISABLE_TASKBAR_ICON_MENU_IN_SPLIT_SELECT
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskbarInteractionPolicyControllerTest {

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 2) val taskbarUnitTestRule = TaskbarUnitTestRule(context)

    private val policyController
        by taskbarUnitTestRule.delegate { it.taskbarInteractionPolicyController }
    private val dragController by taskbarUnitTestRule.delegate { it.taskbarDragController }
    private val allAppsController by taskbarUnitTestRule.delegate { it.taskbarAllAppsController }
    private val uiController by taskbarUnitTestRule.delegate { it.uiController }

    @Test
    @EnableFlags(FLAG_DISABLE_TASKBAR_ICON_MENU_IN_SPLIT_SELECT)
    fun testOnRecentsStateChanged_defaultState() {
        runOnTaskbarUiThreadSync {
            policyController.onRecentsStateChanged(RecentsState.DEFAULT)
        }
        assertThat(dragController.isDisallowGlobalDrag).isTrue()
        assertThat(allAppsController.isDisallowGlobalDrag).isTrue()
        assertThat(dragController.isDisallowLongClick).isFalse()
        assertThat(allAppsController.isDisallowLongClick).isFalse()
        assertThat(uiController.allowInitialSplitSelection).isTrue()
    }

    @Test
    @EnableFlags(FLAG_DISABLE_TASKBAR_ICON_MENU_IN_SPLIT_SELECT)
    fun testOnRecentsStateChanged_splitSelectState() {
        runOnTaskbarUiThreadSync {
            policyController.onRecentsStateChanged(RecentsState.OVERVIEW_SPLIT_SELECT)
        }
        assertThat(dragController.isDisallowGlobalDrag).isFalse()
        assertThat(allAppsController.isDisallowGlobalDrag).isFalse()
        assertThat(dragController.isDisallowLongClick).isTrue()
        assertThat(allAppsController.isDisallowLongClick).isTrue()
        assertThat(uiController.allowInitialSplitSelection).isFalse()
    }

    @Test
    @EnableFlags(FLAG_DISABLE_TASKBAR_ICON_MENU_IN_SPLIT_SELECT)
    fun testOnLauncherStateChanged_normalState() {
        runOnTaskbarUiThreadSync {
            policyController.onLauncherStateChanged(
                launcherState = LauncherState.NORMAL,
                launcherIsSplitSelectActive = false,
                launcherIsAnimatingToLauncher = false,
            )
        }
        assertThat(dragController.isDisallowGlobalDrag).isFalse()
        assertThat(allAppsController.isDisallowGlobalDrag).isFalse()
        assertThat(dragController.isDisallowLongClick).isFalse()
        assertThat(allAppsController.isDisallowLongClick).isFalse()
        assertThat(uiController.allowInitialSplitSelection).isFalse()
    }

    @Test
    @EnableFlags(FLAG_DISABLE_TASKBAR_ICON_MENU_IN_SPLIT_SELECT)
    fun testOnLauncherStateChanged_overviewState() {
        runOnTaskbarUiThreadSync {
            policyController.onLauncherStateChanged(
                launcherState = LauncherState.OVERVIEW,
                launcherIsSplitSelectActive = true,
                launcherIsAnimatingToLauncher = false,
            )
        }
        assertThat(dragController.isDisallowGlobalDrag).isTrue()
        assertThat(allAppsController.isDisallowGlobalDrag).isTrue()
        assertThat(dragController.isDisallowLongClick).isTrue()
        assertThat(allAppsController.isDisallowLongClick).isTrue()
        assertThat(uiController.allowInitialSplitSelection).isTrue()
    }

    @Test
    @DisableFlags(FLAG_DISABLE_TASKBAR_ICON_MENU_IN_SPLIT_SELECT)
    fun testFlagDisabled_doesNotUpdateState() {
        runOnTaskbarUiThreadSync {
            // Set initial known state
            dragController.setDisallowGlobalDrag(false)
            allAppsController.setDisallowGlobalDrag(false)
            dragController.setDisallowLongClick(false)
            allAppsController.setDisallowLongClick(false)
            uiController.allowInitialSplitSelection = false

            policyController.onRecentsStateChanged(RecentsState.DEFAULT)
        }
        // Should not change anything because flag is disabled
        assertThat(dragController.isDisallowGlobalDrag).isFalse()
        assertThat(allAppsController.isDisallowGlobalDrag).isFalse()
        assertThat(dragController.isDisallowLongClick).isFalse()
        assertThat(allAppsController.isDisallowLongClick).isFalse()
        assertThat(uiController.allowInitialSplitSelection).isFalse()
    }
}
