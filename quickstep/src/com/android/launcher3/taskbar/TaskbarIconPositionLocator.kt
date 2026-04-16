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
import android.os.RemoteException
import android.util.Log
import com.android.launcher3.util.Executors.getTaskbarUiThread
import com.android.quickstep.SystemUiProxy
import com.android.wm.shell.desktopmode.api.ITaskbarIconPositionCallback
import com.android.wm.shell.desktopmode.api.ITaskbarIconPositionLocator

/** Provides a utility to locate the positions of Taskbar icons for given tasks. */
class TaskbarIconPositionLocator(
    private val sysuiProxy: SystemUiProxy,
    private val taskbarProvider: TaskbarProvider,
) {

    /** Returns the [TaskbarActivityContext] for a given display. */
    interface TaskbarProvider {
        fun getTaskbarForDisplay(displayId: Int): TaskbarActivityContext?
    }

    /**
     * Registers the icon locator through [SystemUiProxy] so SysUI / WM Shell can use this utility.
     */
    fun registerForSysUi() {
        sysuiProxy.setTaskbarIconPositionLocator(createIconPositionLocator())
    }

    /** Unregisters the icon locator through [SystemUiProxy]. */
    fun unregisterForSysUi() {
        sysuiProxy.setTaskbarIconPositionLocator(null)
    }

    private fun createIconPositionLocator() =
        object : ITaskbarIconPositionLocator.Stub() {
            override fun getIconCenterPositions(
                taskIds: IntArray,
                displayIds: IntArray,
                callback: ITaskbarIconPositionCallback,
            ) =
                getTaskbarUiThread().execute {
                    val iconPositions = ArrayList<PointF?>(taskIds.size)
                    for (i in taskIds.indices) {
                        iconPositions.add(getAppIconCentrePosition(displayIds[i], taskIds[i]))
                    }
                    try {
                        callback.onTaskbarIconPositionResult(iconPositions)
                    } catch (e: RemoteException) {
                        Log.e(TAG, "Couldn't call onTaskbarIconPositionResult()", e)
                    }
                }
        }

    private fun getAppIconCentrePosition(displayId: Int, taskId: Int): PointF? {
        val activityContext: TaskbarActivityContext =
            taskbarProvider.getTaskbarForDisplay(displayId) ?: return null
        val bounds =
            activityContext.controllers.taskbarViewController.getAppIconBounds(taskId)
                ?: return null
        return PointF(bounds.exactCenterX(), bounds.exactCenterY())
    }

    companion object {
        private const val TAG = "TaskbarIconPositionLocator"
    }
}
