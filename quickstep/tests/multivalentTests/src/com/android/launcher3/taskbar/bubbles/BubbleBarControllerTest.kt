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

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Bundle
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.dynamicanimation.animation.DynamicAnimation
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.waitForIdleSync
import com.android.launcher3.taskbar.TaskbarSharedState
import com.android.launcher3.taskbar.rules.TaskbarAnimatorTestRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode.PINNED
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode.TRANSIENT
import com.android.launcher3.taskbar.rules.TaskbarModeRule.TaskbarMode
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_BOUNCER_SHOWING
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_DIALOG_SHOWING
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_IME_VISIBLE
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_NOTIFICATION_PANEL_EXPANDED
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_QUICK_SETTINGS_EXPANDED
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING
import com.android.users.UserType
import com.android.wm.shell.Flags.FLAG_ENABLE_BUBBLE_BAR
import com.android.wm.shell.Flags.FLAG_FIX_BUBBLE_BAR_STASHING_WITH_HARDWARE_KEYBOARD
import com.android.wm.shell.bubbles.IBubblesListener
import com.android.wm.shell.shared.animation.PhysicsAnimatorTestUtils
import com.android.wm.shell.shared.bubbles.BubbleBarLocation
import com.android.wm.shell.shared.bubbles.BubbleBarUpdate
import com.android.wm.shell.shared.bubbles.BubbleInfo
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
@EnableFlags(FLAG_ENABLE_BUBBLE_BAR)
class BubbleBarControllerTest {

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 2) val taskbarModeRule = TaskbarModeRule(context)
    @get:Rule(order = 3) val taskbarUnitTestRule = TaskbarUnitTestRule(context)
    @get:Rule(order = 4) val animatorTestRule = TaskbarAnimatorTestRule(this)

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

    @Before
    fun setUp() {
        PhysicsAnimatorTestUtils.prepareForTest()
        PhysicsAnimatorTestUtils.setLooper(getTaskbarUiThread().looper)
    }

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

    @TaskbarMode(TRANSIENT)
    @Test
    fun testInit_withSavedState_transient() {
        setupMockLauncherApps()
        val sharedState = TaskbarSharedState()
        val bubbleInfo = createBubbleInfo("key")
        sharedState.bubbleInfoItems = listOf(bubbleInfo)
        sharedState.selectedBubbleKey = "key"
        sharedState.bubbleBarLocation = BubbleBarLocation.RIGHT
        val mockLocationListener = mock<BubbleBarController.BubbleBarLocationListener>()
        runOnTaskbarUiThreadSync {
            bubbleBarController.init(bubbleControllers, mockLocationListener, sharedState)
        }
        assertThat(bubbleBarViewController.isHiddenForNoBubbles).isFalse()
        assertThat(bubbleStashedHandleViewController.get().isHiddenForNoBubbles).isFalse()
        assertThat(bubbleBarController.selectedBubbleKey).isEqualTo("key")
        // Happens twice because sharedState is populated
        verify(mockLocationListener, times(2))
            .onBubbleBarLocationUpdated(eq(BubbleBarLocation.RIGHT))
    }

    @TaskbarMode(PINNED)
    @Test
    fun testInit_withSavedState_pinned() {
        setupMockLauncherApps()
        val sharedState = TaskbarSharedState()
        val bubbleInfo = createBubbleInfo("key")
        sharedState.bubbleInfoItems = listOf(bubbleInfo)
        sharedState.selectedBubbleKey = "key"
        sharedState.bubbleBarLocation = BubbleBarLocation.RIGHT
        val mockLocationListener = mock<BubbleBarController.BubbleBarLocationListener>()
        runOnTaskbarUiThreadSync {
            bubbleBarController.init(bubbleControllers, mockLocationListener, sharedState)
        }
        assertThat(bubbleBarViewController.isHiddenForNoBubbles).isFalse()
        assertThat(bubbleStashedHandleViewController.isPresent).isFalse() // todo remove?
        assertThat(bubbleBarController.selectedBubbleKey).isEqualTo("key")
        // Happens twice because sharedState is populated
        verify(mockLocationListener, times(2))
            .onBubbleBarLocationUpdated(eq(BubbleBarLocation.RIGHT))
    }

    @TaskbarMode(TRANSIENT)
    @Test
    fun testInit_withoutSavedState_transient() {
        setupMockLauncherApps()
        val sharedState = TaskbarSharedState()
        sharedState.bubbleInfoItems = emptyList()
        val mockLocationListener = mock<BubbleBarController.BubbleBarLocationListener>()
        runOnTaskbarUiThreadSync {
            bubbleBarController.init(bubbleControllers, mockLocationListener, sharedState)
        }
        assertThat(bubbleBarViewController.isHiddenForNoBubbles).isTrue()
        assertThat(bubbleStashedHandleViewController.get().isHiddenForNoBubbles).isTrue()
    }

    @TaskbarMode(PINNED)
    @Test
    fun testInit_withoutSavedState_pinned() {
        setupMockLauncherApps()
        val sharedState = TaskbarSharedState()
        sharedState.bubbleInfoItems = emptyList()
        val mockLocationListener = mock<BubbleBarController.BubbleBarLocationListener>()
        runOnTaskbarUiThreadSync {
            bubbleBarController.init(bubbleControllers, mockLocationListener, sharedState)
        }
        assertThat(bubbleBarViewController.isHiddenForNoBubbles).isTrue()
        assertThat(bubbleStashedHandleViewController.isPresent).isFalse() // todo remove?
    }

    @Test
    fun testOnDestroy_savesState() {
        setupMockLauncherApps()
        val sharedState = TaskbarSharedState()
        val mockLocationListener = mock<BubbleBarController.BubbleBarLocationListener>()
        runOnTaskbarUiThreadSync {
            bubbleBarController.init(bubbleControllers, mockLocationListener, sharedState)
        }
        val listener = getBubblesListener()

        // Add a bubble and expand
        val bubbleInfo1 = createBubbleInfo("key1")
        val update1 = BubbleBarUpdate.createInitialState()
        update1.addedBubble = bubbleInfo1
        update1.selectedBubbleKey = "key1"
        update1.expanded = true
        update1.expandedChanged = true
        val bundle1 = Bundle()
        bundle1.putParcelable("update", update1)
        listener.onBubbleStateChange(bundle1)
        getTaskbarUiThread().waitForIdleSync()

        // Wait for expand
        runOnTaskbarUiThreadSync { animatorTestRule.advanceTimeBy(1000) }
        PhysicsAnimatorTestUtils.blockUntilAnimationsEnd(DynamicAnimation.TRANSLATION_Y)
        getTaskbarUiThread().waitForIdleSync()
        assertThat(bubbleBarViewController.isExpanded).isTrue()

        // Add a bubble that will be suppressed
        val bubbleInfo2 = createBubbleInfo("key2")
        val update2 = BubbleBarUpdate()
        update2.addedBubble = bubbleInfo2
        val bundle2 = Bundle()
        bundle2.putParcelable("update", update2)
        listener.onBubbleStateChange(bundle2)
        getTaskbarUiThread().waitForIdleSync()

        // Suppress it
        val update3 = BubbleBarUpdate()
        update3.suppressedBubbleKey = "key2"
        val bundle3 = Bundle()
        bundle3.putParcelable("update", update3)
        listener.onBubbleStateChange(bundle3)
        getTaskbarUiThread().waitForIdleSync()

        runOnTaskbarUiThreadSync { bubbleBarController.onDestroy() }

        // Verify shared state saved
        assertThat(sharedState.bubbleBarExpanded).isTrue()
        assertThat(sharedState.selectedBubbleKey).isEqualTo("key1")
        assertThat(sharedState.bubbleInfoItems).hasSize(1)
        assertThat(sharedState.bubbleInfoItems[0].key).isEqualTo("key1")
        assertThat(sharedState.suppressedBubbleInfoItems).hasSize(1)
        assertThat(sharedState.suppressedBubbleInfoItems[0].key).isEqualTo("key2")
    }

    private fun createBubbleInfo(key: String, title: String = "App Title"): BubbleInfo {
        return BubbleInfo(
            key /* key */,
            0,
            null,
            null,
            0,
            context.packageName,
            title,
            "App Name",
            false,
            null,
            true,
            false,
            UserType.MAIN,
        )
    }

    private fun getBubblesListener(): IBubblesListener {
        val binder = context.systemUiProxy.bubblesListeners.listeners.first()
        return IBubblesListener.Stub.asInterface(binder)
    }

    private fun setupMockLauncherApps() {
        val mockLauncherApps = mock<LauncherApps>()
        context.base.mockService(
            Context.LAUNCHER_APPS_SERVICE,
            LauncherApps::class.java,
            mockLauncherApps,
        )
        whenever(mockLauncherApps.getApplicationInfo(any(), any(), any()))
            .thenReturn(ApplicationInfo().apply { packageName = context.packageName })
        whenever(mockLauncherApps.getShortcuts(any(), any())).thenReturn(null)
        bubbleBarController.setBubbleStateExecutor(Runnable::run)
    }
}
