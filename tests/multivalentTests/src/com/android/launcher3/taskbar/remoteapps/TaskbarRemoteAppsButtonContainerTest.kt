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

import android.content.ContextWrapper
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.Flags
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.statehandlers.DesktopVisibilityController
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.runOnTaskbarUiThreadSync
import com.android.launcher3.taskbar.remoteapps.RemoteAppsPackageProvider.Companion.EXTRA_IS_FULL_SCREEN
import com.android.launcher3.taskbar.remoteapps.RemoteAppsPackageProvider.Companion.REMOTE_APPS_INTENT_ACTION
import com.android.launcher3.taskbar.rules.TaskbarModeRule
import com.android.launcher3.taskbar.rules.TaskbarModeRule.Mode
import com.android.launcher3.taskbar.rules.TaskbarModeRule.TaskbarMode
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR
import com.android.launcher3.util.MutableListenableRef
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
@EnableFlags(Flags.FLAG_ENABLE_TASKBAR_REMOTE_APPS)
class TaskbarRemoteAppsButtonContainerTest {

    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()
    @get:Rule(order = 1) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 2) val taskbarUnitTestRule = TaskbarUnitTestRule(context)
    @get:Rule(order = 3) val taskbarModeRule = TaskbarModeRule(context)

    private val packageProvider by lazy { context.base.appComponent.remoteAppsPackageProvider }
    private val workspaceItemRef = MutableListenableRef<WorkspaceItemInfo?>(null)
    private lateinit var buttonContainer: TaskbarRemoteAppsButtonContainer
    private var interceptedIntent: Intent? = null
    private val desktopVisibilityController: DesktopVisibilityController
        get() = DesktopVisibilityController.INSTANCE[context]

    @Before
    fun setUp() {
        doReturn(listOf(createResolveInfo()))
            .whenever(context.base.packageManager)
            .queryIntentActivities(any<android.content.Intent>(), any<Int>())

        packageProvider.updateResources()
        UI_HELPER_EXECUTOR.submit {}.get()

        doReturn(ApplicationInfo().apply { packageName = TEST_PACKAGE })
            .whenever(context.base.packageManager)
            .getApplicationInfo(eq(TEST_PACKAGE), any<Int>())

        runOnTaskbarUiThreadSync {
            buttonContainer =
                TaskbarRemoteAppsButtonContainer(
                    object : ContextWrapper(taskbarUnitTestRule.activityContext) {
                        override fun startActivity(intent: Intent) {
                            interceptedIntent = intent
                        }
                    }
                )
        }
    }

    @Test
    @TaskbarMode(Mode.PINNED)
    fun testClickListener_notDesktopMode_callsSystemUiProxyWithCorrectBounds() {
        val launchIntent =
            Intent(REMOTE_APPS_INTENT_ACTION).apply { flags = FLAG_ACTIVITY_NEW_TASK }
        updateWorkspaceItem(launchIntent)
        assertThat(buttonContainer.contentDescription.toString()).isEqualTo(TEST_LABEL)

        setDesktopMode(false)
        runOnTaskbarUiThreadSync { buttonContainer.performClick() }

        assertThat(interceptedIntent).isNotNull()
        assertThat(interceptedIntent?.getBooleanExtra(EXTRA_IS_FULL_SCREEN, false)).isTrue()
    }

    @Test
    @TaskbarMode(Mode.PINNED)
    fun testClickListener_desktopMode_callsSystemUiProxyWithCalculatedBounds() {
        val launchIntent =
            Intent(REMOTE_APPS_INTENT_ACTION).apply { flags = FLAG_ACTIVITY_NEW_TASK }
        updateWorkspaceItem(launchIntent)
        assertThat(buttonContainer.contentDescription.toString()).isEqualTo(TEST_LABEL)
        setDesktopMode(true)

        runOnTaskbarUiThreadSync {
            buttonContainer.layout(100, 100, 148, 148)
            buttonContainer.performClick()
        }

        assertThat(interceptedIntent).isNotNull()
        assertThat(interceptedIntent?.getBooleanExtra(EXTRA_IS_FULL_SCREEN, true)).isFalse()
    }

    private fun setDesktopMode(isInDesktopMode: Boolean) {
        whenever(desktopVisibilityController.isInDesktopMode(any())).thenReturn(isInDesktopMode)
    }

    private fun updateWorkspaceItem(launchIntent: Intent): WorkspaceItemInfo {
        val info =
            WorkspaceItemInfo().apply {
                intent = launchIntent
                title = TEST_LABEL
                contentDescription = TEST_LABEL
            }
        runOnTaskbarUiThreadSync { buttonContainer.updateIcon(info) }
        return info
    }

    private fun createResolveInfo() =
        ResolveInfo().apply {
            activityInfo =
                ActivityInfo().apply {
                    packageName = TEST_PACKAGE
                    name = TEST_ACTIVITY
                    applicationInfo = ApplicationInfo().apply { packageName = TEST_PACKAGE }
                }
        }

    private companion object {
        const val TEST_PACKAGE = "com.test.package"
        const val TEST_ACTIVITY = "TestActivity"
        const val TEST_LABEL = "Remote App"
    }
}
