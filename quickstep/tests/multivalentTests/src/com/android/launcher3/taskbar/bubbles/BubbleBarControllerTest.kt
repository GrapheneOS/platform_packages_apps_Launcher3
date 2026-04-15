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

package com.android.launcher3.taskbar.bubbles

import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.rules.TaskbarModeRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode.PINNED
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode.TRANSIENT
import com.android.launcher3.taskbar.rules.TaskbarModeRule.TaskbarMode
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_BOUNCER_SHOWING
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_DIALOG_SHOWING
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_IME_VISIBLE
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_NOTIFICATION_PANEL_EXPANDED
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_QUICK_SETTINGS_EXPANDED
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING
import com.android.wm.shell.Flags.FLAG_ENABLE_BUBBLE_BAR
import com.android.wm.shell.Flags.FLAG_FIX_BUBBLE_BAR_STASHING_WITH_HARDWARE_KEYBOARD
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@EnableFlags(FLAG_ENABLE_BUBBLE_BAR)
class BubbleBarControllerTest {

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 2) val taskbarModeRule = TaskbarModeRule(context)
    @get:Rule(order = 3) val taskbarUnitTestRule = TaskbarUnitTestRule(context)

    private val bubbleBarController by
        taskbarUnitTestRule.delegate { it.bubbleControllers.orElseThrow().bubbleBarController }
    private val bubbleBarViewController by
        taskbarUnitTestRule.delegate { it.bubbleControllers.orElseThrow().bubbleBarViewController }
    private val bubbleStashController by
        taskbarUnitTestRule.delegate { it.bubbleControllers.orElseThrow().bubbleStashController }
    private val bubbleStashedHandleViewController by
        taskbarUnitTestRule.delegate {
            it.bubbleControllers.orElseThrow().bubbleStashedHandleViewController
        }
    private val bubbleControllers by
        taskbarUnitTestRule.delegate { it.bubbleControllers.orElseThrow() }

    private val activityContext by taskbarUnitTestRule::activityContext

    @Test
    fun testUpdateStateForSysuiFlags_imeVisibleAndDocked_doesStash() {
        activityContext.setImeDockedOverrideForTest(true)

        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_IME_VISIBLE)
        }

        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
    }

    @Test
    @EnableFlags(FLAG_FIX_BUBBLE_BAR_STASHING_WITH_HARDWARE_KEYBOARD)
    fun testUpdateStateForSysuiFlags_imeVisibleAndNotDocked_withFlagEnabled_doesNotStash() {
        activityContext.setImeDockedOverrideForTest(false)

        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_IME_VISIBLE)
        }

        assertThat(bubbleBarViewController.isHiddenForSysui).isFalse()
    }

    @Test
    fun testUpdateStateForSysuiFlags_imeHidden_doesNotStash() {
        activityContext.setImeDockedOverrideForTest(false)

        runOnTaskbarUiThreadSync { bubbleBarController.updateStateForSysuiFlags(0) }

        assertThat(bubbleBarViewController.isHiddenForSysui).isFalse()
    }

    @Test
    @EnableFlags(FLAG_FIX_BUBBLE_BAR_STASHING_WITH_HARDWARE_KEYBOARD)
    fun testOnImeInsetChanged_imeDocked_doesStash() {
        activityContext.setImeDockedOverrideForTest(true)

        runOnTaskbarUiThreadSync { bubbleBarController.onImeInsetChanged() }

        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
    }

    @Test
    @EnableFlags(FLAG_FIX_BUBBLE_BAR_STASHING_WITH_HARDWARE_KEYBOARD)
    fun testOnImeInsetChanged_imeNotDocked_doesNotStash() {
        activityContext.setImeDockedOverrideForTest(false)

        runOnTaskbarUiThreadSync { bubbleBarController.onImeInsetChanged() }

        assertThat(bubbleBarViewController.isHiddenForSysui).isFalse()
    }

    @TaskbarMode(TRANSIENT)
    @Test
    fun testUpdateStateForSysuiFlags_bouncerShowing() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_BOUNCER_SHOWING)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleStashedHandleViewController.get().isHiddenForSysui).isTrue()
        assertThat(bubbleBarViewController.isSysuiLocked).isTrue()
        assertThat(bubbleStashController.isSysuiLocked).isTrue()
    }

    @TaskbarMode(PINNED)
    @Test
    fun testUpdateStateForSysuiFlags_bouncerShowing_pinned() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_BOUNCER_SHOWING)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleBarViewController.isSysuiLocked).isTrue()
        assertThat(bubbleStashController.isSysuiLocked).isTrue()
    }

    @TaskbarMode(TRANSIENT)
    @Test
    fun testUpdateStateForSysuiFlags_keyguardShowing() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleStashedHandleViewController.get().isHiddenForSysui).isTrue()
        assertThat(bubbleBarViewController.isSysuiLocked).isTrue()
        assertThat(bubbleStashController.isSysuiLocked).isTrue()
    }

    @TaskbarMode(PINNED)
    @Test
    fun testUpdateStateForSysuiFlags_keyguardShowing_pinned() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleBarViewController.isSysuiLocked).isTrue()
        assertThat(bubbleStashController.isSysuiLocked).isTrue()
    }

    @TaskbarMode(TRANSIENT)
    @Test
    fun testUpdateStateForSysuiFlags_notificationPanelExpanded() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_NOTIFICATION_PANEL_EXPANDED)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleStashedHandleViewController.get().isHiddenForSysui).isFalse()
        assertThat(bubbleBarViewController.isSysuiLocked).isFalse()
        assertThat(bubbleStashController.isSysuiLocked).isFalse()
    }

    @TaskbarMode(PINNED)
    @Test
    fun testUpdateStateForSysuiFlags_notificationPanelExpanded_pinned() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_NOTIFICATION_PANEL_EXPANDED)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleBarViewController.isSysuiLocked).isFalse()
        assertThat(bubbleStashController.isSysuiLocked).isFalse()
    }

    @TaskbarMode(TRANSIENT)
    @Test
    fun testUpdateStateForSysuiFlags_quickSettingsExpanded() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_QUICK_SETTINGS_EXPANDED)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleStashedHandleViewController.get().isHiddenForSysui).isFalse()
        assertThat(bubbleBarViewController.isSysuiLocked).isFalse()
        assertThat(bubbleStashController.isSysuiLocked).isFalse()
    }

    @TaskbarMode(PINNED)
    @Test
    fun testUpdateStateForSysuiFlags_quickSettingsExpanded_pinned() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_QUICK_SETTINGS_EXPANDED)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleBarViewController.isSysuiLocked).isFalse()
        assertThat(bubbleStashController.isSysuiLocked).isFalse()
    }

    @TaskbarMode(TRANSIENT)
    @Test
    fun testUpdateStateForSysuiFlags_dialogShowing() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_DIALOG_SHOWING)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleStashedHandleViewController.get().isHiddenForSysui).isFalse()
        assertThat(bubbleBarViewController.isSysuiLocked).isFalse()
        assertThat(bubbleStashController.isSysuiLocked).isFalse()
    }

    @TaskbarMode(PINNED)
    @Test
    fun testUpdateStateForSysuiFlags_dialogShowing_pinned() {
        runOnTaskbarUiThreadSync {
            bubbleBarController.updateStateForSysuiFlags(SYSUI_STATE_DIALOG_SHOWING)
        }
        assertThat(bubbleBarViewController.isHiddenForSysui).isTrue()
        assertThat(bubbleBarViewController.isSysuiLocked).isFalse()
        assertThat(bubbleStashController.isSysuiLocked).isFalse()
    }
}
