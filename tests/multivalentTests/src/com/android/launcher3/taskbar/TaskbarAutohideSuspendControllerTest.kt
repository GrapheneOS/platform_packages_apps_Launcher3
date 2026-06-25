/*
 * Copyright (C) 2024 The Android Open Source Project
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

import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.LauncherPrefs.Companion.TASKBAR_PINNING_IN_DESKTOP_MODE
import com.android.launcher3.statehandlers.DesktopVisibilityController
import com.android.launcher3.taskbar.TaskbarAutohideSuspendController.FLAG_AUTOHIDE_SUSPEND_BUBBLES
import com.android.launcher3.taskbar.TaskbarAutohideSuspendController.FLAG_AUTOHIDE_SUSPEND_DRAGGING
import com.android.launcher3.taskbar.TaskbarAutohideSuspendController.FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS
import com.android.launcher3.taskbar.TaskbarAutohideSuspendController.FLAG_AUTOHIDE_SUSPEND_HOVERING_PINNED_TASKBAR
import com.android.launcher3.taskbar.TaskbarAutohideSuspendController.FLAG_AUTOHIDE_SUSPEND_IN_LAUNCHER
import com.android.launcher3.taskbar.TaskbarAutohideSuspendController.FLAG_AUTOHIDE_SUSPEND_TOUCHING
import com.android.launcher3.taskbar.TaskbarAutohideSuspendController.FLAG_AUTOHIDE_SUSPEND_TRANSIENT_TASKBAR
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.rules.SandboxParams
import com.android.launcher3.taskbar.rules.TaskbarAnimatorTestRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode.DESKTOP_TASKBAR
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode.TRANSIENT
import com.android.launcher3.taskbar.rules.TaskbarModeRule.TaskbarMode
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.launcher3.util.rule.ScreenRecordRule
import com.android.window.flags.Flags.FLAG_ENABLE_DESKTOP_TASKBAR_AUTOHIDE_ON_HOMESCREEN
import com.android.window.flags.Flags.FLAG_ENABLE_DESKTOP_TASKBAR_IN_FULLSCREEN_MODE
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class TaskbarAutohideSuspendControllerTest {

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1)
    val context =
        TaskbarWindowSandboxContext.create(
            params =
                SandboxParams {
                    doAnswer { i -> latestSuspendNotification = i.getArgument(0) }
                        .whenever(it.systemUiProxy)
                        .notifyTaskbarAutohideSuspend(anyOrNull())
                }
        )
    @get:Rule(order = 2) val animatorTestRule = TaskbarAnimatorTestRule(this)
    @get:Rule(order = 3) val taskbarModeRule = TaskbarModeRule(context)
    @get:Rule(order = 4) val taskbarUnitTestRule = TaskbarUnitTestRule(context)
    @get:Rule(order = 5) val screenRecordRule = ScreenRecordRule()

    private val autohideSuspendController by
        taskbarUnitTestRule.delegate { it.taskbarAutohideSuspendController }
    private val stashController by taskbarUnitTestRule.delegate { it.taskbarStashController }

    private val desktopVisibilityController: DesktopVisibilityController
        get() = DesktopVisibilityController.INSTANCE[context]

    private var latestSuspendNotification: Boolean? = null

    @Test
    fun testUpdateFlag_suspendInLauncher_notifiesSuspend() {
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_IN_LAUNCHER, true)
        }
        assertThat(latestSuspendNotification).isTrue()
    }

    @Test
    fun testUpdateFlag_toggleSuspendDraggingTwice_notifiesUnsuspend() {
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_DRAGGING, true)
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_DRAGGING, false)
        }
        assertThat(latestSuspendNotification).isFalse()
    }

    @Test
    fun testUpdateFlag_resetsAlreadyUnsetFlag_noNotifyUnsuspend() {
        // Reset flag as it might have been set by a previous controller.onDestroy
        latestSuspendNotification = null
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_DRAGGING, false)
        }
        assertThat(latestSuspendNotification).isNull()
    }

    @Test
    @TaskbarMode(TRANSIENT)
    fun testUpdateFlag_suspendTransientTaskbarForTouch_cancelsAutoStashTimeout() {
        // Unstash and verify alarm.
        runOnTaskbarUiThreadSync {
            stashController.updateAndAnimateTransientTaskbar(false)
            animatorTestRule.advanceTimeBy(stashController.stashDuration)
        }
        assertThat(stashController.timeoutAlarm.alarmPending()).isTrue()

        // EDU opens while unstashed.
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_TOUCHING, true)
        }
        assertThat(stashController.timeoutAlarm.alarmPending()).isFalse()
    }

    @Test
    fun isSuspended_withBubblesFlag_returnsCorrectValue() {
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_BUBBLES, true)
        }
        assertThat(autohideSuspendController.isSuspended).isTrue()

        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_BUBBLES, false)
        }
        assertThat(autohideSuspendController.isSuspended).isFalse()
    }

    // Tests that the reference counter for FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS works correctly
    // when hover exit events fire after hover enter events (e.g. moving between adjacent icons).
    // This prevents the taskbar from prematurely hiding during such transitions.
    @Test
    fun testUpdateFlag_hoveringIcons_overlappingEvents_keepsSuspended() {
        runOnTaskbarUiThreadSync {
            // Hover enter first icon
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS, true)
        }
        assertThat(autohideSuspendController.isSuspended).isTrue()

        runOnTaskbarUiThreadSync {
            // Hover enter second icon before exiting first
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS, true)
        }
        assertThat(autohideSuspendController.isSuspended).isTrue()

        runOnTaskbarUiThreadSync {
            // Hover exit first icon
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS, false)
        }
        // Should still be suspended because we are still hovering the second icon
        assertThat(autohideSuspendController.isSuspended).isTrue()

        runOnTaskbarUiThreadSync {
            // Hover exit second icon
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS, false)
        }
        // Should finally be unsuspended
        assertThat(autohideSuspendController.isSuspended).isFalse()
    }

    @Test
    @TaskbarMode(TRANSIENT)
    fun suspendAutoHideForBubbles_doesNotSuspendTransientTaskbarStashing() {
        // Unstash and verify alarm.
        runOnTaskbarUiThreadSync {
            stashController.updateAndAnimateTransientTaskbar(false)
            animatorTestRule.advanceTimeBy(stashController.stashDuration)
        }
        assertThat(stashController.timeoutAlarm.alarmPending()).isTrue()

        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_BUBBLES, true)
        }
        assertThat(stashController.timeoutAlarm.alarmPending()).isTrue()
        assertThat(autohideSuspendController.isTransientTaskbarStashingSuspended).isFalse()
    }

    @Test
    fun suspendedForBubbles_shouldForceVisible() {
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_BUBBLES, true)
        }
        assertThat(autohideSuspendController.shouldForceVisible()).isTrue()

        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_BUBBLES, false)
        }
        assertThat(autohideSuspendController.shouldForceVisible()).isFalse()
    }

    @Test
    fun suspendedForUnstashedTaskbar_shouldForceVisible() {
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_TRANSIENT_TASKBAR, true)
        }
        assertThat(autohideSuspendController.shouldForceVisible()).isTrue()

        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_TRANSIENT_TASKBAR, false)
        }
        assertThat(autohideSuspendController.shouldForceVisible()).isFalse()
    }

    @Test
    @TaskbarMode(DESKTOP_TASKBAR)
    @EnableFlags(
        FLAG_ENABLE_DESKTOP_TASKBAR_IN_FULLSCREEN_MODE,
        FLAG_ENABLE_DESKTOP_TASKBAR_AUTOHIDE_ON_HOMESCREEN,
    )
    @ScreenRecordRule.ScreenRecord
    fun testHoverExit_desktopTaskbarMode_hoveringIconsFlag_setsTimeoutToZero() {
        whenever(desktopVisibilityController.isInDesktopMode(context.displayId)).thenReturn(true)
        com.android.launcher3.LauncherPrefs.get(context).put(TASKBAR_PINNING_IN_DESKTOP_MODE, false)
        runOnTaskbarUiThreadSync {
            // Updating the preference will trigger the taskbar stash.
            animatorTestRule.advanceTimeBy(stashController.stashDuration)

            // Simulate hover enter on icon
            stashController.updateAndAnimatePinnedTaskbar(false)
            animatorTestRule.advanceTimeBy(stashController.stashDuration)
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS, true)
        }

        // Verify that taskbar is unstashed
        assertThat(stashController.isStashed).isFalse()

        // Simulate hover exit from icon
        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(FLAG_AUTOHIDE_SUSPEND_HOVERING_ICONS, false)
        }

        // Verify that alarm timeout was set to 0 (immediate hide)
        assertThat(stashController.timeoutAlarm.getLastSetTimeout()).isEqualTo(0)

        // Finish alarm to trigger immediate hide
        runOnTaskbarUiThreadSync { stashController.timeoutAlarm.finishAlarm() }
        assertThat(stashController.isStashed).isTrue()
    }

    @Test
    @TaskbarMode(DESKTOP_TASKBAR)
    @EnableFlags(
        FLAG_ENABLE_DESKTOP_TASKBAR_IN_FULLSCREEN_MODE,
        FLAG_ENABLE_DESKTOP_TASKBAR_AUTOHIDE_ON_HOMESCREEN,
    )
    @ScreenRecordRule.ScreenRecord
    fun testHoverExit_desktopTaskbarMode_pinnedTaskbarFlag_setsTimeoutToZero() {
        whenever(desktopVisibilityController.isInDesktopMode(context.displayId)).thenReturn(true)
        com.android.launcher3.LauncherPrefs.get(context).put(TASKBAR_PINNING_IN_DESKTOP_MODE, false)
        runOnTaskbarUiThreadSync {
            // Updating the preference will trigger the taskbar stash.
            animatorTestRule.advanceTimeBy(stashController.stashDuration)

            stashController.updateAndAnimatePinnedTaskbar(false)
            animatorTestRule.advanceTimeBy(stashController.stashDuration)
            autohideSuspendController.updateFlag(
                FLAG_AUTOHIDE_SUSPEND_HOVERING_PINNED_TASKBAR,
                true,
            )
        }
        assertThat(stashController.isStashed).isFalse()

        runOnTaskbarUiThreadSync {
            autohideSuspendController.updateFlag(
                FLAG_AUTOHIDE_SUSPEND_HOVERING_PINNED_TASKBAR,
                false,
            )
        }
        assertThat(stashController.timeoutAlarm.getLastSetTimeout()).isEqualTo(0)

        runOnTaskbarUiThreadSync { stashController.timeoutAlarm.finishAlarm() }
        assertThat(stashController.isStashed).isTrue()
    }
}
