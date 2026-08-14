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

package com.android.launcher3.taskbar.remoteapps

import android.content.Intent
import android.graphics.Color
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.core.graphics.drawable.toDrawable
import androidx.test.filters.SmallTest
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.AbstractFloatingView.TYPE_REMOTE_APPS_PANEL
import com.android.launcher3.AbstractFloatingViewHelper
import com.android.launcher3.Flags
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.rules.SandboxParams
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext_ModifiedComponent
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.launcher3.util.LauncherMultivalentJUnit
import com.android.launcher3.util.LauncherMultivalentJUnit.Companion.isRunningInRobolectric
import com.android.launcher3.util.LooperExecutor
import com.android.launcher3.util.MutableListenableRef
import com.android.launcher3.util.RoboApiWrapper
import com.android.systemui.shared.system.ActivityManagerWrapper
import com.android.tools.dagger.mutation.annotations.BindValue
import com.android.tools.dagger.mutation.annotations.MutatedComponent
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

@SmallTest
@RunWith(LauncherMultivalentJUnit::class)
@EnableFlags(Flags.FLAG_ENABLE_TASKBAR_REMOTE_APPS)
@MutatedComponent(target = TaskbarWindowSandboxContext_ModifiedComponent::class)
class TaskbarRemoteAppsControllerTest {

    @BindValue val activityManagerWrapper: ActivityManagerWrapper = mock()

    private val remoteAppsPackageInfo = MutableListenableRef<RemoteAppsPackageInfo?>(null)

    @BindValue
    val remoteAppsPackageProvider: RemoteAppsPackageProvider = mock {
        on { packageInfo } doReturn remoteAppsPackageInfo
    }

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1)
    val context =
        TaskbarWindowSandboxContext.create(
            params = SandboxParams(builderBase = mutatedComponentBuilder())
        )
    @get:Rule(order = 2) val taskbarUnitTestRule = TaskbarUnitTestRule(context)

    private val controller by taskbarUnitTestRule.delegate { it.taskbarRemoteAppsController.get() }

    @Test
    fun controller_canBeCreated() {
        assertThat(controller).isNotNull()
    }

    @Test
    fun packageAvailabilityChanged_updatesVisibility() {
        val controllers = taskbarUnitTestRule.activityContext.controllers
        runOnTaskbarUiThreadSync {
            val icon = RemoteAppsPackageIcon(TEST_ICON, isMonochrome = false)
            val packageInfo = RemoteAppsPackageInfo(icon, Intent(), TEST_LABEL, emptyList())
            remoteAppsPackageInfo.dispatchValue(packageInfo)
        }

        val container = controllers.taskbarViewController.remoteAppsButtonContainer
        assertThat(container).isNotNull()
        assertThat(container?.parent).isNotNull()
    }

    @Test
    fun packageAvailabilityChanged_updatesListenerView() {
        val activityContext = taskbarUnitTestRule.activityContext
        val displayId = activityContext.displayId

        // Case: Initial state.
        runOnTaskbarUiThreadSync {
            assertThat(AbstractFloatingView.hasAnyView(activityContext, TYPE_REMOTE_APPS_PANEL))
                .isFalse()
        }

        // Case: Matching task on different display.
        runOnTaskbarUiThreadSync {
            val icon = RemoteAppsPackageIcon(TEST_ICON, isMonochrome = false)
            val task = RemoteAppsPackageTask(taskId = 1, displayId = displayId + 1)
            val packageInfo = RemoteAppsPackageInfo(icon, Intent(), TEST_LABEL, listOf(task))
            remoteAppsPackageInfo.dispatchValue(packageInfo)
            assertThat(AbstractFloatingView.hasAnyView(activityContext, TYPE_REMOTE_APPS_PANEL))
                .isFalse()
        }

        // Case: Matching task on same display.
        runOnTaskbarUiThreadSync {
            val icon = RemoteAppsPackageIcon(TEST_ICON, isMonochrome = false)
            val task = RemoteAppsPackageTask(taskId = 1, displayId = displayId)
            val packageInfo = RemoteAppsPackageInfo(icon, Intent(), TEST_LABEL, listOf(task))
            remoteAppsPackageInfo.dispatchValue(packageInfo)
            assertThat(AbstractFloatingView.hasAnyView(activityContext, TYPE_REMOTE_APPS_PANEL))
                .isTrue()
        }

        // Case: No matching task.
        runOnTaskbarUiThreadSync {
            val icon = RemoteAppsPackageIcon(TEST_ICON, isMonochrome = false)
            val packageInfo = RemoteAppsPackageInfo(icon, Intent(), TEST_LABEL, emptyList())
            remoteAppsPackageInfo.dispatchValue(packageInfo)
            assertThat(AbstractFloatingView.hasAnyView(activityContext, TYPE_REMOTE_APPS_PANEL))
                .isFalse()
        }
    }

    @Test
    fun closingAbstractFloatingViewRemovesTask() {
        val activityContext = taskbarUnitTestRule.activityContext
        val displayId = activityContext.displayId

        runOnTaskbarUiThreadSync {
            // Verify initial state.
            val icon = RemoteAppsPackageIcon(TEST_ICON, isMonochrome = false)
            val task = RemoteAppsPackageTask(taskId = 1, displayId = displayId)
            val packageInfo = RemoteAppsPackageInfo(icon, Intent(), TEST_LABEL, listOf(task))
            remoteAppsPackageInfo.dispatchValue(packageInfo)
            assertThat(controller.isRemoteAppsPanelClosing).isFalse()

            // Close abstract floating view.
            AbstractFloatingViewHelper.closeOpenViews(
                activityContext,
                /* animate= */ false,
                TYPE_REMOTE_APPS_PANEL,
            )
            assertThat(controller.isRemoteAppsPanelClosing).isTrue()
            verify(activityManagerWrapper).removeTask(task.taskId)
        }

        // Verify state automatically resets.
        waitForLooperWithDelaySync(getTaskbarUiThread(), TimeUnit.SECONDS.toMillis(1L))
        assertThat(controller.isRemoteAppsPanelClosing).isFalse()
    }

    private fun waitForLooperWithDelaySync(executor: LooperExecutor, delayMillis: Long) {
        val future = CompletableFuture<Void>()
        getTaskbarUiThread().handler.postDelayed({ future.complete(null) }, delayMillis)
        if (isRunningInRobolectric) RoboApiWrapper.waitForLooperSync(executor.looper)
        future.get()
    }

    private companion object {
        const val TEST_LABEL = "Remote App"
        val TEST_ICON = Color.RED.toDrawable().constantState!!
    }
}
