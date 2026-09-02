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

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.taskbar.TaskbarViewTestUtil.createTask
import com.android.launcher3.taskbar.rules.TaskbarUnitTestRule
import com.android.launcher3.taskbar.rules.TaskbarWindowSandboxContext
import com.android.quickstep.util.SingleTask
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class TaskbarDragControllerTest {

    @get:Rule(order = 0) val context = TaskbarWindowSandboxContext.create()
    @get:Rule(order = 1) val taskbarUnitTestRule = TaskbarUnitTestRule(context)

    private val dragController by taskbarUnitTestRule.delegate { it.taskbarDragController }

    private val userHandle = Process.myUserHandle()
    private val settingsComponent =
        ComponentName("com.android.settings", "com.android.settings.Settings")
    private val subActivityComponent =
        ComponentName(
            "com.android.settings",
            "com.android.settings.homepage.SettingsHomepageActivity",
        )

    @Test
    fun getComponentForSingleTask_resolvesLauncherComponentFromPackageManagerHelper() {
        val launcherApps = context.base.spyServiceForChildren(LauncherApps::class.java)
        val mockActivityInfo =
            mock<LauncherActivityInfo> { on { componentName } doReturn settingsComponent }
        doReturn(listOf(mockActivityInfo))
            .whenever(launcherApps)
            .getActivityList(eq("com.android.settings"), any<UserHandle>())

        val task =
            createTask(id = 1, componentName = subActivityComponent, localUserHandle = userHandle)
        val singleTask = SingleTask(task)

        val resolvedComponent = dragController.getComponentForSingleTask(singleTask, userHandle)
        assertThat(resolvedComponent).isEqualTo(settingsComponent)
    }

    @Test
    fun getComponentForSingleTask_whenNoLauncherActivity_returnsNull() {
        val launcherApps = context.base.spyServiceForChildren(LauncherApps::class.java)
        doReturn(emptyList<LauncherActivityInfo>())
            .whenever(launcherApps)
            .getActivityList(anyOrNull<String>(), any<UserHandle>())

        val task =
            createTask(id = 1, componentName = subActivityComponent, localUserHandle = userHandle)
        val singleTask = SingleTask(task)

        val resolvedComponent = dragController.getComponentForSingleTask(singleTask, userHandle)
        assertThat(resolvedComponent).isNull()
    }

    @Test
    fun getMainActivityLaunchIntent_whenSecurityExceptionThrown_returnsNullWithoutCrashing() {
        val launcherApps = context.base.spyServiceForChildren(LauncherApps::class.java)
        doThrow(
                SecurityException(
                    "Attempt to launch activity without category Intent.CATEGORY_LAUNCHER"
                )
            )
            .whenever(launcherApps)
            .getMainActivityLaunchIntent(
                any<ComponentName>(),
                anyOrNull<Bundle>(),
                any<UserHandle>(),
            )

        val result = dragController.getMainActivityLaunchIntent(subActivityComponent, userHandle)
        assertThat(result).isNull()
    }

    @Test
    fun getMainActivityLaunchIntent_whenSuccessful_returnsPendingIntent() {
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                Intent().setComponent(settingsComponent),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val launcherApps = context.base.spyServiceForChildren(LauncherApps::class.java)
        doReturn(pendingIntent)
            .whenever(launcherApps)
            .getMainActivityLaunchIntent(
                any<ComponentName>(),
                anyOrNull<Bundle>(),
                any<UserHandle>(),
            )

        val result = dragController.getMainActivityLaunchIntent(settingsComponent, userHandle)
        assertThat(result).isSameInstanceAs(pendingIntent)
    }

    @Test
    fun getMainActivityLaunchIntent_whenComponentNull_returnsNull() {
        val result = dragController.getMainActivityLaunchIntent(null, userHandle)
        assertThat(result).isNull()
    }
}
