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

import android.graphics.PointF
import android.graphics.Rect
import android.platform.test.flag.junit.SetFlagsRule
import com.android.launcher3.taskbar.TaskbarControllerTestUtil.waitForIdleSync
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.launcher3.util.LauncherMultivalentJUnit
import com.android.quickstep.SystemUiProxy
import com.android.wm.shell.desktopmode.api.ITaskbarIconPositionCallback
import com.android.wm.shell.desktopmode.api.ITaskbarIconPositionLocator
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(LauncherMultivalentJUnit::class)
class TaskbarIconPositionLocatorTest : TaskbarBaseTestCase() {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val sysUiProxy = mock<SystemUiProxy>()
    private val taskbarGetter =
        object : TaskbarIconPositionLocator.TaskbarProvider {
            override fun getTaskbarForDisplay(displayId: Int): TaskbarActivityContext =
                taskbarActivityContext
        }
    private val nullTaskbarGetter =
        object : TaskbarIconPositionLocator.TaskbarProvider {
            override fun getTaskbarForDisplay(displayId: Int): TaskbarActivityContext? = null
        }
    private val iconPositionCallback = mock<ITaskbarIconPositionCallback>()

    private val iconPositionLocator = TaskbarIconPositionLocator(sysUiProxy, taskbarGetter)
    private val nullTaskbarIconPositionLocator =
        TaskbarIconPositionLocator(sysUiProxy, nullTaskbarGetter)

    @Before
    fun setUp() {
        whenever(taskbarActivityContext.controllers).thenReturn(taskbarControllers)
    }

    @Test
    fun register_callsSysUiProxy() {
        iconPositionLocator.registerForSysUi()
        verify(sysUiProxy).setTaskbarIconPositionLocator(any())

        iconPositionLocator.unregisterForSysUi()
        verify(sysUiProxy).setTaskbarIconPositionLocator(eq(null))
    }

    @Test
    fun getIconCenterPositions_noTaskbarActivity_callsCallback() {
        val arg = argumentCaptor<ITaskbarIconPositionLocator>()
        nullTaskbarIconPositionLocator.registerForSysUi()
        verify(sysUiProxy).setTaskbarIconPositionLocator(arg.capture())
        val taskIds = intArrayOf(1)
        val displayIds = intArrayOf(2)

        arg.firstValue.getIconCenterPositions(taskIds, displayIds, iconPositionCallback)
        getTaskbarUiThread().waitForIdleSync()

        verify(iconPositionCallback).onTaskbarIconPositionResult(eq(listOf(null)))
    }

    @Test
    fun getIconCenterPositions_noBoundsForTask_callsCallback() {
        val arg = argumentCaptor<ITaskbarIconPositionLocator>()
        iconPositionLocator.registerForSysUi()
        verify(sysUiProxy).setTaskbarIconPositionLocator(arg.capture())
        val taskIds = intArrayOf(1)
        val displayIds = intArrayOf(2)
        whenever(taskbarViewController.getAppIconBounds(anyInt())).thenReturn(null)

        arg.firstValue.getIconCenterPositions(taskIds, displayIds, iconPositionCallback)
        getTaskbarUiThread().waitForIdleSync()

        verify(iconPositionCallback).onTaskbarIconPositionResult(eq(listOf(null)))
    }

    @Test
    fun getIconCenterPositions_boundsExistForTask_callsCallback() {
        val arg = argumentCaptor<ITaskbarIconPositionLocator>()
        iconPositionLocator.registerForSysUi()
        verify(sysUiProxy).setTaskbarIconPositionLocator(arg.capture())
        val taskIds = intArrayOf(1)
        val displayIds = intArrayOf(2)
        val taskRect = Rect(1, 2, 3, 4)
        whenever(taskbarViewController.getAppIconBounds(anyInt())).thenReturn(taskRect)

        arg.firstValue.getIconCenterPositions(taskIds, displayIds, iconPositionCallback)
        getTaskbarUiThread().waitForIdleSync()

        val expectedPos = PointF(2f, 3f) // x=centreOf(1,3), y=centreOf(2,4)
        verify(iconPositionCallback).onTaskbarIconPositionResult(eq(listOf(expectedPos)))
    }
}
