/*
 * Copyright (C) 2025 The Android Open Source Project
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

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.Flags.FLAG_ENABLE_SYSTEM_DRAG
import com.android.launcher3.Launcher
import com.android.launcher3.Utilities
import com.android.launcher3.dagger.ActivityContextComponent
import com.android.launcher3.dagger.DaggerLauncherAppComponent
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dragndrop.DragLayer
import com.android.launcher3.dragndrop.LauncherDragController
import com.android.launcher3.dragndrop.SystemDragControllerImpl
import com.android.launcher3.statehandlers.DesktopVisibilityController
import com.android.launcher3.states.RotationHelper
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.launcher3.testutil.rule.LazyInitRule.Companion.lazyRule
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.TestUtil
import com.android.launcher3.util.rule.MockUsersRule
import com.android.launcher3.util.rule.MockUsersRule.MockUser
import com.android.quickstep.SystemUiProxy
import com.android.quickstep.util.SystemUiFlagUtils.KEYGUARD_SYSUI_FLAGS
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_NAVIGATION_BAR_DISABLED
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_STATUS_BAR_KEYGUARD_GOING_AWAY
import com.android.systemui.shared.system.QuickStepContract.SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING
import com.android.users.UserType
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.reset
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class TaskbarManagerTest {

    @get:Rule(order = 0) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 1) val mockUsers = lazyRule { MockUsersRule(context.base) }
    @get:Rule(order = 2) val taskbarUnitTestRule = TaskbarUnitTestRule(context)
    @get:Rule(order = 3) val mockitoRule = MockitoJUnit.rule()
    @get:Rule(order = 4) val setFlagsRule = SetFlagsRule()

    private val mockerUserRule: MockUsersRule by mockUsers

    private val taskbarManager by taskbarUnitTestRule::taskbarManager
    private val activityContext by taskbarUnitTestRule::activityContext
    private val desktopVisibilityController: DesktopVisibilityController
        get() = DesktopVisibilityController.INSTANCE[context]

    @After
    fun cleanUp() {
        reset(desktopVisibilityController)
    }

    @Test
    fun addDisplay_externalActivityContextInitialized() {
        val displayId = context.virtualDisplayRule.add()
        val activityContext = checkNotNull(taskbarManager.getTaskbarForDisplay(displayId))

        assertThat(activityContext.displayId).isEqualTo(displayId)
        // Allow drag layer to attach before checking.
        runOnTaskbarUiThreadSync {
            assertThat(activityContext.dragLayer.isAttachedToWindow).isTrue()
        }
    }

    @Test
    fun addDisplay_noSystemDecor_externalActivityContextNotInitialized() {
        whenever(context.windowManagerSpy.shouldShowSystemDecors(anyInt())).thenReturn(false)

        val displayId = context.virtualDisplayRule.add()

        assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNull()
    }

    @Test
    fun recreateTaskbarForDisplay_perDisplayComponentNull_returnsNull() {
        val wasInTestHarness = Utilities.isRunningInTestHarness()
        if (wasInTestHarness) {
            Utilities.disableRunningInTestHarnessForTests()
        }
        try {
            val displayId = context.virtualDisplayRule.add()
            val resource = checkNotNull(taskbarManager.getPerDisplayResourceForTest(displayId))
            // Simulate PerDisplayComponentRepo destroying the component for displayId due to rapid
            // display removal or disconnection.
            context.virtualDisplayRule.remove(displayId)

            // Attempting to recreate the taskbar when PerDisplayComponent is null must gracefully
            // return without throwing IllegalArgumentException from requireNotNull.
            taskbarManager.recreateTaskbarForDisplay(resource, /* duration= */ 0, "test")

            assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNull()
        } finally {
            if (wasInTestHarness) {
                Utilities.enableRunningInTestHarnessForTests()
            }
        }
    }

    @Test
    fun removeDisplay_externalActivityContextDestroyed() {
        val displayId = context.virtualDisplayRule.add()
        val activityContext = checkNotNull(taskbarManager.getTaskbarForDisplay(displayId))
        context.virtualDisplayRule.remove(displayId)

        assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNull()
        assertThat(activityContext.dragLayer.isAttachedToWindow).isFalse()
        assertThat(activityContext.isDestroyed).isTrue()
    }

    @Test
    @MockUser(userType = UserType.MAIN, isUserUnlocked = false)
    fun userLocked_primaryDisplay_hasTaskbarInDirectBootSandbox() {
        assertThat(activityContext.applicationContext)
            .isInstanceOf(TaskbarBootAppContext::class.java)
    }

    @Test
    @MockUser(userType = UserType.MAIN, isUserUnlocked = false)
    fun userLocked_externalDisplay_missingTaskbarInDirectBootStage() {
        val displayId = context.virtualDisplayRule.add()
        assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNull()
    }

    @Test
    @MockUser(userType = UserType.MAIN, isUserUnlocked = false)
    fun onUserUnlocked_directBootStage_taskbarRecreatedOutsideBootAppContext() {
        mockerUserRule.unlockMainUser()
        TestUtil.runOnExecutorSync(getTaskbarUiThread()) {}

        assertThat(activityContext.applicationContext).isInstanceOf(SandboxApplication::class.java)
    }

    @Test
    @MockUser(userType = UserType.MAIN, isUserUnlocked = false)
    fun onUserUnlocked_directBootStage_connectedDisplay_taskbarRecreatedOutsideBootAppContext() {
        val displayId = context.virtualDisplayRule.add()
        mockerUserRule.unlockMainUser()
        TestUtil.runOnExecutorSync(getTaskbarUiThread()) {}

        val application =
            checkNotNull(taskbarManager.getTaskbarForDisplay(displayId)).applicationContext
        assertThat(application).isInstanceOf(SandboxApplication::class.java)
    }

    @Test
    fun toggleAllAppsSearch_deviceLocked_allAppsNotOpened() {
        SystemUiProxy.INSTANCE[context].focusState.focusedDisplayId = context.displayId
        runOnTaskbarUiThreadSync {
            taskbarManager.onSystemUiFlagsChanged(
                SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING,
                context.displayId,
            )
            taskbarManager.toggleAllAppsSearch()
        }
        assertThat(activityContext.controllers.taskbarAllAppsController.isOpen).isFalse()
    }

    @Test
    fun toggleAllAppsSearch_deviceUnlocked_allAppsOpened() {
        SystemUiProxy.INSTANCE[context].focusState.focusedDisplayId = context.displayId
        runOnTaskbarUiThreadSync {
            taskbarManager.onSystemUiFlagsChanged(
                SYSUI_STATE_STATUS_BAR_KEYGUARD_GOING_AWAY,
                context.displayId,
            )
            taskbarManager.toggleAllAppsSearch()
        }
        assertThat(activityContext.controllers.taskbarAllAppsController.isOpen).isTrue()
    }

    @Test
    fun onSystemUiFlagsChanged_navBarDisabled_taskbarDestroyed() {
        assertThat(taskbarManager.currentActivityContext).isNotNull()

        runOnTaskbarUiThreadSync {
            taskbarManager.onSystemUiFlagsChanged(
                SYSUI_STATE_NAVIGATION_BAR_DISABLED,
                context.displayId,
            )
        }

        assertThat(taskbarManager.currentActivityContext).isNull()
    }

    @Test
    fun onSystemUiFlagsChanged_navBarEnabled_taskbarCreated() {
        runOnTaskbarUiThreadSync {
            // Start with taskbar disabled
            taskbarManager.onSystemUiFlagsChanged(
                SYSUI_STATE_NAVIGATION_BAR_DISABLED,
                context.displayId,
            )
        }
        assertThat(taskbarManager.currentActivityContext).isNull()

        runOnTaskbarUiThreadSync {
            // Then enable it
            taskbarManager.onSystemUiFlagsChanged(0, context.displayId)
        }

        assertThat(taskbarManager.currentActivityContext).isNotNull()
    }

    @Test
    fun onSystemUiFlagsChanged_connectedDisplay_navBarDisabled_taskbarDestroyed() {
        val displayId = context.virtualDisplayRule.add()
        assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNotNull()

        runOnTaskbarUiThreadSync {
            taskbarManager.onSystemUiFlagsChanged(SYSUI_STATE_NAVIGATION_BAR_DISABLED, displayId)
        }

        assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNull()
    }

    @Test
    fun onSystemUiFlagsChanged_connectedDisplay_navBarEnabled_taskbarCreated() {
        val displayId = context.virtualDisplayRule.add()
        runOnTaskbarUiThreadSync {
            // Start with taskbar disabled
            taskbarManager.onSystemUiFlagsChanged(SYSUI_STATE_NAVIGATION_BAR_DISABLED, displayId)
        }
        assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNull()

        runOnTaskbarUiThreadSync {
            // Then enable it
            taskbarManager.onSystemUiFlagsChanged(0, displayId)
        }

        assertThat(taskbarManager.getTaskbarForDisplay(displayId)).isNotNull()
    }

    @Test
    fun recreateTaskbar_forExternalDisplay_recreatesDeviceProfile() {
        // Create an external display, which creates an initial DeviceProfile.
        val displayId = context.virtualDisplayRule.add()
        val initialActivityContext = checkNotNull(taskbarManager.getTaskbarForDisplay(displayId))
        val initialDeviceProfile = initialActivityContext.deviceProfile

        // Get the PerDisplayTaskbarResource for the external display.
        val perDisplayResource =
            checkNotNull(taskbarManager.getPerDisplayResourceForTest(displayId)) {
                "PerDisplayTaskbarResource not found for displayId: $displayId"
            }

        // Recreate the taskbar for the external display.
        runOnTaskbarUiThreadSync {
            taskbarManager.recreateTaskbarForDisplay(
                perDisplayResource,
                0 /* duration */,
                "recreateTaskbar_forExternalDisplay_recreatesDeviceProfile",
            )
        }

        // Verify that the DeviceProfile was recreated.
        val newActivityContext = checkNotNull(taskbarManager.getTaskbarForDisplay(displayId))
        val newDeviceProfile = newActivityContext.deviceProfile
        assertThat(newActivityContext).isNotSameInstanceAs(initialActivityContext)
        assertThat(newDeviceProfile).isNotSameInstanceAs(initialDeviceProfile)
    }

    @Test
    fun setSetupUIVisible_updatesSharedState() {
        val displayId = context.displayId
        runOnTaskbarUiThreadSync { taskbarManager.setSetupUIVisible(true) }

        val resource = taskbarManager.getPerDisplayResourceForTest(displayId)
        assertThat(resource?.sharedState?.setupUIVisible).isTrue()
    }

    @Test
    fun setWallpaperVisible_updatesSharedState() {
        val displayId = context.displayId
        runOnTaskbarUiThreadSync { taskbarManager.setWallpaperVisible(displayId, true) }

        val resource = taskbarManager.getPerDisplayResourceForTest(displayId)
        assertThat(resource?.sharedState?.wallpaperVisible).isTrue()
    }

    @Test
    fun onSystemBarAttributesChanged_updatesSharedState() {
        val displayId = context.displayId
        val behavior = 123
        runOnTaskbarUiThreadSync {
            taskbarManager.onSystemBarAttributesChanged(displayId, behavior)
        }

        val resource = taskbarManager.getPerDisplayResourceForTest(displayId)
        assertThat(resource?.sharedState?.systemBarAttrsDisplayId).isEqualTo(displayId)
        assertThat(resource?.sharedState?.systemBarAttrsBehavior).isEqualTo(behavior)
    }

    @Test
    fun onNavButtonsDarkIntensityChanged_updatesSharedState() {
        val displayId = context.displayId
        val darkIntensity = 0.5f
        runOnTaskbarUiThreadSync { taskbarManager.onNavButtonsDarkIntensityChanged(darkIntensity) }

        val resource = taskbarManager.getPerDisplayResourceForTest(displayId)
        assertThat(resource?.sharedState?.navButtonsDarkIntensity).isEqualTo(darkIntensity)
    }

    @Test
    fun addDisplay_propagatesKeyguardFlags() {
        val testFlags =
            SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING or SYSUI_STATE_NAVIGATION_BAR_DISABLED
        context.systemUiProxy.lastSystemUiStateFlags = testFlags
        val displayId = context.virtualDisplayRule.add()
        val resource = taskbarManager.getPerDisplayResourceForTest(displayId)

        val expectedFlags = testFlags and KEYGUARD_SYSUI_FLAGS

        assertThat(resource!!.sharedState.sysuiStateFlags).isEqualTo(expectedFlags)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SYSTEM_DRAG)
    fun systemDragController_daggerInit_underLockedUser_doesNotAccessEncryptedStorage() {
        val lockedContext =
            object : ContextWrapper(context.base) {
                override fun getApplicationContext(): Context = this

                override fun isCredentialProtectedStorage(): Boolean = true

                override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
                    throw IllegalStateException(
                        "SharedPreferences in credential encrypted storage are not available until after user (id 0) is unlocked"
                    )
                }
            }
        val mockLifecycle = mock<Lifecycle> { on { currentState } doReturn Lifecycle.State.STARTED }
        val mockLauncher =
            mock<Launcher> {
                on { dragController } doReturn mock<LauncherDragController>()
                on { lifecycle } doReturn mockLifecycle
                on { rotationHelper } doReturn mock<RotationHelper>()
                on { dragLayer } doReturn mock<DragLayer>()
            }
        val launcherAppComponent =
            DaggerLauncherAppComponent.builder()
                .appContext(lockedContext)
                .setSafeModeEnabled(true)
                .build() as LauncherAppComponent
        val activityComponent =
            launcherAppComponent.activityContextComponentBuilder
                .activityContext(mockLauncher)
                .setAllAppsPreloaded(false)
                .build() as ActivityContextComponent
        val systemDragController =
            activityComponent.systemDragController as SystemDragControllerImpl

        // Creating SystemDragListener executes SystemDragListenerFactory.create().
        // Verify that initializing SystemDragListener under a locked user does not eagerly
        // resolve InvariantDeviceProfile or access credential-encrypted storage before the user is
        // unlocked.
        systemDragController.createSystemDragListener()
    }
}
